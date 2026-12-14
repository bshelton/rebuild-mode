package com.rebuildmode;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Map;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

final class GearOverlay extends WidgetItemOverlay
{
	private static final Color BACKGROUND = new Color(12, 14, 17, 220);
	private static final Color LOCKED = new Color(255, 109, 97);
	private static final Color GOAL = new Color(255, 203, 82);
	private final RebuildModeConfig config;
	private volatile Map<Integer, Integer> gear = Map.of();
	volatile View view;

	GearOverlay(RebuildModeConfig config)
	{
		this.config = config;
		showOnInventory();
		showOnBank();
		showOnEquipment();
	}

	void setGear(Map<Integer, Integer> rawToCanonical)
	{
		gear = Map.copyOf(rawToCanonical);
	}

	boolean enabled(int group)
	{
		switch (group)
		{
			case InterfaceID.BANKMAIN:
				return config.bankMarks();
			case InterfaceID.WORNITEMS:
				return config.equipmentMarks();
			case InterfaceID.INVENTORY:
			case InterfaceID.BANKSIDE:
			case InterfaceID.EQUIPMENT_SIDE:
				return config.inventoryMarks();
			default:
				return false;
		}
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int raw, WidgetItem item)
	{
		View snapshot = view;
		if (snapshot == null || snapshot.run == 0)
		{
			return;
		}
		Integer id = gear.get(raw);
		if (id == null || item.getQuantity() <= 0)
		{
			return;
		}
		boolean unlocked = snapshot.unlocked(id);
		boolean goal = snapshot.goals.contains(id);
		if ((!unlocked || goal) && enabled(WidgetUtil.componentToInterface(item.getWidget().getId())))
		{
			draw(graphics, item.getCanvasBounds(), unlocked, goal);
		}
	}

	static void draw(Graphics2D g, Rectangle bounds, boolean unlocked, boolean goal)
	{
		Color previous = g.getColor();
		if (!unlocked)
		{
			int x = bounds.x + bounds.width - 12;
			int y = bounds.y + bounds.height - 12;
			g.setColor(BACKGROUND);
			g.fillRoundRect(x, y, 12, 12, 4, 4);
			g.setColor(LOCKED);
			g.drawRoundRect(x + 4, y + 2, 4, 6, 4, 4);
			g.fillRect(x + 2, y + 5, 8, 5);
		}
		if (goal)
		{
			g.setColor(GOAL);
			g.drawRoundRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1, 5, 5);
		}
		g.setColor(previous);
	}
}
