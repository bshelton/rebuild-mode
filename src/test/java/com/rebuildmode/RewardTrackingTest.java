package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.http.api.loottracker.LootRecordType;
import org.junit.Before;
import org.junit.Test;
import static com.rebuildmode.RaidRewards.Raid.*;
import static net.runelite.api.gameval.ItemID.*;
import static org.junit.Assert.*;

public class RewardTrackingTest
{
	private final Rebuild state = new Rebuild();
	private final LootSession loot = new LootSession();
	private final Possessions held = loot.possessions;
	private final RaidRewards chest = new RaidRewards();
	private final LootSession.Stack helm = new LootSession.Stack(RUNE_FULL_HELM, RUNE_FULL_HELM, 1, 10000, true);
	private final LootSession.Stack coins = new LootSession.Stack(COINS, COINS, 100, 1, false);

	@Before
	public void start()
	{
		state.start("PvM rebuild", List.of(), 0);
		inventory(1, Map.of());
	}

	private void inventory(int tick, Map<Integer, Long> items)
	{
		held.update(Possessions.Location.INVENTORY, items, items, tick, false, state);
	}

	@Test
	public void onlySupportedRewardEventsAreAccepted()
	{
		for (String tier : List.of("Beginner", "Easy", "Medium", "Hard", "Elite", "Master"))
		{
			assertEquals(RewardSource.DIRECT, RewardSource.from(LootRecordType.EVENT, "Clue Scroll (" + tier + ")"));
		}
		for (String name : List.of("Stone chest", "Dorgesh-Kaan Chest", "Rogues' Chest", "H.A.M. chest (steel)",
			"Chest (Aldarin Villas)", "Barrows", "Lunar Chest"))
		{
			assertEquals(RewardSource.DIRECT, RewardSource.from(LootRecordType.EVENT, name));
		}
		assertEquals(RewardSource.PICKPOCKET, RewardSource.from(LootRecordType.PICKPOCKET, "Knight"));
		assertNull(RewardSource.from(LootRecordType.EVENT, "Loot Chest"));
		assertNull(RewardSource.from(LootRecordType.EVENT, TOA.name));
		assertNull(RewardSource.from(LootRecordType.PLAYER, "Stone chest"));
	}

	@Test
	public void thievingAndCluesRequireMatchingGainsAndNeverDuplicate()
	{
		inventory(2, Map.of(COINS, 100L));
		assertTrue(loot.receive(state, 2, 2000, "Stone chest", List.of(coins), RewardSource.DIRECT, true));
		assertFalse(loot.receive(state, 2, 2001, "Stone chest", List.of(coins), RewardSource.DIRECT, true));
		loot.receive(state, 4, 4000, "Clue Scroll (Hard)", List.of(helm), RewardSource.DIRECT, true);
		assertFalse(state.unlocked(RUNE_FULL_HELM));
		inventory(5, Map.of(RUNE_FULL_HELM, 1L, COINS, 100L));
		assertTrue(state.unlocked(RUNE_FULL_HELM));
		loot.receive(state, 8, 8000, "Knight", List.of(coins), RewardSource.PICKPOCKET, true);
		inventory(8, Map.of(COINS, 200L));
		assertEquals(10200, state.availableGp());
		assertEquals(10200, held.profit.snapshot().net());
	}

	@Test
	public void eachRaidCanSendDirectlyToBankWithoutOpeningBank() throws Exception
	{
		int total = 0;
		for (RaidRewards.Raid raid : List.of(COX, TOB, TOA))
		{
			assertEquals(raid, RaidRewards.Raid.source(raid.name));
			chest.preview(raid, List.of(helm, coins));
			assertTrue(chest.watching(raid.container));
			assertEquals(total, state.balance);
			chest.click(raid.bank, "Bank-all", -1, 20);
			assertTrue(chest.changed(loot, state, 21, 21000, raw -> 0, true));
			total += 10100;
			assertTrue(state.unlocked(RUNE_FULL_HELM));
			assertEquals(total, state.balance);
			assertFalse(chest.watching(raid.container));
			chest.preview(raid, List.of(helm, coins));
			assertFalse(chest.changed(loot, state, 22, 22000, raw -> 0, true));
			assertEquals(total, held.profit.snapshot().net());
		}
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		assertEquals(total, ProfileStore.decode(new StringReader(out.toString()), "test").balance);
	}

