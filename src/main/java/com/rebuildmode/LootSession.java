package com.rebuildmode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import lombok.Value;

final class LootSession
{
	@Value
	static class Stack
	{
		int raw;
		int id;
		int quantity;
		long price;
		boolean gear;
	}

	final Map<Integer, GearFilter> equipment = new HashMap<>();
	RaidRewards raid;
	final ReclaimFees fees = new ReclaimFees();
	final Possessions possessions = new Possessions();
	final Gauntlet gauntlet = new Gauntlet();
	private int lastGauntletTick = -1;
	private final Set<String> recent = new HashSet<>();
	private int tick = -1;
	private int lastChestTick;
	private Chest lastChest;
	private long estimate;
	private boolean incomplete;

	String estimate()
	{
		return String.format("%,d", estimate) + (incomplete ? " + unknown" : "");
	}

	boolean receive(Rebuild state, int tick, long time, String source, List<Stack> stacks)
	{
		return receive(state, tick, time, source, stacks, RewardSource.NPC, false);
	}

	boolean receive(Rebuild state, int tick, long time, String source, List<Stack> stacks, RewardSource type, boolean autoPickups)
	{
		Chest chest = type == RewardSource.DIRECT ? Chest.source(source) : null;
		boolean gauntletReward = type == RewardSource.DIRECT && Gauntlet.reward(source);
		if (gauntletReward && lastGauntletTick >= 0 && tick >= lastGauntletTick && tick - lastGauntletTick <= 8)
		{
			return false;
		}
		boolean reward = type != RewardSource.NPC;
		if (chest != null && lastChest == chest && tick >= lastChestTick && tick - lastChestTick <= 8)
		{
			return false;
		}
		if (state.run == 0 || source == null || source.isBlank())
		{
			return false;
		}
		List<Stack> sorted = new ArrayList<>(stacks);
		sorted.removeIf(s -> s.quantity <= 0 || s.raw <= 0 || s.id <= 0 || Gauntlet.temporary(s.raw));
		if (sorted.isEmpty())
		{
			return false;
		}
		if (this.tick != tick)
		{
			this.tick = tick;
			recent.clear();
		}
		sorted.sort(Comparator.comparingInt(Stack::getRaw).thenComparingInt(Stack::getQuantity));
		if (type == RewardSource.PICKPOCKET)
		{
			source = "Pickpocket " + source;
		}
		String activity = Grinds.normalize(source);
		if (activity.isEmpty())
		{
			return false;
		}
		StringBuilder key = new StringBuilder(activity);
		for (Stack stack : sorted)
		{
			key.append('/').append(stack.raw).append('x').append(stack.quantity);
		}
		String prefix = time + "/" + tick + "/" + key + "/";
		// Older journals used the original NPC label in observation references.
		String original = time + "/" + tick + "/" + source + key.substring(activity.length()) + "/0";
		if (state.observed(prefix + 0) || state.observed(original) || !recent.add(key.toString()))
		{
			return false;
		}
		if (type == RewardSource.PICKPOCKET && state.wallet())
		{
			sorted.removeIf(stack -> possessions.pouches.record(stack.raw, stack.quantity, autoPickups));
			if (sorted.isEmpty())
			{
				return false;
			}
		}
		if (gauntletReward)
		{
			lastGauntletTick = tick;
			gauntlet.recorded();
		}
		if (chest != null)
		{
			if (chest == Chest.MOONS)
			{
				possessions.lunar.reset();
			}
			lastChest = chest;
			lastChestTick = tick;
		}
		int winner = 0;
		long value = 0;
		int missing = 0;
		int index = 0;
		for (Stack stack : sorted)
		{
			String ref = prefix + index++;
			if ((stack.gear || (chest != null && chest.rewards.contains(stack.id))) && !state.catalog.contains(stack.id))
			{
				state.apply(new Rebuild.Event(time, Rebuild.Kind.TRACK, stack.id, stack.raw, 0, ref, reward ? source : "NPC drop"));
			}
			Rebuild.Event drop = new Rebuild.Event(time, Rebuild.Kind.LOOT, stack.id, stack.raw,
				stack.quantity, ref, source);
			if (!state.observe(drop))
			{
				continue;
			}
			long price = stack.raw == net.runelite.api.gameval.ItemID.COINS ? 1 : stack.price;
			if (type != RewardSource.CLAIMED)
			{
				possessions.candidate(drop, tick, price);
			}
			if (chest != null && state.grind == chest.key && winner == 0 && state.grinds.wanted(chest.key, stack.id))
			{
				winner = stack.id;
			}
			if (reward && (autoPickups || state.dropOnly()))
			{
				if (type == RewardSource.CLAIMED)
				{
					state.collect(drop, stack.quantity, price);
					possessions.profit.pickup(price, stack.quantity);
				}
				else
				{
					if (chest == Chest.MOONS)
					{
						possessions.lunar.remember(drop, price);
					}
					possessions.chestReward(state, drop, tick, price);
				}
			}
			if (price <= 0)
			{
				missing = 1;
			}
			else
			{
				try
				{
					value = Math.addExact(value, Math.multiplyExact(price, stack.quantity));
				}
				catch (ArithmeticException ex)
				{
					missing = 1;
				}
			}
		}
		if (state.grind > 0 || (chest != null && state.grind == chest.key))
		{
			state.apply(new Rebuild.Event(time, Rebuild.Kind.GRIND_LOOT, state.grind, missing, value,
				(reward ? "chest/" : Grinds.NPC_LOOT_PREFIX) + prefix, activity));
			if (winner != 0)
			{
				state.apply(new Rebuild.Event(time, Rebuild.Kind.COMPLETE_GOAL, chest.key, winner, 0, prefix, source));
			}
		}
		// A personal set piece confirms the gear drop even when the backpack
		// update was missed. Finish counting this chest before closing item goals.
		if (chest != null && (autoPickups || state.dropOnly()))
		{
			for (Stack stack : sorted)
			{
				if (chest.rewards.contains(stack.id) && !state.unlocked(stack.id))
				{
					state.apply(Rebuild.Event.action(Rebuild.Kind.MANUAL_UNLOCK, stack.id, 0, "chest", chest.title));
				}
			}
		}
		incomplete |= missing != 0;
		try
		{
			estimate = Math.addExact(estimate, value);
		}
		catch (ArithmeticException ex)
		{
			incomplete = true;
		}
		return true;
	}
}
