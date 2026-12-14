package com.rebuildmode;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static com.rebuildmode.Rebuild.Kind.*;
import static org.junit.Assert.*;

public class ProgressOverlayTest
{
	private View snapshot(Rebuild state)
	{
		return new View("Test", state, new LootSession(), Map.of(), Map.of(), action -> {},
			query -> {}, (source, query, callback) -> {}, ids -> {});
	}

	@Test
	public void rendersOnlyWithActiveProgressAndEnabledConfig() throws Exception
	{
		Graphics2D graphics = new BufferedImage(240, 80, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			ProgressOverlay overlay = new ProgressOverlay(new RebuildModePlugin(), new RebuildModeConfig() {});
			assertNull(overlay.render(graphics));
			overlay.view = DashboardTest.fixture();
			assertNull(overlay.render(graphics));
			Rebuild state = new Rebuild(DropSources.load());
			int id = Gear.STARTING_CATALOG.get(0);
			state.start("PvM rebuild", List.of(), 250);
			state.apply(Rebuild.Event.action(GOAL, id, 0, "", ""));
			overlay.view = snapshot(state);
			assertNull(overlay.render(graphics));
			state.apply(Rebuild.Event.action(GRIND, id, 0, "", ""));
			state.apply(Grinds.settings(id, "", -500, 0, false));
			overlay.view = snapshot(state);
			assertEquals("250 / 500 GP", overlay.view.grindProgress);
			assertTrue(overlay.render(graphics).height > 0);
			Object line = overlay.getPanelComponent().getChildren().get(0);
			overlay.render(graphics);
			assertSame(line, overlay.getPanelComponent().getChildren().get(0));
			state.apply(Grinds.settings(id, "Cerberus", 50, 0, false));
			state.grinds.message(state, "Your Cerberus kill count is: 123.");
			overlay.view = snapshot(state);
			assertEquals("1 / 50 KC", overlay.view.grindProgress);
			overlay.render(graphics);
			assertNotSame(line, overlay.getPanelComponent().getChildren().get(0));
			ProgressOverlay disabled = new ProgressOverlay(new RebuildModePlugin(), new RebuildModeConfig()
			{
				@Override
				public boolean overlay()
				{
					return false;
				}
			});
			disabled.view = overlay.view;
			assertNull(disabled.render(graphics));
			state.apply(Rebuild.Event.action(PAUSE, id, 0, "", ""));
			overlay.view = snapshot(state);
			assertNull(overlay.render(graphics));
			state.apply(Rebuild.Event.action(GRIND, id, 0, "", ""));
			state.apply(Rebuild.Event.action(COMPLETE_GOAL, id, 0, "", ""));
			overlay.view = snapshot(state);
			assertNull(overlay.render(graphics));
		}
		finally
		{
			graphics.dispose();
		}
	}
}
