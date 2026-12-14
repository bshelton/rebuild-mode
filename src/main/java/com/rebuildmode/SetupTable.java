package com.rebuildmode;

import java.awt.Color;
import java.awt.Component;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableModel;
import net.runelite.client.util.AsyncBufferedImage;

// Only visible rows and a small margin need sprites, even for a full bank.
final class SetupTable extends JTable
{
	private static final Color INCLUDED = new Color(36, 62, 57);
	private static final Color ALTERNATE = new Color(44, 47, 54);
	private static final javax.swing.border.Border PADDING = BorderFactory.createEmptyBorder(0, 8, 0, 8);
	private Map<Integer, AsyncBufferedImage> available;
	private final Map<Integer, ImageIcon> icons = new HashMap<>();
	private final Set<Integer> requested = new HashSet<>();
	private final Consumer<List<Integer>> load;
	private final boolean editable;
	private boolean queued;

	SetupTable(TableModel model, View view, boolean editable)
	{
		super(model);
		this.editable = editable;
		this.load = view.loadImages;
		setRowHeight(44);
		setShowGrid(false);
		setIntercellSpacing(new java.awt.Dimension(0, 0));
		setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		setBackground(RunSetup.SURFACE);
		setSelectionBackground(new Color(59, 64, 73));
		getTableHeader().setReorderingAllowed(false);
		getTableHeader().setResizingAllowed(false);
		getTableHeader().setBackground(RunSetup.BASE);
		getTableHeader().setForeground(RunSetup.MUTED);
		getTableHeader().setPreferredSize(new java.awt.Dimension(0, 30));
		getColumnModel().getColumn(0).setMaxWidth(60);
		getColumnModel().getColumn(1).setPreferredWidth(290);
		getColumnModel().getColumn(2).setMaxWidth(76);
		getColumnModel().getColumn(3).setPreferredWidth(116);
		getAccessibleContext().setAccessibleName(editable ? "Starting permissions" : "Confirmed choices");
		getModel().addTableModelListener(event -> schedule());
		images(view.images);
	}

	JScrollPane scroll()
	{
		JScrollPane scroll = new JScrollPane(this);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getViewport().setBackground(RunSetup.SURFACE);
		scroll.getViewport().addChangeListener(event -> schedule());
		return scroll;
	}

	@Override
	public void addNotify()
	{
		super.addNotify();
		schedule();
	}

	private void schedule()
	{
		if (!queued)
		{
			queued = true;
			SwingUtilities.invokeLater(() ->
			{
				queued = false;
				if (isShowing())
				{
					requestVisible();
				}
			});
		}
	}

	void requestVisible()
	{
		Rectangle area = getVisibleRect();
		int start = Math.max(0, area.y / getRowHeight() - 2);
		int end = Math.min(getRowCount(), (area.y + area.height) / getRowHeight() + 3);
		List<Integer> ids = new ArrayList<>();
		for (int row = start; row < end; row++)
		{
			ids.add((Integer) getValueAt(row, 2));
		}
		request(ids);
	}

	void request(List<Integer> ids)
	{
		List<Integer> missing = new ArrayList<>();
		for (int id : ids)
		{
			if (!available.containsKey(id) && requested.add(id))
			{
				missing.add(id);
			}
		}
		if (!missing.isEmpty())
		{
			load.accept(missing);
		}
	}

	void images(Map<Integer, AsyncBufferedImage> images)
	{
		available = images;
		repaint();
	}

	private ImageIcon icon(int id)
	{
		AsyncBufferedImage image = available.get(id);
		if (image == null)
		{
			return null;
		}
		return icons.computeIfAbsent(id, key ->
		{
			image.onLoaded(this::repaint);
			return new ImageIcon(image);
		});
	}

	@Override
	public boolean isCellEditable(int row, int column)
	{
		return editable && super.isCellEditable(row, column);
	}

	@Override
	public Component prepareRenderer(TableCellRenderer renderer, int row, int column)
	{
		Component cell = super.prepareRenderer(renderer, row, column);
		boolean included = Boolean.TRUE.equals(getValueAt(row, 0));
		cell.setBackground(included ? INCLUDED : isRowSelected(row) ? getSelectionBackground()
			: row % 2 == 0 ? RunSetup.SURFACE : ALTERNATE);
		cell.setForeground(column == 1 ? (included ? RunSetup.MINT : Color.WHITE) : RunSetup.MUTED);
		if (cell instanceof JLabel)
		{
			JLabel label = (JLabel) cell;
			label.setBorder(PADDING);
			label.setIconTextGap(10);
			label.setIcon(column == 1 ? icon((Integer) getValueAt(row, 2)) : null);
			label.setToolTipText(label.getText());
		}
		return cell;
	}
}
