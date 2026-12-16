package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import net.runelite.api.gameval.ItemID;

final class ChangeCard extends JPanel
{
	private final JLabel detail = RunSetup.label("", 13, RunSetup.MINT);

	ChangeCard(View view, int id, String title, String text)
	{
		super(new BorderLayout(12, 0));
		setBackground(RunSetup.SURFACE);
		setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(36, 32));
		if (view.images.containsKey(id))
		{
			view.images.get(id).addTo(icon);
		}
		add(icon, BorderLayout.WEST);
		JPanel lines = new JPanel(new GridLayout(0, 1, 0, 4));
		lines.setOpaque(false);
		lines.add(RunSetup.label(title, 15, Color.WHITE));
		detail.setText(text);
		lines.add(detail);
		add(lines, BorderLayout.CENTER);
	}

	static ChangeCard wallet(View view, JTextField amount, boolean increase)
	{
		String before = view.gp + " GP";
		ChangeCard card = new ChangeCard(view, ItemID.COINS, "Available balance", before);
		Dashboard.watch(amount, () ->
		{
			try
			{
				long value = RunSetup.parseGP(amount.getText());
				long after = increase ? Math.addExact(view.balance, Math.max(0, value - view.shortfall)) : view.balance - value;
				if (after < 0)
				{
					throw new NumberFormatException();
				}
				card.detail.setForeground(increase ? RunSetup.MINT : RunSetup.GOLD);
				card.detail.setText(value == 0 ? before : before + String.format("   →   %,d GP", after));
			}
			catch (NumberFormatException | ArithmeticException invalid)
			{
				card.detail.setForeground(RunSetup.GOLD);
				card.detail.setText(before + "   ·   Check amount");
			}
		});
		return card;
	}
}
