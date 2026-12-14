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
	public void start()
	{
		state = new Rebuild();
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
	public void explicitKillMessagesDoNotImportTotalsOrOfflineGaps() throws Exception
	{
		kc("Zulrah", 400);
		action(GRIND, HELM);
		assertFalse(kc("Zulrah", 400));
		assertTrue(state.grinds.message(state, "Your <col=fff000>Zulrah</col> kill count is: 1,200."));
		assertFalse(kc("ZULRAH", 1200));
		assertFalse(kc("Zulrah", 1199));
		assertFalse(state.grinds.message(state, "Your Chambers of Xeric completion count is: 5."));
		assertFalse(state.grinds.message(state, "Your Zulrah kill count is: 99999999999999999999999."));
		assertEquals(1, goal().getSession().getKills());
		reload();
		assertEquals(0, goal().getSession().getKills());
		assertFalse(kc("Zulrah", 1200));
		assertTrue(kc("Zulrah", 1300));
		assertEquals(2, goal().getTotal().getKills());
		assertEquals(1, goal().getSession().getKills());
	}

	@Test
	public void activityAndRateApplyOnlyToMatchingObservations()
	{
		action(GRIND, HELM);
		state.apply(Grinds.settings(HELM, " General  Graardor ", 20, 2, false));
		assertTrue(goal().probability().isEmpty());
		kc("General Graardor", 1);
		kc("General Graardor", 2);
		kc("Zulrah", 500);
		assertEquals("75.00%", goal().probability());
		assertEquals(2, goal().getTotal().getKills());
		state.apply(Grinds.settings(HELM, "zulrah", 0, 0, false));
		assertEquals(1, goal().getTotal().getKills());
		state.apply(Grinds.settings(HELM, "", 0, 0, false));
		assertEquals(3, goal().getTotal().getKills());
		assertTrue(goal().probability().isEmpty());
	}

	@Test
	public void oneLootEventWithManyStacksNeverCreatesKcOrGp() throws Exception
	{
		action(GRIND, HELM);
		state.apply(Grinds.settings(HELM, "Zulrah", 0, 0, false));
		List<LootSession.Stack> loot = List.of(new LootSession.Stack(HELM, HELM, 2, 50, true),
			new LootSession.Stack(BODY, BODY, 1, 0, true));
		assertTrue(session.receive(state, 1, 100, "Zulrah", loot));
		assertFalse(session.receive(state, 1, 101, "ZULRAH", loot));
		session.receive(state, 2, 102, "Vorkath", loot);
		assertEquals(1, goal().getTotal().getDrops());
		assertEquals("100 + unknown", goal().getTotal().estimate());
		assertEquals("Not tracked", goal().getTotal().kc());
		assertEquals(0, state.balance);
		reload();
		assertFalse(session.receive(state, 1, 100, "Zulrah", loot));
		assertEquals(1, goal().getTotal().getDrops());
		assertEquals(0, goal().getSession().getDrops());
	}

	@Test
	public void switchingPausingAndReorderingRetainGoalBaselines() throws Exception
	{
		action(GRIND, HELM);
		state.apply(Rebuild.Event.action(ACTIVE_TICKS, HELM, 50, "", ""));
		kc("Zulrah", 1);
		action(PAUSE, HELM);
		kc("Zulrah", 2);
		action(GOAL, BODY);
		action(GRIND, BODY);
		kc("Zulrah", 3);
		action(GRIND, HELM);
		kc("Zulrah", 4);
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
		kc("Zulrah", 4);
		action(RESET_GRIND_SESSION, HELM);
		kc("Zulrah", 5);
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
			assertTrue(DashboardTest.find(panel, JLabel.class).stream().anyMatch(l -> "Not tracked".equals(l.getText())));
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
