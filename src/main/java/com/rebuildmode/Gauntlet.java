package com.rebuildmode;

import net.runelite.api.gameval.ObjectID;
import static net.runelite.api.gameval.ItemID.*;

final class Gauntlet
{
	private static final String NORMAL = "The Gauntlet";
	private static final String CORRUPTED = "The Corrupted Gauntlet";
	private String chest;
	private int clicked;
	private int claimed = -1;

	boolean watching()
	{
		return chest != null;
	}

	void recorded()
	{
		chest = null;
	}

	static boolean temporary(int id)
	{
		// The permanent crystalline cape sits between the two sets of instance items.
		return (id >= GAUNTLET_SCEPTRE_HM && id <= GAUNTLET_TELEPORT_CRYSTAL_HM)
			|| (id >= GAUNTLET_SCEPTRE && id <= GAUNTLET_TELEPORT_CRYSTAL)
			|| (id >= GAUNTLET_COMBO_FOOD_HM && id <= GAUNTLET_ESCAPE_CRYSTAL)
			|| id == GAUNTLET_HM_HARPOON_FISHING || id == ECHO_GAUNTLET_CRYSTAL_DAGGER_T3;
	}

	static boolean reward(String name)
	{
		return NORMAL.equals(name) || CORRUPTED.equals(name) || "Gauntlet".equals(name)
			|| "Corrupted Gauntlet".equals(name) || "Crystalline Hunllef".equals(name)
			|| "Corrupted Hunllef".equals(name);
	}

	void click(int object, int tick)
	{
		switch (object)
		{
			case ObjectID.GAUNTLET_CHEST:
			case ObjectID.GAUNTLET_CHEST_CLOSED:
				chest = NORMAL;
				break;
			case ObjectID.GAUNTLET_CHEST_HM:
			case ObjectID.GAUNTLET_CHEST_CLOSED_HM:
				chest = CORRUPTED;
				break;
			default:
				return;
		}
		clicked = tick;
		claimed = -1;
	}

	// A click may only start walking. Wait for the server to clear the reward
	// and allow the inventory update to arrive one tick later.
	String claim(int tick, boolean available)
	{
		if (tick < clicked || tick - clicked > 12 || (claimed >= 0 && tick - claimed > 1))
		{
			chest = null;
		}
		if (chest == null || available)
		{
			return null;
		}
		if (claimed < 0)
		{
			claimed = tick;
		}
		return chest;
	}
}
