package com.rebuildmode;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static com.rebuildmode.SessionProfit.Cost.*;
import static net.runelite.api.gameval.ItemID.*;
import static net.runelite.api.GrandExchangeOfferState.*;
import static org.junit.Assert.*;

public class SessionProfitTest
{
	private final SessionProfit profit = new SessionProfit();
	private final AtomicInteger priced = new AtomicInteger();

	private void observe(int tick, Map<Integer, Long> held, int ammo, boolean fighting, boolean transfer)
	{
		profit.observe(held, ammo, Set.of(DEATHRUNE), tick, fighting, transfer, id ->
		{
			priced.incrementAndGet();
			return id == DEATHRUNE ? 150 : 75;
		});
	}

	@Test
	public void matchingPickupsLessSuppliesFundGearWithoutSale()
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(), 500);
		LootSession session = new LootSession();
		Possessions held = session.possessions;
		held.update(Possessions.Location.INVENTORY, Map.of(), Map.of(), 1, false, state);
		session.receive(state, 2, 1002, "Dragon", List.of(new LootSession.Stack(DRAGON_BONES, DRAGON_BONES, 200, 10000, false)));
		assertEquals("2,000,000", session.estimate());
		assertEquals(0, held.profit.snapshot().net());
		held.take(DRAGON_BONES, 2, true);
		Map<Integer, Long> gain = Map.of(DRAGON_BONES, 100L);
		held.update(Possessions.Location.INVENTORY, gain, gain, 3, false, state);
		assertEquals(1000000, held.profit.snapshot().net());
		SessionProfit.Snapshot before = held.profit.snapshot();
		held.profit.observe(Map.of(SHARK, 1L), 0, Set.of(), 4, false, false, id -> 0);
		held.profit.click(SHARK, FOOD, 150000, 4);
		held.profit.observe(Map.of(), 0, Set.of(), 5, false, false, id -> 0);
		assertEquals(850000, held.profit.snapshot().net());
		assertTrue(held.profit.postCosts(state, before));
		held.profit.postCosts(state, before);
		assertEquals(850500, state.availableGp());
		state.moveSavings("Gear", 200, false);
		assertEquals(850000, held.profit.snapshot().net());
		state.exchange.observe(state, new Exchange.Snapshot(0, EMPTY, 0, 0, 0, 0, 0), 0, true);
		state.exchange.observe(state, new Exchange.Snapshot(0, SELLING, DRAGON_BONES, 100, 10000, 0, 0), DRAGON_BONES, false);
		state.exchange.observe(state, new Exchange.Snapshot(0, SOLD, DRAGON_BONES, 100, 10000, 100, 1000000), DRAGON_BONES, false);
		assertEquals(850300, state.availableGp());
		state.exchange.observe(state, new Exchange.Snapshot(0, EMPTY, 0, 0, 0, 0, 0), 0, false);
		assertEquals(850300, state.availableGp());
		assertTrue(state.exchange.reserve(state, 0, RUNE_FULL_HELM, RUNE_FULL_HELM, 1, 500000));
		state.exchange.observe(state, new Exchange.Snapshot(0, BOUGHT, RUNE_FULL_HELM, 1, 500000, 1, 500000),
			RUNE_FULL_HELM, false);
		assertEquals(350300, state.availableGp());
		assertTrue(state.unlocked(RUNE_FULL_HELM));
		assertEquals(200, state.savedGp);
		assertEquals(850000, held.profit.snapshot().net());
		assertEquals(0, new LootSession().possessions.profit.snapshot().net());
	}

	@Test
	public void oneDoseAndOneFoodChargedOnceEvenWithRepeatedClicks()
	{
		observe(1, Map.of(SHARK, 2L, _4DOSEPRAYERRESTORE, 1L), 0, false, false);
		profit.click(SHARK, FOOD, 500, 1);
		profit.click(SHARK, FOOD, 500, 1);
		profit.click(_4DOSEPRAYERRESTORE, DRINK, SupplyTracker.perDose(10001, 4), 1);
		observe(2, Map.of(SHARK, 1L, _3DOSEPRAYERRESTORE, 1L), 0, false, false);
		assertEquals(2500, profit.snapshot().getDrink());
		assertEquals(500, profit.snapshot().getFood());
		observe(3, Map.of(), 0, false, false);
		assertEquals(-3000, profit.snapshot().net());
		assertEquals(0, priced.get());
	}

	@Test
	public void movingItemsDoesNotCountAsSpending()
	{
		Map<Integer, Long> items = Map.of(SHARK, 1L, RUNE_ARROW, 20L, DEATHRUNE, 30L);
		observe(1, items, RUNE_ARROW, true, false);
		profit.click(SHARK, FOOD, 500, 1);
		observe(2, items, 0, true, false);
		observe(3, items, RUNE_ARROW, true, false);
		observe(4, Map.of(), 0, true, true);
		observe(5, items, RUNE_ARROW, true, true);
		observe(6, Map.of(), 0, true, false);
		assertEquals(0, profit.snapshot().costs());
		assertEquals(0, priced.get());
	}

	@Test
	public void expiredClicksAndNonCombatLossesIgnored()
	{
		observe(1, Map.of(SHARK, 1L, DEATHRUNE, 3L, RUNE_ARROW, 1L), RUNE_ARROW, false, false);
		profit.click(SHARK, FOOD, 500, 1);
		observe(10, Map.of(), 0, false, false);
		assertEquals(0, profit.snapshot().costs());
	}

	@Test
	public void combatLossesOnlyPriceChangedStacks()
	{
		observe(1, Map.of(RUNE_ARROW, 1L, DEATHRUNE, 100L), RUNE_ARROW, true, false);
		observe(2, Map.of(DEATHRUNE, 98L), 0, true, false);
		SessionProfit.Snapshot totals = profit.snapshot();
		observe(3, Map.of(DEATHRUNE, 98L), 0, true, false);
		assertSame(totals, profit.snapshot());
		assertEquals(2, priced.get());
		assertEquals(300, totals.getRunes());
		assertEquals(75, totals.getAmmo());
		assertTrue(SupplyTracker.pouchChanged(VarbitID.RUNE_POUCH_TYPE_1));
		assertTrue(SupplyTracker.pouchChanged(VarbitID.RUNE_POUCH_QUANTITY_6));
		assertFalse(SupplyTracker.pouchChanged(VarbitID.GE_SELECTEDSLOT));
	}

	@Test
	public void missingPricesAndOverflowAreExplicit()
	{
		profit.pickup(1, 100);
		profit.pickup(Long.MAX_VALUE, 2);
		observe(1, Map.of(SHARK, 1L), 0, false, false);
		profit.click(SHARK, FOOD, 0, 1);
		observe(2, Map.of(), 0, false, false);
		assertTrue(profit.snapshot().isMissingLoot());
		assertTrue(profit.snapshot().isMissingCost());
		assertEquals(100, profit.snapshot().net());
	}

	@Test
	public void financeTabRefreshesWithoutNewJournalEntries() throws Exception
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(), 500);
		LootSession session = new LootSession();
		SwingUtilities.invokeAndWait(() ->
		{
			Dashboard dashboard = new Dashboard(null);
			dashboard.update(view(state, session), "");
			JTabbedPane tabs = DashboardTest.find(dashboard.content(), JTabbedPane.class).get(0);
			tabs.setSelectedIndex(2);
			ProfitPanel panel = DashboardTest.find(dashboard.content(), ProfitPanel.class).get(0);
			session.possessions.profit.pickup(450, 2);
			dashboard.update(view(state, session), "");
			assertEquals(2, DashboardTest.find(panel, JLabel.class).stream().filter(l -> "900 GP".equals(l.getText())).count());
			state.start("Drop only", List.of(), 0);
			dashboard.update(view(state, new LootSession()), "");
			assertFalse(tabs.isEnabledAt(2));
			assertFalse(DashboardTest.find(panel, JLabel.class).stream().anyMatch(l -> "900 GP".equals(l.getText())));
		});
	}

	private View view(Rebuild state, LootSession session)
	{
		return new View("Player", state, session, Map.of(), Map.of(), action -> {}, q -> {}, (s, q, c) -> {}, ids -> {});
	}
}
