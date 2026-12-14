package com.rebuildmode;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class GearOverlayTest
{
	@Test
	public void unlockedGearOnlyShowsAnOptionalGoalBorder()
	{
		BufferedImage image = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try
		{
			graphics.setColor(Color.BLUE);
			Rectangle bounds = new Rectangle(0, 0, 36, 32);
			GearOverlay.draw(graphics, bounds, false, false);
			assertNotEquals(0, image.getRGB(30, 27));
			graphics.setBackground(new Color(0, true));
			graphics.clearRect(0, 0, 36, 32);
			GearOverlay.draw(graphics, bounds, true, false);
			assertEquals(0, image.getRGB(30, 27));
			assertEquals(Color.BLUE, graphics.getColor());
			assertEquals(0, image.getRGB(18, 16));
			assertEquals(0, image.getRGB(18, 0));
			GearOverlay.draw(graphics, bounds, true, true);
			assertEquals(0, image.getRGB(30, 27));
			assertNotEquals(0, image.getRGB(18, 0));
			assertEquals(0, image.getRGB(18, 16));
		}
		finally
		{
			graphics.dispose();
		}
	}

	@Test
	public void interfaceSwitchesAreIndependent()
	{
		GearOverlay overlay = new GearOverlay(new RebuildModeConfig()
		{
			@Override
			public boolean inventoryMarks() { return false; }
		});
		assertTrue(overlay.enabled(InterfaceID.BANKMAIN));
		assertTrue(overlay.enabled(InterfaceID.WORNITEMS));
		assertFalse(overlay.enabled(InterfaceID.INVENTORY));
		assertFalse(overlay.enabled(InterfaceID.BANKSIDE));
		assertFalse(overlay.enabled(InterfaceID.GE_OFFERS));
	}

	@Test
	public void equipmentWarningsAreThrottledAndRearmAfterRemoval()
	{
		Possessions possessions = new Possessions();
		Set<Integer> locked = Set.of(ItemID.RUNE_SCIMITAR);
		assertEquals(locked, possessions.warnings(locked, 1));
		assertTrue(possessions.warnings(locked, 2).isEmpty());
		possessions.warnings(Set.of(), 3);
		assertTrue(possessions.warnings(locked, 4).isEmpty());
		assertTrue(possessions.warnings(locked, 50).isEmpty());
		possessions.warnings(Set.of(), 51);
		assertEquals(locked, possessions.warnings(locked, 52));
	}

	@Test
	public void oneTimeImportsStaySeparateFromLiveOwnership()
	{
		int helm = ItemID.RUNE_FULL_HELM;
		int body = ItemID.RUNE_PLATEBODY;
		Rebuild state = new Rebuild();
		state.startRun("PvM rebuild", List.of(new StartingItems.Choice(helm, "Helm", StartingItems.Source.BANK)), 0);
		Possessions possessions = new Possessions();
		assertNull(possessions.snapshot().getBank());
		possessions.update(Possessions.Location.BANK, Map.of(helm, 1L), Map.of(), 1, true, state);
		possessions.update(Possessions.Location.BANK, Map.of(body, 1L), Map.of(), 2, true, state);
		possessions.update(Possessions.Location.EQUIPMENT, Map.of(body, 1L), Map.of(), 3, false, state);
		assertTrue(state.unlocked(helm));
		assertFalse(state.unlocked(body));
		assertFalse(possessions.snapshot().getBank().containsKey(helm));
		assertEquals(2, state.history.size());
	}
}
