package com.rebuildmode;

import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.util.Text;

final class ItemMenu
{
	static boolean supported(MenuAction action, int component)
	{
		return (action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY)
			&& (component == InterfaceID.Inventory.ITEMS || component == InterfaceID.Bankmain.ITEMS
				|| component == InterfaceID.Bankside.ITEMS || component == InterfaceID.Bankside.WORNOPS
				|| component == InterfaceID.EquipmentSide.ITEMS
				|| WidgetUtil.componentToInterface(component) == InterfaceID.WORNITEMS);
	}

	static boolean equip(MenuAction action, int component, String option)
	{
		return supported(action, component) && option != null && Gear.equipAction(Text.removeTags(option).trim());
	}

	static boolean block(MenuOptionClicked event, Rebuild state, int id, boolean gear)
	{
		if (state.run == 0 || !gear || id <= 0 || state.unlocked(id))
		{
			return false;
		}
		event.consume();
		return true;
	}

	static int rawId(MenuEntry entry)
	{
		int raw = entry.getItemId();
		if (raw > 0)
		{
			return raw;
		}
		Widget widget = entry.getWidget();
		if (widget != null && WidgetUtil.componentToInterface(entry.getParam1()) == InterfaceID.WORNITEMS)
		{
			widget = widget.getChild(1);
		}
		return widget == null ? -1 : widget.getItemId();
	}
}
