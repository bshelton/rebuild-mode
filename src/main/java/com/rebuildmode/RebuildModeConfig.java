package com.rebuildmode;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(RebuildModeConfig.GROUP)
public interface RebuildModeConfig extends Config
{
	String GROUP = "rebuild-mode";

	@ConfigItem(keyName = "overlay", name = "Grind overlay", description = "Show progress only while a grind is active")
	default boolean overlay()
	{
		return true;
	}

	@ConfigItem(keyName = "unlockNotifications", name = "Unlock notifications",
		description = "Briefly show new item permissions, including the item sprite and unlock source.")
	default boolean unlockNotifications()
	{
		return true;
	}

	@ConfigItem(keyName = "autoPickups", name = "Auto-confirm pickups",
		description = "Track NPC loot after Take and an inventory gain. Matched loot funds the PvM wallet at its estimated value.")
	default boolean autoPickups()
	{
		return true;
	}

	@ConfigItem(keyName = "compact", name = "Compact overlay", description = "Show the active item, progress and kills per hour")
	default boolean compact()
	{
		return false;
	}

	@ConfigItem(keyName = "geRestriction", name = "PvM GE buy restriction",
		description = "PvM allows funded gear purchases. Drop only always requires an unlock before buying any item.")
	default GeRestriction geRestriction()
	{
		return GeRestriction.GEAR;
	}

	@ConfigItem(keyName = "bankMarks", name = "Bank gear markers", description = "Show permission icons and goal borders in your bank")
	default boolean bankMarks()
	{
		return true;
	}

	@ConfigItem(keyName = "inventoryMarks", name = "Inventory gear markers", description = "Mark gear in your inventory")
	default boolean inventoryMarks()
	{
		return true;
	}

	@ConfigItem(keyName = "equipmentMarks", name = "Equipment gear markers", description = "Mark worn gear in the equipment tab")
	default boolean equipmentMarks()
	{
		return true;
	}

	@ConfigItem(keyName = "warnLocked", name = "Warn on locked equipment", description = "Show a local game message when you equip locked gear")
	default boolean warnLocked()
	{
		return true;
	}

	@ConfigItem(keyName = "blockLocked", name = "Block locked gear",
		description = "Stop Wear, Wield and Equip clicks on locked gear during a run. You can still withdraw and deposit items.")
	default boolean blockLocked()
	{
		return false;
	}
}
