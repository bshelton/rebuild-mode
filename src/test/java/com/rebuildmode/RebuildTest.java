package com.rebuildmode;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import org.junit.Test;
import static com.rebuildmode.Rebuild.Kind.*;
import static org.junit.Assert.*;

public class RebuildTest
{
	private final int helm = Gear.STARTING_CATALOG.get(0);
	private final int body = Gear.STARTING_CATALOG.get(1);
	private final Rebuild state = new Rebuild();

	private void fresh()
	{
		state.start("PvM rebuild", List.of(), 0);
	}

	private void action(Rebuild.Kind kind, int id)
	{
		state.apply(Rebuild.Event.action(kind, id, 0, "", "decision"));
	}

	private void adjust(long value)
	{
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, value, "", "manual"));
	}

	private static void rejects(Runnable operation)
	{
		try
		{
			operation.run();
			fail("invalid operation accepted");
		}
		catch (IllegalArgumentException | ArithmeticException expected)
		{
			// Rejected before appending to history.
		}
	}

	private String encode() throws IOException
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "one", state.history);
		return out.toString();
	}

	private Rebuild reload() throws IOException
	{
		return ProfileStore.decode(new StringReader(encode()), "one");
	}

	@Test
	public void clearPersistsAsInactiveAndDoesNotReuseRunNumbers() throws Exception
	{
		state.start("PvM rebuild", List.of(helm), 900);
		action(GOAL, body);
		action(GRIND, body);
		state.observe(Rebuild.Event.action(PENDING, body, 1, "drop", "NPC"));
		state.clearRun();
		Rebuild cleared = reload();
		assertEquals(0, cleared.run);
		assertEquals(1, cleared.runCount);
		assertEquals(0, cleared.balance);
		assertEquals(0, cleared.grind);
		assertFalse(cleared.unlocked(helm));
		assertTrue(cleared.pending.isEmpty());
		assertTrue(cleared.goals.isEmpty());
		assertEquals(STARTER, cleared.history.get(1).kind);
		assertEquals(CLEAR, cleared.history.get(cleared.history.size() - 1).kind);
		rejects(cleared::clearRun);
		rejects(() -> cleared.apply(Rebuild.Event.action(MANUAL_UNLOCK, helm, 0, "", "")));
		assertFalse(cleared.observe(Rebuild.Event.action(PENDING, body, 1, "new", "NPC")));
		cleared.start("Drop only", List.of(), 0);
		assertEquals(2, cleared.run);
		assertFalse(cleared.unlocked(helm));
	}

	@Test
	public void separateAccountsAndRuns() throws Exception
	{
		state.start("Drop only", List.of(helm), 100);
		assertTrue(state.unlocked(helm));
		assertFalse(state.unlocked(body));
		Rebuild other = new Rebuild();
		other.start("PvM rebuild", List.of(body), 0);
		assertFalse(other.unlocked(helm));
		assertEquals(0, other.balance);
		try
		{
			ProfileStore.decode(new StringReader(encode()), "two");
			fail("wrong account");
		}
		catch (IllegalArgumentException expected)
		{
			// The embedded key must match the file's owner.
		}
		fresh();
		Rebuild loaded = reload();
		assertEquals(2, loaded.run);
		assertFalse(loaded.unlocked(helm));
		assertEquals(0, loaded.balance);
		assertEquals(STARTER, loaded.history.get(1).kind);
	}

	@Test
	public void manualDecisionsAndFreshReviewedDropSurviveRestart() throws Exception
	{
		fresh();
		action(MANUAL_UNLOCK, helm);
		action(REVOKE, helm);
		assertFalse(reload().unlocked(helm));
		Rebuild.Event drop = Rebuild.Event.action(PENDING, helm, 1, "drop", "NPC");
		assertTrue(state.observe(drop));
		assertFalse(state.unlocked(helm));
		assertFalse(reload().observe(drop));
		state.apply(Rebuild.Event.action(CONFIRM_DROP, helm, 0, "drop", "NPC"));
		assertTrue(reload().unlocked(helm));
		assertEquals(5, reload().history.size());
		rejects(() -> state.apply(Rebuild.Event.action(CONFIRM_DROP, helm, 0, "drop", "NPC")));
		action(REVOKE, helm);
		assertFalse(reload().observe(drop));
	}

	@Test
	public void oldCandidateCannotUndoManualRevocation()
	{
		fresh();
		state.observe(Rebuild.Event.action(PENDING, helm, 1, "old", "NPC"));
		action(MANUAL_UNLOCK, helm);
		action(REVOKE, helm);
		rejects(() -> state.apply(Rebuild.Event.action(CONFIRM_DROP, helm, 0, "old", "NPC")));
		assertFalse(state.unlocked(helm));
	}

	@Test
	public void lootIsPendingAndNeverSpendable()
	{
		LootSession session = new LootSession();
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(helm, helm, 2, 50, true));
		assertFalse(session.receive(state, 1, 1, "NPC", loot));
		fresh();
		assertTrue(session.receive(state, 2, 10, "NPC", loot));
		assertFalse(session.receive(state, 2, 11, "NPC", loot));
		assertEquals("100", session.estimate());
		assertEquals(1, state.pending.size());
		Rebuild.Event candidate = state.pending.values().iterator().next();
		assertEquals(2, candidate.amount);
		assertFalse(state.unlocked(helm));
		state.apply(Rebuild.Event.action(DISMISS, helm, 0, candidate.reference, ""));
		assertFalse(state.unlocked(helm));
		assertEquals(0, state.balance);
		assertEquals("0", new LootSession().estimate());
	}

	@Test
	public void unlistedDropRemainsLockedUntilReviewedAndSurvivesRestart() throws Exception
	{
		fresh();
		int gear = net.runelite.api.gameval.ItemID.MYSTIC_ROBE_BOTTOM;
		int coins = net.runelite.api.gameval.ItemID.COINS;
		assertFalse(state.catalog.contains(gear));
		LootSession session = new LootSession();
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(gear, gear, 1, 300, true),
			new LootSession.Stack(coins, coins, 25, 1, false));
		session.receive(state, 1, 10, "NPC", loot);
		assertFalse(session.receive(state, 1, 11, "NPC", loot));
		assertTrue(state.catalog.contains(gear));
		assertFalse(state.catalog.contains(coins));
		assertEquals(2, reload().pending.size());
		assertTrue(GeRestriction.GEAR.blocks(state, 0, gear, true));
		Rebuild.Event pending = state.pending.values().stream().filter(e -> e.id == gear).findFirst().get();
		state.confirmPickup(pending.reference, 1);
		assertEquals(1, reload().pending.size());
		assertEquals(coins, reload().pending.values().iterator().next().id);
		assertFalse(GeRestriction.GEAR.blocks(reload(), 0, gear, true));
		assertEquals(0, state.balance);
		action(REVOKE, gear);
		assertTrue(GeRestriction.GEAR.blocks(reload(), 0, gear, true));
	}

	@Test
	public void unknownPricesAreExplicit()
	{
		fresh();
		LootSession session = new LootSession();
		session.receive(state, 1, 12, "NPC", List.of(new LootSession.Stack(body, body, 1, 0, true)));
		assertTrue(session.estimate().contains("unknown"));
		assertEquals(0, state.balance);
	}

	@Test
	public void ledgerGuardsUnderflowOverflowAndMissingReasons() throws Exception
	{
		fresh();
		adjust(20000);
		adjust(-18000);
		rejects(() -> adjust(-2001));
		rejects(() -> adjust(Long.MAX_VALUE));
		rejects(() -> state.apply(Rebuild.Event.action(ADJUST_GP, 0, 1, "", "")));
		assertEquals(2000, reload().balance);
		assertEquals(3, state.history.size());
		assertTrue(state.permissions.isEmpty());
	}

	@Test
	public void goalsAreIndependentOfPermissionsAndReset() throws Exception
	{
		fresh();
		action(GOAL, helm);
		action(GRIND, helm);
		assertEquals(helm, reload().grind);
		assertFalse(state.unlocked(helm));
		action(PAUSE, helm);
		assertEquals(0, state.grind);
		assertTrue(state.goals.contains(helm));
		fresh();
		assertTrue(reload().goals.isEmpty());
	}

	@Test
	public void additionalCatalogItemsStartLocked() throws Exception
	{
		fresh();
		int id = net.runelite.api.gameval.ItemID.MYSTIC_ROBE_BOTTOM;
		action(TRACK, id);
		assertTrue(reload().catalog.contains(id));
		assertFalse(reload().unlocked(id));
	}

	@Test
	public void malformedOrUnknownSchemaNeverBecomesFreshProfile() throws Exception
	{
		fresh();
		for (String bad : List.of("{", encode().replace("schema\":1", "schema\":99"), encode().replace("START", "OTHER")))
		{
			try
			{
				ProfileStore.decode(new StringReader(bad), "one");
				fail("invalid data accepted");
			}
			catch (IOException | IllegalArgumentException | IllegalStateException expected)
			{
				// No empty fallback for existing files.
			}
		}
	}
}
