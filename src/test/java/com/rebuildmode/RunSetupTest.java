package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.JRadioButton;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static com.rebuildmode.StartingItems.Choice;
import static com.rebuildmode.StartingItems.Source;
import static org.junit.Assert.*;

public class RunSetupTest
{
	private final int helm = Gear.STARTING_CATALOG.get(0);
	private final int boots = Gear.STARTING_CATALOG.get(7);
	private final int extra = net.runelite.api.gameval.ItemID.MYSTIC_ROBE_BOTTOM;

	@Test
	public void shorthandExpandsExactlyWithoutRounding()
	{
		assertEquals(1000000L, RunSetup.parseGP("1m"));
		assertEquals(1000000L, RunSetup.parseGP(" 1M "));
		assertEquals(1500000L, RunSetup.parseGP("1.5m"));
		assertEquals(250000L, RunSetup.parseGP("250K"));
		assertEquals(2500000000L, RunSetup.parseGP("2.5b"));
		assertEquals(1L, RunSetup.parseGP("0.000001m"));
	}

	@Test
	public void switchingModeClarifiesGpAndKeepsDraft()
		throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			RunSetup setup = new RunSetup(DashboardTest.fixture());
			List<JRadioButton> modes = DashboardTest.find(setup, JRadioButton.class);
			assertEquals(2, modes.size());
			assertEquals("PvM rebuild", modes.get(0).getActionCommand());
			assertTrue(modes.get(0).isSelected());
			assertTrue(modes.get(0).getText().contains("GE buys"));
			JTextField gp = DashboardTest.find(setup, JTextField.class).get(0);
			gp.setText("1m");
			SetupTable table = DashboardTest.find(setup, SetupTable.class).get(0);
			table.setValueAt(true, 0, 0);
			modes.get(1).doClick(0);
			assertEquals("Drop only", modes.get(1).getActionCommand());
			assertTrue(modes.get(1).isSelected());
			assertFalse(modes.get(0).isSelected());
			assertTrue(DashboardTest.find(setup, JLabel.class).stream()
				.anyMatch(l -> "No wallet. Earn each GE unlock first.".equals(l.getText())));
			assertFalse(gp.getParent().isVisible());
			assertEquals("1m", gp.getText());
			assertEquals(true, table.getValueAt(0, 0));
			modes.get(0).doClick(0);
			assertTrue(gp.getParent().isVisible());
			assertTrue(DashboardTest.find(setup, JLabel.class).stream()
				.anyMatch(l -> "Funded gear unlocks when the GE purchase fills.".equals(l.getText())));
		});
	}

	@Test
	public void setupShowsAmountSourceCountAndItemIcon() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			View view = DashboardTest.fixture();
			RunSetup setup = new RunSetup(view);
			JTextField gp = DashboardTest.find(setup, JTextField.class).get(0);
			gp.setText("1m");
			assertTrue(DashboardTest.find(setup, JLabel.class).stream().anyMatch(l -> "1,000,000 GP".equals(l.getText())));
			SetupTable table = DashboardTest.find(setup, SetupTable.class).get(0);
			int row = 0;
			while (row < table.getRowCount() && !table.getValueAt(row, 2).equals(helm))
			{
				row++;
			}
			assertTrue(row < table.getRowCount());
			JLabel label = (JLabel) table.prepareRenderer(table.getCellRenderer(row, 1), row, 1);
			assertSame(view.images.get(helm), ((javax.swing.ImageIcon) label.getIcon()).getImage());
			table.setValueAt(true, row, 0);
			assertTrue(DashboardTest.find(setup, JLabel.class).stream().anyMatch(l -> "1 starting unlock".equals(l.getText())));
			JLabel preview = DashboardTest.find(setup, JLabel.class).stream()
				.filter(l -> "Rune full helm".equals(l.getToolTipText())).findFirst().get();
			assertSame(view.images.get(helm), ((javax.swing.ImageIcon) preview.getIcon()).getImage());
			table.setValueAt(false, row, 0);
			assertFalse(DashboardTest.find(setup, JLabel.class).stream().anyMatch(l -> "Rune full helm".equals(l.getToolTipText())));
		});
	}

	@Test
	public void spriteRequestsAreBoundedAndDeduplicated() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			List<Integer> requests = new java.util.ArrayList<>();
			View view = new View("Test", new Rebuild(), new LootSession(), Map.of(), Map.of(),
				action -> {}, query -> {}, (source, query, callback) -> {}, requests::addAll);
			RunSetup setup = new RunSetup(view);
			SetupTable table = DashboardTest.find(setup, SetupTable.class).get(0);
			table.setSize(520, 90);
			table.requestVisible();
			int first = requests.size();
			assertTrue(first > 0 && first < table.getRowCount());
			table.requestVisible();
			assertEquals(first, requests.size());
			int id = requests.get(0);
			net.runelite.client.util.AsyncBufferedImage image = new net.runelite.client.util.AsyncBufferedImage(
				null, 36, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			table.images(Map.of(id, image));
			JLabel cell = (JLabel) table.prepareRenderer(table.getCellRenderer(0, 1), 0, 1);
			assertSame(image, ((javax.swing.ImageIcon) cell.getIcon()).getImage());
			cell = (JLabel) table.prepareRenderer(table.getCellRenderer(1, 1), 1, 1);
			assertNull(cell.getIcon());
		});
	}

	@Test
	public void allowanceAllowsZeroAndGroupedAmounts()
	{
		assertEquals(0L, RunSetup.parseGP("0"));
		assertEquals(5000000000L, RunSetup.parseGP("5,000,000,000"));
		for (String bad : List.of("", "-1", "50.5", "1,2", "-1m", "1mm", "0.0000001m", "9223372036854775807b", "9223372036854775808"))
		{
			try
			{
				RunSetup.parseGP(bad);
				fail(bad);
			}
			catch (NumberFormatException expected)
			{
				// Invalid amounts cannot reach the journal.
			}
		}
	}

	@Test
	public void excludesPlaceholdersEmptySlotsAndUnobtainedEntries()
	{
		assertFalse(StartingItems.eligible(helm, 1, 42, 0));
		assertFalse(StartingItems.eligible(helm, 0, -1, 0));
		assertFalse(StartingItems.eligible(-1, 1, -1, 0));
		assertFalse(StartingItems.eligible(helm, 1, -1, 128));
		assertTrue(StartingItems.eligible(helm, 1, -1, 0));
	}

	@Test
	public void onlyConfirmedSubsetPersistsWithSources() throws Exception
	{
		StartingItems draft = new StartingItems();
		draft.select(new Choice(helm, "Helm", Source.BANK), true);
		draft.select(new Choice(helm, "Helm", Source.EQUIPMENT), true);
		draft.select(new Choice(extra, "Robes", Source.LOG), true);
		Choice excluded = new Choice(boots, "Boots", Source.INVENTORY);
		draft.select(excluded, true);
		draft.select(excluded, false);
		assertEquals(2, draft.snapshot().size());
		Rebuild state = new Rebuild();
		state.startRun("PvM rebuild", draft.snapshot(), 1234);
		draft.select(excluded, true);
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "player", state.history);
		Rebuild loaded = ProfileStore.decode(new StringReader(out.toString()), "player");
		assertTrue(loaded.unlocked(helm));
		assertFalse(loaded.unlocked(boots));
		assertTrue(loaded.catalog.contains(extra));
		assertEquals(Rebuild.Kind.BANK_IMPORT, loaded.permissions.get(helm).kind);
		assertEquals(Rebuild.Kind.COLLECTION_LOG_IMPORT, loaded.permissions.get(extra).kind);
		assertEquals(1234L, loaded.balance);
		loaded.startRun("Drop only", List.of(), 0);
		assertFalse(loaded.unlocked(helm));
		assertFalse(loaded.unlocked(extra));
		assertEquals(0, loaded.balance);
	}

	@Test
	public void invalidDraftCannotArchiveCurrentRun()
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(helm), 20);
		Choice item = new Choice(extra, "Robes", Source.LOG);
		try
		{
			state.startRun("PvM rebuild", List.of(item, item), 0);
			fail("duplicate selection accepted");
		}
		catch (IllegalArgumentException expected)
		{
			assertEquals(1, state.run);
			assertEquals(20, state.balance);
			assertTrue(state.unlocked(helm));
		}
	}

	@Test
	public void startingListUsesOnlyGearFromPreviousCatalog() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Rebuild state = new Rebuild();
			int coins = net.runelite.api.gameval.ItemID.COINS;
			state.catalog.add(coins);
			state.catalog.add(extra);
			View view = new View("Test", state, new LootSession(), Map.of(coins, "Coins", extra, "Robes"), Map.of(),
				action -> fail("preview wrote to profile"), query -> {}, (source, query, receive) ->
				{
					assertEquals(Source.STARTER, source);
					assertEquals("", query);
					receive.accept(new StartingItems.Result(Map.of(extra, "Robes"), ""));
				}, ids -> {});
			JTable table = DashboardTest.find(new RunSetup(view), JTable.class).get(0);
			assertEquals(Gear.STARTING_CATALOG.size() + 1, table.getRowCount());
			assertEquals(extra, table.getValueAt(table.getRowCount() - 1, 2));
			for (int row = 0; row < table.getRowCount(); row++)
			{
				assertNotEquals(coins, table.getValueAt(row, 2));
			}
			assertTrue(state.catalog.contains(coins));
		});
	}

	@Test
	public void previewIsOptInAndRetainsSelectionsAcrossSources() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Rebuild state = new Rebuild();
			View view = new View("Test", state, new LootSession(), Map.of(), Map.of(),
				action -> fail("preview wrote to profile"), query -> {},
				(source, query, receive) -> receive.accept(new StartingItems.Result(
					source == Source.BANK ? Map.of(helm, "Helm", boots, "Boots") : Map.of(helm, "Helm"), "Partial")),
				ids -> {});
			RunSetup panel = new RunSetup(view);
			JComboBox sources = DashboardTest.find(panel, JComboBox.class).get(0);
			JTable table = DashboardTest.find(panel, JTable.class).get(0);
			sources.setSelectedItem("Bank");
			JButton scan = DashboardTest.find(panel, JButton.class).stream()
				.filter(b -> b.getText().equals("Scan")).findFirst().get();
			scan.doClick(0);
			assertEquals(2, table.getRowCount());
			assertEquals(false, table.getValueAt(0, 0));
			table.setValueAt(true, 1, 0);
			sources.setSelectedItem("Collection log");
			scan.doClick(0);
			assertEquals(true, table.getValueAt(0, 0));
			sources.setSelectedItem("Selected items");
			assertEquals(1, table.getRowCount());
			table.setValueAt(false, 0, 0);
			assertEquals(0, table.getRowCount());
			assertTrue(state.history.isEmpty());
		});
	}
}
