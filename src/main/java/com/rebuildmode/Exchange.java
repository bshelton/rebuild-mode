package com.rebuildmode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
		boolean debitOnly;
		@lombok.With long budget;
		@lombok.With String exclusion;

		boolean isAmbiguous()
		{
			return !exclusion.isEmpty();
		}
	}

	@Value
	private static class Reservation
	{
		int canonical;
		Snapshot order;
		@lombok.With boolean revoked;

		long held()
		{
			return Math.multiplyExact(order.price, order.total - order.filled);
		}

		boolean matches(Snapshot next, int id)
		{
			if (canonical != id || !next.follows(order) || next.filled > next.total)
			{
				return false;
			}
			long cost = next.amount - order.amount;
			int units = next.filled - order.filled;
			return units == 0 ? cost == 0 : cost >= units && cost <= order.price * units;
		}
	}

	private final Map<Integer, Reservation> reservations = new HashMap<>();
	private final Map<Integer, Snapshot> slots = new HashMap<>();
	private final Map<Integer, String> uncertain = new HashMap<>();
	final Map<String, Fill> pending = new LinkedHashMap<>();
	// Only the current live offer can supply collection evidence. The journal
	// still replays old manual settlements, but never queues them for the player.
	private final Map<Integer, List<Fill>> sales = new HashMap<>();
	private final Map<Integer, Long> payouts = new HashMap<>();

	void payout(int slot, long coins)
	{
		Snapshot order = slots.get(slot);
		if (sales.containsKey(slot) && order.filled == order.total && coins > 0 && coins <= order.amount)
		{
			payouts.merge(slot, coins, (previous, current) -> previous.equals(current) ? previous : 0L);
		}
	}

	private void trackSale(Rebuild state, Snapshot old, Snapshot next, Fill fill, boolean baseline)
	{
		int slot = next.slot;
		List<Fill> parts = sales.get(slot);
		if (!baseline && (next.state == SELLING || next.state == SOLD))
		{
			boolean continued = next.follows(old);
			if (continued && next.filled == old.filled && next.amount == old.amount)
			{
				return;
			}
			if (fill != null && !fill.isAmbiguous() && fill.id != ItemID.COINS
				&& (fill.quantity == next.filled ? available(state.lots, fill) >= next.total : continued && parts != null))
			{
				if (fill.quantity == next.filled)
				{
					parts = new ArrayList<>();
					sales.put(slot, parts);
				}
				parts.add(fill);
				payouts.remove(slot);
				return;
			}
		}
		sales.remove(slot);
		Long coins = payouts.remove(slot);
		if (!baseline && next.state == EMPTY && parts != null && old.state == SOLD
			&& coins != null && coins > 0 && state.balance <= Long.MAX_VALUE - coins)
		{
			credit(state, parts, old, coins);
		}
	}

	private void credit(Rebuild state, List<Fill> parts, Snapshot sold, long coins)
	{
		Fill first = parts.get(0);
		if (sold.filled != sold.total || available(state.lots, first) < sold.total
			|| sold.amount > Integer.MAX_VALUE || coins < parts.size())
		{
			return;
		}
		// Preserve the existing per-fill journal format. Allocate the one observed
		// payout proportionally, carrying rounding forward to the last fill.
		long[] credits = new long[parts.size()];
		long gross = 0;
		long allocated = 0;
		long quantity = 0;
		for (int i = 0; i < parts.size(); i++)
		{
			Fill part = parts.get(i);
			gross += part.amount;
			quantity += part.quantity;
			long remaining = coins - allocated;
			long minimum = Math.max(1, remaining - (sold.amount - gross));
			long maximum = Math.min(part.amount, remaining - (parts.size() - i - 1));
			long share = Math.max(minimum, Math.min(maximum, coins * gross / sold.amount - allocated));
			if (part.id != first.id || part.observedAt < first.observedAt || share <= 0 || share > part.amount)
			{
				return;
			}
			credits[i] = share;
			allocated += share;
		}
		if (quantity != sold.total || gross != sold.amount || allocated != coins)
		{
			return;
		}
		for (int i = 0; i < parts.size(); i++)
		{
			Fill part = parts.get(i);
			pending.put(part.reference, part);
			state.apply(Rebuild.Event.action(GE_SELL, part.id, credits[i], part.reference, parts.size() == 1 ? "GE sale" : "Split sale " + first.reference));
		}
	}

	long reserved()
	{
		long total = 0;
		for (Reservation order : reservations.values())
		{
			total = Math.addExact(total, order.held());
		}
		return total;
	}

	boolean awaiting(int slot)
	{
		return reservations.containsKey(slot) && slots.get(slot).state == EMPTY;
	}

	boolean canFund(Rebuild state, int slot, int id, int quantity, long price)
	{
		Snapshot old = slots.get(slot);
		return state.run > 0 && "PvM rebuild".equals(state.rule) && id > 0 && !state.unlocked(id)
			&& id != ItemID.OSRS_BOND && id != ItemID.BOUGHT_OSRS_BOND
			&& old != null && old.state == EMPTY && !reservations.containsKey(slot)
			&& quantity > 0 && price > 0 && price <= state.availableGp() / quantity;
	}

	boolean reserve(Rebuild state, int slot, int raw, int id, int quantity, long price)
	{
		if (raw <= 0 || !canFund(state, slot, id, quantity, price))
		{
			return false;
		}
		Snapshot order = new Snapshot(slot, BUYING, raw, quantity, price, 0, 0);
		state.apply(new Rebuild.Event(System.currentTimeMillis(), GE_RESERVE, id, raw, 0, order.key(),
			"Slot " + (slot + 1) + " | Hold " + (price * quantity) + " GP for " + quantity + " × " + price));
		return true;
	}

	void hold(Rebuild state, Rebuild.Event event)
	{
		Snapshot order = Snapshot.decode(event);
		require(order.state == BUYING && order.filled == 0 && order.amount == 0
			&& canFund(state, order.slot, event.id, order.total, order.price));
		reservations.put(order.slot, new Reservation(event.id, order, false));
	}

	void observe(Rebuild state, Snapshot next, int canonical, boolean baseline)
	{
		Snapshot old = slots.get(next.slot);
		Reservation order = reservations.get(next.slot);
		boolean release = order != null && next.state == EMPTY;
		if (state.run == 0 || (!release && next.equals(old) && (order != null || !baseline || next.state == EMPTY
			|| !uncertain.get(next.slot).isEmpty())))
		{
			return;
		}
		boolean funded = !baseline && order != null && order.matches(next, canonical);
		String ref = "GE-" + state.history.size();
		String note = "Slot " + (next.slot + 1) + " | " + next.state + " | " + next.filled + "/" + next.total;
		state.apply(new Rebuild.Event(System.currentTimeMillis(), baseline ? GE_BASELINE : GE_UPDATE,
			canonical, next.id, next.amount, next.key(), note));
		Fill fill = pending.get(ref);
		trackSale(state, old, next, fill, baseline);
		if (funded && fill != null && !fill.isAmbiguous() && fill.amount <= state.availableGp())
		{
			state.apply(Rebuild.Event.action(GE_BUY, canonical, fill.amount, ref,
				fill.debitOnly ? "GE purchase (re-lock kept)" : "GE purchase"));
		}
		pending.remove(ref);
	}

	void record(Rebuild.Event e, int index, long balance)
	{
		Snapshot next = Snapshot.decode(e);
		Snapshot old = slots.put(next.slot, next);
		boolean continued = next.follows(old);
		Reservation order = reservations.remove(next.slot);
		boolean mismatch = order != null && !order.matches(next, e.id);
		if (order != null && !mismatch && e.kind == GE_UPDATE && next.state == BUYING && next.filled < next.total)
		{
			reservations.put(next.slot, new Reservation(e.id, next, order.revoked));
		}
		String reason = "";
		if (next.state != EMPTY)
		{
			if (mismatch)
			{
				reason = "Offer differs from the funded confirmation.";
			}
			else if (e.kind == GE_BASELINE || old == null)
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
			pending.put(ref, new Fill(ref, next.slot, e.id, next.buy(), quantity, amount, e.time,
				order != null && order.revoked, balance, reason));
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
		reservations.replaceAll((slot, order) -> order.canonical == id ? order.withRevoked(true) : order);
		pending.replaceAll((ref, fill) -> fill.buy && fill.id == id ? fill.withExclusion("Manually re-locked after this purchase.") : fill);
	}

	static long available(Map<String, LootLot> lots, Fill fill)
	{
		return lots.values().stream().filter(l -> l.getDrop().id == fill.id && l.getDrop().time <= fill.observedAt).mapToLong(LootLot::getRemaining).sum();
	}

	// Consume eligible pickups oldest first.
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
					&& state.availableGp() >= e.amount && state.rule.equals("PvM rebuild"));
				spent(e.amount);
				state.balance -= e.amount;
				state.catalog.add(e.id);
				if (!fill.debitOnly && !state.unlocked(e.id))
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
