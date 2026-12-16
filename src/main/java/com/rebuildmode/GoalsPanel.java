package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import net.runelite.client.util.AsyncBufferedImage;
import static com.rebuildmode.Rebuild.Kind.*;

final class GoalsPanel extends JPanel
{
	private final JPanel rows = new JPanel(new GridLayout(0, 1, 0, 10));
	private final JLabel summary = RunSetup.label("", 14, RunSetup.GOLD);
	private final JComboBox<String> filter = new JComboBox<>(new String[]{"All goals", "Active", "Queued", "Completed"});
	private View view;
	private final JPanel shortcuts = new JPanel(new GridLayout(1, 0, 6, 0));

	private final IntConsumer showDrops;

	GoalsPanel(Runnable equipment, IntConsumer showDrops)
	{
		super(new BorderLayout(0, 10));
		this.showDrops = showDrops;
		JPanel top = new JPanel(new BorderLayout(12, 0));
		top.add(summary, BorderLayout.CENTER);
		top.add(filter, BorderLayout.WEST);
		shortcuts.add(Dashboard.button("Add from equipment", equipment));
		top.add(shortcuts, BorderLayout.SOUTH);
		add(top, BorderLayout.NORTH);
		add(Dashboard.gridScroll(rows), BorderLayout.CENTER);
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
		while (shortcuts.getComponentCount() > 1)
		{
			shortcuts.remove(1);
		}
		if (next != null && next.run > 0)
		{
			summary.setText(next.goals.size() + " open   |   " + (next.queue.size() - next.goals.size()) + " completed");
			int selected = filter.getSelectedIndex();
			List<Integer> missing = new ArrayList<>();
			for (Chest chest : Chest.values())
			{
				boolean open = next.goals.contains(chest.key);
				JButton button = Dashboard.button(chest.title + (open ? " · In goals" : " grind"), () -> choose(next, chest));
				button.setEnabled(!open);
				shortcuts.add(button);
				for (int id : chest.rewards)
				{
					if (!next.images.containsKey(id))
					{
						missing.add(id);
					}
				}
			}
			for (Grinds.Goal goal : next.queue)
			{
				boolean active = next.grind == goal.getId();
				if (selected == 0 || (selected == 1 && active) || (selected == 2 && !active && !goal.isCompleted())
					|| (selected == 3 && goal.isCompleted()))
				{
					rows.add(card(next, goal));
					if (goal.getId() > 0 && !next.images.containsKey(goal.getId()))
					{
						missing.add(goal.getId());
					}
				}
			}
			if (!missing.isEmpty())
			{
				next.loadImages.accept(missing);
			}
			if (rows.getComponentCount() == 0)
			{
				rows.add(new JLabel(next.queue.isEmpty() ? "Choose Add goal on an equipment card or right-click an item." : "No matching goals."));
			}
		}
		rows.revalidate();
		rows.repaint();
	}

	private void choose(View v, Chest chest)
	{
		ChestPicker picker = new ChestPicker(v, chest);
		while (JOptionPane.showOptionDialog(this, picker, chest.title, JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE, null, new String[]{"Start grind", "Cancel"}, "Start grind") == 0)
		{
			long mask = picker.mask();
			if (mask != 0)
			{
				filter.setSelectedIndex(0);
				v.edit.accept(state -> chest.start(state, mask));
				return;
			}
			JOptionPane.showMessageDialog(this, "Select at least one piece.");
		}
	}

	private static String time(long ticks)
	{
		long seconds = ticks * 3 / 5;
		return String.format("%dh %02dm %02ds", seconds / 3600, seconds / 60 % 60, seconds % 60);
	}

