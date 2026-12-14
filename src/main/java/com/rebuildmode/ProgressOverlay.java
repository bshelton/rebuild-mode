package com.rebuildmode;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.LineComponent;

final class ProgressOverlay extends OverlayPanel
{
	private final RebuildModeConfig config;
	volatile View view;
	private Grinds.Goal rendered;
	private boolean compact;

	ProgressOverlay(RebuildModePlugin plugin, RebuildModeConfig config)
	{
		super(plugin);
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
		setClearChildren(false);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		View snapshot = view;
		if (snapshot == null || snapshot.active == null || !config.overlay())
		{
			if (rendered != null)
			{
				panelComponent.getChildren().clear();
				rendered = null;
			}
			return null;
		}
		boolean small = config.compact();
		if (rendered != snapshot.active || compact != small)
		{
			compact = small;
			rendered = snapshot.active;
			refresh(snapshot);
		}
		return super.render(graphics);
	}

	private void refresh(View snapshot)
	{
		panelComponent.getChildren().clear();
		if (snapshot.images.containsKey(snapshot.grind))
		{
			panelComponent.getChildren().add(new ImageComponent(snapshot.images.get(snapshot.grind)));
		}
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.current()).leftColor(Color.ORANGE).build());
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.grindProgress).build());
		if (!compact)
		{
			if (!snapshot.sessionKc.isEmpty())
			{
				panelComponent.getChildren().add(LineComponent.builder().left("Session KC").right(snapshot.sessionKc).build());
			}
			panelComponent.getChildren().add(LineComponent.builder().left("Session loot est.").right(snapshot.sessionLoot).build());
		}
	}
}
