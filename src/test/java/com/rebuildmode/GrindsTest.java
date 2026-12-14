package com.rebuildmode;

import java.awt.Component;
import java.awt.Container;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;
import org.junit.Before;
import org.junit.Test;
import static com.rebuildmode.Rebuild.Kind.*;
import static org.junit.Assert.*;

public class GrindsTest
{
	private static final int HELM = ItemID.RUNE_FULL_HELM;
	private static final int BODY = ItemID.RUNE_PLATEBODY;
	private Rebuild state;
	private LootSession session;

	@Before
	public void start() throws Exception
	{
		state = new Rebuild(DropSources.load());
		session = new LootSession();
		state.start("PvM rebuild", List.of(), 0);
		action(GOAL, HELM);
	}

	private void action(Rebuild.Kind kind, int id)
	{
		state.apply(Rebuild.Event.action(kind, id, 0, "", ""));
	}

	private Grinds.Goal goal()
	{
		return state.grinds.snapshot(state).get(0);
	}

	private void reload() throws Exception
	{
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		state = ProfileStore.decode(new StringReader(out.toString()), "test");
		session = new LootSession();
		state.grinds.newSession();
	}

	private boolean kc(String source, int count)
	{
		return state.grinds.message(state, "Your " + source + " kill count is: <col=ff0000>" + count + "</col>.");
	}

	@Test
	public void bloodShardGrindIgnoresGryphonChatAndLootButKeepsLootValue() throws Exception
	{
		action(REMOVE_GOAL, HELM);
		int shard = ItemID.BLOOD_SHARD;
		action(TRACK, shard);
		action(GOAL, shard);
		action(GRIND, shard);
		List<LootSession.Stack> drops = List.of(new LootSession.Stack(HELM, HELM, 1, 100, true));
		assertTrue(kc("Shellbane Gryphon", 15));
		assertTrue(session.receive(state, 1, 100, "Shellbane Gryphon", drops));
		assertEquals("0 KC", view().grindProgress);
		assertEquals(100, goal().getTotal().getValue());
		assertTrue(session.receive(state, 2, 200, " VYREWATCH  Sentinel ", drops));
		assertEquals("1 KC", view().grindProgress);
		assertEquals("60.0", ProgressOverlay.killsPerHour(goal(), 100));
		state.apply(Grinds.settings(shard, "Shellbane Gryphon", 10, 100, false));
		assertFalse(goal().tracksKc());
		assertEquals(0, goal().getTotal().getKills());
		assertEquals("", goal().probability());
		assertEquals("—", ProgressOverlay.killsPerHour(goal(), 100));
		state.apply(Grinds.settings(shard, "", 10, 0, false));
		reload();
		assertEquals("1 / 10 KC", view().grindProgress);
		assertEquals("0", view().sessionKc);
		assertEquals(2, goal().getTotal().getDrops());
		assertEquals(200, goal().getTotal().getValue());
	}

	@Test
	public void missingTableNeverCountsUnrelatedKills()
	{
		state = new Rebuild();
		state.start("PvM rebuild", List.of(), 0);
		action(GOAL, HELM);
		action(GRIND, HELM);
		kc("Shellbane Gryphon", 1);
		assertEquals("KC unavailable", view().grindProgress);
		assertEquals(0, goal().getTotal().getKills());
	}

	@Test
	public void eligibleBossMessageStillCountsWithoutLoot()
	{
		action(GRIND, HELM);
		assertTrue(kc("Cerberus", 23));
		assertTrue(kc("Zulrah", 40));
		assertEquals("1 KC", view().grindProgress);
		assertEquals("1", view().sessionKc);
	}

