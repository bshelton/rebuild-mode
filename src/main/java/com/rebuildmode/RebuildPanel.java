package com.rebuildmode;

import java.awt.Dimension;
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
	private final JLabel sales = new JLabel();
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
		add(sales);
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
				JRadioButton button = new JRadioButton("<html>" + copies.get(i).replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>") + "</html>");
				button.setActionCommand(Integer.toString(i));
				button.addActionListener(e -> keep.setEnabled(true));
				group.add(button);
				list.add(button);
			}
			JScrollPane scroll = new JScrollPane(list);
			scroll.setPreferredSize(new Dimension(470, Math.min(340, list.getPreferredSize().height + 24)));
			JOptionPane pane = new JOptionPane(new Object[]{"Close RuneLite on your other computers first.", scroll,
				"Other saves will be backed up here. Progress won’t be combined."},
				JOptionPane.QUESTION_MESSAGE, JOptionPane.DEFAULT_OPTION, null, new Object[]{keep, "Cancel"});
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
		long pending = ready ? view.fills.stream().filter(fill -> !fill.isBuy()).count() : 0;
		sales.setText(pending == 0 ? "" : "Finances · " + pending + (pending == 1 ? " sale" : " sales") + " to review");
	}
}
