package com.rebuildmode;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import lombok.Value;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class UnlockOverlay extends Overlay
{
	private static final long DURATION = 4_000_000_000L;
	private static final Color GOLD = new Color(255, 205, 94);
	private static final Color MINT = new Color(129, 223, 179);
	private static final Color BACKGROUND = new Color(24, 28, 34, 245);
	private static final Color SLOT = new Color(53, 58, 62);
	private static final Font HEADER = new Font(Font.SANS_SERIF, Font.BOLD, 11);
	private static final Font ITEM = HEADER.deriveFont(15f);
	private static final Font SOURCE = HEADER.deriveFont(Font.PLAIN, 12f);
	private final RebuildModeConfig config;
	private final LongSupplier clock;
	private final Deque<Notice> notices = new ArrayDeque<>();

	@Value
	private static class Notice
	{
		String name;
		String source;
		BufferedImage sprite;
		long start;
	}

	UnlockOverlay(RebuildModePlugin plugin, RebuildModeConfig config)
	{
		this(plugin, config, System::nanoTime);
	}

	UnlockOverlay(RebuildModePlugin plugin, RebuildModeConfig config, LongSupplier clock)
	{
		super(plugin);
		this.config = config;
		this.clock = clock;
		setPosition(OverlayPosition.TOP_CENTER);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	void clear()
	{
		notices.clear();
	}

	void update(View previous, View next, IntFunction<BufferedImage> images)
	{
		if (previous == null || next == null || next.run == 0 || previous.run != next.run
			|| !previous.player.equals(next.player) || !config.unlockNotifications())
		{
			clear();
			return;
		}
		int first = 0;
		int count = 0;
		for (int id : next.catalog)
		{
			if (!previous.unlocked(id) && next.unlocked(id))
			{
				if (count++ == 0)
				{
					first = id;
				}
			}
		}
		if (count == 0)
		{
			return;
		}
		Rebuild.Event grant = next.permissions.get(first);
		String source;
		switch (grant.kind)
		{
			case PICKUP_VALUE:
			case PICKUP:
			case CONFIRM_DROP: source = "Drop | " + grant.note; break;
			case DIARY_REWARD: source = count == 1 ? grant.note : "Diary rewards"; break;
			case QUEST_REWARD: source = count == 1 ? grant.note : "Quest rewards"; break;
			case GE_BUY: source = String.format("Grand Exchange | %,d GP", grant.amount); break;
			case MANUAL_UNLOCK:
				source = "chest".equals(grant.reference) ? "Drop | " + grant.note
					: "inventory".equals(grant.reference) ? "Obtained" : "Manual unlock";
				break;
			default: return;
		}
		long now = clock.getAsLong();
		if (notices.size() >= 4)
		{
			notices.removeLast();
		}
		long start = notices.isEmpty() ? now : Math.max(now, notices.getLast().start + DURATION);
		String name = next.name(first) + (count > 1 ? " +" + (count - 1) + " more" : "");
		notices.addLast(new Notice(name, source, images.apply(first), start));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (notices.isEmpty())
		{
			return null;
		}
		if (!config.unlockNotifications())
		{
			clear();
			return null;
		}
		long now = clock.getAsLong();
		while (!notices.isEmpty() && now - notices.getFirst().start >= DURATION)
		{
			notices.removeFirst();
		}
		if (notices.isEmpty())
		{
			return null;
		}
		Notice notice = notices.getFirst();
		long elapsed = now - notice.start;
		float alpha = Math.min(1f, (DURATION - elapsed) / 500_000_000f);
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setComposite(AlphaComposite.SrcOver.derive(alpha));
			g.setColor(BACKGROUND);
			g.fillRoundRect(0, 0, 294, 72, 12, 12);
			g.setColor(GOLD);
			g.drawRoundRect(0, 0, 293, 71, 12, 12);
			g.setColor(SLOT);
			g.fillRoundRect(10, 12, 48, 48, 9, 9);
			if (notice.sprite != null)
			{
				g.drawImage(notice.sprite, 34 - notice.sprite.getWidth() / 2, 36 - notice.sprite.getHeight() / 2, null);
			}
			g.setColor(MINT);
			g.setFont(HEADER);
			g.drawString("ITEM UNLOCKED", 68, 18);
			g.setColor(GOLD);
			g.setFont(ITEM);
			g.drawString(fit(g, notice.name), 68, 39);
			g.setColor(Color.WHITE);
			g.setFont(SOURCE);
			g.drawString(fit(g, notice.source), 68, 57);
			g.setColor(MINT);
			g.fillRect(10, 67, (int) (274 * (1d - (double) elapsed / DURATION)), 2);
		}
		finally
		{
			g.dispose();
		}
		return new Dimension(294, 72);
	}

	private static String fit(Graphics2D g, String text)
	{
		if (g.getFontMetrics().stringWidth(text) <= 216)
		{
			return text;
		}
		int length = Math.min(40, text.length());
		while (length > 0 && g.getFontMetrics().stringWidth(text.substring(0, length)) > 200)
		{
			length--;
		}
		return text.substring(0, length) + "…";
	}
}
