package com.rebuildmode;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.runelite.api.Constants;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.LineComponent;

final class ProgressOverlay extends OverlayPanel
{
	private final RebuildModeConfig config;
	volatile View view;
	private Grinds.Goal rendered;
	private volatile String rate = "—";
	private String renderedRate;
	private boolean compact;

	ProgressOverlay(RebuildModePlugin plugin, RebuildModeConfig config)
	{
		super(plugin);
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
		setClearChildren(false);
	}

	// Include ticks since the last journal checkpoint without writing more events.
	void updateRate(View snapshot, int pendingTicks)
	{
		Grinds.Goal goal = snapshot == null ? null : snapshot.active;
		rate = goal == null ? "—" : killsPerHour(goal, pendingTicks);
	}

	static String killsPerHour(Grinds.Goal goal, int pendingTicks)
	{
		long ticks = goal.getSessionTicks() + pendingTicks;
		return ticks == 0 || !goal.tracksKc() ? "—" : String.format(Locale.ROOT, "%.1f",
			goal.getSession().getKills() * (double) TimeUnit.HOURS.toMillis(1) / Constants.GAME_TICK_LENGTH / ticks);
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
		String currentRate = rate;
		if (rendered != snapshot.active || compact != small || !currentRate.equals(renderedRate))
		{
			renderedRate = currentRate;
			compact = small;
			rendered = snapshot.active;
			refresh(snapshot);
		}
		return super.render(graphics);
	}

	private void refresh(View snapshot)
	{
		panelComponent.getChildren().clear();
		if (snapshot.images.containsKey(snapshot.active.sprite()))
		{
			panelComponent.getChildren().add(new ImageComponent(snapshot.images.get(snapshot.active.sprite())));
		}
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.current()).leftColor(Color.ORANGE).build());
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.grindProgress).build());
		if (snapshot.active.getTarget() < 0)
		{
			panelComponent.getChildren().add(LineComponent.builder().left("Grind KC").right(snapshot.totalKc).build());
		}
		panelComponent.getChildren().add(LineComponent.builder().left(snapshot.grind < 0 ? "Chests/hr" : "Kills/hr").right(renderedRate).build());
		if (!compact)
		{
			panelComponent.getChildren().add(LineComponent.builder().left(snapshot.grind < 0 ? "Session chests" : "Session KC").right(snapshot.sessionKc).build());
			panelComponent.getChildren().add(LineComponent.builder().left("Session loot est.").right(snapshot.sessionLoot).build());
		}
	}
}
