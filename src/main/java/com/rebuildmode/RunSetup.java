package com.rebuildmode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.table.AbstractTableModel;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.util.AsyncBufferedImage;
import static com.rebuildmode.StartingItems.Choice;
import static com.rebuildmode.StartingItems.Source;

final class RunSetup extends JPanel
{
	static final Color BASE = new Color(27, 30, 35);
	static final Color SURFACE = new Color(38, 41, 48);
	static final Color GOLD = new Color(243, 196, 110);
	static final Color MINT = new Color(129, 223, 179);
	static final Color MUTED = new Color(183, 191, 204);
	private View view;
	private final JLabel expanded = label("", 14, GOLD);
	private final SourceSummary summary = new SourceSummary();
	private final JPanel selectedSprites = panel(new GridLayout(1, 5, 6, 0));
	private final SetupTable table;
	private SetupTable reviewTable;
	private final StartingItems selection = new StartingItems();
	private final Map<Source, Map<Integer, String>> previews = new EnumMap<>(Source.class);
	private final Map<Source, String> messages = new EnumMap<>(Source.class);
	private final ButtonGroup rules = new ButtonGroup();
	private final JLabel gpHint = label("", 12, MUTED);
	private final JTextField allowance = new JTextField("0", 13);
	private final List<JComponent> walletControls = new ArrayList<>();
	private final JComboBox<String> sources = new JComboBox<>();
	private final JTextField filter = new JTextField(17);
	private final JLabel help = new JLabel();
	private final JLabel status = new JLabel();
	private final JLabel total = new JLabel();
	private final JButton read = Dashboard.button("Scan", this::read);
	private final Rows rows = new Rows();

	RunSetup(View view)
	{
		super(new BorderLayout(0, 10));
		this.view = view;
		setBackground(BASE);
		setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
		for (Source source : Source.values())
		{
			previews.put(source, new LinkedHashMap<>());
			sources.addItem(source.label);
		}
		sources.addItem("Selected items");
		for (int id : Gear.STARTING_CATALOG)
		{
			previews.get(Source.STARTER).put(id, view.name(id));
		}

		JPanel header = panel(new BorderLayout());
		header.add(label("Set up your run", 23, Color.WHITE), BorderLayout.WEST);
		header.add(label(view.player + "    /    Run " + (view.runCount + 1), 14, GOLD), BorderLayout.EAST);
		JPanel intro = panel(new BorderLayout(0, 10));
		intro.add(header, BorderLayout.NORTH);
		JPanel modes = panel(new GridLayout(1, 2, 12, 0));
		modes.add(mode("PvM rebuild", "Net loot after supplies and death fees funds GE buys.", true));
		modes.add(mode("Drop only", "Obtain items first, then buy more freely on the GE.", false));
		intro.add(modes, BorderLayout.CENTER);
		add(intro, BorderLayout.NORTH);

		JPanel body = panel(new BorderLayout(16, 0));
		body.add(settings(), BorderLayout.WEST);
		JPanel gear = section();
		JPanel top = panel(new BorderLayout(0, 9));
		JPanel heading = panel(new BorderLayout());
		heading.add(label("Starting gear", 18, Color.WHITE), BorderLayout.WEST);
		heading.add(total, BorderLayout.EAST);
		total.setForeground(MUTED);
		top.add(heading, BorderLayout.NORTH);
		JPanel controls = panel(new BorderLayout(8, 0));
		controls.add(sources, BorderLayout.WEST);
		filter.putClientProperty("JTextField.placeholderText", "Filter by item name or ID");
		filter.getAccessibleContext().setAccessibleName("Item name or ID");
		controls.add(filter, BorderLayout.CENTER);
		controls.add(read, BorderLayout.EAST);
		top.add(controls, BorderLayout.CENTER);
		help.setForeground(MUTED);
		top.add(help, BorderLayout.SOUTH);
		gear.add(top, BorderLayout.NORTH);
		table = new SetupTable(rows, view, true);
		gear.add(table.scroll(), BorderLayout.CENTER);
		JPanel tools = panel(new BorderLayout(0, 5));
		JPanel bulk = row();
		bulk.add(Dashboard.button("Select shown", () -> selectShown(true)));
		bulk.add(Dashboard.button("Clear shown", () -> selectShown(false)));
		tools.add(bulk, BorderLayout.NORTH);
		status.setForeground(MUTED);
		tools.add(status, BorderLayout.SOUTH);
		gear.add(tools, BorderLayout.SOUTH);
		body.add(gear, BorderLayout.CENTER);
		add(body, BorderLayout.CENTER);

		JPanel footer = panel(new BorderLayout());
		footer.add(label("Both modes allow starting gear, automatic pickups and manual overrides.", 12, MUTED), BorderLayout.WEST);
		JPanel actions = row();
		actions.add(Dashboard.button("Cancel", this::close));
		JButton review = Dashboard.button("Start run", this::startRun);
		review.setBackground(GOLD);
		review.setForeground(BASE);
		review.setFont(review.getFont().deriveFont(Font.BOLD));
		review.setPreferredSize(new Dimension(136, 34));
		actions.add(review);
		footer.add(actions, BorderLayout.EAST);
		add(footer, BorderLayout.SOUTH);
		sources.addActionListener(e ->
		{
			filter.setText("");
			refresh();
		});
		filter.addActionListener(e -> read());
		Dashboard.watch(filter, this::refresh);
		refresh();
		// Recheck previous runs' catalog additions on the client thread.
		if (view.catalog.stream().anyMatch(id -> !Gear.STARTING_CATALOG.contains(id)))
		{
			view.reader.read(Source.STARTER, "", result ->
			{
				previews.get(Source.STARTER).putAll(result.getItems());
				refresh();
			});
		}
	}

