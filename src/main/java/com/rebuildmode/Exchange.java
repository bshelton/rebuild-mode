package com.rebuildmode;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Value;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import static com.rebuildmode.Rebuild.Kind.*;
import static com.rebuildmode.Rebuild.require;
import static net.runelite.api.GrandExchangeOfferState.*;

final class Exchange
{
	@Value
	static class Snapshot
	{
		int slot;
		GrandExchangeOfferState state;
		int id;
		int total;
		long price;
		int filled;
		long amount;

		static Snapshot read(int slot, GrandExchangeOffer offer)
		{
			return offer.getState() == EMPTY ? new Snapshot(slot, EMPTY, 0, 0, 0, 0, 0)
				: new Snapshot(slot, offer.getState(), offer.getItemId(), offer.getTotalQuantity(),
					offer.getPrice(), offer.getQuantitySold(), offer.getSpent());
		}

		boolean buy()
		{
			return state == BUYING || state == BOUGHT || state == CANCELLED_BUY;
		}

		boolean follows(Snapshot old)
		{
			return old != null && (old.state == BUYING || old.state == SELLING)
				&& old.id == id && old.buy() == buy() && old.total == total && old.price == price
				&& old.filled <= filled && old.amount <= amount;
		}

		String key()
		{
			return slot + "/" + state + "/" + total + "/" + price + "/" + filled;
		}

		static Snapshot decode(Rebuild.Event e)
		{
			String[] fields = e.reference.split("/");
			require(fields.length == 5);
			Snapshot s = new Snapshot(Integer.parseInt(fields[0]), GrandExchangeOfferState.valueOf(fields[1]),
				e.raw, Integer.parseInt(fields[2]), Long.parseLong(fields[3]), Integer.parseInt(fields[4]), e.amount);
			require(s.slot >= 0 && s.amount >= 0 && s.price >= 0 && s.filled >= 0 && s.filled <= s.total);
			require(s.state == EMPTY ? e.id == 0 && s.filled == 0 : e.id > 0 && s.id > 0);
			return s;
		}
	}

	@Value
	static class Fill
	{
		String reference;
		int slot;
		int id;
		boolean buy;
		int quantity;
		long amount;
		long observedAt;
		@lombok.With long budget;
		@lombok.With String exclusion;

		boolean isAmbiguous()
		{
			return !exclusion.isEmpty();
		}
	}

	private final Map<Integer, Snapshot> slots = new HashMap<>();
	private final Map<Integer, String> uncertain = new HashMap<>();
	final Map<String, Fill> pending = new LinkedHashMap<>();

	void observe(Rebuild state, Snapshot next, int canonical, boolean baseline)
	{
		Snapshot old = slots.get(next.slot);
		if (state.run == 0 || (next.equals(old) && (!baseline || next.state == EMPTY
			|| !uncertain.get(next.slot).isEmpty())))
		{
			return;
		}
		String note = "Slot " + (next.slot + 1) + " • " + next.state + " • " + next.filled + "/" + next.total;
		state.apply(new Rebuild.Event(System.currentTimeMillis(), baseline ? GE_BASELINE : GE_UPDATE,
			canonical, next.id, next.amount, next.key(), note));
	}

	void record(Rebuild.Event e, int index, long balance)
	{
		Snapshot next = Snapshot.decode(e);
		Snapshot old = slots.put(next.slot, next);
		boolean continued = next.follows(old);
		String reason = "";
		if (next.state != EMPTY)
		{
			if (e.kind == GE_BASELINE || old == null)
			{
				reason = "Offer already present when tracking began or resumed.";
			}
			else if (old.state != EMPTY)
			{
				reason = continued ? uncertain.get(next.slot) : "Offer changed without a verified empty slot.";
			}
		}
		uncertain.put(next.slot, reason);
		if (next.state == EMPTY || next.equals(old))
		{
			return;
		}
		int quantity = next.filled - (continued ? old.filled : 0);
		long amount = next.amount - (continued ? old.amount : 0);
		if (quantity > 0)
		{
			String ref = "GE-" + index;
			if (e.id == ItemID.OSRS_BOND || e.id == ItemID.BOUGHT_OSRS_BOND)
			{
				reason = "Bonds are excluded from eligible transactions.";
			}
			else if (amount <= 0)
			{
				reason = "No positive transaction amount could be verified.";
			}
			pending.put(ref, new Fill(ref, next.slot, e.id, next.buy(), quantity, amount, e.time, balance, reason));
		}
	}

	// Later income cannot retroactively fund a purchase. A debit uses the same
	// pool of eligible GP across all outstanding fills.
	void spent(long gp)
	{
		pending.replaceAll((ref, fill) -> fill.buy ? fill.withBudget(Math.max(0, fill.budget - gp)) : fill);
	}

	void revoked(int id)
	{
		pending.replaceAll((ref, fill) -> fill.buy && fill.id == id ? fill.withExclusion("Manually re-locked after this purchase.") : fill);
	}

	static long available(Map<String, LootLot> lots, Fill fill)
	{
		return lots.values().stream().filter(l -> l.getDrop().id == fill.id && l.getDrop().time <= fill.observedAt).mapToLong(LootLot::getRemaining).sum();
	}

	// Player confirms the entire fill came from these pickups. Consume oldest first.
	private static void consume(Rebuild state, Fill fill)
	{
		long quantity = fill.quantity;
		require(quantity > 0 && available(state.lots, fill) >= quantity);
		for (Map.Entry<String, LootLot> entry : state.lots.entrySet())
		{
			LootLot lot = entry.getValue();
			if (quantity > 0 && lot.getDrop().id == fill.id && lot.getDrop().time <= fill.observedAt && lot.getRemaining() > 0)
			{
				long used = Math.min(quantity, lot.getRemaining());
				entry.setValue(lot.remove(used));
				quantity -= used;
			}
		}
	}

	void review(Rebuild state, Rebuild.Event e)
	{
		Fill fill = pending.get(e.reference);
		require(fill != null && fill.id == e.id);
		if (e.kind == GE_IGNORE)
		{
			require(e.amount == 0);
		}
		else
		{
			require(!fill.isAmbiguous() && e.amount > 0 && e.amount <= fill.amount);
			if (e.kind == GE_BUY)
			{
				require(fill.buy && e.amount == fill.amount && fill.budget >= e.amount
					&& state.balance >= e.amount && state.rule.equals("PvM rebuild"));
				spent(e.amount);
				state.balance -= e.amount;
				state.catalog.add(e.id);
				if (!state.unlocked(e.id))
				{
					state.permissions.put(e.id, e);
				}
			}
			else
			{
				require(e.kind == GE_SELL && !fill.buy && e.id != ItemID.COINS);
				long balance = Math.addExact(state.balance, e.amount);
				consume(state, fill);
				state.balance = balance;
			}
		}
		pending.remove(e.reference);
	}
}
