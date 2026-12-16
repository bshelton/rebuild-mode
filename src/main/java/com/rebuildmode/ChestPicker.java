package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

final class ChestPicker extends JPanel
{
	private final List<JCheckBox> choices = new ArrayList<>();
	private final JLabel count = RunSetup.label("", 14, RunSetup.MINT);

	ChestPicker(View view, Chest chest)
	{
		super(new BorderLayout(0, 10));
		JPanel controls = new JPanel(new GridLayout(1, 0, 6, 0));
		controls.add(count);
		controls.add(Dashboard.button("Still locked", () -> selectLocked(view, chest)));
		controls.add(Dashboard.button("All pieces", () -> choices.forEach(box -> box.setSelected(true))));
		controls.add(Dashboard.button("None", () -> choices.forEach(box -> box.setSelected(false))));
		add(controls, BorderLayout.NORTH);
		JPanel grid = new JPanel(new GridLayout(0, 4, 4, 4));
		for (int id : chest.rewards)
		{
			JCheckBox box = new JCheckBox(view.name(id));
			box.setForeground(view.unlocked(id) ? RunSetup.MUTED : Color.WHITE);
			box.setToolTipText(view.unlocked(id) ? "Already unlocked" : "Locked");
			box.addItemListener(e -> refresh());
			choices.add(box);
			JPanel tile = new JPanel(new BorderLayout());
			JLabel icon = new JLabel();
			if (view.images.containsKey(id))
			{
				view.images.get(id).addTo(icon);
			}
			tile.add(icon, BorderLayout.WEST);
			tile.add(box, BorderLayout.CENTER);
			grid.add(tile);
		}
		add(grid, BorderLayout.CENTER);
		add(RunSetup.label("First chest with any selected piece finishes the grind.", 13, RunSetup.GOLD), BorderLayout.SOUTH);
		selectLocked(view, chest);
	}

	private void selectLocked(View view, Chest chest)
	{
		for (int i = 0; i < choices.size(); i++)
		{
			choices.get(i).setSelected(!view.unlocked(chest.rewards.get(i)));
		}
		refresh();
	}

	private void refresh()
	{
		count.setText(Long.bitCount(mask()) + " of " + choices.size() + " selected");
	}

	long mask()
	{
		long mask = 0;
		for (int i = 0; i < choices.size(); i++)
		{
			if (choices.get(i).isSelected())
			{
				mask |= 1L << i;
			}
		}
		return mask;
	}
}
