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
	public void dropOnlyIgnoresStartingStockTransfersAndUnequipsButLearnsNewSupplies() throws Exception
	{
		state.start("Drop only", List.of(), 0);
		inventory(1, 5, false);
		assertFalse(state.unlocked(id));
		inventory(2, 12, true);
		assertFalse(state.unlocked(id));
		int helm = ItemID.RUNE_FULL_HELM;
		held.update(EQUIPMENT, Map.of(helm, 1L), Map.of(), 3, false, state);
		held.update(EQUIPMENT, Map.of(), Map.of(), 4, false, state);
		held.update(INVENTORY, Map.of(helm, 1L, id, 12L), Map.of(helm, 1L, id, 12L), 4, false, state);
		assertFalse(state.unlocked(helm));
		inventory(5, 13, false);
		inventory(6, 0, false);
		Rebuild loaded = replay();
		assertTrue(loaded.unlocked(id));
		assertFalse(GeRestriction.ALL.blocks(loaded, 0, id, false));
		assertEquals(0, loaded.balance);
	}

	@Test
	public void dropOnlyUnlocksPickedSuppliesAndCoinsWithoutCreatingIncome() throws Exception
	{
		state.start("Drop only", List.of(), 0);
		inventory(1, 0, false);
		drop(2);
		assertFalse(state.unlocked(id));
		int coins = ItemID.COINS;
		session.receive(state, 3, 1003, "Dragon", List.of(new LootSession.Stack(coins, coins, 50, 1, false)));
		held.take(id, 4, true);
		held.take(coins, 4, true);
		Map<Integer, Long> amounts = Map.of(id, 10L, coins, 50L);
		held.update(INVENTORY, amounts, amounts, 5, false, state);
		Rebuild loaded = replay();
		assertEquals(0, loaded.balance);
		assertTrue(loaded.unlocked(id));
		assertEquals(2, loaded.lots.size());
		assertEquals("250", held.pickedEstimate());
	}

	@Test
	public void combinedCoinStacksCreditOnlyTheActualGainOnce() throws Exception
	{
		int coins = ItemID.COINS;
		inventory(1, 0, false);
		for (int tick = 2; tick <= 3; tick++)
		{
			session.receive(state, tick, 1000 + tick, "Dragon", List.of(new LootSession.Stack(coins, coins, 100, 1, false)));
		}
		held.take(coins, 4, true);
		held.update(INVENTORY, Map.of(coins, 150L), Map.of(coins, 150L), 5, false, state);
		held.update(INVENTORY, Map.of(coins, 150L), Map.of(coins, 150L), 6, false, state);
		assertEquals(150, replay().balance);
		assertEquals("150", held.pickedEstimate());
		assertEquals("200", session.estimate());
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
		assertEquals(1, replay().lots.values().iterator().next().getConfirmed());
		assertEquals(20000, replay().balance);
		assertEquals(20000, state.balance);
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
	public void disabledTrackingLeavesTheDropUncredited()
	{
		inventory(1, 0, false);
		String ref = drop(2);
		held.take(id, 3, false);
		inventory(4, 10, false);
		assertTrue(state.pending.containsKey(ref));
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
	public void repeatedDropsOnlyCountOneInventoryGain()
	{
		inventory(1, 0, false);
		drop(2);
		drop(3);
		held.take(id, 4, true);
		inventory(5, 10, false);
		assertEquals(1, state.pending.size());
		assertEquals(1, state.lots.size());
	}

	@Test
	public void existingWealthAndLaterWithdrawalsNeverGrantAnything()
	{
		String ref = drop(1);
		held.update(BANK, Map.of(id, 15L), Map.of(), 2, true, state);
		inventory(3, 5, true);
		held.take(id, 4, true);
		inventory(5, 15, true);
		assertTrue(state.pending.containsKey(ref));
		assertFalse(state.unlocked(id));
		assertTrue(state.lots.isEmpty());
		assertEquals(0, state.balance);
	}

	@Test
	public void partialGainOnlyRecordsActualQuantity() throws Exception
	{
		inventory(1, 15, false);
		String ref = drop(2);
		held.take(id, 3, true);
		inventory(4, 19, false);
		inventory(4, 19, false);
		assertTrue(state.pending.isEmpty());
		assertEquals(4, replay().lots.get(ref).getConfirmed());
		assertEquals(10, replay().lots.get(ref).getDrop().amount);
		assertEquals("Dragon", replay().lots.get(ref).getDrop().note);
		assertFalse(state.unlocked(id));
		assertEquals(80, state.balance);
		assertEquals(80, replay().balance);
	}

	@Test
	public void supplyDeficitSurvivesReloadAndLaterLootPaysItDown() throws Exception
	{
		state.chargeSupplies(150);
		assertEquals(150, replay().shortfall());
		assertEquals(0, replay().availableGp());
		inventory(1, 0, false);
		drop(2);
		held.take(id, 3, true);
		inventory(4, 10, false);
		assertEquals(50, replay().availableGp());
		assertEquals(0, replay().shortfall());
	}

	@Test
	public void missingPricesStillUnlockWithoutCreatingGp() throws Exception
	{
		int gear = ItemID.RUNE_FULL_HELM;
		inventory(1, 0, false);
		session.receive(state, 2, 1002, "Boss", List.of(new LootSession.Stack(gear, gear, 1, 0, true)));
		held.take(gear, 3, true);
		held.update(INVENTORY, Map.of(gear, 1L), Map.of(gear, 1L), 4, false, state);
		assertTrue(replay().unlocked(gear));
		assertEquals(0, replay().availableGp());
		assertTrue(held.profit.snapshot().isMissingLoot());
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
	public void lateGainIgnoredAndSubsequentPartialGainCounted()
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
		assertEquals(1, state.lots.size());
		assertEquals(1, state.pending.size());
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

	@Test
	public void directDrakeBonesCountOnlyTheSackIncreaseOnce() throws Exception
	{
		int bones = ItemID.DRAKE_BONES;
		inventory(1, 0, false);
		session.receive(state, 2, 1002, "Drake", List.of(new LootSession.Stack(bones, bones, 1, 4000, false)));
		assertFalse(held.sackChanged(raw -> 7, 2, false, state));
		held.take(bones, bones, 3, true, 7);
		assertFalse(held.sackChanged(raw -> 7, 3, false, state));
		assertTrue(held.sackChanged(raw -> raw == bones ? 8 : 0, 4, false, state));
		assertEquals(4000, held.profit.snapshot().net());
		assertEquals(4000, state.availableGp());
		assertFalse(held.sackChanged(raw -> 8, 4, false, state));
		assertFalse(held.sackChanged(raw -> 0, 5, false, state));
		held.update(INVENTORY, Map.of(bones, 8L), Map.of(bones, 8L), 5, false, state);
		assertEquals(4000, replay().balance);
		assertEquals(1, state.lots.size());
	}

	@Test
	public void sackRejectsTransfersExpiredClicksAndUnmatchedBones()
	{
		held.take(id, 1, true);
		held.sackChanged(raw -> 1, 2, false, state);
		drop(3);
		held.take(id, 4, true);
		held.sackChanged(raw -> 1, 5, true, state);
		held.sackChanged(raw -> 1, 6, false, state);
		held.take(id, 7, true);
		held.sackChanged(raw -> 1, 16, false, state);
		held.take(id, 17, false);
		held.sackChanged(raw -> 1, 18, false, state);
		assertEquals(0, held.profit.snapshot().net());
		assertEquals(0, state.balance);
		assertTrue(state.lots.isEmpty());
	}

	@Test
	public void fullSackFallsBackToBackpackAndMovingBonesDoesNotPayAgain()
	{
		inventory(1, 0, false);
		drop(2);
		drop(3);
		held.take(id, id, 4, true, 28);
		held.sackChanged(raw -> 28, 5, false, state);
		inventory(5, 1, false);
		held.sackChanged(raw -> 29, 6, false, state);
		assertEquals(20, state.balance);
		assertEquals(20, held.profit.snapshot().net());
	}
}
