package com.rebuildmode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static com.rebuildmode.ItemAction.*;
import static org.junit.Assert.*;

public class ItemMenuTest
{
	private final Rebuild state = new Rebuild();
	private final int id = ItemID.ADAMANT_FULL_HELM;

	private List<ItemAction> options()
	{
		View view = new View("Test", state, new LootSession(), Map.of(), Map.of(),
			action -> action.accept(state), query -> {}, (source, query, callback) -> {}, ids -> {});
		return ItemAction.options(view, id);
	}

	@Test
	public void onlyEquipmentActionsOnKnownItemWidgetsQualify()
	{
		assertFalse(new RebuildModeConfig() {}.blockLocked());
		assertTrue(ItemMenu.equip(MenuAction.CC_OP, InterfaceID.Inventory.ITEMS, "Wield"));
		assertTrue(ItemMenu.equip(MenuAction.CC_OP_LOW_PRIORITY, InterfaceID.Bankside.ITEMS, "<col=ff00ff>Wear</col>"));
		assertTrue(ItemMenu.equip(MenuAction.CC_OP, InterfaceID.EquipmentSide.ITEMS, "Equip"));
		assertFalse(ItemMenu.equip(MenuAction.RUNELITE, InterfaceID.Inventory.ITEMS, "Wear"));
		assertFalse(ItemMenu.equip(MenuAction.CC_OP, InterfaceID.GeOffers.SETUP_CONFIRM, "Equip"));
		for (String option : List.of("Withdraw-1", "Deposit-All", "Remove", "Examine", "Use"))
		{
			assertFalse(ItemMenu.equip(MenuAction.CC_OP, InterfaceID.Bankmain.ITEMS, option));
		}
	}

	@Test
	public void consumeOnlyLockedGearDuringARun()
	{
		MenuOptionClicked allowed = new MenuOptionClicked(null);
		assertFalse(ItemMenu.block(allowed, state, id, true));
		state.start("PvM rebuild", List.of(), 0);
		assertFalse(ItemMenu.block(allowed, state, id, false));
		assertFalse(ItemMenu.block(allowed, state, -1, true));
		MenuOptionClicked blocked = new MenuOptionClicked(null);
		assertTrue(ItemMenu.block(blocked, state, id, true));
		assertTrue(blocked.isConsumed());
		UNLOCK.apply(state, id, "Helm", "exception");
		assertFalse(ItemMenu.block(allowed, state, id, true));
		assertFalse(allowed.isConsumed());
	}

	@Test
	public void goalTracksNewItemWithoutGrantingPermission()
	{
		state.start("PvM rebuild", List.of(), 0);
		assertFalse(state.catalog.contains(id));
		assertEquals(List.of(UNLOCK, ADD), options());
		ADD.apply(state, id, "Helm", "");
		assertTrue(state.catalog.contains(id));
		assertFalse(state.unlocked(id));
		assertEquals(List.of(UNLOCK, START_GRIND, REMOVE), options());
		START_GRIND.apply(state, id, "Helm", "");
		assertEquals(List.of(UNLOCK, STOP_GRIND, REMOVE), options());
		STOP_GRIND.apply(state, id, "Helm", "");
		REMOVE.apply(state, id, "Helm", "");
		assertEquals(List.of(UNLOCK, ADD), options());
	}

	@Test
	public void menuPermissionsRecordEmptyNotesAndConfirmEachChangeOnce()
	{
		state.start("Drop only", List.of(), 0);
		List<String> chat = new ArrayList<>();
		ADD.applyFromMenu(state, id, "Helm", chat::add);
		assertTrue(chat.isEmpty());
		UNLOCK.applyFromMenu(state, id, "Helm", chat::add);
		assertTrue(state.unlocked(id));
		assertEquals("", state.permissions.get(id).note);
		UNLOCK.applyFromMenu(state, id, "Helm", chat::add);
		LOCK.applyFromMenu(state, id, "Helm", chat::add);
		LOCK.applyFromMenu(state, id, "Helm", chat::add);
		assertFalse(state.unlocked(id));
		assertEquals("", state.permissions.get(id).note);
		assertEquals(List.of("Rebuild Mode: Unlocked Helm.", "Rebuild Mode: Re-locked Helm."), chat);
	}

	@Test
	public void manualDecisionsTrackOnceAndReplay()
	{
		state.start("Drop only", List.of(), 0);
		UNLOCK.apply(state, id, "Helm", "exception");
		assertEquals(List.of(LOCK, ADD), options());
		LOCK.apply(state, id, "Helm", "undo");
		Rebuild replay = new Rebuild();
		state.history.forEach(replay::apply);
		assertEquals(4, replay.history.size());
		assertEquals("exception", replay.history.get(2).note);
		assertEquals("undo", replay.permissions.get(id).note);
		assertFalse(replay.unlocked(id));
	}
}
