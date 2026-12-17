package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReclaimFeesTest
{
	private static final String BANK = "Payment has been taken from your bank: 12,345 x Coins";
	private static final String SUCCESS = "You successfully retrieved everything from your gravestone.";
	private final ReclaimFees fees = new ReclaimFees();
	private final Rebuild state = new Rebuild();
	private final LootSession loot = new LootSession();
	private final SessionProfit profit = loot.possessions.profit;

	@Before
	public void start()
	{
		state.start("PvM rebuild", List.of(), 100000);
	}

	@Test
	public void mixedPaymentPostsOnlyFullCostAndReplays() throws Exception
	{
		assertEquals(0, fees.message(BANK, 4, () -> true));
		assertEquals(0, fees.poll(4));
		long amount = fees.message("Death charges you <col=ff0000>50,000</col> x Coins. You have nothing left in Death's Coffer.", 4, () -> false);
		assertTrue(profit.reclaim(state, amount));
		assertEquals(0, fees.poll(5));
		assertEquals(50000, state.availableGp());
		assertEquals(50000, profit.snapshot().getReclaims());
		assertEquals(-50000, profit.snapshot().net());
		profit.postCosts(state, profit.snapshot());
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		assertEquals(50000, ProfileStore.decode(new StringReader(out.toString()), "test").availableGp());
	}

	@Test
	public void bankOnlyOfficeAndGravestonePaymentsNeedEvidence()
	{
		assertEquals(0, fees.message("Payment has been taken from your bank: 5,964 coins.", 1, () -> true));
		assertEquals(5964, fees.poll(2));
		assertEquals(0, fees.poll(3));
		fees.clicked(4);
		fees.message(BANK, 6, () -> false);
		assertEquals(12345, fees.poll(7));
		fees.message(BANK, 20, () -> false);
		assertEquals(0, fees.poll(21));
		fees.message(SUCCESS, 22, () -> false);
		assertEquals(12345, fees.poll(23));
		assertEquals(0, fees.poll(24));
	}

	@Test
	public void noChargeForFreeReclaimsUnrelatedPaymentsExpiredContextOrLogout()
	{
		fees.clicked(1);
		for (String line : List.of("Oh dear, you are dead!", SUCCESS, "Death charges you 0 x Coins.",
			"Death charges you 5,00 x Coins.", "Death charges you 99999999999999999 coins.",
			"Some of your payment has been taken from your bank.", "Payment has been taken from your coffer: 500 x Coins"))
		{
			assertEquals(0, fees.message(line, 2, () -> true));
		}
		fees.message(BANK, 10, () -> false);
		fees.message(SUCCESS, 16, () -> false);
		assertEquals(0, fees.poll(17));
		fees.message(BANK, 18, () -> true);
		fees.reset();
		assertEquals(0, fees.poll(19));
	}

	@Test
	public void cofferOnlyShortfallDoesNotChargeDropOnly()
	{
		long amount = fees.message("Death charges you 150,000 x Coins. You have 5,000 x Coins left in Death's Coffer.", 8, () -> false);
		assertTrue(profit.reclaim(state, amount));
		assertEquals(0, state.availableGp());
		assertEquals(50000, state.shortfall());
		state.start("Drop only", List.of(), 0);
		assertFalse(profit.reclaim(state, amount));
		assertEquals(0, state.balance);
	}

	@Test
	public void feesRemainSeparateFromAdjacentSupplies() throws Exception
	{
		state.chargeSupplies(100);
		profit.reclaim(state, 500);
		Rebuild.Event event = state.history.get(state.history.size() - 1);
		state.chargeSupplies(200);
		assertTrue(Dashboard.showTransaction(event, 2));
		assertFalse(Dashboard.showTransaction(event, 7));
		assertTrue(Dashboard.showTransaction(event, 8));
		SwingUtilities.invokeAndWait(() ->
		{
			WalletLedger ledger = new WalletLedger();
			ledger.showView(new View("Test", state, loot, Map.of(), Map.of(), a -> {}, q -> {},
				(source, query, cb) -> {}, ids -> {}), 0);
			List<JLabel> labels = DashboardTest.find(ledger, JLabel.class);
			assertEquals(1, labels.stream().filter(l -> "Death reclaim fee".equals(l.getText())).count());
			assertEquals(2, labels.stream().filter(l -> "Supplies".equals(l.getText())).count());
		});
	}
}
