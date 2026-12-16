package com.rebuildmode;

import java.util.List;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.MenuAction;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;
import org.junit.Test;
import static com.rebuildmode.GeRestriction.*;
import static org.junit.Assert.*;

public class GeRestrictionTest
{
	private final Rebuild state = new Rebuild();
	private final int tracked = ItemID.ABYSSAL_WHIP;
	private final int unlisted = ItemID.MYSTIC_ROBE_BOTTOM;

	@Test
	public void onlyTargetsTheConfirmWidget()
	{
		assertTrue(isConfirmation(MenuAction.CC_OP, InterfaceID.GeOffers.SETUP_CONFIRM));
		assertTrue(isConfirmation(MenuAction.CC_OP_LOW_PRIORITY, InterfaceID.GeOffers.SETUP_CONFIRM));
		assertFalse(isConfirmation(MenuAction.CC_OP, InterfaceID.GeOffers.COLLECTALL));
		assertFalse(isConfirmation(MenuAction.CC_OP, InterfaceID.GeOffers.DETAILS_MODIFY));
		assertFalse(isConfirmation(MenuAction.CANCEL, InterfaceID.GeOffers.SETUP_CONFIRM));
	}

	@Test
	public void salesUnknownOfferTypesAndInactiveRunsAreUnaffected()
	{
		assertFalse(ALL.blocks(state, 0, tracked, true));
		state.start("PvM rebuild", List.of(), 0);
		for (GeRestriction mode : values())
		{
			assertFalse(mode.blocks(state, 1, tracked, true));
			assertFalse(mode.blocks(state, -1, tracked, true));
			assertFalse(mode.blocks(state, 0, -1, true));
		}
		assertFalse(OFF.blocks(state, 0, tracked, true));
		state.clearRun();
		assertFalse(ALL.blocks(state, 0, tracked, true));
	}

	@Test
	public void separatesGearFromCatalogAndSupplies()
	{
		state.start("PvM rebuild", List.of(), 0);
		assertTrue(GEAR.blocks(state, 0, unlisted, true));
		assertFalse(TRACKED.blocks(state, 0, unlisted, true));
		assertTrue(TRACKED.blocks(state, 0, tracked, true));
		assertTrue(GEAR.blocks(state, 0, tracked, false));
		assertFalse(GEAR.blocks(state, 0, ItemID.COINS, false));
		assertTrue(ALL.blocks(state, 0, ItemID.COINS, false));
	}

	@Test
	public void dropOnlyRequiresFirstAcquisitionAcrossAllPvmSettings()
	{
		state.start("Drop only", List.of(), 0);
		int supply = ItemID.DRAGON_BONES;
		for (GeRestriction scope : values())
		{
			assertTrue(scope.blocks(state, 0, supply, false));
			assertFalse(scope.blocks(state, 1, supply, false));
		}
		state.acquired(supply);
		assertFalse(ALL.blocks(state, 0, supply, false));
		assertFalse(state.exchange.canFund(state, 0, tracked, 1, 1));
	}

	@Test
	public void permissionWinsUntilRevokedRegardlessOfBalance()
	{
		state.start("PvM rebuild", List.of(tracked), 1000000);
		for (GeRestriction mode : values())
		{
			assertFalse(mode.blocks(state, 0, tracked, true));
		}
		state.apply(Rebuild.Event.action(Rebuild.Kind.REVOKE, tracked, 0, "", ""));
		assertTrue(GEAR.blocks(state, 0, tracked, true));
		assertEquals(1000000, state.balance);
		assertEquals(3, state.history.size());
	}

	@Test
	public void gearDetectionExcludesAmmunition()
	{
		assertFalse(Gear.isGear(null));
		assertTrue(Gear.isGear(stats(EquipmentInventorySlot.LEGS)));
		assertFalse(Gear.isGear(stats(EquipmentInventorySlot.AMMO)));
	}

	@Test
	public void missingStatsUseEquipActionsWithoutIncludingAmmoOrFood()
	{
		assertTrue(Gear.hasEquipAction(false, new String[]{null, "Wear"}));
		assertTrue(Gear.hasEquipAction(false, new String[]{"Wield"}));
		assertFalse(Gear.hasEquipAction(true, new String[]{"Wield"}));
		assertFalse(Gear.hasEquipAction(false, new String[]{"Eat", "Drop"}));
		assertFalse(Gear.hasEquipAction(false, null));
	}

	@Test
	public void defaultGuardsGearOutsideEquipmentEvenWhenSuppliesAreTracked()
	{
		GeRestriction policy = new RebuildModeConfig() {}.geRestriction();
		state.start("PvM rebuild", List.of(tracked), 0);
		state.apply(Rebuild.Event.action(Rebuild.Kind.TRACK, ItemID.COINS, 0, "", ""));
		assertFalse(policy.blocks(state, 0, tracked, true));
		assertTrue(policy.blocks(state, 0, unlisted, true));
		assertFalse(policy.blocks(state, 0, ItemID.COINS, false));
	}

	private static ItemStats stats(EquipmentInventorySlot slot)
	{
		return new ItemStats(true, 0, 0, ItemEquipmentStats.builder().slot(slot.getSlotIdx()).build());
	}
}
