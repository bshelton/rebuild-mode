package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import net.runelite.client.util.LinkBrowser;

final class DropSourcesPanel extends JPanel
{
	private final JTextField search = new JTextField();
	private final JList<DropSources.Item> items = new JList<>();
	private final JLabel title = RunSetup.label("Loading drop sources...", 16, RunSetup.GOLD);
	private final JLabel credit = new JLabel();
	private final Rates rates = new Rates();
	private final JTable table = new JTable(rates)
	{
		@Override
		public String getToolTipText(java.awt.event.MouseEvent event)
		{
			int row = rowAtPoint(event.getPoint());
			int column = columnAtPoint(event.getPoint());
			return row < 0 || column < 0 ? null : getValueAt(row, column).toString();
		}
	};
	private int selectedId;
	private final JButton wiki = Dashboard.button("View on Wiki", () ->
		LinkBrowser.browse("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + selectedId));
	private DropSources data;
	private SwingWorker<DropSources, Void> worker;
	private DropSources.Item requested;

	DropSourcesPanel()
	{
		super(new BorderLayout(12, 8));
		JPanel left = new JPanel(new BorderLayout(0, 8));
		left.setPreferredSize(new Dimension(215, 0));
		search.putClientProperty("JTextField.placeholderText", "Item name or ID");
		search.getAccessibleContext().setAccessibleName("Search drops by item name or ID");
		items.setFixedCellHeight(26);
		items.setFixedCellWidth(195);
		items.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		items.getAccessibleContext().setAccessibleName("Items with known drops");
		left.add(search, BorderLayout.NORTH);
		left.add(new JScrollPane(items), BorderLayout.CENTER);
		add(left, BorderLayout.WEST);
		JPanel right = new JPanel(new BorderLayout(0, 8));
		JPanel heading = new JPanel(new BorderLayout(8, 0));
		heading.add(title, BorderLayout.CENTER);
		heading.add(wiki, BorderLayout.EAST);
		wiki.setEnabled(false);
		right.add(heading, BorderLayout.NORTH);
		table.setToolTipText("");
		table.setRowHeight(27);
		table.setShowGrid(false);
		table.setFillsViewportHeight(true);
		table.getTableHeader().setReorderingAllowed(false);
		table.getColumnModel().getColumn(0).setPreferredWidth(185);
		table.getColumnModel().getColumn(1).setPreferredWidth(104);
		table.getColumnModel().getColumn(2).setPreferredWidth(210);
		table.getAccessibleContext().setAccessibleName("Monster drop rates");
		right.add(new JScrollPane(table), BorderLayout.CENTER);
		add(right, BorderLayout.CENTER);
		JPanel notes = new JPanel(new GridLayout(0, 1, 0, 4));
		notes.add(new JLabel("Direct drops only. Rates are per roll. * Check the Wiki for conditions and notes."));
		credit.setForeground(RunSetup.MUTED);
		notes.add(credit);
		add(notes, BorderLayout.SOUTH);
		Dashboard.watch(search, this::filter);
		items.addListSelectionListener(e ->
		{
			if (!e.getValueIsAdjusting() && items.getSelectedValue() != null)
			{
				showItem(items.getSelectedValue());
			}
		});
	}

	void load()
	{
		if (data != null || worker != null)
		{
			return;
		}
		title.setText("Loading drop sources...");
		worker = new SwingWorker<DropSources, Void>()
		{
			@Override
			protected DropSources doInBackground() throws Exception
			{
				return DropSources.load();
			}

			@Override
			protected void done()
			{
				if (worker != this)
				{
					return;
				}
				worker = null;
				try
				{
					populate(get());
				}
				catch (InterruptedException | ExecutionException ex)
				{
					title.setText("Could not load rates. Reopen this tab to retry.");
				}
			}
		};
		worker.execute();
	}

	void release()
	{
		if (worker != null)
		{
			// cancel() can synchronously invoke done() on the EDT.
			SwingWorker<DropSources, Void> pending = worker;
			worker = null;
			pending.cancel(false);
		}
		requested = null;
		data = null;
		items.setListData(new DropSources.Item[0]);
		showItem(null);
	}

	void populate(DropSources data)
	{
		this.data = data;
		credit.setText(data.attribution);
		DropSources.Item pending = requested;
		filter();
		if (pending != null)
		{
			select(pending.id, pending.name);
		}
	}

	void select(int id, String name)
	{
		if (data == null)
		{
			requested = new DropSources.Item(id, name);
			return;
		}
		requested = null;
		search.setText("");
		DropSources.Item item = data.items.get(id);
		if (item == null)
		{
			items.clearSelection();
			showItem(new DropSources.Item(id, name));
			return;
		}
		items.setSelectedValue(item, true);
	}

	private void filter()
	{
		requested = null;
		if (data == null)
		{
			return;
		}
		List<DropSources.Item> results = data.search(search.getText());
		items.setListData(results.toArray(new DropSources.Item[0]));
		if (results.isEmpty())
		{
			showItem(null);
		}
		else
		{
			items.setSelectedIndex(0);
			items.ensureIndexIsVisible(0);
		}
	}

	private void showItem(DropSources.Item item)
	{
		selectedId = item == null ? 0 : item.id;
		wiki.setEnabled(item != null);
		rates.rows = item == null ? List.of() : item.sources();
		rates.fireTableDataChanged();
		table.scrollRectToVisible(table.getCellRect(0, 0, true));
		title.setText(item == null ? "No matching items" : item.name
			+ (rates.rows.isEmpty() ? "  |  No direct drops listed" : "  |  #" + item.id));
		title.setToolTipText(title.getText());
	}

	private static final class Rates extends AbstractTableModel
	{
		private List<DropSources.Source> rows = List.of();

		@Override
		public int getRowCount() { return rows.size(); }

		@Override
		public int getColumnCount() { return 3; }

		@Override
		public String getColumnName(int column)
		{
			return List.of("Boss or monster", "Rate per roll", "Variant / rolls").get(column);
		}

		@Override
		public Object getValueAt(int row, int column)
		{
			DropSources.Source source = rows.get(row);
			switch (column)
			{
				case 0: return source.getMonster();
				case 1: return "1".equals(source.getRate()) ? "Always" : source.getRate();
				default: return (source.getVariant() + (source.getRolls() > 1 ? "  " + source.getRolls() + " rolls" : "")).trim();
			}
		}
	}
}
