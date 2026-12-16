package com.rebuildmode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;
import net.runelite.api.gameval.ItemID;

// Session-only evidence. Inventory changes alone never establish a pickup.
final class Possessions
{
	enum Location { INVENTORY, EQUIPMENT, BANK }

	@Value
	static class Snapshot
	{
		Map<Integer, Long> inventory;
		Map<Integer, Long> equipment;
		Map<Integer, Long> bank;

		String describe(int id)
		{
			return "Inv " + count(inventory, id) + "   Worn " + count(equipment, id) + "   Bank " + count(bank, id);
		}

		private static String count(Map<Integer, Long> container, int id)
		{
			return container == null ? "?" : String.valueOf(container.getOrDefault(id, 0L));
		}
	}

	private Map<Integer, Long> inventory;
	private Map<Integer, Long> equipment;
	private Map<Integer, Long> bank;
	private Map<Integer, Long> rawInventory;
	private static final int MAX_AGE = 200;
	@Value
	private static class Candidate
	{
		int tick;
		long price;
	}

	private final Map<String, Candidate> observed = new LinkedHashMap<>();
	private long pickedValue;
	private boolean unknownPrice;
	private int equipmentTick = -1;
	private Map<Integer, Long> previousEquipment;
	private final Map<Integer, Integer> lastWarning = new HashMap<>();
	private Set<Integer> wornLocked = Set.of();
	@Value
	private static class Take
	{
		int canonical;
		int tick;
		boolean auto;
	}

	private final Map<Integer, Take> takes = new LinkedHashMap<>();

	Snapshot snapshot()
	{
		return new Snapshot(inventory, equipment, bank);
	}

	void candidate(Rebuild.Event event, int tick, long price)
	{
		Iterator<Candidate> times = observed.values().iterator();
		while (times.hasNext() && tick - times.next().tick > MAX_AGE)
		{
			times.remove();
		}
		observed.put(event.reference, new Candidate(tick, price));
	}

	String pickedEstimate()
	{
		return String.format("%,d", pickedValue) + (unknownPrice ? " + unknown" : "");
	}

	void resetInventory()
	{
		rawInventory = null;
		takes.clear();
	}

	void take(int raw, int tick, boolean autoConfirm)
	{
		take(raw, raw, tick, autoConfirm);
	}

	void take(int raw, int canonical, int tick, boolean autoConfirm)
	{
		takes.values().removeIf(take -> tick - take.tick > 8);
		takes.put(raw, new Take(canonical, tick, autoConfirm));
	}

	boolean update(Location location, Map<Integer, Long> counts, Map<Integer, Long> raw, int tick,
		boolean transfer, Rebuild state)
	{
		Map<Integer, Long> next = Map.copyOf(counts);
		switch (location)
		{
			case BANK:
				takes.clear();
				boolean bankChanged = !next.equals(bank);
				bank = next;
				return bankChanged;
			case EQUIPMENT:
				boolean wornChanged = !next.equals(equipment);
				previousEquipment = equipment;
				equipmentTick = tick;
				equipment = next;
				return wornChanged;
			case INVENTORY:
				boolean changed = !next.equals(inventory);
				if (transfer || rawInventory == null)
				{
					takes.clear();
				}
				else if (state.dropOnly())
				{
					// Compare canonical quantities, so noting or moving worn gear
					// into the inventory does not count as a new acquisition.
					for (Map.Entry<Integer, Long> item : next.entrySet())
					{
						int id = item.getKey();
						if (item.getValue() > inventory.getOrDefault(id, 0L)
							&& (equipment == null || !equipment.containsKey(id))
							&& (previousEquipment == null || tick - equipmentTick > 1 || !previousEquipment.containsKey(id))
							&& takes.values().stream().noneMatch(take -> take.canonical == id && tick - take.tick <= 8))
						{
							state.acquired(id);
						}
					}
				}
				Iterator<Map.Entry<Integer, Take>> clicks = takes.entrySet().iterator();
				while (clicks.hasNext())
				{
					Map.Entry<Integer, Take> click = clicks.next();
					int takeId = click.getKey();
					Take take = click.getValue();
					if (tick < take.tick || tick - take.tick > 8)
					{
						clicks.remove();
						continue;
					}
					long delta = raw.getOrDefault(takeId, 0L) - rawInventory.getOrDefault(takeId, 0L);
					if (delta > 0)
					{
						matchPickup(state, tick, delta, takeId, take);
						clicks.remove();
						changed = true;
					}
				}
				rawInventory = Map.copyOf(raw);
				inventory = next;
				return changed;
			default:
				throw new IllegalArgumentException();
		}
	}

	// Match only the observed inventory gain. Prefer the latest matching
	// drops and never infer that an entire pile was picked up.
	private void matchPickup(Rebuild state, int tick, long delta, int takeId, Take take)
	{
		if (!take.auto && !state.dropOnly())
		{
			return;
		}
		List<Rebuild.Event> matches = new ArrayList<>();
		long available = 0;
		for (Map.Entry<String, Candidate> entry : observed.entrySet())
		{
			Rebuild.Event drop = state.pending.get(entry.getKey());
			Candidate candidate = entry.getValue();
			if (drop == null || drop.raw != takeId || candidate.tick > take.tick || tick - candidate.tick > MAX_AGE)
			{
				continue;
			}
			matches.add(drop);
			available += drop.amount;
		}
		if (available < delta)
		{
			state.acquired(take.canonical);
			return;
		}
		boolean coins = state.wallet() && takeId == ItemID.COINS;
		if (coins && state.balance > Long.MAX_VALUE - delta)
		{
			return;
		}
		for (int i = matches.size() - 1; i >= 0 && delta > 0; i--)
		{
			Rebuild.Event drop = matches.get(i);
			long quantity = Math.min(drop.amount, delta);
			long price = observed.remove(drop.reference).price;
			state.confirmPickup(drop.reference, quantity);
			if (coins)
			{
				state.apply(Rebuild.Event.action(Rebuild.Kind.CREDIT_COINS, drop.id, quantity, drop.reference,
					"Auto pickup | " + drop.note));
			}
			if (price <= 0 || quantity > (Long.MAX_VALUE - pickedValue) / price)
			{
				unknownPrice = true;
			}
			else
			{
				pickedValue += price * quantity;
			}
			delta -= quantity;
		}
	}

	Set<Integer> warnings(Set<Integer> locked, int tick)
	{
		Set<Integer> result = new HashSet<>();
		for (int id : locked)
		{
			if (!wornLocked.contains(id) && (!lastWarning.containsKey(id) || tick - lastWarning.get(id) >= 15))
			{
				result.add(id);
				lastWarning.put(id, tick);
			}
		}
		wornLocked = Set.copyOf(locked);
		return result;
	}
}
