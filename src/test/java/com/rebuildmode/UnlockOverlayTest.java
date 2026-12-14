package com.rebuildmode;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class UnlockOverlayTest
{
	private final Rebuild state = new Rebuild();
	private final AtomicLong clock = new AtomicLong();
	private final int id = ItemID.RUNE_FULL_HELM;

	private View view()
	{
		return new View("Player", state, new LootSession(), Map.of(id, "Rune full helm"), Map.of(),
			action -> action.accept(state), q -> {}, (s, q, c) -> {}, ids -> {});
	}

	@Test
	public void onlyNewPermissionsAreShownAndTheyExpire()
	{
		UnlockOverlay overlay = new UnlockOverlay(new RebuildModePlugin(), new RebuildModeConfig() {}, clock::get);
		BufferedImage image = new BufferedImage(300, 80, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try
		{
			state.start("PvM rebuild", List.of(ItemID.RUNE_PLATEBODY), 0);
			View initial = view();
			overlay.update(null, initial, i -> null);
			assertNull(overlay.render(g));
			state.observe(Rebuild.Event.action(Rebuild.Kind.LOOT, id, 1, "npc", "Boss"));
			View pending = view();
			overlay.update(initial, pending, i -> null);
			assertNull(overlay.render(g));
			state.confirmPickup("npc", 1);
			View unlocked = view();
			overlay.update(pending, unlocked, i ->
			{
				assertEquals(id, i);
				BufferedImage sprite = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
				sprite.setRGB(1, 1, 0xffff00ff);
				return sprite;
			});
			assertNotNull(overlay.render(g));
			assertEquals(0xffff00ff, image.getRGB(34, 36));
			overlay.update(unlocked, view(), i -> null);
			clock.addAndGet(4_000_000_000L);
			assertNull(overlay.render(g));
			state.start("Drop only", List.of(id), 0);
			overlay.update(unlocked, view(), i -> null);
			assertNull(overlay.render(g));
		}
		finally
		{
			g.dispose();
		}
	}

	@Test
	public void disabledNotificationsSkipImageLoading()
	{
		UnlockOverlay overlay = new UnlockOverlay(new RebuildModePlugin(), new RebuildModeConfig()
		{
			@Override
			public boolean unlockNotifications() { return false; }
		}, clock::get);
		state.start("PvM rebuild", List.of(), 0);
		View old = view();
		ItemAction.UNLOCK.apply(state, id, "Helm", "");
		overlay.update(old, view(), i -> { throw new AssertionError(); });
		assertNull(overlay.render(null));
	}
}
