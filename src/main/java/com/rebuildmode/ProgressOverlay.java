package com.rebuildmode;

import net.runelite.client.ui.overlay.components.ImageComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;

final class ProgressOverlay extends OverlayPanel
{
	private final RebuildModeConfig config;
	volatile View view;

	ProgressOverlay(RebuildModePlugin plugin, RebuildModeConfig config)
	{
		super(plugin);
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		View snapshot = view;
		if (snapshot == null || snapshot.run == 0 || !config.overlay())
		{
			return null;
		}
		panelComponent.getChildren().add(LineComponent.builder()
			.left("Rebuild Mode").right(snapshot.progress).rightColor(Color.ORANGE).build());
		if (snapshot.images.containsKey(snapshot.grind))
		{
			panelComponent.getChildren().add(new ImageComponent(snapshot.images.get(snapshot.grind)));
		}
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.current()).build());
		if (!config.compact())
		{
			if (snapshot.active != null)
			{
				panelComponent.getChildren().add(LineComponent.builder().left("Session KC")
					.right(snapshot.active.getSession().kc()).build());
				if (snapshot.active.getTarget() != 0)
				{
					panelComponent.getChildren().add(LineComponent.builder().left("Target")
						.right(snapshot.active.targetText()).rightColor(Color.ORANGE).build());
				}
			}
			panelComponent.getChildren().add(LineComponent.builder().left("Eligible GP").right(snapshot.gp).build());
			panelComponent.getChildren().add(LineComponent.builder().left("Loot est.").right(snapshot.loot).build());
		}
		return super.render(graphics);
	}
}
