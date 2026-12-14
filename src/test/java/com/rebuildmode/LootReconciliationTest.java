package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Before;
import org.junit.Test;
import static com.rebuildmode.Possessions.Location.*;
import static org.junit.Assert.*;

public class LootReconciliationTest
{
	private final int id = ItemID.DRAGON_BONES;
	private final Rebuild state = new Rebuild();
	private final LootSession session = new LootSession();
	private final Possessions held = session.possessions;

	@Before
	public void start()
	{
		state.start("PvM rebuild", List.of(), 0);
	}

	private Rebuild replay() throws Exception
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "account", state.history);
		return ProfileStore.decode(new StringReader(out.toString()), "account");
	}

	private String drop(int tick)
	{
		session.receive(state, tick, 1000L + tick, "Dragon", List.of(new LootSession.Stack(id, id, 10, 20, false)));
		return state.history.get(state.history.size() - 1).reference;
	}

	private void inventory(int tick, long qty, boolean bank)
	{
		held.update(INVENTORY, Map.of(id, qty), Map.of(id, qty), tick, bank, state);
	}

	@Test
	public void exactGearPickupUnlocksAndSurvivesReload() throws Exception
	{
		int helm = ItemID.RUNE_FULL_HELM;
		inventory(1, 0, false);
		session.receive(state, 2, 1002, "Slayer", List.of(new LootSession.Stack(helm, helm, 1, 20000, true)));
		held.take(helm, 3, true);
		held.update(INVENTORY, Map.of(helm, 1L), Map.of(helm, 1L), 4, false, state);
		assertTrue(state.pending.isEmpty());
		assertTrue(replay().unlocked(helm));
		assertEquals(1, replay().lots.values().iterator().next().getRemaining());
		assertEquals(0, state.balance);
	}

	@Test
	public void coinsCreditOnlyOnceAndOnlyForTheGain() throws Exception
	{
		int coins = ItemID.COINS;
		held.update(INVENTORY, Map.of(coins, 20L), Map.of(coins, 20L), 1, false, state);
		session.receive(state, 2, 1002, "Slayer", List.of(new LootSession.Stack(coins, coins, 125, 1, false)));
		held.take(coins, 3, true);
		for (int i = 0; i < 2; i++)
		{
			held.update(INVENTORY, Map.of(coins, 145L), Map.of(coins, 145L), 4, false, state);
		}
		assertEquals(125, replay().balance);
		assertEquals(0, replay().lots.values().iterator().next().getRemaining());
		assertTrue(state.pending.isEmpty());
	}

	@Test
	public void manualModeKeepsExactPickupPending()
	{
		inventory(1, 0, false);
		String ref = drop(2);
		held.take(id, 3, false);
		inventory(4, 10, false);
		assertEquals(Map.of(ref, 10L), held.suggestions(state));
		assertTrue(state.lots.isEmpty());
	}

	@Test
	public void expiredEvidenceDoesNotBlockANewMatchOrDeleteTheReview()
	{
		inventory(1, 0, false);
		String old = drop(2);
		String recent = drop(205);
		held.take(id, 206, true);
		inventory(207, 10, false);
		assertTrue(state.pending.containsKey(old));
		assertTrue(state.lots.containsKey(recent));
	}

	@Test
	public void sameSizeRepeatedDropsRemainAmbiguous()
	{
		inventory(1, 0, false);
		drop(2);
		drop(3);
		held.take(id, 4, true);
		inventory(5, 10, false);
		assertEquals(2, state.pending.size());
		assertTrue(state.lots.isEmpty());
	}

	@Test
	public void existingWealthAndLaterWithdrawalsNeverGrantAnything()
	{
		String ref = drop(1);
		held.update(BANK, Map.of(id, 15L), Map.of(), 2, true, state);
		inventory(3, 5, true);
		held.take(id, 4, true);
		inventory(5, 15, true);
		assertTrue(held.suggestions(state).isEmpty());
		assertTrue(state.pending.containsKey(ref));
		assertFalse(state.unlocked(id));
		assertTrue(state.lots.isEmpty());
		assertEquals(0, state.balance);
	}

	@Test
	public void partialGainIsASuggestionNotAnUnlock() throws Exception
	{
		inventory(1, 15, false);
		String ref = drop(2);
		held.take(id, 3, true);
		inventory(4, 19, false);
		inventory(4, 19, false);
		assertEquals(Map.of(ref, 4L), held.suggestions(state));
		assertTrue(state.lots.isEmpty());
		state.confirmPickup(ref, 4);
		assertEquals(4, replay().lots.get(ref).getRemaining());
		assertEquals(10, replay().lots.get(ref).getDrop().amount);
		assertEquals("Dragon", replay().lots.get(ref).getDrop().note);
		assertTrue(held.suggestions(state).isEmpty());
		assertFalse(state.unlocked(id));
		assertEquals(0, state.balance);
	}

	@Test
	public void duplicatePickupAndOversizedAdjustmentsAreRejected() throws Exception
	{
		String ref = drop(2);
		reject(() -> state.confirmPickup(ref, 11));
		reject(() -> state.confirmPickup(ref, 0));
		state.confirmPickup(ref, 7);
		reject(() -> state.confirmPickup(ref, 7));
		state.apply(Rebuild.Event.action(Rebuild.Kind.REMOVE_LOOT, id, 3, ref, "used"));
		reject(() -> state.apply(Rebuild.Event.action(Rebuild.Kind.REMOVE_LOOT, id, 5, ref, "lost")));
		assertEquals(4, replay().lots.get(ref).getRemaining());
		assertEquals(7, replay().lots.get(ref).getConfirmed());
		state.clearRun();
		assertTrue(replay().lots.isEmpty());
	}

	@Test
	public void onlyExactRecentUnambiguousMatchesAreSuggested()
	{
		inventory(1, 0, false);
		drop(2);
		held.take(ItemID.COINS, 3, true);
		inventory(4, 2, false);
		held.take(id, 5, true);
		inventory(18, 3, false);
		drop(19);
		held.take(id, 20, true);
		inventory(21, 4, false);
		assertTrue(held.suggestions(state).isEmpty());
		assertEquals(2, state.pending.size());
	}

	@Test
	public void rawVariantAndObservationSurviveReorderingAndReplay() throws Exception
	{
		int raw = ItemID.Cert.RUNE_FULL_HELM;
		int canonical = ItemID.RUNE_FULL_HELM;
		LootSession.Stack first = new LootSession.Stack(raw, canonical, 1, 200, true);
		LootSession.Stack second = new LootSession.Stack(id, id, 10, 20, false);
		assertTrue(session.receive(state, 5, 1000, "NPC", List.of(first, second)));
		assertFalse(session.receive(state, 5, 1001, "NPC", List.of(second, first)));
		assertFalse(new LootSession().receive(replay(), 5, 1000, "NPC", List.of(second, first)));
		Rebuild.Event pending = state.pending.values().stream().filter(e -> e.id == canonical).findFirst().get();
		state.confirmPickup(pending.reference, 1);
		assertEquals(raw, replay().lots.get(pending.reference).getDrop().raw);
		assertTrue(replay().unlocked(canonical));
		assertEquals("400", session.estimate());
	}

	@Test
	public void alreadyUnlockedDropsHaveIndependentQuantities()
	{
		int gear = ItemID.RUNE_FULL_HELM;
		state.apply(Rebuild.Event.action(Rebuild.Kind.MANUAL_UNLOCK, gear, 0, "", "test"));
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(gear, gear, 1, 500, true));
		session.receive(state, 1, 1, "NPC", loot);
		session.receive(state, 2, 2, "NPC", loot);
		for (String ref : List.copyOf(state.pending.keySet()))
		{
			state.confirmPickup(ref, 1);
		}
		assertEquals(2, state.lots.size());
		assertEquals(Rebuild.Kind.MANUAL_UNLOCK, state.permissions.get(gear).kind);
		assertTrue(state.unlocked(gear));
	}

	@Test
	public void preRevocationPickupsRetainQuantityWithoutRestoringPermission() throws Exception
	{
		int gear = ItemID.RUNE_FULL_HELM;
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(gear, gear, 1, 500, true));
		session.receive(state, 1, 1, "NPC", loot);
		String old = state.pending.keySet().iterator().next();
		state.apply(Rebuild.Event.action(Rebuild.Kind.MANUAL_UNLOCK, gear, 0, "", ""));
		state.apply(Rebuild.Event.action(Rebuild.Kind.REVOKE, gear, 0, "", ""));
		Rebuild loaded = replay();
		loaded.confirmPickup(old, 1);
		assertFalse(loaded.unlocked(gear));
		assertEquals(1, loaded.lots.get(old).getRemaining());
		session.receive(loaded, 2, 2, "NPC", loot);
		loaded.confirmPickup(loaded.pending.keySet().iterator().next(), 1);
		assertTrue(loaded.unlocked(gear));
		assertEquals(2, loaded.lots.size());
	}

	private static void reject(Runnable operation)
	{
		try
		{
			operation.run();
			fail("Expected rejection");
		}
		catch (IllegalArgumentException expected)
		{
			// No mutation expected.
		}
	}
}