	@Test
	public void sessionRateIncludesUncheckpointedTicksAndResetsWithSession() throws Exception
	{
		action(GRIND, HELM);
		assertEquals("—", ProgressOverlay.killsPerHour(goal(), 0));
		assertEquals("0.0", ProgressOverlay.killsPerHour(goal(), 10));
		state.apply(Grinds.settings(HELM, "Cerberus", 0, 0, false));
		kc("Cerberus", 3);
		kc("Cerberus", 4);
		kc("Vorkath", 1);
		state.apply(Rebuild.Event.action(ACTIVE_TICKS, HELM, 150, "", ""));
		assertEquals("60.0", ProgressOverlay.killsPerHour(goal(), 50));
		action(RESET_GRIND_SESSION, HELM);
		assertEquals("—", ProgressOverlay.killsPerHour(goal(), 0));
		kc("Cerberus", 5);
		assertEquals("150.0", ProgressOverlay.killsPerHour(goal(), 40));
		reload();
		assertEquals("0.0", ProgressOverlay.killsPerHour(goal(), 10));
	}

	@Test
	public void explicitKillMessagesDoNotImportTotalsOrOfflineGaps() throws Exception
	{
		kc("Cerberus", 400);
		action(GRIND, HELM);
		assertFalse(kc("Cerberus", 400));
		assertTrue(state.grinds.message(state, "Your <col=fff000>Cerberus</col> kill count is: 1,200."));
		assertFalse(kc("CERBERUS", 1200));
		assertFalse(kc("Cerberus", 1199));
		assertFalse(state.grinds.message(state, "Your Chambers of Xeric completion count is: 5."));
		assertFalse(state.grinds.message(state, "Your Cerberus kill count is: 99999999999999999999999."));
		assertEquals(1, goal().getSession().getKills());
		reload();
		assertEquals(0, goal().getSession().getKills());
		assertFalse(kc("Cerberus", 1200));
		assertTrue(kc("Cerberus", 1300));
		assertEquals(2, goal().getTotal().getKills());
		assertEquals(1, goal().getSession().getKills());
	}

	@Test
	public void activityAndRateApplyOnlyToMatchingObservations()
	{
		action(GRIND, HELM);
		state.apply(Grinds.settings(HELM, " Abyssal  Sire ", 20, 2, false));
		assertTrue(goal().probability().isEmpty());
		kc("Abyssal Sire", 1);
		kc("Abyssal Sire", 2);
		kc("Cerberus", 500);
		assertEquals("75.00%", goal().probability());
		assertEquals(2, goal().getTotal().getKills());
		state.apply(Grinds.settings(HELM, "cerberus", 0, 0, false));
		assertEquals(1, goal().getTotal().getKills());
		state.apply(Grinds.settings(HELM, "", 0, 0, false));
		assertEquals(3, goal().getTotal().getKills());
		assertTrue(goal().probability().isEmpty());
	}

