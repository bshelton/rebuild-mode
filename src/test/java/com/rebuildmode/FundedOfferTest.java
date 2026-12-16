package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import org.junit.Before;
import org.junit.Test;
import static net.runelite.api.GrandExchangeOfferState.*;
import static org.junit.Assert.*;

public class FundedOfferTest
{
	private static final int ITEM = ItemID.ADAMANT_FULL_HELM;
	private static final int OTHER = ItemID.RUNE_PLATEBODY;
	private Rebuild state;

	@Before
	public void start()
	{
		state = new Rebuild();
		state.start("PvM rebuild", List.of(), 1000);
		empty(0, true);
		empty(1, true);
	}

	private void empty(int slot, boolean baseline)
	{
		state.exchange.observe(state, new Exchange.Snapshot(slot, EMPTY, 0, 0, 0, 0, 0), 0, baseline);
	}

	private boolean order(int slot, int id, int quantity, long price)
	{
		return state.exchange.reserve(state, slot, id, id, quantity, price);
	}

	private void update(GrandExchangeOfferState status, int filled, long cost, boolean baseline)
	{
		state.exchange.observe(state, new Exchange.Snapshot(0, status, ITEM, 2, 400, filled, cost), ITEM, baseline);
	}

	private void reload() throws Exception
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "profile", state.history);
		state = ProfileStore.decode(new StringReader(out.toString()), "profile");
		state.grinds.newSession();
	}

	@Test
	public void savingsAndHoldsProtectSeparateAmountsAcrossReload() throws Exception
	{
		state.moveSavings("Whip", 300, false);
		state.moveSavings(" whip ", 100, false);
		state.moveSavings("Boots", 100, false);
		assertEquals(500, state.availableGp());
		assertFalse(order(0, ITEM, 1, 501));
		assertTrue(order(0, ITEM, 1, 400));
		reload();
		assertEquals(100, state.availableGp());
		assertEquals(500, state.savedGp);
		assertEquals(Long.valueOf(400), state.savings.get("Whip"));
		assertEquals(2, state.savings.size());
		rejectTransfer("Boots", 101, false);
		rejectTransfer("Whip", 401, true);
		rejectTransfer("Missing", 1, true);
		state.moveSavings("Whip", 400, true);
		reload();
		assertEquals(500, state.availableGp());
		assertEquals(100, state.savedGp);
		assertFalse(state.savings.containsKey("Whip"));
		assertEquals(400, state.exchange.reserved());
		state.start("Drop only", List.of(), 0);
		assertTrue(state.savings.isEmpty());
		assertEquals(0, state.savedGp);
		rejectTransfer("Whip", 50, false);
	}

	private void rejectTransfer(String name, long gp, boolean withdraw)
	{
		long available = state.availableGp();
		long saved = state.savedGp;
		int size = state.history.size();
		try
		{
			state.moveSavings(name, gp, withdraw);
			fail("Invalid transfer accepted");
		}
		catch (IllegalArgumentException expected)
		{
			assertEquals(available, state.availableGp());
			assertEquals(saved, state.savedGp);
			assertEquals(size, state.history.size());
		}
	}

	@Test
	public void instantPurchaseDebitsActualPriceOnlyOnce() throws Exception
	{
		assertTrue(order(0, ITEM, 2, 400));
		assertTrue(state.exchange.awaiting(0));
		assertEquals(200, state.availableGp());
		assertFalse(state.unlocked(ITEM));
		update(BOUGHT, 2, 730, false);
		assertTrue(state.unlocked(ITEM));
		assertEquals(270, state.availableGp());
		assertEquals(0, state.exchange.reserved());
		assertTrue(state.exchange.pending.isEmpty());
		assertEquals(Rebuild.Kind.GE_BUY, state.permissions.get(ITEM).kind);
		update(BOUGHT, 2, 730, false);
		reload();
		update(BOUGHT, 2, 730, true);
		assertEquals(270, state.balance);
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void completeOrderMustFitAndUnknownPricesNeverBypass()
	{
		assertFalse(order(0, ITEM, 3, 400));
		assertFalse(order(0, ITEM, 2, Long.MAX_VALUE));
		assertFalse(order(0, ITEM, 0, 10));
		assertFalse(order(0, ITEM, 1, 0));
		assertFalse(order(-1, ITEM, 1, 50));
		assertTrue(order(0, ITEM, 2, 500));
		assertEquals(0, state.availableGp());
		assertFalse(order(1, OTHER, 1, 1));
	}

	@Test
	public void heldFundsCannotBeSpentTwice()
	{
		assertTrue(order(0, ITEM, 2, 400));
		assertFalse(order(0, ITEM, 1, 1));
		assertFalse(order(1, OTHER, 1, 201));
		assertTrue(order(1, OTHER, 1, 200));
		try
		{
			state.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, -1, "", "expense"));
			fail("Reserved GP could be spent");
		}
		catch (IllegalArgumentException expected)
		{
			assertEquals(1000, state.balance);
		}
		empty(1, false);
		assertEquals(200, state.availableGp());
		update(BUYING, 1, 300, false);
		assertTrue(state.unlocked(ITEM));
		assertEquals(400, state.exchange.reserved());
		assertEquals(300, state.availableGp());
		update(CANCELLED_BUY, 1, 300, false);
		assertEquals(700, state.availableGp());
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void livePartialFillsAfterReloadSpendOnlyTheDelta() throws Exception
	{
		order(0, ITEM, 2, 400);
		update(BUYING, 0, 0, false);
		assertFalse(state.exchange.awaiting(0));
		reload();
		update(BUYING, 0, 0, true);
		assertEquals(200, state.availableGp());
		update(BUYING, 1, 350, false);
		update(BUYING, 1, 350, false);
		update(BOUGHT, 2, 700, false);
		assertEquals(300, state.availableGp());
		assertEquals(350, state.permissions.get(ITEM).amount);
		assertTrue(state.exchange.pending.isEmpty());
	}

	@Test
	public void failedOrCancelledOfferReleasesFundsWithoutAnUnlock() throws Exception
	{
		order(0, ITEM, 2, 400);
		empty(0, false);
		assertEquals(1000, state.availableGp());
		assertTrue(order(0, ITEM, 2, 400));
		update(CANCELLED_BUY, 0, 0, false);
		assertEquals(1000, state.availableGp());
		assertFalse(state.unlocked(ITEM));
		empty(0, false);
		order(0, ITEM, 2, 400);
		reload();
		empty(0, true);
		assertEquals(1000, state.availableGp());
	}

	@Test
	public void changedAndOfflineOffersNeverGrantAutomatically() throws Exception
	{
		order(0, ITEM, 2, 400);
		update(BOUGHT, 2, 801, false);
		assertFalse(state.unlocked(ITEM));
		assertTrue(state.exchange.pending.values().iterator().next().isAmbiguous());
		empty(0, false);
		order(0, ITEM, 2, 400);
		reload();
		update(BOUGHT, 2, 750, true);
		assertFalse(state.unlocked(ITEM));
		assertEquals(1000, state.balance);
	}

	@Test
	public void reLockStopsLaterFillsFromUndoingIt() throws Exception
	{
		order(0, ITEM, 2, 400);
		update(BUYING, 1, 400, false);
		ItemAction.LOCK.apply(state, ITEM, "Helm", "");
		reload();
		assertEquals(400, state.exchange.reserved());
		update(BOUGHT, 2, 800, false);
		assertFalse(state.unlocked(ITEM));
		assertEquals(200, state.balance);
		assertEquals(0, state.exchange.reserved());
	}

	@Test
	public void dropOnlyNeverReserves()
	{
		state.start("Drop only", List.of(), 1000);
		empty(0, true);
		assertFalse(order(0, ITEM, 1, 5));
		assertEquals(1000, state.availableGp());
	}
}
