package com.rebuildmode;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import javax.imageio.ImageIO;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.ImageUtil;
import org.junit.Test;
import static org.junit.Assert.*;

public class PackagingTest
{
	@Test
	public void hubListingMatchesPlugin() throws IOException
	{
		Properties listing = new Properties();
		try (InputStream input = Files.newInputStream(Path.of("runelite-plugin.properties")))
		{
			listing.load(input);
		}
		PluginDescriptor descriptor = RebuildModePlugin.class.getAnnotation(PluginDescriptor.class);
		assertEquals(descriptor.name(), listing.getProperty("displayName"));
		assertEquals(descriptor.description(), listing.getProperty("description"));
		assertEquals(RebuildModePlugin.class.getName(), listing.getProperty("plugins"));
		assertEquals("Lumby Labs", listing.getProperty("author"));
		assertEquals("standard", listing.getProperty("build"));
	}

	@Test
	public void toolbarResourceMatchesHubIcon() throws IOException
	{
		BufferedImage small = ImageUtil.loadImageResource(RebuildModePlugin.class, "icon.png");
		BufferedImage hub = ImageIO.read(Path.of("icon.png").toFile());
		assertEquals(16, small.getWidth());
		assertEquals(16, small.getHeight());
		assertEquals(48, hub.getWidth());
		assertEquals(48, hub.getHeight());
		for (int y = 0; y < 48; y++)
		{
			for (int x = 0; x < 48; x++)
			{
				assertEquals(small.getRGB(x / 3, y / 3), hub.getRGB(x, y));
			}
		}
	}
}
