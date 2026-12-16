package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static com.rebuildmode.Rebuild.Kind.*;
import static net.runelite.api.GrandExchangeOfferState.*;
import static org.junit.Assert.*;

public class ExchangeTest
{
	private static final int ITEM = ItemID.ADAMANT_FULL_HELM;
	private Rebuild state = new Rebuild();

	private void start(long gp)
	{
		state.start("PvM rebuild", List.of(), gp);
		update(0, EMPTY, 0, 0, true);
	}

	private void update(int slot, GrandExchangeOfferState status, int filled, long amount, boolean baseline)
	{
		int id = status == EMPTY ? 0 : ITEM;
		state.exchange.observe(state, new Exchange.Snapshot(slot, status, id, 10, 2000, filled, amount), id, baseline);
	}

	private Exchange.Fill first()
	{
		return state.exchange.pending.values().iterator().next();
	}

	private void review(Rebuild.Kind kind, long amount)
	{
		state.apply(Rebuild.Event.action(kind, ITEM, amount, first().getReference(), "review"));
	}

	private void reload() throws Exception
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		state = ProfileStore.decode(new StringReader(out.toString()), "test");
	}

	private void pickup(int id, long count, String ref)
	{
		state.observe(Rebuild.Event.action(LOOT, id, count, ref, "NPC"));
		state.confirmPickup(ref, count);
	}

	private void rejects(Runnable operation)
	{
		int size = state.history.size();
		long gp = state.balance;
		try
		{
			operation.run();
			fail("Invalid review accepted");
		}
		catch (IllegalArgumentException | ArithmeticException expected)
		{
			assertEquals(size, state.history.size());
			assertEquals(gp, state.balance);
		}
	}

	@Test
	public void creditsObservedCoinsOnceWhenSaleClears() throws Exception
	{
		start(100);
		pickup(ITEM, 10, "drop");
		update(0, SELLING, 0, 0, false);
		update(0, SELLING, 10, 20339, false);
		state.exchange.payout(0, 19933);
		update(0, SOLD, 10, 20339, false);
		assertEquals(100, state.balance);
		update(0, EMPTY, 0, 0, false);
		assertEquals(20033, state.balance);
		assertEquals(0, state.lots.get("drop").getRemaining());
		assertTrue(state.exchange.pending.isEmpty());
		update(0, EMPTY, 0, 0, false);
		reload();
		assertEquals(20033, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void unverifiedOrMixedSalesNeverEnterWallet()
	{
		start(0);
		pickup(ITEM, 10, "drop");
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(1, 19600);
		state.exchange.payout(0, 20001);
		update(0, EMPTY, 0, 0, false);
		assertEquals(0, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
		state.start("PvM rebuild", List.of(), 0);
		update(0, EMPTY, 0, 0, true);
		pickup(ITEM, 9, "short");
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(0, 19600);
		update(0, EMPTY, 0, 0, false);
		assertEquals(0, state.balance);
		assertEquals(9, state.lots.get("short").getRemaining());
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void conflictingAmountsIgnoredButVerifiedSplitFillsSettle() throws Exception
	{
		start(0);
		pickup(ITEM, 20, "drop");
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(0, 19500);
		state.exchange.payout(0, 19600);
		update(0, EMPTY, 0, 0, false);
		update(0, SELLING, 5, 10000, false);
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(0, 19600);
		update(0, EMPTY, 0, 0, false);
		assertEquals(19600, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
		assertEquals(10, state.lots.get("drop").getRemaining());
		reload();
		assertEquals(19600, state.balance);
		assertEquals(10, state.lots.get("drop").getRemaining());
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void replayCannotAutoCreditAnOldSaleOrReuseSlotEvidence() throws Exception
	{
		start(0);
		pickup(ITEM, 20, "drop");
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(0, 19600);
		reload();
		update(0, EMPTY, 0, 0, true);
		update(0, SOLD, 10, 20000, false);
		update(0, EMPTY, 0, 0, false);
		assertEquals(0, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void splitSaleCannotUseLaterLootOrDoubleCredit()
	{
		start(0);
		pickup(ITEM, 5, "first");
		update(0, SELLING, 5, 10000, false);
		long later = state.history.get(state.history.size() - 1).time + 10000;
		state.observe(new Rebuild.Event(later, LOOT, ITEM, ITEM, 5, "late", "NPC"));
		state.confirmPickup("late", 5);
		update(0, SOLD, 10, 20000, false);
		state.exchange.payout(0, 19600);
		update(0, EMPTY, 0, 0, false);
		assertEquals(0, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void unevenSplitRoundsOnceAndCancelledOfferDoesNotCarryAcrossSlots() throws Exception
	{
		start(0);
		pickup(ITEM, 20, "batch");
		update(0, SELLING, 2, 4001, false);
		update(0, CANCELLED_SELL, 2, 4001, false);
		state.exchange.payout(0, 3900);
		update(0, EMPTY, 0, 0, false);
		update(0, SELLING, 3, 6001, false);
		update(0, SELLING, 9, 18007, false);
		update(0, SOLD, 10, 20011, false);
		state.exchange.payout(0, 19611);
		update(0, EMPTY, 0, 0, false);
		update(0, EMPTY, 0, 0, false);
		reload();
		assertEquals(19611, state.balance);
		assertEquals(10, state.lots.get("batch").getRemaining());
		assertTrue(state.exchange.pending.isEmpty());
	}

	// Feed historical snapshots directly, as ProfileStore does when replaying
	// journals from versions that allowed manual settlement.
	private void legacy(int slot, GrandExchangeOfferState status, int filled, long amount, boolean baseline)
	{
		int id = status == EMPTY ? 0 : ITEM;
		Exchange.Snapshot offer = new Exchange.Snapshot(slot, status, id, 10, 2000, filled, amount);
		state.apply(new Rebuild.Event(System.currentTimeMillis(), baseline ? GE_BASELINE : GE_UPDATE,
			id, id, amount, offer.key(), "legacy"));
	}

	@Test
	public void partialSaleCancellationAndReuse() throws Exception
	{
		start(0);
		pickup(ITEM, 3, "a");
		pickup(ITEM, 7, "b");
		legacy(0, SELLING, 4, 8000, false);
		legacy(0, SELLING, 4, 8000, false);
		legacy(0, CANCELLED_SELL, 6, 12000, false);
		assertEquals(2, state.exchange.pending.size());
		assertEquals(0, state.balance);
		rejects(() -> review(GE_SELL, 8001));
		review(GE_SELL, 7800);
		assertEquals(0, state.lots.get("a").getRemaining());
		assertEquals(6, state.lots.get("b").getRemaining());
		assertEquals(2, first().getQuantity());
		assertEquals(4000, first().getAmount());
		legacy(0, CANCELLED_SELL, 6, 12000, true);
		review(GE_SELL, 3900);
		reload();
		assertEquals(11700, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
		legacy(0, EMPTY, 0, 0, false);
		legacy(0, SOLD, 10, 20000, false);
		rejects(() -> review(GE_SELL, 19000));
		assertEquals(4, state.lots.get("b").getRemaining());
	}

	@Test
	public void simultaneousBuysCannotReuseFundsOrLaterIncome() throws Exception
	{
		start(20000);
		legacy(1, EMPTY, 0, 0, true);
		legacy(0, BOUGHT, 10, 18000, false);
		legacy(1, BOUGHT, 10, 18000, false);
		assertFalse(state.unlocked(ITEM));
		rejects(() -> review(GE_BUY, 100));
		review(GE_BUY, 18000);
		assertTrue(state.unlocked(ITEM));
		assertEquals(2000, state.balance);
		Rebuild.Event replay = state.history.get(state.history.size() - 1);
		rejects(() -> state.apply(replay));
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 20000, "", "Later earnings"));
		rejects(() -> review(GE_BUY, 18000));
		reload();
		assertEquals(22000, state.balance);
	}

	@Test
	public void legacyOfflineFillsCannotSettle() throws Exception
	{
		start(20000);
		legacy(0, BUYING, 3, 300, true);
		legacy(0, BUYING, 4, 400, false);
		assertTrue(first().isAmbiguous());
		rejects(() -> review(GE_BUY, 300));
		review(GE_IGNORE, 0);
		rejects(() -> review(GE_BUY, 100));
		reload();
		legacy(0, BOUGHT, 10, 1000, true);
		assertEquals(1, state.exchange.pending.size());
		assertFalse(state.unlocked(ITEM));
	}

	@Test
	public void dropOnlyAndInsufficientFundsStayLocked()
	{
		start(8000);
		legacy(0, BOUGHT, 10, 20000, false);
		rejects(() -> review(GE_BUY, 20000));
		state.start("Drop only", List.of(), 30000);
		assertTrue(state.exchange.pending.isEmpty());
		legacy(0, EMPTY, 0, 0, true);
		legacy(0, BOUGHT, 10, 20000, false);
		rejects(() -> review(GE_BUY, 20000));
		assertFalse(state.unlocked(ITEM));
	}

	@Test
	public void coinCreditRequiresConfirmedLotAndCannotRepeat() throws Exception
	{
		start(0);
		pickup(ItemID.COINS, 400, "coins");
		Rebuild.Event credit = Rebuild.Event.action(CREDIT_COINS, ItemID.COINS, 400, "coins", "NPC");
		assertEquals(0, state.balance);
		state.apply(credit);
		reload();
		rejects(() -> state.apply(credit));
		assertEquals(400, state.balance);
		assertEquals(0, state.lots.get("coins").getRemaining());
	}

	@Test
	public void bondAndDiscontinuousOfferCannotSettle()
	{
		start(20000);
		int bond = ItemID.OSRS_BOND;
		state.apply(new Rebuild.Event(100, GE_UPDATE, bond, bond, 100, new Exchange.Snapshot(0, BOUGHT, bond, 1, 100, 1, 100).key(), "legacy"));
		assertTrue(first().getExclusion().contains("Bonds"));
		rejects(() -> state.apply(Rebuild.Event.action(GE_BUY, bond, 100, first().getReference(), "test")));
		state.apply(Rebuild.Event.action(GE_IGNORE, bond, 0, first().getReference(), "excluded"));
		legacy(0, BOUGHT, 10, 1000, false);
		assertTrue(first().getExclusion().contains("empty slot"));
		rejects(() -> review(GE_BUY, 1000));
	}

	@Test
	public void latePickupCannotFundPreexistingSale()
	{
		start(0);
		legacy(0, SOLD, 10, 20000, false);
		state.observe(new Rebuild.Event(first().getObservedAt() + 1, LOOT, ITEM, ITEM, 10, "late", "NPC"));
		state.confirmPickup("late", 10);
		rejects(() -> review(GE_SELL, 19000));
		assertEquals(10, state.lots.get("late").getRemaining());
	}

	@Test
	public void priorPurchaseCannotOverrideManualRelock()
	{
		start(20000);
		legacy(0, BOUGHT, 10, 18000, false);
		ItemAction.UNLOCK.apply(state, ITEM, "Helm", "");
		ItemAction.LOCK.apply(state, ITEM, "Helm", "");
		rejects(() -> review(GE_BUY, 18000));
		assertFalse(state.unlocked(ITEM));
	}
}
