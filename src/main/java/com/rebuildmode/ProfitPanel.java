package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

// Keep volatile session estimates independent of the persistent wallet ledger.
final class ProfitPanel extends JPanel
{
	private final JLabel loot = new JLabel();
	private final JLabel costs = new JLabel();
	private final JLabel profit = new JLabel();
	private SessionProfit.Snapshot current;

	ProfitPanel()
	{
		super(new BorderLayout(10, 0));
		setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 8));
		setBackground(new Color(32, 34, 36));
		JPanel metrics = new JPanel(new GridLayout(1, 3, 10, 0));
		metrics.setOpaque(false);
		metrics.add(metric("Picked up", loot));
		metrics.add(metric("Supplies used", costs));
		metrics.add(metric("Est. session profit", profit));
		add(metrics, BorderLayout.CENTER);
		add(Dashboard.button("Breakdown", this::details), BorderLayout.EAST);
	}

	private static JPanel metric(String label, JLabel amount)
	{
		JPanel panel = new JPanel(new GridLayout(2, 1));
		panel.setOpaque(false);
		JLabel caption = new JLabel(label);
		caption.setForeground(Color.LIGHT_GRAY);
		amount.setFont(amount.getFont().deriveFont(Font.BOLD, 15f));
		panel.add(caption);
		panel.add(amount);
		return panel;
	}

	void updateProfit(SessionProfit.Snapshot next)
	{
		if (current == next)
		{
			return;
		}
		current = next;
		if (next == null)
		{
			loot.setText("");
			costs.setText("");
			profit.setText("");
			return;
		}
		amount(loot, next.getPicked(), next.isMissingLoot());
		amount(costs, next.costs(), next.isMissingCost());
		amount(profit, next.net(), next.isMissingLoot() || next.isMissingCost());
		profit.setForeground(next.net() < 0 ? new Color(255, 145, 126) : RunSetup.MINT);
	}

	private static void amount(JLabel label, long gp, boolean partial)
	{
		label.setText(String.format("%,d GP", gp) + (partial ? " (partial)" : ""));
		label.setToolTipText(label.getText() + (partial ? " · Missing prices excluded" : ""));
	}

	private static void line(JPanel panel, String label, long gp)
	{
		panel.add(new JLabel(label));
		panel.add(new JLabel(String.format("%,d GP", gp), SwingConstants.RIGHT));
	}

	private void details()
	{
		if (current == null)
		{
			return;
		}
		JPanel totals = new JPanel(new GridLayout(0, 2, 16, 5));
		line(totals, "Matched pickups", current.getPicked());
		line(totals, "Food", -current.getFood());
		line(totals, "Drinks and doses", -current.getDrink());
		line(totals, "Ammunition", -current.getAmmo());
		line(totals, "Combat runes", -current.getRunes());
		line(totals, "Estimated profit", current.net());
		JOptionPane.showMessageDialog(this, new Object[]{totals,
			current.isMissingLoot() || current.isMissingCost() ? "Some prices were unavailable and were excluded." : "",
			"Based on matched NPC loot and observed supply use this session.",
			"Requires Loot Tracker and Auto-confirm pickups. Charges are excluded.",
			"Pickups fund your wallet. Supplies reduce it. GE sales are ignored."},
			"Session profit estimate", JOptionPane.PLAIN_MESSAGE);
	}
}