	@Test
	public void partialInventoryThenBankPaysOnlyRemovedAmounts()
	{
		chest.preview(TOB, List.of(helm, coins));
		chest.click(TOB.items, "Take-X", COINS, 5);
		assertTrue(chest.changed(loot, state, 6, 6000, raw -> raw == COINS ? 70 : 1, true));
		inventory(6, Map.of(COINS, 30L));
		assertEquals(30, state.balance);
		assertFalse(state.unlocked(RUNE_FULL_HELM));
		chest.click(TOB.bankIcon, "Bank", -1, 8);
		assertTrue(chest.changed(loot, state, 9, 9000, raw -> 0, true));
		assertEquals(10100, state.balance);
		assertEquals(10100, held.profit.snapshot().net());
	}

	@Test
	public void previewUnchangedFailedExpiredOrDiscardedClaimsDoNotPay()
	{
		chest.preview(TOA, List.of(helm));
		chest.click(TOA.bank, "Bank", -1, 2);
		assertFalse(chest.changed(loot, state, 3, 3000, raw -> 1, true));
		chest.click(InterfaceID.ToaChests.DISCARD, "Discard", -1, 4);
		assertFalse(chest.changed(loot, state, 5, 5000, raw -> 0, true));
		chest.preview(COX, List.of(helm));
		chest.click(COX.bank, "Bank", -1, 6);
		assertFalse(chest.changed(loot, state, 18, 18000, raw -> 0, true));
		chest.preview(TOB, List.of(helm));
		chest.click(TOA.bank, "Bank", -1, 20);
		assertFalse(chest.changed(loot, state, 21, 21000, raw -> 0, true));
		assertFalse(state.unlocked(RUNE_FULL_HELM));
		assertEquals(0, state.balance);
	}

	@Test
	public void raidInDropOnlyUnlocksWithoutWalletAndHonorsPvmOptOut()
	{
		chest.preview(COX, List.of(helm));
		chest.click(COX.inventory, "Take", -1, 2);
		chest.changed(loot, state, 3, 3000, raw -> 0, false);
		assertEquals(0, state.balance);
		assertFalse(state.unlocked(RUNE_FULL_HELM));
		state.start("Drop only", List.of(), 0);
		chest.preview(TOA, List.of(helm));
		chest.click(TOA.bank, "Bank", -1, 4);
		chest.changed(loot, state, 5, 5000, raw -> 0, false);
		assertEquals(0, state.balance);
		assertTrue(state.unlocked(RUNE_FULL_HELM));
	}

	@Test
	public void openingPouchesExcludesExistingStockAndCreditsOnlyOnce()
	{
		int pouch = PICKPOCKET_COIN_POUCH_KNIGHT;
		inventory(2, Map.of(pouch, 1L, COINS, 10L));
		LootSession.Stack gained = new LootSession.Stack(pouch, pouch, 2, 0, false);
		loot.receive(state, 3, 3000, "Knight", List.of(gained), RewardSource.PICKPOCKET, true);
		loot.receive(state, 3, 3001, "Knight", List.of(gained), RewardSource.PICKPOCKET, true);
		inventory(3, Map.of(pouch, 3L, COINS, 10L));
		assertEquals(0, state.balance);
		held.pouches.open(pouch, 4);
		inventory(5, Map.of(COINS, 160L));
		assertEquals(100, held.claimCoins());
		assertEquals(0, held.claimCoins());
	}
}
