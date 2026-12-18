package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.InterfaceID.PmoonReward;
import org.junit.Before;
import org.junit.Test;
import static com.rebuildmode.Rebuild.Kind.*;
import static net.runelite.api.gameval.ItemID.*;
import static org.junit.Assert.*;

public class ChestTest
{
	private final Rebuild state = new Rebuild();
	private final LootSession loot = new LootSession();

	@Before
	public void start()
	{
		state.start("PvM rebuild", List.of(), 0);
	}

	private boolean chest(int tick, Chest chest, int... ids)
	{
		List<LootSession.Stack> rewards = new java.util.ArrayList<>();
		for (int id : ids)
		{
			rewards.add(new LootSession.Stack(id, id, 1, 100, false));
		}
		return loot.receive(state, tick, tick * 600L, chest.event, rewards, RewardSource.DIRECT, true);
	}

	private void inventory(int tick, Map<Integer, Long> contents, boolean transfer)
	{
		loot.possessions.update(Possessions.Location.INVENTORY, contents, contents, tick, transfer, state);
	}

	private Rebuild reload() throws Exception
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		return ProfileStore.decode(new StringReader(out.toString()), "test");
	}

	@Test
	public void onlyChosenEquipmentFinishesAndMultiplePiecesCountOnce() throws Exception
	{
		Chest.BARROWS.start(state, 3);
		chest(10, Chest.MOONS, BLOOD_MOON_HELM);
		loot.receive(state, 11, 6600, "Barrows", List.of(new LootSession.Stack(COINS, COINS, 1, 1, false)));
		state.grinds.message(state, "Your Barrows kill count is: 20.");
		assertTrue(chest(20, Chest.BARROWS, BARROWS_AHRIM_LEGS, BARROWS_KARIL_AMMO));
		assertFalse(chest(21, Chest.BARROWS, BARROWS_AHRIM_LEGS, BARROWS_KARIL_AMMO));
		assertEquals(Chest.BARROWS.key, state.grind);
		assertTrue(chest(100, Chest.BARROWS, BARROWS_AHRIM_BODY, BARROWS_AHRIM_HEAD));
		assertEquals(0, state.grind);
		assertEquals(0, state.balance);
		Rebuild copy = reload();
		Grinds.Goal g = copy.grinds.snapshot(copy).get(0);
		assertTrue(g.isCompleted());
		assertEquals(BARROWS_AHRIM_HEAD, g.getWinner());
		assertEquals(3, g.getChoices());
		assertEquals(2, g.getTotal().getKills());
		assertEquals(400, g.getTotal().getValue());
		assertFalse(copy.catalog.contains(Chest.BARROWS.key));
	}

	@Test
	public void moonPauseResumeAndSessionResetSurviveReplay() throws Exception
	{
		int key = Chest.MOONS.key;
		Chest.MOONS.start(state, 1);
		state.apply(Rebuild.Event.action(ACTIVE_TICKS, key, 50, "", ""));
		chest(1, Chest.MOONS, COINS);
		state.apply(Rebuild.Event.action(PAUSE, key, 0, "", ""));
		chest(20, Chest.MOONS, BLOOD_MOON_HELM);
		state.apply(Rebuild.Event.action(GRIND, key, 0, "", ""));
		state.apply(Rebuild.Event.action(RESET_GRIND_SESSION, key, 0, "", ""));
		chest(40, Chest.MOONS, ATLATL_DART);
		Rebuild copy = reload();
		assertEquals(key, copy.grind);
		Grinds.Goal g = copy.grinds.snapshot(copy).get(0);
		assertEquals(50, g.getTicks());
		assertEquals(2, g.getTotal().getKills());
		assertEquals(1, g.getSession().getKills());
	}

	@Test
	public void inventoryCanArriveBeforeOrAfterChestAndTransfersNeverPay() throws Exception
	{
		inventory(1, Map.of(), false);
		Chest.MOONS.start(state, 1);
		chest(10, Chest.MOONS, BLOOD_MOON_HELM, FROSTMOON_SPEAR);
		assertTrue(state.unlocked(BLOOD_MOON_HELM));
		assertEquals(0, state.balance);
		inventory(11, Map.of(BLOOD_MOON_HELM, 1L), false);
		assertTrue(state.unlocked(BLOOD_MOON_HELM));
		inventory(12, Map.of(FROSTMOON_SPEAR, 1L), true);
		assertTrue(state.unlocked(FROSTMOON_SPEAR));
		assertEquals(100, state.balance);
		inventory(30, Map.of(BARROWS_VERAC_HEAD, 1L), false);
		chest(30, Chest.BARROWS, BARROWS_VERAC_HEAD);
		assertTrue(state.unlocked(BARROWS_VERAC_HEAD));
		assertEquals(200, reload().balance);
	}

	@Test
	public void dharokRewardUnlocksEvenWhenNoBackpackChangeWasSeen() throws Exception
	{
		int body = BARROWS_DHAROK_BODY;
		Chest.BARROWS.start(state, 1L << Chest.BARROWS.rewards.indexOf(body));
		chest(10, Chest.BARROWS, body, COINS);
		assertTrue(state.unlocked(body));
		assertEquals(0, state.grind);
		assertEquals(0, state.balance);
		Rebuild copy = reload();
		assertTrue(copy.unlocked(body));
		assertEquals(body, copy.grinds.snapshot(copy).get(0).getWinner());
		assertFalse(copy.unlocked(BARROWS_DHAROK_LEGS));
		assertFalse(copy.unlocked(COINS));
		assertEquals(0, copy.balance);
	}

	@Test
	public void rewardWithoutGrindRespectsRelockAndOnlyPaysOnDeposit() throws Exception
	{
		int body = BARROWS_DHAROK_BODY;
		inventory(1, Map.of(), false);
		chest(2, Chest.BARROWS, body);
		assertTrue(state.unlocked(body));
		state.apply(Rebuild.Event.action(REVOKE, body, 0, "", ""));
		inventory(3, Map.of(body, 1L), false);
		assertFalse(state.unlocked(body));
		assertEquals(100, reload().balance);
	}

	@Test
	public void pvmOptOutKeepsChestGearLocked()
	{
		int body = BARROWS_DHAROK_BODY;
		loot.receive(state, 2, 1200, "Barrows", List.of(new LootSession.Stack(body, body, 1, 100, true)),
			RewardSource.DIRECT, false);
		assertFalse(state.unlocked(body));
	}

	@Test
	public void lunarBankAllAfterReadingRewardsCreditsOriginalRollOnce() throws Exception
	{
		Chest.MOONS.start(state, 2);
		inventory(1, Map.of(), false);
		loot.receive(state, 2, 1200, Chest.MOONS.event, List.of(
			new LootSession.Stack(BLOOD_MOON_CHESTPLATE, BLOOD_MOON_CHESTPLATE, 1, 2921488, true),
			new LootSession.Stack(COINS, COINS, 100, 1, false)), RewardSource.DIRECT, true);
		assertEquals(0, state.balance);
		assertEquals(0, state.grind);
		Possessions held = loot.possessions;
		held.lunar.click(PmoonReward.BANK_ALL, "Bank all", -1, 35);
		held.lunar.changed(state, held.profit, 36, id -> 0);
		held.lunar.changed(state, held.profit, 37, id -> 0);
		inventory(38, Map.of(BLOOD_MOON_CHESTPLATE, 1L, COINS, 100L), true);
		assertEquals(2921588, state.balance);
		assertEquals(state.balance, held.profit.snapshot().net());
		assertEquals(2, state.lots.size());
		assertEquals(1, state.grinds.snapshot(state).get(0).getTotal().getKills());
		assertEquals(state.balance, reload().balance);
	}

	@Test
	public void lunarInventoryAndChestChangesCanArriveInEitherOrder()
	{
		inventory(1, Map.of(), false);
		chest(2, Chest.MOONS, BLOOD_MOON_HELM, FROSTMOON_SPEAR);
		Possessions held = loot.possessions;
		held.lunar.click(PmoonReward.REWARD_INV, "Take", BLOOD_MOON_HELM, 10);
		inventory(11, Map.of(BLOOD_MOON_HELM, 1L), false);
		assertEquals(100, state.balance);
		held.lunar.changed(state, held.profit, 11, id -> id == FROSTMOON_SPEAR ? 1 : 0);
		held.lunar.click(PmoonReward.INV_ALL, "Take all", -1, 14);
		held.lunar.changed(state, held.profit, 15, id -> 0);
		inventory(15, Map.of(BLOOD_MOON_HELM, 1L, FROSTMOON_SPEAR, 1L), false);
		assertEquals(200, state.balance);
		assertEquals(200, held.profit.snapshot().net());
	}

	@Test
	public void recoveryUsesOnlyWholeOutstandingRollsAndSurvivesReload() throws Exception
	{
		Chest.MOONS.start(state, 1);
		inventory(1, Map.of(), false);
		chest(2, Chest.MOONS, COINS, FROSTMOON_SPEAR);
		inventory(3, Map.of(COINS, 1L), false);
		chest(20, Chest.MOONS, BLOOD_MOON_HELM, FROSTMOON_SPEAR);
		Rebuild copy = reload();
		Map<Rebuild.Event, List<Rebuild.Event>> missed = LunarRewards.missed(copy.historySnapshot(), copy.pendingSnapshot());
		assertEquals(1, missed.size());
		missed.forEach((roll, drops) -> LunarRewards.recover(copy, roll, drops));
		missed.forEach((roll, drops) -> LunarRewards.recover(copy, roll, drops));
		assertEquals(201, copy.balance);
		assertTrue(LunarRewards.missed(copy.historySnapshot(), copy.pendingSnapshot()).isEmpty());
		assertEquals(1, copy.pending.size());
	}

	@Test
	public void lunarDiscardStaleClickAndFailedBankDoNotPay()
	{
		chest(2, Chest.MOONS, BLOOD_MOON_HELM);
		Possessions held = loot.possessions;
		held.lunar.click(PmoonReward.BANK_ALL, "Bank all", -1, 4);
		held.lunar.changed(state, held.profit, 5, id -> 1);
		held.lunar.click(PmoonReward.DISCARD_ALL, "Discard all", -1, 6);
		held.lunar.changed(state, held.profit, 7, id -> 0);
		chest(20, Chest.MOONS, FROSTMOON_SPEAR);
		held.lunar.click(PmoonReward.BANK_ALL, "Bank all", -1, 21);
		held.lunar.changed(state, held.profit, 30, id -> 0);
		assertEquals(0, state.balance);
	}

	@Test
	public void pickerDefaultsToLockedPieces() throws Exception
	{
		state.start("PvM rebuild", List.of(BLOOD_MOON_HELM), 0);
		View view = new View("Test", state, loot, Map.of(), Map.of(),
			action -> action.accept(state), q -> {}, (source, query, cb) -> {}, ids -> {});
		SwingUtilities.invokeAndWait(() ->
		{
			for (Chest chest : Chest.values())
			{
				long mask = new ChestPicker(view, chest).mask();
				assertEquals(chest == Chest.MOONS ? 11 : 24, Long.bitCount(mask));
				assertFalse(chest.selected(mask, BLOOD_MOON_HELM));
				assertEquals(chest.rewards.size(), new HashSet<>(chest.rewards).size());
			}
		});
	}

	@Test
	public void disabledPickupsStillCountChestWithoutWalletCredit()
	{
		Chest.MOONS.start(state, 1);
		inventory(1, Map.of(), false);
		loot.receive(state, 2, 1200, Chest.MOONS.event,
			List.of(new LootSession.Stack(COINS, COINS, 100, 1, false)), RewardSource.DIRECT, false);
		inventory(2, Map.of(COINS, 100L), false);
		assertEquals(0, state.balance);
		assertEquals(1, state.grinds.snapshot(state).get(0).getTotal().getKills());
	}

	@Test
	public void dropOnlyUnlocksWithoutWallet()
	{
		state.start("Drop only", List.of(), 0);
		Chest.MOONS.start(state, 1);
		inventory(1, Map.of(), false);
		chest(2, Chest.MOONS, BLOOD_MOON_HELM);
		inventory(2, Map.of(BLOOD_MOON_HELM, 1L), false);
		assertTrue(state.unlocked(BLOOD_MOON_HELM));
		assertEquals(0, state.grind);
		assertEquals(0, state.balance);
	}

	@Test
	public void groundPickupCannotAlsoFundChest()
	{
		inventory(1, Map.of(), false);
		loot.receive(state, 2, 1200, "Monster", List.of(new LootSession.Stack(COINS, COINS, 1, 1, false)));
		loot.possessions.take(COINS, 2, true);
		inventory(3, Map.of(COINS, 1L), false);
		chest(3, Chest.BARROWS, COINS);
		assertEquals(1, state.balance);
	}

	@Test
	public void activeIconUsesSelectedRewardAndInvalidMasksAreRejected()
	{
		Chest.MOONS.start(state, 1L << 11);
		assertEquals(ECLIPSE_ATLATL, state.grinds.activeSprite(state.grind));
		for (long mask : new long[]{0, 1L << 24})
		{
			try
			{
				Chest.BARROWS.start(state, mask);
				fail("Accepted invalid chest selection");
			}
			catch (IllegalArgumentException expected)
			{
				assertEquals(Chest.MOONS.key, state.grind);
			}
		}
	}
}
