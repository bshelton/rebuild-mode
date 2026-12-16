package com.rebuildmode;

import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static com.rebuildmode.DashboardTest.find;
import static com.rebuildmode.Rebuild.Kind.*;
import static net.runelite.api.GrandExchangeOfferState.*;
import static org.junit.Assert.*;

public class DashboardRefreshTest
{
	private final Rebuild state = new Rebuild();
	private final LootSession session = new LootSession();
	private final int id = ItemID.RUNE_FULL_HELM;

	private View view()
	{
		return new View("Player", state, session, Map.of(id, "Rune full helm"), Map.of(),
			action -> action.accept(state), q -> {}, (s, q, c) -> {}, ids -> {});
	}

	@Test
	public void snapshotsReuseUnchangedCollectionsAndPreserveEarlierViews()
	{
		state.start("PvM rebuild", List.of(), 0);
		state.observe(Rebuild.Event.action(LOOT, id, 2, "test", "Boss"));
		View first = view();
		assertSame(first.history, state.historySnapshot());
		state.confirmPickup("test", 2);
		View pickup = view();
		assertTrue(first.lots.isEmpty());
		assertEquals(1, first.pending.size());
		assertTrue(pickup.pending.isEmpty());
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 10, "", "Adjustment"));
		assertSame(pickup.lots, view().lots);
		assertSame(pickup.pending, view().pending);
		state.apply(Rebuild.Event.action(REMOVE_LOOT, id, 1, "test", "Used"));
		assertEquals(2, pickup.lots.get("test").getRemaining());
		assertEquals(1, view().lots.get("test").getRemaining());
		state.clearRun();
		assertTrue(view().lots.isEmpty());
	}

	@Test
	public void saveQueueCoalescesOnlyUnclaimedSnapshots()
	{
		ProfileStore.PendingSave queue = new ProfileStore.PendingSave();
		state.start("PvM rebuild", List.of(), 0);
		assertTrue(queue.offer(state.historySnapshot()));
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 100, "", "Income"));
		assertFalse(queue.offer(state.historySnapshot()));
		List<Rebuild.Event> claimed = queue.claim();
		assertEquals(2, claimed.size());
		state.clearRun();
		assertTrue(queue.offer(state.historySnapshot()));
		assertEquals(2, claimed.size());
		assertEquals(3, queue.claim().size());
	}

	@Test
	public void identicalPartialFillsKeepDistinctSelectionsAcrossBudgetChanges() throws Exception
	{
		state.start("PvM rebuild", List.of(), 100);
		state.exchange.observe(state, new Exchange.Snapshot(0, EMPTY, 0, 0, 0, 0, 0), 0, true);
		state.exchange.observe(state, new Exchange.Snapshot(0, BUYING, id, 2, 10, 1, 10), id, false);
		state.exchange.observe(state, new Exchange.Snapshot(0, BOUGHT, id, 2, 10, 2, 20), id, false);
		SwingUtilities.invokeAndWait(() ->
		{
			FinanceReview panel = new FinanceReview();
			panel.updateView(view());
			JComboBox<?> box = find(panel, JComboBox.class).get(0);
			assertNotEquals(box.getItemAt(0), box.getItemAt(1));
			box.setSelectedIndex(1);
			state.apply(Rebuild.Event.action(ADJUST_GP, 0, -5, "", "Expense"));
			panel.updateView(view());
			assertEquals(1, box.getSelectedIndex());
			panel.updateView(null);
			assertFalse(box.isVisible());
		});
	}

	@Test
	public void transfersStayOutOfIncomeAndSpendingAndDropOnlyHasNoWallet() throws Exception
	{
		state.start("PvM rebuild", List.of(), 1000);
		state.moveSavings("Boots", 500, false);
		state.moveSavings("Boots", 200, true);
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 50, "", "Fishing"));
		SwingUtilities.invokeAndWait(() ->
		{
			Dashboard dashboard = new Dashboard(null);
			dashboard.update(view(), "");
			JTabbedPane tabs = find(dashboard.content(), JTabbedPane.class).get(0);
			tabs.setSelectedIndex(2);
			JPanel finance = (JPanel) tabs.getComponentAt(2);
			JTextArea ledger = find(finance, JTextArea.class).get(0);
			JComboBox<?> selector = find(finance, JComboBox.class).stream()
				.filter(box -> "Ledger entries".equals(box.getAccessibleContext().getAccessibleName())).findFirst().get();
			assertEquals(750, view().balance);
			assertEquals(300, view().savedGp);
			selector.setSelectedItem("Income");
			assertTrue(ledger.getText().contains("Fishing"));
			assertFalse(ledger.getText().contains("Boots"));
			selector.setSelectedItem("Spending");
			assertEquals("No matching entries.", ledger.getText());
			selector.setSelectedItem("Savings");
			assertEquals(2, ledger.getText().lines().count());
			state.start("Drop only", List.of(), 0);
			dashboard.update(view(), "");
			assertFalse(tabs.isEnabledAt(2));
			assertEquals("Loot", tabs.getTitleAt(1));
			assertTrue(ledger.getText().isBlank());
		});
	}

	@Test
	public void historyPagesSearchAllRunsAndHiddenViewsCatchUp() throws Exception
	{
		state.start("PvM rebuild", List.of(), 0);
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 100, "", "Old credit"));
		state.start("Drop only", List.of(), 0);
		for (int i = 0; i < 110; i++)
		{
			state.observe(Rebuild.Event.action(LOOT, id, 1, "loot" + i, "Boss " + i));
		}
		SwingUtilities.invokeAndWait(() ->
		{
			Dashboard dashboard = new Dashboard(null);
			dashboard.update(view(), "");
			JPanel root = dashboard.content();
			JTabbedPane tabs = find(root, JTabbedPane.class).get(0);
			JTextArea history = find((JPanel) tabs.getComponentAt(4), JTextArea.class).get(0);
			assertTrue(history.getText().isEmpty());
			tabs.setSelectedIndex(4);
			assertEquals(100, history.getText().lines().count());
			find(root, JButton.class).stream().filter(b -> "Older".equals(b.getText())).findFirst().get().doClick(0);
			assertTrue(history.getText().contains("Old credit"));
			find((JPanel) tabs.getComponentAt(4), JTextField.class).get(0).setText("old credit");
			assertTrue(history.getText().startsWith("Run 1"));
			assertEquals(1, history.getText().lines().count());
			state.apply(Rebuild.Event.action(ADJUST_GP, 0, 77, "", "Fresh credit"));
			dashboard.update(view(), "");
			tabs.setSelectedIndex(2);
			String ledger = find((JPanel) tabs.getComponentAt(2), JTextArea.class).get(0).getText();
			assertTrue(ledger.contains("Fresh credit"));
			assertFalse(ledger.contains("Old credit"));
			dashboard.update(null, "Logged out");
			assertFalse(history.getText().contains("Old credit"));
		});
	}
}
