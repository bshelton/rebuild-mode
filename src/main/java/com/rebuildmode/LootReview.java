package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import net.runelite.client.util.AsyncBufferedImage;

final class LootReview extends JPanel
{
	private static final int PAGE_SIZE = 20;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d HH:mm:ss")
		.withZone(ZoneId.systemDefault());
	private final JTextField filter = new JTextField(12);
	private final JLabel hint = new JLabel();
	private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 5));
	private final JLabel count = new JLabel();
	private final JButton previous = Dashboard.button("Previous", () -> change(-1));
	private final JButton next = Dashboard.button("Next", () -> change(1));
	private final JScrollPane scroll;
	private int page;
	private View view;

	LootReview()
	{
		super(new BorderLayout(0, 8));
		JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
		JLabel label = new JLabel("Run pickups");
		label.setLabelFor(filter);
		controls.add(label);
		controls.add(filter);
		controls.add(previous);
		controls.add(count);
		controls.add(next);
		add(controls, BorderLayout.NORTH);
		scroll = Dashboard.gridScroll(rows);
		scroll.getVerticalScrollBar().setUnitIncrement(32);
		add(scroll, BorderLayout.CENTER);
		add(hint, BorderLayout.SOUTH);
		Dashboard.watch(filter, this::reset);
	}

	void showView(View nextView)
	{
		boolean reset = view == null || nextView == null || view.run != nextView.run;
		view = nextView;
		if (reset)
		{
			filter.setText("");
			page = 0;
		}
		refresh();
	}

	private void reset()
	{
		page = 0;
		change(0);
	}

	private void change(int offset)
	{
		page += offset;
		refresh();
		scroll.getVerticalScrollBar().setValue(0);
	}

	private void refresh()
	{
		rows.removeAll();
		hint.setText("");
		if (view == null || view.run == 0)
		{
			rows.revalidate();
			rows.repaint();
			return;
		}
		hint.setText("Session estimates   ·   Dropped " + view.loot + " GP   ·   Picked up " + view.picked + " GP"
			+ (view.wallet ? "   ·   Only coins and sale proceeds count as income." : ""));
		List<Rebuild.Event> drops = new ArrayList<>();
		view.lots.values().forEach(lot -> drops.add(lot.getDrop()));
		Collections.reverse(drops);
		String term = filter.getText().trim().toLowerCase(Locale.ROOT);
		if (!term.isEmpty())
		{
			drops.removeIf(drop -> !(view.name(drop.id) + " " + drop.note + " " + drop.id).toLowerCase(Locale.ROOT).contains(term));
		}
		int pages = Math.max(1, (drops.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		page = Math.max(0, Math.min(page, pages - 1));
		count.setText((page + 1) + " / " + pages);
		previous.setEnabled(page > 0);
		next.setEnabled(page + 1 < pages);
		Set<Integer> missing = new LinkedHashSet<>();
		int from = page * PAGE_SIZE;
		for (Rebuild.Event drop : drops.subList(from, Math.min(from + PAGE_SIZE, drops.size())))
		{
			rows.add(row(view, drop));
			if (!view.images.containsKey(drop.id))
			{
				missing.add(drop.id);
			}
		}
		if (drops.isEmpty())
		{
			rows.add(new JLabel(!term.isEmpty() ? "No matching pickups."
				: "No matched pickups yet. Leave unwanted drops on the ground."));
		}
		if (!missing.isEmpty())
		{
			view.loadImages.accept(List.copyOf(missing));
		}
		rows.revalidate();
		rows.repaint();
	}

	private JPanel row(View snapshot, Rebuild.Event drop)
	{
		JPanel row = new JPanel(new BorderLayout(10, 0));
		row.setBackground(RunSetup.SURFACE);
		row.setBorder(BorderFactory.createEmptyBorder(9, 10, 9, 10));
		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(36, 32));
		AsyncBufferedImage image = snapshot.images.get(drop.id);
		if (image != null)
		{
			image.addTo(icon);
		}
		row.add(icon, BorderLayout.WEST);
		JPanel detail = new JPanel(new GridLayout(0, 1, 0, 4));
		detail.setOpaque(false);
		String item = snapshot.name(drop.id);
		LootLot lot = snapshot.lots.get(drop.reference);
		String quantity = " × " + lot.getConfirmed() + (snapshot.wallet ? "   ·   " + lot.getRemaining() + " remaining" : "");
		JLabel heading = RunSetup.label(item + quantity, 14, RunSetup.MINT);
		heading.setToolTipText(heading.getText());
		detail.add(heading);
		JLabel source = RunSetup.label(drop.note + "   ·   " + DATE.format(Instant.ofEpochMilli(drop.time)), 12, RunSetup.MUTED);
		source.setToolTipText(source.getText());
		detail.add(source);
		row.add(detail, BorderLayout.CENTER);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		actions.setOpaque(false);
		if (snapshot.wallet && lot.getRemaining() > 0)
		{
			if (drop.raw == net.runelite.api.gameval.ItemID.COINS && drop.id == drop.raw)
			{
				actions.add(Dashboard.button("Credit coins", () ->
				{
					long gp = lot.getRemaining();
					if (JOptionPane.showConfirmDialog(this, new ChangeCard(snapshot, drop.id, "Credit coins", String.format("%,d   →   %,d GP", snapshot.balance, snapshot.balance + gp)),
						"Credit confirmed pickup", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
					{
						snapshot.edit.accept(s -> s.apply(Rebuild.Event.action(Rebuild.Kind.CREDIT_COINS,
							drop.id, gp, drop.reference, drop.note)));
					}
				}));
			}
			actions.add(Dashboard.button("Remove quantity", () -> remove(snapshot, lot)));
		}
		row.add(actions, BorderLayout.EAST);
		return row;
	}

	private void remove(View snapshot, LootLot lot)
	{
		Rebuild.Event drop = lot.getDrop();
		JSpinner quantity = new JSpinner(new SpinnerNumberModel(1L, 1L, lot.getRemaining(), 1L));
		JTextField reason = new JTextField();
		ChangeCard preview = new ChangeCard(snapshot, drop.id, snapshot.name(drop.id), lot.getRemaining() + " eligible");
		Object[] message = {preview, "Remove quantity", quantity, "Reason (optional)", reason};
		if (JOptionPane.showOptionDialog(this, message, "Remove eligible quantity", JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE, null, new String[]{"Remove", "Cancel"}, "Cancel") == 0)
		{
			Long amount = amount(quantity, lot.getRemaining());
			String note = reason.getText().isBlank() ? "Removed from eligible loot" : reason.getText().trim();
			if (amount != null)
			{
				snapshot.edit.accept(s -> s.apply(Rebuild.Event.action(Rebuild.Kind.REMOVE_LOOT, drop.id, amount, drop.reference, note)));
			}
		}
	}

	private Long amount(JSpinner spinner, long max)
	{
		try
		{
			spinner.commitEdit();
			long value = ((Number) spinner.getValue()).longValue();
			if (value > 0 && value <= max)
			{
				return value;
			}
		}
		catch (java.text.ParseException ex)
		{
			// Show the same bounds guidance as an out-of-range number.
		}
		JOptionPane.showMessageDialog(this, "Enter a whole quantity from 1 to " + max + ".");
		return null;
	}
}