	private JRadioButton mode(String name, String description, boolean initial)
	{
		JRadioButton button = new JRadioButton("<html><b>" + name + "</b><br>" + description + "</html>");
		button.setActionCommand(name);
		button.getAccessibleContext().setAccessibleName(name);
		button.getAccessibleContext().setAccessibleDescription(description);
		button.setIconTextGap(10);
		button.setOpaque(true);
		button.setBorderPainted(true);
		button.setPreferredSize(new Dimension(1, 60));
		rules.add(button);
		button.addItemListener(event -> styleMode(button));
		button.setSelected(initial);
		styleMode(button);
		return button;
	}

	private void styleMode(JRadioButton button)
	{
		boolean active = button.isSelected();
		button.setBackground(active ? new Color(57, 50, 39) : SURFACE);
		button.setForeground(active ? GOLD : MUTED);
		button.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(active ? GOLD : SURFACE),
			BorderFactory.createEmptyBorder(5, 12, 5, 10)));
		if (active)
		{
			boolean wallet = "PvM rebuild".equals(button.getActionCommand());
			walletControls.forEach(component -> component.setVisible(wallet));
			gpHint.setText(wallet ? "Funded gear unlocks when the GE purchase fills." : "No wallet. Earn each GE unlock first.");
		}
	}

	static JLabel label(String text, int size, Color color)
	{
		JLabel result = new JLabel(text);
		result.setFont(result.getFont().deriveFont(size >= 14 ? Font.BOLD : Font.PLAIN, (float) size));
		result.setForeground(color);
		return result;
	}

	private static JPanel panel(java.awt.LayoutManager layout)
	{
		JPanel panel = new JPanel(layout);
		panel.setOpaque(false);
		return panel;
	}

	private static JPanel row()
	{
		return panel(new FlowLayout(FlowLayout.LEFT, 5, 0));
	}

	private static JPanel section()
	{
		JPanel section = new JPanel(new BorderLayout(0, 12));
		section.setBackground(SURFACE);
		section.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
		return section;
	}

	private static JComponent space(int height)
	{
		JPanel gap = panel(null);
		gap.setPreferredSize(new Dimension(0, height));
		gap.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
		return gap;
	}

	private JPanel settings()
	{
		JPanel side = section();
		side.setPreferredSize(new Dimension(258, 0));
		JPanel stack = panel(null);
		stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
		JLabel coins = new JLabel();
		AsyncBufferedImage image = view.images.get(ItemID.COINS);
		if (image != null)
		{
			image.addTo(coins);
		}
		JPanel amount = panel(new BorderLayout(6, 0));
		amount.add(coins, BorderLayout.WEST);
		allowance.getAccessibleContext().setAccessibleName("Starting eligible GP");
		allowance.setFont(allowance.getFont().deriveFont(Font.BOLD, 16f));
		amount.add(allowance, BorderLayout.CENTER);
		JPanel presets = panel(new GridLayout(1, 3, 5, 0));
		for (String value : List.of("0", "100k", "1m"))
		{
			presets.add(Dashboard.button(value, () -> allowance.setText(value)));
		}
		Dashboard.watch(allowance, this::showGP);
		showGP();
		JLabel gpTitle = label("Starting eligible GP", 16, Color.WHITE);
		walletControls.addAll(List.of(gpTitle, amount, presets, expanded));
		for (JComponent part : List.of(gpTitle, amount, presets, expanded, gpHint,
			new JSeparator(), summary))
		{
			part.setAlignmentX(LEFT_ALIGNMENT);
			part.setMaximumSize(new Dimension(Integer.MAX_VALUE, part.getPreferredSize().height));
			stack.add(part);
			stack.add(space(6));
		}
		side.add(stack, BorderLayout.NORTH);
		JPanel strip = panel(new BorderLayout());
		selectedSprites.setPreferredSize(new Dimension(220, 36));
		strip.add(selectedSprites, BorderLayout.NORTH);
		side.add(strip, BorderLayout.CENTER);
		JButton selected = Dashboard.button("View selected items", () -> sources.setSelectedItem("Selected items"));
		side.add(selected, BorderLayout.SOUTH);
		return side;
	}

	private void showGP()
	{
		try
		{
			expanded.setText(String.format(Locale.US, "%,d GP", parseGP(allowance.getText())));
			expanded.setForeground(GOLD);
		}
		catch (NumberFormatException ex)
		{
			expanded.setText("Enter whole GP, e.g. 250k or 1m");
			expanded.setForeground(new Color(255, 165, 135));
		}
	}

	void updateImages(View next)
	{
		boolean changed = next.images != view.images;
		view = next;
		if (!changed)
		{
			return;
		}
		table.images(next.images);
		refreshSprites(selection.snapshot());
		if (reviewTable != null)
		{
			reviewTable.images(next.images);
		}
	}

	private Source source()
	{
		int index = sources.getSelectedIndex();
		return index < Source.values().length ? Source.values()[index] : null;
	}

	private void read()
	{
		Source target = source();
		String query = filter.getText().trim();
		if (target == null || (target == Source.STARTER && query.isEmpty()))
		{
			return;
		}
		view.reader.read(target, query, result ->
		{
			Map<Integer, String> preview = previews.get(target);
			if (target != Source.LOG && target != Source.STARTER)
			{
				preview.clear();
			}
			preview.putAll(result.getItems());
			messages.put(target, result.getItems().size() + " found. " + result.getMessage());
			if (target == Source.STARTER && source() == target && query.matches("[0-9]+") && !result.getItems().isEmpty())
			{
				filter.setText(result.getItems().keySet().iterator().next().toString());
			}
			refresh();
		});
	}

	private void refresh()
	{
		Source source = source();
		read.setVisible(source != null);
		read.setText(source == Source.STARTER ? "Find item" : "Scan");
		String term = filter.getText().trim().toLowerCase(Locale.ROOT);
		rows.visible.clear();
		if (source == null)
		{
			help.setText("Each item counts once. Uncheck anything you want to leave locked.");
			status.setText("Only these permissions will be granted.");
			rows.visible.addAll(selection.snapshot());
		}
		else
		{
			help.setText(source == Source.LOG ? "Open Collection Log and click Search in game, then Scan here. Coverage is partial."
				: source == Source.DIARY ? "Scan for the highest completed tier in each diary. Select the gear you want."
				: source == Source.BANK ? "Open your bank in game, then Scan. Placeholders are excluded."
				: source == Source.STARTER ? "Choose gear or use Find item to search by name or ID."
				: "Click Scan to preview your current " + source.label.toLowerCase(Locale.ROOT) + ".");
			status.setText(messages.getOrDefault(source, "Selections stay checked when you change sources."));
			previews.get(source).forEach((id, name) -> rows.visible.add(new Choice(id, name, source)));
		}
		rows.visible.removeIf(item -> !item.getName().toLowerCase(Locale.ROOT).contains(term)
			&& !String.valueOf(item.getId()).contains(term));
		rows.visible.sort(Comparator.comparing(Choice::getName, String.CASE_INSENSITIVE_ORDER));
		rows.fireTableDataChanged();
		total.setText(rows.visible.size() + " shown");
		List<Choice> selected = selection.snapshot();
		summary.updateCounts(selected);
		refreshSprites(selected);
	}

	private void refreshSprites(List<Choice> selected)
	{
		selectedSprites.removeAll();
		List<Integer> missing = new ArrayList<>();
		int limit = selected.size() > 5 ? 4 : 5;
		for (int i = 0; i < 5; i++)
		{
			JLabel slot = new JLabel("", JLabel.CENTER);
			if (i < selected.size() && i < limit)
			{
				Choice item = selected.get(i);
				slot.setOpaque(true);
				slot.setBackground(BASE);
				slot.setToolTipText(item.getName());
				slot.getAccessibleContext().setAccessibleName(item.getName());
				AsyncBufferedImage image = view.images.get(item.getId());
				if (image == null)
				{
					slot.setText("…");
					missing.add(item.getId());
				}
				else
				{
					image.addTo(slot);
				}
			}
			else if (i == limit)
			{
				slot.setForeground(GOLD);
				slot.setText("+" + (selected.size() - limit));
			}
			selectedSprites.add(slot);
		}
		table.request(missing);
		selectedSprites.revalidate();
		selectedSprites.repaint();
	}

	private void selectShown(boolean include)
	{
		for (Choice item : rows.visible)
		{
			selection.select(item, include);
		}
		refresh();
	}

	static long parseGP(String text)
	{
		String input = text.trim().toLowerCase(Locale.ROOT);
		if (input.matches("[0-9]+|[0-9]{1,3}(,[0-9]{3})+"))
		{
			return Long.parseLong(input.replace(",", ""));
		}
		if (!input.matches("[0-9]+([.][0-9]+)?[kmb]"))
		{
			throw new NumberFormatException();
		}
		int end = input.length() - 1;
		int places = 3 * ("kmb".indexOf(input.charAt(end)) + 1);
		try
		{
			return new BigDecimal(input.substring(0, end)).movePointRight(places).longValueExact();
		}
		catch (ArithmeticException ex)
		{
			throw new NumberFormatException();
		}
	}

	private void startRun()
	{
		String rule = rules.getSelection().getActionCommand();
		boolean wallet = "PvM rebuild".equals(rule);
		long gp;
		try
		{
			gp = wallet ? parseGP(allowance.getText()) : 0;
		}
		catch (NumberFormatException ex)
		{
			JOptionPane.showMessageDialog(this, "Enter zero or a positive whole GP amount, such as 1m or 1,000,000.");
			return;
		}
		List<Choice> selected = selection.snapshot();
		if (view.run == 0)
		{
			view.edit.accept(state -> state.startRun(rule, selected, gp));
			close();
			return;
		}
		Rows reviewRows = new Rows();
		reviewRows.visible.addAll(selected);
		reviewTable = new SetupTable(reviewRows, view, false);
		JScrollPane list = reviewTable.scroll();
		list.setPreferredSize(new Dimension(540, 34 + Math.min(8, selected.size()) * 44));
		Object[] content = {new ChangeCard(view, ItemID.COINS, "New run   ·   " + rule,
			(wallet ? String.format(Locale.US, "%,d GP   ·   ", gp) : "") + selected.size() + " starting unlocks"),
			selected.isEmpty() ? "" : list, "Archive run " + view.run + " and start fresh?"};
		if (JOptionPane.showOptionDialog(this, content, "Start run " + (view.runCount + 1) + "?",
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, new String[]{"Start run", "Back"}, "Back") == 0)
		{
			view.edit.accept(state -> state.startRun(rule, selected, gp));
			close();
		}
		reviewTable = null;
	}

	private void close()
	{
		var window = javax.swing.SwingUtilities.getWindowAncestor(this);
		if (window instanceof JDialog)
		{
			window.dispose();
		}
	}

	private final class Rows extends AbstractTableModel
	{
		final List<Choice> visible = new ArrayList<>();

		public int getRowCount() { return visible.size(); }
		public int getColumnCount() { return 4; }
		public String getColumnName(int column) { return List.of("Include", "Item", "ID", "Source").get(column); }
		public Class<?> getColumnClass(int column) { return column == 0 ? Boolean.class : column == 2 ? Object.class : String.class; }
		public boolean isCellEditable(int row, int column) { return column == 0; }

		public Object getValueAt(int row, int column)
		{
			Choice item = visible.get(row);
			switch (column)
			{
				case 0: return selection.contains(item.getId());
				case 1: return item.getName();
				case 2: return item.getId();
				default: return item.getSource().label;
			}
		}

		public void setValueAt(Object value, int row, int column)
		{
			selection.select(visible.get(row), Boolean.TRUE.equals(value));
			refresh();
		}
	}
}