	private static void stats(JPanel table, String label, Grinds.Stats stats, long ticks, boolean tracksKc, boolean showDrops)
	{
		table.add(RunSetup.label(label, 13, Color.WHITE));
		table.add(RunSetup.label(tracksKc ? stats.kc() : "Unavailable", 13, Color.WHITE));
		if (showDrops)
		{
			table.add(RunSetup.label(String.valueOf(stats.getDrops()), 13, Color.WHITE));
		}
		table.add(RunSetup.label(stats.estimate(), 13, Color.WHITE));
		table.add(RunSetup.label(time(ticks), 13, Color.WHITE));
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
		Chest chest = Chest.goal(id);
		AsyncBufferedImage sprite = v.images.get(g.sprite());
		if (sprite != null)
		{
			sprite.addTo(icon);
		}
		head.add(icon, BorderLayout.WEST);
		String activity = g.getSource().isEmpty() ? "All activities" : g.getSource();
		JLabel title = RunSetup.label(v.name(id) + (chest == null ? "   |   " + activity : g.getWinner() == 0 ? "" : "   ·   " + v.name(g.getWinner())), 16, Color.WHITE);
		title.setToolTipText(title.getText() + " | Created " + java.time.Instant.ofEpochMilli(g.getCreated())
			+ (g.getStarted() == 0 ? "" : " | Started " + java.time.Instant.ofEpochMilli(g.getStarted())));
		head.add(title, BorderLayout.CENTER);
		JPanel info = new JPanel(new BorderLayout(10, 0));
		info.setOpaque(false);
		info.add(RunSetup.label(status + "   |   " + g.targetText(), 14, active ? RunSetup.MINT : RunSetup.GOLD), BorderLayout.CENTER);
		if (chest == null)
		{
			info.add(Dashboard.button("Drop sources", () -> showDrops.accept(id)), BorderLayout.EAST);
		}
		head.add(info, BorderLayout.EAST);
		card.add(head, BorderLayout.NORTH);
		JPanel table = new JPanel(new GridLayout(0, chest == null ? 5 : 4, 8, 4));
		table.setOpaque(false);
		for (String text : chest == null ? List.of("Period", "Observed KC", "Loot events", "Est. GP", "Active time")
			: List.of("Period", "Chests", "Est. GP", "Active time"))
		{
			table.add(RunSetup.label(text, 12, RunSetup.MUTED));
		}
		if (!g.isCompleted())
		{
			stats(table, "Session", g.getSession(), g.getSessionTicks(), g.tracksKc(), chest == null);
		}
		stats(table, "Since start", g.getTotal(), g.getTicks(), g.tracksKc(), chest == null);
		card.add(table, BorderLayout.CENTER);
		JPanel bottom = new JPanel(new BorderLayout(0, 5));
		bottom.setOpaque(false);
		if (g.getTarget() < 0 || (g.getTarget() > 0 && g.tracksKc()))
		{
			long target = Math.abs(g.getTarget());
			JProgressBar progress = new JProgressBar(0, 1000);
			progress.setValue((int) Math.min(1000, g.progress(v.balance) * 1000d / target));
			JPanel targetLine = new JPanel(new BorderLayout(10, 0));
			targetLine.setOpaque(false);
			targetLine.add(RunSetup.label(String.format("%,d / %s", g.progress(v.balance), g.targetText()),
				13, RunSetup.MINT), BorderLayout.EAST);
			targetLine.add(progress, BorderLayout.CENTER);
			progress.setForeground(RunSetup.MINT);
			bottom.add(targetLine, BorderLayout.NORTH);
		}
		if (chest != null)
		{
			JPanel rewards = new JPanel(new GridLayout(0, 12, 2, 2));
			rewards.setOpaque(false);
			for (int reward : chest.rewards)
			{
				if (chest.selected(g.getChoices(), reward) && v.images.containsKey(reward))
				{
					JLabel piece = new JLabel();
					piece.setToolTipText(v.name(reward));
					v.images.get(reward).addTo(piece);
					rewards.add(piece);
				}
			}
			bottom.add(rewards, BorderLayout.CENTER);
		}
		else if (!g.tracksKc())
		{
			bottom.add(RunSetup.label("KC unavailable for this activity. Check Drop sources.", 12, RunSetup.GOLD), BorderLayout.CENTER);
		}
		else if (!g.probability().isEmpty())
		{
			bottom.add(RunSetup.label("Chance of at least one drop   " + g.probability()
				+ "   |   One independent roll per kill at 1 in " + g.getRate(), 12, RunSetup.GOLD), BorderLayout.CENTER);
		}
		if (!g.isCompleted())
		{
			JPanel actions = new JPanel(new GridLayout(1, 0, 4, 0));
			actions.setOpaque(false);
			actions.add(button(v, g, active ? "Pause" : "Start grind", active ? PAUSE : GRIND));
			if (chest == null)
			{
				actions.add(Dashboard.button("Edit goal", () -> edit(v, g)));
			}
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
			if ((kind == COMPLETE_GOAL || kind == REMOVE_GOAL || kind == RESET_GRIND_SESSION) && JOptionPane.showOptionDialog(this,
				new ChangeCard(v, goal.sprite(), v.name(goal.getId()), kind == RESET_GRIND_SESSION
					? "Reset session only   ·   Total progress stays" : goal.getTotal().kc() + (goal.getId() < 0 ? " chests   ·   " : " KC   ·   ") + goal.getTotal().estimate() + " loot"),
				label + " goal", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
				new String[]{label, "Cancel"}, "Cancel") != 0)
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
		g.getMonsters().stream().sorted().forEach(source::addItem);
		source.setSelectedItem(g.getSource());
		JComboBox<String> mode = new JComboBox<>(new String[]{"Item only", "Observed kills"});
		if (v.wallet)
		{
			mode.addItem("Available GP balance");
		}
		mode.setSelectedIndex(v.wallet && g.getTarget() < 0 ? 2 : g.getTarget() > 0 ? 1 : 0);
		JTextField amount = new JTextField(g.getTarget() == 0 ? "" : String.valueOf(Math.abs(g.getTarget())));
		JTextField rate = new JTextField(g.getRate() == 0 ? "" : String.valueOf(g.getRate()));
		JCheckBox auto = new JCheckBox("Complete when unlocked", g.isAuto());
		Object[] fields = {new ChangeCard(v, g.getId(), v.name(g.getId()), g.getTotal().kc() + " KC"),
			"Source (blank for all)", source,
			"Progress target", mode, "Target amount", amount, auto,
			"Drop chance · 1 in (optional)", rate};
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
