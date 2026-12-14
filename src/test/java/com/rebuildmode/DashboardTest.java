package com.rebuildmode;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.Test;
import static org.junit.Assert.*;

public class DashboardTest
{
	static <T> List<T> find(Container root, Class<T> type)
	{
		List<T> found = new ArrayList<>();
		for (Component child : root.getComponents())
		{
			if (type.isInstance(child))
			{
				found.add(type.cast(child));
			}
			else if (child instanceof Container)
			{
				found.addAll(find((Container) child, type));
			}
		}
		return found;
	}

	static View fixture()
	{
		Rebuild state = new Rebuild();
		int id = Gear.STARTING_CATALOG.get(0);
		state.start("PvM rebuild", List.of(id), 0);
		Map<Integer, AsyncBufferedImage> sprites = new HashMap<>();
		sprites.put(id, new AsyncBufferedImage(null, 36, 32, BufferedImage.TYPE_INT_ARGB));
		return new View("Test player", state, new LootSession(), Map.of(id, "Rune full helm"),
			sprites, action -> action.accept(state), query -> {}, (source, query, callback) -> {}, ids -> {});
	}

	@Test
	public void searchResultsUseMatchingIconsAndClearMissingOnes() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			View view = fixture();
			int id = Gear.STARTING_CATALOG.get(0);
			int other = Gear.STARTING_CATALOG.get(1);
			javax.swing.JList<Integer> list = Dashboard.itemResults(Map.of(id, view.name(id), other, "Other"), view.images);
			JLabel row = (JLabel) list.getCellRenderer().getListCellRendererComponent(list, id, 0, true, false);
			assertSame(view.images.get(id), ((javax.swing.ImageIcon) row.getIcon()).getImage());
			row = (JLabel) list.getCellRenderer().getListCellRendererComponent(list, other, 1, false, false);
			assertNull(row.getIcon());
		});
	}

	@Test
	public void archivedRunLeavesOnlyHistoryAndStartAvailable() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Rebuild state = new Rebuild();
			state.start("PvM rebuild", List.of(), 300);
			state.clearRun();
			Dashboard dashboard = new Dashboard(null);
			dashboard.update(new View("Test", state, new LootSession(), Map.of(), Map.of(),
				action -> {}, query -> {}, (source, query, callback) -> {}, ids -> {}), "");
			JPanel root = dashboard.content();
			javax.swing.JTabbedPane tabs = find(root, javax.swing.JTabbedPane.class).get(0);
			assertEquals("History", tabs.getTitleAt(tabs.getSelectedIndex()));
			assertFalse(tabs.isEnabledAt(0));
			assertTrue(find(root, JButton.class).stream().anyMatch(b -> "Start run".equals(b.getText()) && b.isVisible()));
			assertFalse(find(root, JButton.class).stream().anyMatch(b -> "Clear run".equals(b.getText()) && b.isVisible()));
			assertTrue(find(root, javax.swing.JTextArea.class).stream().anyMatch(t -> t.getText().contains("Run 1") && t.getText().contains("CLEAR")));
		});
	}

	@Test
	public void searchSpritesMissingImageAndLogout() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Dashboard dashboard = new Dashboard(null);
			JPanel root = dashboard.content();
			dashboard.update(fixture(), "");
			assertEquals(1, find(root, JLabel.class).stream().filter(l -> l.getIcon() != null).count());
			assertTrue(find(root, JLabel.class).stream().anyMatch(l -> "Image unavailable".equals(l.getText())));
			find(root, JTextField.class).get(0).setText("HELM");
			assertTrue(find(root, JButton.class).stream().anyMatch(b -> "Re-lock".equals(b.getText())));
			assertFalse(find(root, JButton.class).stream().anyMatch(b -> "Unlock manually".equals(b.getText())));
			dashboard.update(null, "Logged out");
			assertFalse(find(root, JLabel.class).stream().anyMatch(l -> l.getIcon() != null));
		});
	}
}
