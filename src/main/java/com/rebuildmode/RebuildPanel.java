package com.rebuildmode;

import javax.swing.JButton;
import javax.swing.JLabel;
import net.runelite.client.ui.PluginPanel;

final class RebuildPanel extends PluginPanel
{
	private final JLabel status = new JLabel();
	private final JLabel grind = new JLabel();
	private final JLabel kills = new JLabel();
	private final JLabel gp = new JLabel();
	private final JLabel sales = new JLabel();
	private final JLabel sync = new JLabel();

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
		JButton overlay = new JButton("Toggle grind overlay");
		overlay.setToolTipText("Start a grind in Goals to see its progress in game.");
		overlay.addActionListener(e -> toggle.run());
		add(overlay);
	}

	void syncWarning(String message)
	{
		sync.setText(message == null ? "" : "<html><body width='140'>" + message + "</body></html>");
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
