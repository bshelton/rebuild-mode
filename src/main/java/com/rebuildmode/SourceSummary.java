package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import static com.rebuildmode.StartingItems.Source;

// Counts use the original selection source, even when another scan contains the same item.
final class SourceSummary extends JPanel
{
	private static final Color[] COLORS = {RunSetup.GOLD, RunSetup.MINT, new Color(125, 182, 246),
		new Color(192, 155, 238), new Color(235, 145, 115), new Color(95, 199, 209)};
	private final int[] counts = new int[Source.values().length];
	private final JLabel[] values = new JLabel[counts.length];
	private final JLabel heading = RunSetup.label("", 17, Color.WHITE);
	private int total;

	SourceSummary()
	{
		super(new BorderLayout(0, 10));
		setOpaque(false);
		JPanel top = new JPanel(new BorderLayout(0, 9));
		top.setOpaque(false);
		top.add(heading, BorderLayout.NORTH);
		JPanel bar = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				super.paintComponent(graphics);
				int x = 0;
				int sum = 0;
				for (int i = 0; i < counts.length && total > 0; i++)
				{
					sum += counts[i];
					int next = Math.round((float) getWidth() * sum / total);
					graphics.setColor(COLORS[i]);
					graphics.fillRect(x, 0, next - x, getHeight());
					x = next;
				}
			}
		};
		bar.setPreferredSize(new Dimension(1, 7));
		bar.setBackground(RunSetup.BASE);
		top.add(bar, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);
		JPanel legend = new JPanel(new GridLayout(0, 1, 0, 7));
		legend.setOpaque(false);
		for (Source source : Source.values())
		{
			int i = source.ordinal();
			JPanel line = new JPanel(new BorderLayout(9, 0));
			line.setOpaque(false);
			JPanel mark = new JPanel();
			mark.setPreferredSize(new Dimension(4, 14));
			mark.setBackground(COLORS[i]);
			line.add(mark, BorderLayout.WEST);
			line.add(new JLabel(source.label), BorderLayout.CENTER);
			values[i] = new JLabel("0");
			line.add(values[i], BorderLayout.EAST);
			legend.add(line);
		}
		add(legend, BorderLayout.CENTER);
	}

	void updateCounts(List<StartingItems.Choice> selected)
	{
		total = selected.size();
		heading.setText(total + (total == 1 ? " starting unlock" : " starting unlocks"));
		java.util.Arrays.fill(counts, 0);
		for (StartingItems.Choice item : selected)
		{
			counts[item.getSource().ordinal()]++;
		}
		for (int i = 0; i < counts.length; i++)
		{
			values[i].setText(String.valueOf(counts[i]));
			values[i].setForeground(counts[i] == 0 ? RunSetup.MUTED : COLORS[i]);
		}
		repaint();
	}
}
