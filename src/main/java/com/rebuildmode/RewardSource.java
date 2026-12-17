package com.rebuildmode;

import java.util.Set;
import net.runelite.http.api.loottracker.LootRecordType;

enum RewardSource
{
	NPC, DIRECT, PICKPOCKET, CLAIMED;

	private static final Set<String> EVENTS = Set.of(
		"Clue Scroll (Beginner)", "Clue Scroll (Easy)", "Clue Scroll (Medium)",
		"Clue Scroll (Hard)", "Clue Scroll (Elite)", "Clue Scroll (Master)",
		"Stone chest", "Dorgesh-Kaan Chest", "Rogues' Chest", "Dark Chest",
		"Isle of Souls Chest", "Chest (Aldarin Villas)", "Chest (Ancient Vault)",
		"Rusty chest", "Tarnished chest", "Reinforced chest",
		"H.A.M. chest (bronze)", "H.A.M. chest (iron)", "H.A.M. chest (steel)", "H.A.M. chest (silver)");

	static RewardSource from(LootRecordType type, String name)
	{
		if (name == null || name.isBlank())
		{
			return null;
		}
		if ((type == LootRecordType.NPC || type == LootRecordType.EVENT) && Gauntlet.reward(name))
		{
			return DIRECT;
		}
		if (type == LootRecordType.NPC)
		{
			return NPC;
		}
		if (type == LootRecordType.PICKPOCKET)
		{
			return PICKPOCKET;
		}
		return type == LootRecordType.EVENT && (Chest.source(name) != null || EVENTS.contains(name)) ? DIRECT : null;
	}
}