	@Test
	public void oneLootEventWithManyStacksCountsOnceWithoutCreditingGp() throws Exception
	{
		action(GRIND, HELM);
		state.apply(Grinds.settings(HELM, "Cerberus", 0, 0, false));
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(HELM, HELM, 2, 50, true),
			new LootSession.Stack(BODY, BODY, 1, 0, true));
		assertTrue(session.receive(state, 1, 100, "Cerberus", loot));
		assertFalse(session.receive(state, 1, 101, "CERBERUS", loot));
		session.receive(state, 2, 102, "Vorkath", loot);
		assertEquals(1, goal().getTotal().getDrops());
		assertEquals("100 + unknown", goal().getTotal().estimate());
		assertEquals("1", goal().getTotal().kc());
		assertEquals(0, state.balance);
		reload();
		assertFalse(session.receive(state, 1, 100, "Cerberus", loot));
		assertEquals(1, goal().getTotal().getDrops());
		assertEquals(0, goal().getSession().getDrops());
		assertEquals(1, goal().getTotal().getKills());
		assertEquals(0, goal().getSession().getKills());
	}

	@Test
	public void pairsChatAndLootInEitherOrderWithoutCountingOlderLoot() throws Exception
	{
		action(GRIND, HELM);
		state.apply(new Rebuild.Event(100, GRIND_LOOT, HELM, 0, 10, "legacy", "cerberus"));
		assertEquals("0 KC", view().grindProgress);
		assertEquals("0", view().sessionKc);
		state.apply(new Rebuild.Event(200, BOSS_KC, HELM, HELM, 50, "cerberus", "cerberus"));
		state.apply(new Rebuild.Event(800, GRIND_LOOT, HELM, 0, 10, "npc/a", "cerberus"));
		state.apply(new Rebuild.Event(1000, GRIND_LOOT, HELM, 0, 10, "npc/b", "cerberus"));
		state.apply(new Rebuild.Event(1500, BOSS_KC, HELM, HELM, 51, "cerberus", "cerberus"));
		assertEquals("2 KC", view().grindProgress);
		assertEquals("2", view().sessionKc);
		assertEquals(3, goal().getTotal().getDrops());
		reload();
		assertEquals("2 KC", view().grindProgress);
		assertEquals("0", view().sessionKc);
	}

	@Test
	public void separateSourcesAndExpiredObservationsCountIndependently()
	{
		action(GRIND, HELM);
		state.apply(new Rebuild.Event(100, BOSS_KC, HELM, HELM, 1, "cerberus", "cerberus"));
		state.apply(new Rebuild.Event(200, GRIND_LOOT, HELM, 0, 10, "npc/a", "gargoyle"));
		state.apply(new Rebuild.Event(6000, GRIND_LOOT, HELM, 0, 10, "npc/b", "cerberus"));
		assertEquals("3 KC", view().grindProgress);
		action(PAUSE, HELM);
		session.receive(state, 1, 6100, "Gargoyle", List.of(new LootSession.Stack(HELM, HELM, 1, 1, true)));
		action(GRIND, HELM);
		assertEquals("3 KC", view().grindProgress);
		state.apply(Grinds.settings(HELM, "Gargoyle", 10, 0, false));
		assertEquals("1 / 10 KC", view().grindProgress);
	}

	@Test
	public void switchingPausingAndReorderingRetainGoalBaselines() throws Exception
	{
		action(GRIND, HELM);
		state.apply(Rebuild.Event.action(ACTIVE_TICKS, HELM, 50, "", ""));
		kc("Cerberus", 1);
		action(PAUSE, HELM);
		kc("Cerberus", 2);
		action(GOAL, BODY);
		action(GRIND, BODY);
		kc("Cerberus", 3);
		action(GRIND, HELM);
		kc("Cerberus", 4);
		assertEquals(2, goal().getTotal().getKills());
		assertEquals(50, goal().getSessionTicks());
		reload();
		assertEquals(0, goal().getSessionTicks());
		assertEquals(50, goal().getTicks());
		action(PRIORITIZE, BODY);
		assertEquals(BODY, goal().getId());
		assertEquals(1, goal().getTotal().getKills());
		assertEquals(HELM, state.grind);
	}

	@Test
	public void automaticCompletionIsOptionalAndRequiresPermission() throws Exception
	{
		state.apply(Grinds.settings(HELM, "", -1000000, 0, true));
		action(GRIND, HELM);
		state.apply(Rebuild.Event.action(ADJUST_GP, 0, 1000000, "", "Credit"));
		assertEquals(HELM, state.grind);
		assertFalse(goal().isCompleted());
		action(MANUAL_UNLOCK, HELM);
		reload();
		assertTrue(goal().isCompleted());
		assertTrue(state.goals.isEmpty());
		assertEquals(0, state.grind);
		action(GOAL, BODY);
		action(MANUAL_UNLOCK, BODY);
		assertFalse(goal().isCompleted());
		state.clearRun();
		assertTrue(state.grinds.snapshot(state).isEmpty());
	}

	@Test
	public void resettingOneSessionAndRepeatingAGoalPreservesCompletedTotals() throws Exception
	{
		action(GRIND, HELM);
		kc("Cerberus", 4);
		action(RESET_GRIND_SESSION, HELM);
		kc("Cerberus", 5);
		assertEquals(1, goal().getSession().getKills());
		assertEquals(2, goal().getTotal().getKills());
		action(COMPLETE_GOAL, HELM);
		action(GOAL, HELM);
		reload();
		assertEquals(0, goal().getTotal().getKills());
		Grinds.Goal finished = state.grinds.snapshot(state).get(1);
		assertTrue(finished.isCompleted());
		assertEquals(2, finished.getTotal().getKills());
		assertNotEquals(finished.getKey(), goal().getKey());
	}

	@Test
	public void staleEditorCannotChangeReplacementGoal()
	{
		Grinds.Goal old = goal();
		action(REMOVE_GOAL, HELM);
		action(GOAL, HELM);
		try
		{
			state.grinds.change(state, old, Grinds.settings(HELM, "boss", 10, 0, true));
			fail();
		}
		catch (IllegalArgumentException expected)
		{
			assertEquals(0, goal().getTarget());
		}
	}

	@Test
	public void ownedUnknownAbsentAndHybridFilters()
	{
		ItemEquipmentStats stats = ItemEquipmentStats.builder().slot(EquipmentInventorySlot.HEAD.getSlotIdx())
			.astab(3).amagic(2).arange(-2).build();
		GearFilter gear = GearFilter.of(new ItemStats(true, 0, 0, stats));
		Possessions.Snapshot partial = new Possessions.Snapshot(Map.of(HELM, 1L), Map.of(), null);
		assertTrue(gear.matches("Head", 1, 1, partial, HELM));
		assertTrue(gear.matches("Head", 3, 1, partial, HELM));
		assertFalse(gear.matches("Head", 2, 1, partial, HELM));
		assertFalse(gear.matches("Weapon", 0, 1, partial, HELM));
		assertTrue(GearFilter.UNKNOWN.matches("Unknown", 0, 3, partial, BODY));
		assertFalse(gear.matches("All slots", 0, 2, partial, BODY));
		assertTrue(gear.matches("All slots", 0, 2, new Possessions.Snapshot(Map.of(), Map.of(), Map.of()), BODY));
	}

	@Test
	public void goalsPanelCanStartAndPauseTheSelectedItem() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalsPanel panel = new GoalsPanel(() -> {}, id -> {});
			panel.showView(view());
			DashboardTest.find(panel, JButton.class).stream().filter(b -> "Start grind".equals(b.getText())).findFirst().get().doClick(0);
			assertEquals(HELM, state.grind);
			panel.showView(view());
			assertTrue(DashboardTest.find(panel, JLabel.class).stream().anyMatch(l -> "0".equals(l.getText())));
			DashboardTest.find(panel, JButton.class).stream().filter(b -> "Pause".equals(b.getText())).findFirst().get().doClick(0);
			assertEquals(0, state.grind);
			panel.showView(null);
		});
	}

	private static void layout(Container parent)
	{
		parent.doLayout();
		for (Component child : parent.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}

	@Test
	public void longActivityStaysWithinNarrowViewport() throws Exception
	{
		state.apply(Grinds.settings(HELM, "A very long activity name with a high denominator for the displayed drop chance",
			100, 100000, false));
		SwingUtilities.invokeAndWait(() ->
		{
			GoalsPanel panel = new GoalsPanel(() -> {}, id -> {});
			panel.showView(view());
			panel.setSize(690, 320);
			layout(panel);
			JViewport viewport = DashboardTest.find(panel, JViewport.class).get(0);
			assertTrue(viewport.getWidth() > 0);
			assertEquals(viewport.getWidth(), viewport.getView().getWidth());
			JButton remove = DashboardTest.find(panel, JButton.class).stream()
				.filter(b -> "Remove".equals(b.getText())).findFirst().get();
			assertTrue(remove.getWidth() > 0);
			assertTrue(SwingUtilities.convertPoint(remove, remove.getWidth(), 0, viewport).x <= viewport.getWidth());
		});
	}

	private View view()
	{
		return new View("Test", state, session, Map.of(HELM, "Helm"), Map.of(),
			action -> action.accept(state), q -> {}, (source, query, cb) -> {}, ids -> {});
	}
}
