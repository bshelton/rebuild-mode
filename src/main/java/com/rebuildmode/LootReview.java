package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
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
import javax.swing.JComboBox;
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
	private final JComboBox<String> mode = new JComboBox<>(new String[]{"Awaiting review", "Eligible loot"});
	private final JTextField filter = new JTextField(12);
	private final JLabel hint = new JLabel();
	private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 5));
	private final JLabel count = new JLabel();
	private final JButton previous = Dashboard.button("Previous", () -> change(-1));
	private final JButton next = Dashboard.button("Next", () -> change(1));
	private final JScrollPane scroll;
	private final JButton dismiss = Dashboard.button("Dismiss all matching", this::dismissMatching);
	private List<Rebuild.Event> matches = List.of();
	private int page;
	private View view;

	LootReview()
	{
		super(new BorderLayout(0, 8));
		JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
		controls.add(mode);
		JLabel label = new JLabel("Search");
		label.setLabelFor(filter);
		mode.getAccessibleContext().setAccessibleName("Loot status");
		controls.add(label);
		controls.add(filter);
		controls.add(previous);
		controls.add(count);
		controls.add(next);
		add(controls, BorderLayout.NORTH);
		scroll = Dashboard.gridScroll(rows);
		scroll.getVerticalScrollBar().setUnitIncrement(32);
		add(scroll, BorderLayout.CENTER);
		JPanel footer = new JPanel(new BorderLayout());
		footer.add(hint, BorderLayout.CENTER);
		footer.add(dismiss, BorderLayout.EAST);
		add(footer, BorderLayout.SOUTH);
		mode.addActionListener(e -> reset());
		Dashboard.watch(filter, this::reset);
	}

	void showView(View nextView)
	{
		boolean reset = view == null || nextView == null || view.run != nextView.run;
		view = nextView;
		if (reset)
		{
			filter.setText("");
			mode.setSelectedIndex(0);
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

	private void dismissMatching()
	{
		View snapshot = view;
		List<Rebuild.Event> targets = matches;
		if (targets.isEmpty() || JOptionPane.showConfirmDialog(this,
			"Dismiss " + targets.size() + " pending drops across all matching pages? This cannot be undone.",
			"Dismiss uncollected drops", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
		{
			return;
		}
		snapshot.edit.accept(state ->
		{
			for (Rebuild.Event drop : targets)
			{
				if (state.pending.get(drop.reference) == drop)
				{
					state.apply(Rebuild.Event.action(Rebuild.Kind.DISMISS, drop.id, 0, drop.reference, drop.note));
				}
			}
		});
	}

	private void refresh()
	{
		rows.removeAll();
		matches = List.of();
		dismiss.setVisible(false);
		if (view == null || view.run == 0)
		{
			rows.revalidate();
			rows.repaint();
			return;
		}
		boolean pending = mode.getSelectedIndex() == 0;
		hint.setText(pending ? "Review unmatched pickups or dismiss drops you left behind."
			: "Credit coins once. Remove quantities you used or lost.");
		List<Rebuild.Event> drops = new ArrayList<>();
		if (pending)
		{
			drops.addAll(view.pending);
		}
		else
		{
			view.lots.values().forEach(lot -> drops.add(lot.getDrop()));
		}
		Collections.reverse(drops);
		String term = filter.getText().trim().toLowerCase(Locale.ROOT);
		if (!term.isEmpty())
		{
			drops.removeIf(drop -> !(view.name(drop.id) + " " + drop.note + " " + drop.id).toLowerCase(Locale.ROOT).contains(term));
		}
		if (pending && !drops.isEmpty())
		{
			matches = drops;
			dismiss.setText("Dismiss all matching (" + matches.size() + ")");
			dismiss.setVisible(true);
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
			rows.add(row(view, drop, pending));
			if (!view.images.containsKey(drop.id))
			{
				missing.add(drop.id);
			}
		}
		if (drops.isEmpty())
		{
			rows.add(new JLabel(!term.isEmpty() ? "No matching drops." : pending
				? "No drops awaiting review. Keep Loot Tracker enabled to observe NPC drops."
				: "Confirmed quantities will appear here."));
		}
		if (!missing.isEmpty())
		{
			view.loadImages.accept(List.copyOf(missing));
		}
		rows.revalidate();
		rows.repaint();
	}

	private JPanel row(View snapshot, Rebuild.Event drop, boolean pending)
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
		String quantity = pending ? " × " + drop.amount : "   " + lot.getRemaining() + " of " + lot.getConfirmed() + " eligible";
		JLabel heading = RunSetup.label(item + quantity, 14, pending ? Color.WHITE : RunSetup.MINT);
		heading.setToolTipText(heading.getText());
		detail.add(heading);
		Long match = snapshot.suggestions.get(drop.reference);
		String evidence = pending ? (match == null ? "Awaiting confirmation" : "Inventory gain +" + match) : "Confirmed pickup";
		JLabel source = RunSetup.label(drop.note + "   ·   " + DATE.format(Instant.ofEpochMilli(drop.time)), 12, RunSetup.MUTED);
		source.setToolTipText(source.getText());
		detail.add(source);
		detail.add(RunSetup.label(evidence, 12, match == null ? RunSetup.MUTED : RunSetup.GOLD));
		row.add(detail, BorderLayout.CENTER);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		actions.setOpaque(false);
		if (pending)
		{
			actions.add(Dashboard.button("Confirm pickup", () -> confirm(snapshot, drop, match)));
			actions.add(Dashboard.button("Dismiss", () -> snapshot.edit.accept(s ->
				s.apply(Rebuild.Event.action(Rebuild.Kind.DISMISS, drop.id, 0, drop.reference, drop.note)))));
		}
		else if (lot.getRemaining() > 0)
		{
			if (drop.raw == net.runelite.api.gameval.ItemID.COINS && drop.id == drop.raw)
			{
				actions.add(Dashboard.button("Credit coins", () ->
				{
					long gp = lot.getRemaining();
					if (JOptionPane.showConfirmDialog(this, String.format("Add %,d GP and consume this coin lot? Skip if already recorded.", gp),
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

	private void confirm(View snapshot, Rebuild.Event drop, Long match)
	{
		JSpinner quantity = new JSpinner(new SpinnerNumberModel(match == null ? drop.amount : match.longValue(), 1L, drop.amount, 1L));
		Object[] message = {snapshot.name(drop.id) + " from " + drop.note + " × " + drop.amount,
			"How many did you receive? Any remainder will be dismissed.", quantity,
			snapshot.catalog.contains(drop.id) && !snapshot.unlocked(drop.id) && !snapshot.quantityOnly.contains(drop.reference)
				? "This also unlocks the item. No GP will be credited." : "This records quantity only. Permissions and GP stay unchanged."};
		if (JOptionPane.showConfirmDialog(this, message, "Confirm pickup", JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION)
		{
			Long amount = amount(quantity, drop.amount);
			if (amount != null)
			{
				snapshot.edit.accept(s -> s.confirmPickup(drop.reference, amount));
			}
		}
	}

	private void remove(View snapshot, LootLot lot)
	{
		Rebuild.Event drop = lot.getDrop();
		JSpinner quantity = new JSpinner(new SpinnerNumberModel(1L, 1L, lot.getRemaining(), 1L));
		JTextField reason = new JTextField();
		Object[] message = {snapshot.name(drop.id) + "   ·   " + lot.getRemaining() + " eligible",
			"Quantity used, lost or otherwise ineligible", quantity, "Reason", reason, "This leaves GP and permissions unchanged."};
		if (JOptionPane.showConfirmDialog(this, message, "Remove eligible quantity", JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION)
		{
			Long amount = amount(quantity, lot.getRemaining());
			String note = reason.getText().trim();
			if (note.isEmpty())
			{
				JOptionPane.showMessageDialog(this, "Enter a reason for removing loot.");
			}
			else if (amount != null)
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
