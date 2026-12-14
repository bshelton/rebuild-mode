package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.GridLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import net.runelite.client.util.AsyncBufferedImage;
import static com.rebuildmode.Rebuild.Kind.*;

final class GoalsPanel extends JPanel
{
	private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 10));
	private final JLabel summary = RunSetup.label("", 14, RunSetup.GOLD);
	private final JComboBox<String> filter = new JComboBox<>(new String[]{"All goals", "Active", "Queued", "Completed"});
	private View view;

	GoalsPanel(Runnable equipment)
	{
		super(new BorderLayout(0, 10));
		JPanel top = new JPanel(new BorderLayout(12, 0));
		top.add(summary, BorderLayout.CENTER);
		top.add(filter, BorderLayout.WEST);
		top.add(Dashboard.button("Add from equipment", equipment), BorderLayout.EAST);
		add(top, BorderLayout.NORTH);
		JPanel list = new JPanel(new BorderLayout());
		list.add(rows, BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.getVerticalScrollBar().setUnitIncrement(28);
		add(scroll, BorderLayout.CENTER);
		filter.addActionListener(e -> showView(view));
	}

	void showView(View next)
	{
		if (next == null || view == null || next.run != view.run)
		{
			view = next;
			if (filter.getSelectedIndex() != 0)
			{
				filter.setSelectedIndex(0);
				return;
			}
		}
		view = next;
		rows.removeAll();
		summary.setText("");
		if (next != null && next.run > 0)
		{
			summary.setText(next.goals.size() + " open   •   " + (next.queue.size() - next.goals.size()) + " completed");
			int selected = filter.getSelectedIndex();
			for (Grinds.Goal goal : next.queue)
			{
				boolean active = next.grind == goal.getId();
				if (selected == 0 || (selected == 1 && active) || (selected == 2 && !active && !goal.isCompleted())
					|| (selected == 3 && goal.isCompleted()))
				{
					rows.add(card(next, goal));
				}
			}
			if (rows.getComponentCount() == 0)
			{
				rows.add(new JLabel(next.queue.isEmpty() ? "Choose Add goal on an equipment card or right-click an item." : "No matching goals."));
			}
		}
		rows.revalidate();
		rows.repaint();
	}

	private static String time(long ticks)
	{
		long seconds = ticks * 3 / 5;
		return String.format("%dh %02dm %02ds", seconds / 3600, seconds / 60 % 60, seconds % 60);
	}

	private static void stats(JPanel table, String label, Grinds.Stats stats, long ticks)
	{
		table.add(new JLabel(label));
		table.add(new JLabel(stats.kc()));
		table.add(new JLabel(String.valueOf(stats.getDrops())));
		table.add(new JLabel(stats.estimate()));
		table.add(new JLabel(time(ticks)));
	}

	private JPanel card(View v, Grinds.Goal g)
	{
		int id = g.getId();
		boolean active = v.grind == id;
		String status = g.isCompleted() ? "Completed" : active ? "Active" : g.getStarted() == 0 ? "Planned" : "Paused";
		JPanel card = new JPanel(new BorderLayout(0, 8));
		card.setBackground(RunSetup.SURFACE);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 4, 0, 0, active ? RunSetup.MINT : RunSetup.MUTED),
			BorderFactory.createEmptyBorder(10, 12, 10, 12)));
		JPanel head = new JPanel(new BorderLayout(10, 0));
		head.setOpaque(false);
		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(36, 32));
		AsyncBufferedImage sprite = v.images.get(id);
		if (sprite != null)
		{
			sprite.addTo(icon);
		}
		head.add(icon, BorderLayout.WEST);
		String activity = g.getSource().isEmpty() ? "All activities" : g.getSource();
		JLabel title = RunSetup.label(v.name(id) + "   •   " + activity, 16, Color.WHITE);
		title.setToolTipText(title.getText() + " • Created " + java.time.Instant.ofEpochMilli(g.getCreated())
			+ (g.getStarted() == 0 ? "" : " • Started " + java.time.Instant.ofEpochMilli(g.getStarted())));
		head.add(title, BorderLayout.CENTER);
		head.add(RunSetup.label(status + "   •   " + g.targetText(), 14, active ? RunSetup.MINT : RunSetup.GOLD), BorderLayout.EAST);
		card.add(head, BorderLayout.NORTH);
		JPanel table = new JPanel(new GridLayout(0, 5, 8, 4));
		table.setOpaque(false);
		for (String text : List.of("Period", "Observed KC", "Loot events", "Est. GP", "Active time"))
		{
			table.add(RunSetup.label(text, 12, RunSetup.MUTED));
		}
		if (!g.isCompleted())
		{
			stats(table, "Session", g.getSession(), g.getSessionTicks());
		}
		stats(table, "Since start", g.getTotal(), g.getTicks());
		card.add(table, BorderLayout.CENTER);
		JPanel bottom = new JPanel(new BorderLayout(0, 5));
		bottom.setOpaque(false);
		if (g.getTarget() != 0)
		{
			long target = Math.abs(g.getTarget());
			JProgressBar progress = new JProgressBar(0, 1000);
			progress.setValue((int) Math.min(1000, g.progress(v.balance) * 1000d / target));
			progress.setStringPainted(true);
			progress.setString(String.format("%,d / %s", g.progress(v.balance), g.targetText()));
			progress.setForeground(RunSetup.MINT);
			bottom.add(progress, BorderLayout.NORTH);
		}
		if (!g.probability().isEmpty())
		{
			bottom.add(new JLabel("Chance of at least one drop so far   " + g.probability()
				+ "   •   Assumes one independent roll per kill at 1 in " + g.getRate()), BorderLayout.CENTER);
		}
		if (!g.isCompleted())
		{
			JPanel actions = new JPanel(new GridLayout(1, 0, 4, 0));
			actions.setOpaque(false);
			actions.add(button(v, g, active ? "Pause" : "Start grind", active ? PAUSE : GRIND));
			actions.add(Dashboard.button("Edit goal", () -> edit(v, g)));
			actions.add(button(v, g, "Move to top", PRIORITIZE));
			actions.add(button(v, g, "Reset session", RESET_GRIND_SESSION));
			actions.add(button(v, g, "Complete", COMPLETE_GOAL));
			actions.add(button(v, g, "Remove", REMOVE_GOAL));
			for (java.awt.Component component : actions.getComponents())
			{
				((JButton) component).setMargin(new Insets(5, 2, 5, 2));
			}
			bottom.add(actions, BorderLayout.SOUTH);
		}
		card.add(bottom, BorderLayout.SOUTH);
		return card;
	}

	private JButton button(View v, Grinds.Goal goal, String label, Rebuild.Kind kind)
	{
		return Dashboard.button(label, () ->
		{
			if ((kind == COMPLETE_GOAL || kind == REMOVE_GOAL || kind == RESET_GRIND_SESSION) && JOptionPane.showConfirmDialog(this,
				kind == RESET_GRIND_SESSION ? "Reset this goal’s session counters? Since-start totals stay intact."
					: label + " " + v.name(goal.getId()) + "?", label + " goal", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
			{
				return;
			}
			v.edit.accept(state -> state.grinds.change(state, goal, Rebuild.Event.action(kind, goal.getId(), 0, "", "")));
		});
	}

	private void edit(View v, Grinds.Goal g)
	{
		JComboBox<String> source = new JComboBox<>();
		source.setEditable(true);
		source.addItem("");
		v.history.stream().skip(g.getKey()).filter(e -> e.kind == LOOT || e.kind == BOSS_KC)
			.map(e -> Grinds.normalize(e.note)).distinct().sorted().limit(150).forEach(source::addItem);
		source.setSelectedItem(g.getSource());
		JComboBox<String> mode = new JComboBox<>(new String[]{"Item only", "Observed kills", "Eligible GP balance"});
		mode.setSelectedIndex(g.getTarget() < 0 ? 2 : g.getTarget() > 0 ? 1 : 0);
		JTextField amount = new JTextField(g.getTarget() == 0 ? "" : String.valueOf(Math.abs(g.getTarget())));
		JTextField rate = new JTextField(g.getRate() == 0 ? "" : String.valueOf(g.getRate()));
		JCheckBox auto = new JCheckBox("Complete when unlocked", g.isAuto());
		Object[] fields = {"NPC or boss name • leave blank for all activities", source,
			"Match the in-game name. KC requires an explicit kill count message.",
			"Progress target", mode, "Target amount", amount, auto,
			"Optional drop chance • 1 in N, only for one independent roll per kill", rate};
		while (JOptionPane.showConfirmDialog(this, fields, "Edit " + v.name(g.getId()),
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION)
		{
			try
			{
				String name = Grinds.normalize(String.valueOf(source.getEditor().getItem()));
				int denominator = rate.getText().isBlank() ? 0 : Integer.parseInt(rate.getText().trim());
				long target = mode.getSelectedIndex() == 0 ? 0 : RunSetup.parseGP(amount.getText());
				Rebuild.require((target > 0 || mode.getSelectedIndex() == 0) && name.length() <= 80
					&& denominator >= 0 && (denominator == 0 || !name.isBlank()));
				Rebuild.Event change = Grinds.settings(g.getId(), name, mode.getSelectedIndex() == 2 ? -target : target,
					denominator, auto.isSelected());
				v.edit.accept(state -> state.grinds.change(state, g, change));
				return;
			}
			catch (IllegalArgumentException ex)
			{
				JOptionPane.showMessageDialog(this, "Use a positive target. A drop rate requires a named activity and a whole denominator.");
			}
		}
	}
}
