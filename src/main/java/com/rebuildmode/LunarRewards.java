package com.rebuildmode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.InterfaceID.PmoonReward;

// Loot Tracker emits the roll when the screen opens. Settle the original
// journal entries on collection so a claim never counts as a second chest.
final class LunarRewards
{
	// Old journals froze one total per grind roll, not individual prices.
	// Offer that total only if every original stack is still outstanding.
	static Map<Rebuild.Event, List<Rebuild.Event>> missed(List<Rebuild.Event> history, List<Rebuild.Event> pending)
	{
		Set<Rebuild.Event> outstanding = new HashSet<>(pending);
		Map<Rebuild.Event, List<Rebuild.Event>> result = new LinkedHashMap<>();
		for (int i = history.size() - 1; i >= 0; i--)
		{
			Rebuild.Event roll = history.get(i);
			if (roll.kind == Rebuild.Kind.START || roll.kind == Rebuild.Kind.CLEAR)
			{
				break;
			}
			if (roll.kind != Rebuild.Kind.GRIND_LOOT || !Chest.MOONS.event.equalsIgnoreCase(roll.note)
				|| roll.amount <= 0 || roll.raw != 0 || !roll.reference.startsWith("chest/"))
			{
				continue;
			}
			String prefix = roll.reference.substring("chest/".length());
			List<Rebuild.Event> drops = new ArrayList<>();
			for (int j = i - 1; j >= 0 && history.get(j).time == roll.time; j--)
			{
				Rebuild.Event drop = history.get(j);
				if (drop.kind == Rebuild.Kind.LOOT && drop.reference.startsWith(prefix))
				{
					drops.add(drop);
				}
			}
			if (!drops.isEmpty() && drops.get(drops.size() - 1).reference.equals(prefix + "0")
				&& outstanding.containsAll(drops))
			{
				result.put(roll, drops);
			}
		}
		return result;
	}

	static void recover(Rebuild state, Rebuild.Event roll, List<Rebuild.Event> drops)
	{
		if (!state.wallet() || drops.isEmpty() || state.balance > Long.MAX_VALUE - roll.amount
			|| drops.stream().anyMatch(drop -> state.pending.get(drop.reference) != drop))
		{
			return;
		}
		state.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, roll.amount, roll.reference, "Recovered Lunar Chest"));
		for (Rebuild.Event drop : drops)
		{
			state.apply(Rebuild.Event.action(Rebuild.Kind.DISMISS, drop.id, 0, drop.reference, drop.note));
		}
	}

	private final Map<Rebuild.Event, Long> preview = new LinkedHashMap<>();
	private int actionTick = -1;
	private int selected;

	void reset()
	{
		preview.clear();
		actionTick = -1;
	}

	void remember(Rebuild.Event drop, long price)
	{
		preview.put(drop, price);
	}

	void click(int component, String option, int item, int tick)
	{
		actionTick = -1;
		selected = 0;
		if (preview.isEmpty())
		{
			return;
		}
		switch (component)
		{
			case PmoonReward.BANK_ALL:
			case PmoonReward.BANK_ALL_BG_1:
			case PmoonReward.BANK_ALL_GRAPHIC_1:
			case PmoonReward.INV_ALL:
			case PmoonReward.INV_ALL_BG:
			case PmoonReward.INV_ALL_GRAPHIC:
				break;
			case PmoonReward.REWARD_INV:
				String operation = option == null ? "" : Grinds.normalize(option);
				if (item <= 0 || !(operation.startsWith("take") || operation.startsWith("bank")
					|| operation.startsWith("withdraw")))
				{
					return;
				}
				selected = item;
				break;
			default:
				return;
		}
		actionTick = tick;
	}

	boolean matches(Rebuild.Event drop, int tick)
	{
		return actionTick >= 0 && tick >= actionTick && tick - actionTick <= 8
			&& (selected == 0 || selected == drop.raw) && preview.containsKey(drop);
	}

	void changed(Rebuild state, SessionProfit profit, int tick, IntUnaryOperator count)
	{
		preview.forEach((drop, price) ->
		{
			if (matches(drop, tick) && state.pending.containsKey(drop.reference))
			{
				long quantity = drop.amount - count.applyAsInt(drop.raw);
				if (quantity > 0)
				{
					state.collect(drop, quantity, price);
					profit.pickup(price, quantity);
				}
			}
		});
		preview.keySet().removeIf(drop -> !state.pending.containsKey(drop.reference));
	}
}
