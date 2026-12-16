package com.rebuildmode;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import static net.runelite.api.gameval.ItemID.*;

// Value only pouches earned this session, at the actual payout when opened.
// Avoid writing a pair of journal entries for every successful pickpocket.
final class CoinPouches
{
	private static final Set<Integer> IDS = Set.of(
		PICKPOCKET_COIN_POUCH_CITIZEN, PICKPOCKET_COIN_POUCH_FARMER, PICKPOCKET_COIN_POUCH_HAM,
		PICKPOCKET_COIN_POUCH_WARRIOR, PICKPOCKET_COIN_POUCH_ROGUE, PICKPOCKET_COIN_POUCH_CAVEGOBLIN,
		PICKPOCKET_COIN_POUCH_GUARD, PICKPOCKET_COIN_POUCH_FREMENNIK, PICKPOCKET_COIN_POUCH_BANDIT2,
		PICKPOCKET_COIN_POUCH_DESERTBANDIT, PICKPOCKET_COIN_POUCH_KNIGHT, PICKPOCKET_COIN_POUCH_BANDIT,
		PICKPOCKET_COIN_POUCH_WATCHMAN, PICKPOCKET_COIN_POUCH_MENAPHITE, PICKPOCKET_COIN_POUCH_PALADIN,
		PICKPOCKET_COIN_POUCH_GNOME, PICKPOCKET_COIN_POUCH_HERO, PICKPOCKET_COIN_POUCH_ELF,
		PICKPOCKET_COIN_POUCH_VYRE, PICKPOCKET_COIN_POUCH_VARLAMORE_WEALTHY, PICKPOCKET_COIN_POUCH_PIRATE);

	private final Map<Integer, Long> earned = new HashMap<>();
	private int opening;
	private int tick;

	boolean record(int raw, int quantity, boolean enabled)
	{
		if (!IDS.contains(raw))
		{
			return false;
		}
		if (enabled)
		{
			earned.merge(raw, (long) quantity, Long::sum);
		}
		return true;
	}

	void open(int raw, int tick)
	{
		opening = earned.containsKey(raw) ? raw : 0;
		this.tick = tick;
	}

	void reset()
	{
		earned.clear();
		opening = 0;
	}

	int payout(Map<Integer, Long> before, Map<Integer, Long> after, int now, boolean transfer)
	{
		if (earned.isEmpty() || before == null)
		{
			return 0;
		}
		int coins = 0;
		if (!transfer && opening != 0 && now >= tick && now - tick <= 4)
		{
			long used = before.getOrDefault(opening, 0L) - after.getOrDefault(opening, 0L);
			if (used > 0)
			{
				long gain = after.getOrDefault(COINS, 0L) - before.getOrDefault(COINS, 0L);
				long eligible = Math.min(used, earned.getOrDefault(opening, 0L));
				coins = (int) (Math.max(0, gain) * eligible / used);
				earned.put(opening, earned.get(opening) - eligible);
				opening = 0;
			}
		}
		else
		{
			opening = 0;
		}
		earned.replaceAll((id, amount) -> Math.min(amount, after.getOrDefault(id, 0L)));
		earned.values().removeIf(amount -> amount == 0);
		return coins;
	}
}
