package com.rebuildmode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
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
	private final Map<String, Integer> observed = new LinkedHashMap<>();
	private final Map<String, Long> suggestions = new HashMap<>();
	private final Map<Integer, Integer> lastWarning = new HashMap<>();
	private Set<Integer> wornLocked = Set.of();
	private int takeId = -1;
	private int takeTick;
	private boolean autoConfirm;

	Snapshot snapshot()
	{
		return new Snapshot(inventory, equipment, bank);
	}

	void candidate(Rebuild.Event event, int tick)
	{
		// Arrival order lets us retire old matching evidence without scanning the review queue.
		Iterator<Integer> times = observed.values().iterator();
		while (times.hasNext() && tick - times.next() > MAX_AGE)
		{
			times.remove();
		}
		observed.put(event.reference, tick);
	}

	Map<String, Long> suggestions(Rebuild state)
	{
		suggestions.keySet().retainAll(state.pending.keySet());
		return Map.copyOf(suggestions);
	}

	void take(int raw, int tick, boolean autoConfirm)
	{
		this.autoConfirm = autoConfirm;
		takeId = raw;
		takeTick = tick;
	}

	boolean update(Location location, Map<Integer, Long> counts, Map<Integer, Long> raw, int tick,
		boolean bankOpen, Rebuild state)
	{
		Map<Integer, Long> next = Map.copyOf(counts);
		switch (location)
		{
			case BANK:
				takeId = -1;
				boolean bankChanged = !next.equals(bank);
				bank = next;
				return bankChanged;
			case EQUIPMENT:
				boolean wornChanged = !next.equals(equipment);
				equipment = next;
				return wornChanged;
			case INVENTORY:
				boolean changed = !next.equals(inventory);
				if (rawInventory != null && !bankOpen && takeId > 0 && tick >= takeTick && tick - takeTick <= 8)
				{
					long delta = raw.getOrDefault(takeId, 0L) - rawInventory.getOrDefault(takeId, 0L);
					if (delta > 0)
					{
						matchPickup(state, tick, delta);
						takeId = -1;
						changed = true;
					}
				}
				if (bankOpen)
				{
					takeId = -1;
				}
				rawInventory = Map.copyOf(raw);
				inventory = next;
				return changed;
			default:
				throw new IllegalArgumentException();
		}
	}

	// Match only one recent, exact raw variant. A click and net gain are clues, never proof.
	private void matchPickup(Rebuild state, int tick, long delta)
	{
		String match = null;
		for (Map.Entry<String, Integer> entry : observed.entrySet())
		{
			Rebuild.Event drop = state.pending.get(entry.getKey());
			if (drop == null || drop.raw != takeId || entry.getValue() > takeTick || tick - entry.getValue() > MAX_AGE)
			{
				continue;
			}
			if (match != null || delta > drop.amount)
			{
				return;
			}
			match = entry.getKey();
		}
		if (match != null)
		{
			Rebuild.Event drop = state.pending.get(match);
			boolean coins = drop.raw == ItemID.COINS && drop.id == ItemID.COINS;
			if (!autoConfirm || delta != drop.amount || suggestions.containsKey(match)
				|| (coins && state.balance > Long.MAX_VALUE - delta))
			{
				suggestions.putIfAbsent(match, delta);
				return;
			}
			observed.remove(match);
			state.confirmPickup(match, delta);
			if (coins)
			{
				state.apply(Rebuild.Event.action(Rebuild.Kind.CREDIT_COINS, drop.id, delta, match,
					"Auto pickup | " + drop.note));
			}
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
