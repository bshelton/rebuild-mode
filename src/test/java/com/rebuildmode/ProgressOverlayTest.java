package com.rebuildmode;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProgressOverlayTest
{
	@Test
	public void rendersOnlyWithActiveProgressAndEnabledConfig()
	{
		Graphics2D graphics = new BufferedImage(240, 80, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			ProgressOverlay overlay = new ProgressOverlay(new RebuildModePlugin(), new RebuildModeConfig() {});
			assertNull(overlay.render(graphics));
			overlay.view = DashboardTest.fixture();
			assertTrue(overlay.render(graphics).height > 0);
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
		}
		finally
		{
			graphics.dispose();
		}
	}
}
