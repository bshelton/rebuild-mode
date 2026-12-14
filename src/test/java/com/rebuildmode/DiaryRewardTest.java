package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static net.runelite.api.gameval.ItemID.*;
import static net.runelite.api.gameval.VarbitID.*;
import static org.junit.Assert.*;

public class DiaryRewardTest
{
	@Test
	public void everyTierHasADistinctRewardAndOnlyHighestIsOffered()
	{
		Set<Integer> flags = new HashSet<>();
		assertTrue(DiaryReward.scan(flag ->
		{
			assertTrue(flags.add(flag));
			return 0;
		}).isEmpty());
		assertEquals(48, flags.size());
		Set<Integer> ids = new HashSet<>();
		for (int flag : flags)
		{
			List<Reward> tier = DiaryReward.scan(id -> id == flag ? 1 : 0);
			assertEquals(1, tier.size());
			assertEquals(flag, tier.get(0).reference);
			assertTrue(ids.add(tier.get(0).id));
		}
		List<Reward> all = DiaryReward.scan(flag -> 1);
		assertEquals(12, all.size());
		assertTrue(all.stream().allMatch(r -> r.label.endsWith("(Elite)")));
		List<Reward> partial = DiaryReward.scan(flag -> flag == ATJUN_MED_DONE || flag == ATJUN_EASY_DONE
			|| flag == KOUREND_DIARY_HARD_COMPLETE ? 1 : 0);
		assertEquals(2, partial.size());
		assertEquals(ATJUN_GLOVES_MED, partial.get(0).id);
		assertEquals(ZEAH_BLESSING_HARD, partial.get(1).id);
		assertTrue(Gear.matches(null, ZEAH_BLESSING_HARD));
	}

	@Test
	public void setupAndActiveGrantsReplayWithoutWealthOrOverridingLocks() throws Exception
	{
		Rebuild state = new Rebuild();
		state.startRun("Drop only", List.of(new StartingItems.Choice(ARDY_CAPE_EASY, "Cloak",
			StartingItems.Source.DIARY)), 123);
		Reward reward = DiaryReward.scan(flag -> flag == VARROCK_DIARY_MEDIUM_COMPLETE ? 1 : 0).get(0);
		assertFalse(state.unlocked(reward.id));
		reward.grant(state);
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "test", state.history);
		Rebuild loaded = ProfileStore.decode(new StringReader(out.toString()), "test");
		assertEquals(Rebuild.Kind.DIARY_REWARD, loaded.permissions.get(ARDY_CAPE_EASY).kind);
		assertTrue(loaded.unlocked(VARROCK_ARMOUR_MEDIUM));
		assertEquals("Varrock (Medium)", loaded.permissions.get(VARROCK_ARMOUR_MEDIUM).note);
		assertEquals(123, loaded.balance);
		assertTrue(loaded.lots.isEmpty());
		ItemAction.LOCK.apply(loaded, reward.id, "Armour", "challenge");
		reward.grant(loaded);
		assertFalse(loaded.unlocked(reward.id));
	}

	@Test
	public void bothScanEntryPointsAreAvailable() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			View view = DashboardTest.fixture();
			AtomicReference<View> scanned = new AtomicReference<>();
			Dashboard dashboard = new Dashboard(null, ignored -> fail(), scanned::set);
			dashboard.update(view, "");
			DashboardTest.find(dashboard.content(), JButton.class).stream()
				.filter(b -> "Scan diary rewards".equals(b.getText())).findFirst().get().doClick(0);
			assertSame(view, scanned.get());
			RunSetup setup = new RunSetup(view);
			JComboBox<?> sources = DashboardTest.find(setup, JComboBox.class).get(0);
			sources.setSelectedItem("Achievement diaries");
			assertEquals("Achievement diaries", sources.getSelectedItem());
			assertTrue(DashboardTest.find(setup, JButton.class).stream().anyMatch(b -> "Scan".equals(b.getText())));
		});
	}
}
