package com.rebuildmode;

import java.util.List;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.ItemComposition;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;

final class Gear
{
	static final List<Integer> STARTING_CATALOG = List.of(
		ItemID.RUNE_FULL_HELM, ItemID.RUNE_PLATEBODY, ItemID.RUNE_PLATELEGS, ItemID.RUNE_KITESHIELD,
		ItemID.RUNE_SCIMITAR, ItemID.DRAGON_SCIMITAR, ItemID.ABYSSAL_WHIP, ItemID.DRAGON_BOOTS,
		ItemID.AMULET_OF_GLORY, ItemID.MAGIC_SHORTBOW, ItemID.MYSTIC_ROBE_TOP, ItemID.BANDOS_CHESTPLATE);

	// The display catalog is only a starting point. Use the same classification for
	// GE offers and personal drop candidates, including items outside that catalog.
	static boolean matches(ItemManager items, int id)
	{
		if (Gauntlet.temporary(id))
		{
			return false;
		}
		if (STARTING_CATALOG.contains(id) || id == ItemID.ZEAH_BLESSING_EASY || id == ItemID.ZEAH_BLESSING_MEDIUM
			|| id == ItemID.ZEAH_BLESSING_HARD || id == ItemID.ZEAH_BLESSING_ELITE)
		{
			return true;
		}
		ItemStats stats = items.getItemStats(id);
		if (stats != null && stats.getEquipment() != null)
		{
			return isGear(stats);
		}
		ItemComposition item = items.getItemComposition(id);
		return hasEquipAction(item.isStackable(), item.getInventoryActions());
	}

	static boolean isGear(ItemStats stats)
	{
		return stats != null && stats.isEquipable() && stats.getEquipment() != null
			&& stats.getEquipment().getSlot() != EquipmentInventorySlot.AMMO.getSlotIdx();
	}

	static boolean hasEquipAction(boolean stackable, String[] actions)
	{
		// Avoid treating stacks of ammunition as gear when slot metadata is missing.
		if (!stackable && actions != null)
		{
			for (String action : actions)
			{
				if (equipAction(action))
				{
					return true;
				}
			}
		}
		return false;
	}

	static boolean equipAction(String action)
	{
		return "Wear".equalsIgnoreCase(action) || "Wield".equalsIgnoreCase(action) || "Equip".equalsIgnoreCase(action);
	}
}
