package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import net.runelite.api.gameval.ItemID;
import static com.rebuildmode.Rebuild.Kind.*;

final class WalletLedger extends JPanel
{
	private static final int PAGE = 20;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault());
	private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 3));
	private final JScrollPane scroll = Dashboard.gridScroll(rows);
	private final JButton previous = Dashboard.button("Previous", () -> move(-1));
	private final JButton next = Dashboard.button("Next", () -> move(1));
	private final JPanel pages = new JPanel(new BorderLayout());
	private final JLabel page = new JLabel("", JLabel.CENTER);
	private final List<Rebuild.Event> entries = new ArrayList<>();
	private View view;
	private int offset;
	private int filter;

	WalletLedger()
	{
		super(new BorderLayout(0, 4));
		pages.add(previous, BorderLayout.WEST);
		pages.add(page, BorderLayout.CENTER);
		pages.add(next, BorderLayout.EAST);
		add(pages, BorderLayout.SOUTH);
		scroll.getVerticalScrollBar().setUnitIncrement(48);
		add(scroll, BorderLayout.CENTER);
	}

	void showView(View current, int selected)
	{
		if (view == null || current == null || filter != selected || view.run != current.run)
		{
			offset = 0;
		}
		view = current;
		filter = selected;
		entries.clear();
		if (view != null && view.wallet)
		{
			for (int i = view.history.size() - 1; i >= 0; i--)
			{
				Rebuild.Event event = view.history.get(i);
				Rebuild.Kind kind = event.kind;
				if ((kind == PICKUP_VALUE || kind == SUPPLY_COST || kind == START || kind == GE_BUY || kind == GE_SELL || kind == CREDIT_COINS || kind == ADJUST_GP)
					&& Dashboard.showTransaction(event, filter))
				{
					// Group rapid ammunition and rune costs without changing the journal.
					if (kind == SUPPLY_COST && !Rebuild.reclaim(event) && !entries.isEmpty())
					{
						Rebuild.Event newer = entries.get(entries.size() - 1);
						if (newer.kind == SUPPLY_COST && !Rebuild.reclaim(newer) && newer.time / 60000 == event.time / 60000
							&& newer.amount >= Long.MIN_VALUE - event.amount)
						{
							entries.set(entries.size() - 1, new Rebuild.Event(newer.time, kind, 0, 0,
								newer.amount + event.amount, "", "Supplies"));
							continue;
						}
					}
					if (kind == GE_SELL && event.note.startsWith("Split sale ") && !entries.isEmpty())
					{
						Rebuild.Event newer = entries.get(entries.size() - 1);
						if (newer.kind == GE_SELL && newer.id == event.id && newer.note.equals(event.note))
						{
							// Show one payout even though legacy journals require a credit per fill.
							entries.set(entries.size() - 1, new Rebuild.Event(newer.time, kind, event.id, event.raw,
								newer.amount + event.amount, event.reference, event.note));
							continue;
						}
					}
					entries.add(event);
				}
				if (kind == START)
				{
					break;
				}
			}
		}
		render();
	}

	private void move(int direction)
	{
		offset += direction * PAGE;
		render();
		scroll.getVerticalScrollBar().setValue(0);
	}

	private void render()
	{
		rows.removeAll();
		int end = Math.min(entries.size(), offset + PAGE);
		pages.setVisible(entries.size() > PAGE);
		previous.setEnabled(offset > 0);
		next.setEnabled(end < entries.size());
		page.setText((offset / PAGE + 1) + " / " + ((entries.size() + PAGE - 1) / PAGE));
		if (entries.isEmpty())
		{
			rows.add(RunSetup.label("No matching entries.", 13, RunSetup.MUTED));
		}
		Set<Integer> missing = new LinkedHashSet<>();
		for (int i = offset; i < end; i++)
		{
			Rebuild.Event event = entries.get(i);
			int id = event.id > 0 ? event.id : ItemID.COINS;
			JPanel row = new JPanel(new BorderLayout(10, 0));
			row.setBackground(RunSetup.SURFACE);
			row.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 12));
			JLabel icon = new JLabel();
			icon.setPreferredSize(new Dimension(36, 32));
			if (view.images.containsKey(id))
			{
				view.images.get(id).addTo(icon);
			}
			else
			{
				missing.add(id);
			}
			row.add(icon, BorderLayout.WEST);
			JPanel info = new JPanel(new GridLayout(2, 1, 0, 2));
			info.setOpaque(false);
			String label = event.kind == START ? "Starting GP" : event.kind == GE_SELL ? "Sold " + view.name(id)
				: event.kind == PICKUP_VALUE ? view.name(id) + " × " + event.raw
				: event.kind == GE_BUY ? "Bought " + view.name(id) : event.kind == CREDIT_COINS ? "Coin pickup" : event.note;
			JLabel title = RunSetup.label("", 14, Color.WHITE);
			title.putClientProperty("html.disable", true);
			title.setText(label);
			info.add(title);
			info.add(RunSetup.label(DATE.format(Instant.ofEpochMilli(event.time)), 12, RunSetup.MUTED));
			row.add(info, BorderLayout.CENTER);
			long amount = event.kind == GE_BUY ? -event.amount : event.amount;
			Color color = Rebuild.transfer(event) || event.kind == START ? RunSetup.GOLD
				: amount < 0 ? new Color(255, 145, 126) : RunSetup.MINT;
			String value = event.kind == PICKUP_VALUE && amount == 0 ? "Unpriced" : String.format("%+,d GP", amount);
			row.add(RunSetup.label(value, 15, color), BorderLayout.EAST);
			rows.add(row);
		}
		rows.revalidate();
		rows.repaint();
		if (!missing.isEmpty())
		{
			view.loadImages.accept(List.copyOf(missing));
		}
	}
}
