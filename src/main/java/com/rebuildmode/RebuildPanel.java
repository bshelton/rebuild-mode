package com.rebuildmode;

import javax.swing.JButton;
import javax.swing.JLabel;
import net.runelite.client.ui.PluginPanel;

final class RebuildPanel extends PluginPanel
{
	private final JLabel status = new JLabel();
	private final JLabel grind = new JLabel();
	private final JLabel gp = new JLabel();

	RebuildPanel(Runnable open, Runnable toggle)
	{
		JButton launch = new JButton("Open dashboard");
		launch.addActionListener(e -> open.run());
		add(launch);
		add(status);
		add(grind);
		add(gp);
		JButton overlay = new JButton("Toggle overlay");
		overlay.addActionListener(e -> toggle.run());
		add(overlay);
	}

	void update(View view, String message)
	{
		boolean ready = view != null && view.run > 0;
		status.setText(ready ? view.progress + " tracked unlocks" : message);
		grind.setText(ready ? view.current() : "");
		gp.setText(ready ? view.gp + " eligible GP" : "");
	}
}
