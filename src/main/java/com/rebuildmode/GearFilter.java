package com.rebuildmode;

import java.util.Locale;
import java.util.Map;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;

final class GearFilter
{
	static final GearFilter UNKNOWN = new GearFilter("Unknown", false, false, false);
	private final String slot;
	private final boolean melee;
	private final boolean ranged;
	private final boolean magic;

	private GearFilter(String slot, boolean melee, boolean ranged, boolean magic)
	{
		this.slot = slot;
		this.melee = melee;
		this.ranged = ranged;
		this.magic = magic;
	}

	static String label(EquipmentInventorySlot slot)
	{
		String name = slot.name();
		return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
	}

	static GearFilter of(ItemStats stats)
	{
		if (stats == null || stats.getEquipment() == null)
		{
			return UNKNOWN;
		}
		ItemEquipmentStats e = stats.getEquipment();
		for (EquipmentInventorySlot slot : EquipmentInventorySlot.values())
		{
			if (slot.getSlotIdx() == e.getSlot())
			{
				return new GearFilter(label(slot),
					e.getAstab() > 0 || e.getAslash() > 0 || e.getAcrush() > 0 || e.getStr() > 0,
					e.getArange() > 0 || e.getRstr() > 0, e.getAmagic() > 0 || e.getMdmg() > 0);
			}
		}
		return UNKNOWN;
	}

	private static boolean has(Map<Integer, Long> container, int id)
	{
		return container != null && container.getOrDefault(id, 0L) > 0;
	}

	boolean matches(String selected, int style, int ownership, Possessions.Snapshot p, int id)
	{
		if (!("All slots".equals(selected) || slot.equals(selected))
			|| (style == 1 && !melee) || (style == 2 && !ranged) || (style == 3 && !magic))
		{
			return false;
		}
		boolean seen = has(p.getBank(), id) || has(p.getInventory(), id) || has(p.getEquipment(), id);
		boolean known = p.getBank() != null && p.getInventory() != null && p.getEquipment() != null;
		return ownership == 0 || (ownership == 1 && seen) || (ownership == 2 && known && !seen)
			|| (ownership == 3 && !known && !seen);
	}
}
