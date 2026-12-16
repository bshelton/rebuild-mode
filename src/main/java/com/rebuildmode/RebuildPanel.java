package com.rebuildmode;

import java.awt.Color;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import net.runelite.client.ui.PluginPanel;

final class RebuildPanel extends PluginPanel
{
	private final JLabel status = new JLabel();
	private final JLabel grind = new JLabel();
	private final JLabel kills = new JLabel();
	private final JLabel gp = new JLabel();
	private final JLabel sync = new JLabel();
	private JDialog comparison;
	private final JButton resolve = new JButton("Compare saves");

	RebuildPanel(Runnable open, Runnable toggle)
	{
		JButton launch = new JButton("Open dashboard");
		launch.addActionListener(e -> open.run());
		add(launch);
		add(status);
		add(grind);
		add(kills);
		add(gp);
		add(sync);
		resolve.setVisible(false);
		add(resolve);
		JButton overlay = new JButton("Toggle grind overlay");
		overlay.setToolTipText("Start a grind in Goals to see its progress in game.");
		overlay.addActionListener(e -> toggle.run());
		add(overlay);
	}

	void syncWarning(String message)
	{
		if (comparison != null)
		{
			comparison.dispose();
			comparison = null;
		}
		resolve.setVisible(false);
		for (var listener : resolve.getActionListeners())
		{
			resolve.removeActionListener(listener);
		}
		sync.setText(message == null ? "" : "<html><body width='140'>" + message + "</body></html>");
	}

	void compare(List<String> copies, IntConsumer use)
	{
		syncWarning("Tracking paused. Choose which save to continue.");
		resolve.setVisible(true);
		resolve.addActionListener(event ->
		{
			JPanel list = new JPanel();
			list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
			ButtonGroup group = new ButtonGroup();
			JButton keep = new JButton("Use selected save");
			keep.setEnabled(false);
			for (int i = 0; i < copies.size(); i++)
			{
				String text = copies.get(i).replace("&", "&amp;").replace("<", "&lt;");
				String[] lines = text.split("\n", 3);
				JRadioButton button = new JRadioButton("<html><b>" + lines[0] + "</b><br>"
					+ "<font color='#81dfb3'>" + lines[1] + "</font><br>" + lines[2] + "</html>");
				button.setOpaque(true);
				button.setBackground(RunSetup.SURFACE);
				button.setForeground(Color.WHITE);
				button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
				button.setBorderPainted(true);
				button.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
				button.addItemListener(e -> button.setBackground(button.isSelected() ? new Color(36, 76, 62) : RunSetup.SURFACE));
				button.setActionCommand(Integer.toString(i));
				button.addActionListener(e -> keep.setEnabled(true));
				group.add(button);
				list.add(button);
				list.add(javax.swing.Box.createVerticalStrut(5));
			}
			JScrollPane scroll = new JScrollPane(list);
			scroll.setPreferredSize(new Dimension(470, Math.min(340, list.getPreferredSize().height + 24)));
			JOptionPane pane = new JOptionPane(new Object[]{"Close RuneLite on your other computers first.", scroll,
				"Other saves stay backed up on this computer."},
				JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{keep, "Cancel"});
			keep.addActionListener(e -> pane.setValue(keep));
			var dialog = pane.createDialog(this, "Choose a Rebuild Mode save");
			comparison = dialog;
			dialog.setVisible(true);
			dialog.dispose();
			if (comparison != dialog)
			{
				return;
			}
			comparison = null;
			if (pane.getValue() == keep && group.getSelection() != null)
			{
				use.accept(Integer.parseInt(group.getSelection().getActionCommand()));
			}
		});
	}

	void update(View view, String message)
	{
		boolean ready = view != null && view.run > 0;
		status.setText(ready ? view.progress + " tracked unlocks" : message);
		grind.setText(ready ? view.current() : "");
		kills.setText(ready && view.active != null ? "KC " + view.totalKc + " · Session " + view.sessionKc : "");
		gp.setText(ready && view.wallet ? view.gp + " available GP" : "");
	}
}
