package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import static com.rebuildmode.Rebuild.Kind.*;

final class FinanceReview extends JPanel
{
	private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
	private final JComboBox<String> choices = new JComboBox<>();
	private final JLabel detail = new JLabel();
	private final JButton apply = Dashboard.button("Review", this::review);
	private final JButton ignore = Dashboard.button("Dismiss", this::dismiss);
	private View view;

	FinanceReview()
	{
		super(new BorderLayout(8, 5));
		choices.getAccessibleContext().setAccessibleName("Grand Exchange fills awaiting review");
		buttons.add(apply);
		buttons.add(ignore);
		add(choices, BorderLayout.CENTER);
		add(buttons, BorderLayout.EAST);
		add(detail, BorderLayout.SOUTH);
		choices.addActionListener(e -> refresh());
	}

	void updateView(View next)
	{
		if (next != null && view != null && next.fills.equals(view.fills))
		{
			view = next;
			refresh();
			return;
		}
		Exchange.Fill selected = selected();
		view = null;
		int count = next == null ? 0 : next.fills.size();
		String[] labels = new String[count];
		int index = 0;
		for (int i = 0; i < count; i++)
		{
			Exchange.Fill fill = next.fills.get(i);
			labels[i] = String.format("Slot %d  |  %s   %,d × %s  |  %,d GP  |  %s",
				fill.getSlot() + 1, fill.isBuy() ? "Buy" : "Sale", fill.getQuantity(),
				next.name(fill.getId()), fill.getAmount(), fill.getReference());
			if (selected != null && fill.getReference().equals(selected.getReference()))
			{
				index = i;
			}
		}
		choices.setModel(new javax.swing.DefaultComboBoxModel<>(labels));
		choices.setVisible(count > 0);
		buttons.setVisible(count > 0);
		if (count > 0)
		{
			choices.setSelectedIndex(index);
		}
		view = next;
		refresh();
	}

	private Exchange.Fill selected()
	{
		int index = choices.getSelectedIndex();
		return view == null || index < 0 ? null : view.fills.get(index);
	}

	private void refresh()
	{
		Exchange.Fill fill = selected();
		String reason = null;
		if (fill == null)
		{
			reason = "No GE fills awaiting review.";
		}
		else if (fill.isAmbiguous())
		{
			reason = fill.getExclusion();
		}
		else if (fill.isBuy())
		{
			if (!"PvM rebuild".equals(view.rule))
			{
				reason = "Drop only disables funded purchases.";
			}
			else if (Math.min(view.balance, fill.getBudget()) < fill.getAmount())
			{
				reason = String.format("Only %,d GP remains eligible for this purchase.", Math.min(view.balance, fill.getBudget()));
			}
		}
		else if (Exchange.available(view.lots, fill) < fill.getQuantity())
		{
			reason = String.format("Tracked pickups cover %,d of %,d. Dismiss and log any eligible income separately.",
				Exchange.available(view.lots, fill), fill.getQuantity());
		}
		detail.setText(reason == null ? "Confirm collection and attribution before updating eligible GP." : reason);
		choices.setToolTipText((String) choices.getSelectedItem());
		apply.setEnabled(reason == null);
		ignore.setEnabled(fill != null);
	}

	private void dismiss()
	{
		View snapshot = view;
		Exchange.Fill fill = selected();
		if (fill != null)
		{
			String note = fill.getReference() + " | " + (fill.isBuy() ? "Buy" : "Sale") + " × " + fill.getQuantity()
				+ " | " + fill.getAmount() + " GP | " + detail.getText();
			if (JOptionPane.showConfirmDialog(this, "Dismiss this fill without changing GP or permissions?",
				"Dismiss " + view.name(fill.getId()), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
			{
				// The view can change while the confirmation dialog is open.
				snapshot.edit.accept(s -> s.apply(Rebuild.Event.action(GE_IGNORE, fill.getId(), 0, fill.getReference(), note)));
			}
		}
	}

	private void review()
	{
		View snapshot = view;
		Exchange.Fill fill = selected();
		if (fill == null || !apply.isEnabled())
		{
			return;
		}
		String item = fill.getQuantity() + " × " + snapshot.name(fill.getId());
		String audit = "Slot " + (fill.getSlot() + 1) + " | " + fill.getAmount() + " GP reported | " + item;
		JTextField net = new JTextField();
		Object[] message = fill.isBuy()
			? new Object[]{item, String.format("Confirm you collected this purchase for %,d GP.", fill.getAmount()),
				"Debit this fill once and grant permission. Skip if already accounted for."}
			: new Object[]{item, "Confirm every item sold came from eligible pickups. Oldest lots are used first.",
				"Dismiss mixed or pre-run stock. Enter the actual collected GP after tax for this fill.", net};
		if (JOptionPane.showConfirmDialog(this, message, fill.isBuy() ? "Fund purchase" : "Credit sale",
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
		{
			return;
		}
		try
		{
			long gp = fill.isBuy() ? fill.getAmount() : RunSetup.parseGP(net.getText());
			if (gp <= 0 || gp > fill.getAmount())
			{
				throw new NumberFormatException();
			}
			snapshot.edit.accept(s -> s.apply(Rebuild.Event.action(fill.isBuy() ? GE_BUY : GE_SELL,
				fill.getId(), gp, fill.getReference(), fill.getReference() + " | " + audit)));
		}
		catch (NumberFormatException ex)
		{
			JOptionPane.showMessageDialog(this, "Enter a positive GP amount up to the reported fill amount.");
		}
	}
}
