package com.rebuildmode;

import java.util.List;
import javax.swing.JButton;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.BeforeClass;
import org.junit.Test;
import static com.rebuildmode.DashboardTest.find;
import static net.runelite.api.gameval.ItemID.*;
import static org.junit.Assert.*;

public class DropSourcesTest
{
	private static DropSources data;

	@BeforeClass
	public static void readResource() throws Exception
	{
		data = DropSources.load();
	}

	@Test
	public void everyBundledItemDecodesAndHasValidOdds()
	{
		for (DropSources.Item item : data.items.values())
		{
			assertTrue(item.id > 0);
			assertFalse(item.name.isBlank());
			List<DropSources.Source> sources = item.sources();
			assertFalse(sources.isEmpty());
			double previous = 1;
			for (DropSources.Source source : sources)
			{
				assertFalse(source.getMonster().isBlank());
				assertTrue(source.getRolls() > 0);
				String[] fraction = source.getRate().split("/");
				double rate = Double.parseDouble(fraction[0]) / (fraction.length == 1 ? 1 : Double.parseDouble(fraction[1]));
				assertTrue(rate > 0 && rate <= previous);
				previous = rate;
			}
		}
	}

	@Test
	public void ratesArePerRollAndPreserveVariants()
	{
		assertTrue(data.items.size() > 1500);
		assertTrue(data.attribution.contains("CC BY-NC-SA"));
		DropSources.Item chest = data.search("BANDOS CHESTPLATE").get(0);
		assertEquals(BANDOS_CHESTPLATE, chest.id);
		assertEquals(4, chest.sources().size());
		assertEquals("General Graardor", chest.sources().get(0).getMonster());
		assertEquals("1/381", chest.sources().get(0).getRate());
		assertEquals("1/16256", chest.sources().get(1).getRate());
		assertEquals(2, data.items.get(BLOWPIPE_FANG).sources().get(0).getRolls());
		assertEquals("1/1024", data.items.get(BLOWPIPE_FANG).sources().get(0).getRate());
		DropSources.Item jaw = data.search(String.valueOf(BASILISK_JAW)).get(0);
		assertTrue(jaw.sources().contains(new DropSources.Source("Basilisk Knight", "On task", "1/1000", 1)));
		assertTrue(jaw.sources().contains(new DropSources.Source("Basilisk Knight", "Off task", "1/5000", 1)));
	}

	@Test
	public void searchAndMissingItemsClearOldRates() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			DropSourcesPanel panel = new DropSourcesPanel();
			panel.select(BANDOS_CHESTPLATE, "Bandos chestplate");
			panel.populate(data);
			JTable table = find(panel, JTable.class).get(0);
			assertEquals("General Graardor", table.getValueAt(0, 0));
			JTextField search = find(panel, JTextField.class).get(0);
			search.setText("Tanzanite fang");
			assertEquals("Zulrah", table.getValueAt(0, 0));
			assertEquals("2 rolls", table.getValueAt(0, 2));
			search.setText("No such item");
			assertEquals(0, table.getRowCount());
			panel.release();
			assertEquals(0, find(panel, javax.swing.JList.class).get(0).getModel().getSize());
			panel.populate(data);
			panel.select(-1, "Missing");
			assertEquals(0, table.getRowCount());
		});
	}

	@Test
	public void closingDuringLoadLeavesNoRows() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			DropSourcesPanel panel = new DropSourcesPanel();
			panel.load();
			panel.release();
			assertEquals(0, find(panel, JTable.class).get(0).getRowCount());
			assertEquals(0, find(panel, javax.swing.JList.class).get(0).getModel().getSize());
		});
	}

	@Test
	public void equipmentShortcutOpensMatchingTab() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Dashboard dashboard = new Dashboard(null);
			dashboard.update(DashboardTest.fixture(), "");
			DropSourcesPanel panel = find(dashboard.content(), DropSourcesPanel.class).get(0);
			panel.populate(data);
			JTabbedPane tabs = find(dashboard.content(), JTabbedPane.class).get(0);
			find(tabs, JButton.class).stream().filter(b -> "Drop sources".equals(b.getText())).findFirst().get().doClick(0);
			assertSame(panel, tabs.getSelectedComponent());
			assertEquals(data.items.get(RUNE_FULL_HELM).sources().size(), find(panel, JTable.class).get(0).getRowCount());
		});
	}
}
