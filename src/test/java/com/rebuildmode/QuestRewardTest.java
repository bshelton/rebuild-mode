package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

public class QuestRewardTest
{
	private final Rebuild state = new Rebuild();

	private List<Reward> bloodMoon()
	{
		return QuestReward.scan(state, q -> q == Quest.THE_BLOOD_MOON_RISES
			? QuestState.FINISHED : QuestState.IN_PROGRESS);
	}

	@Test
	public void completedQuestGrantsTwoRewardsAndNoWealth() throws Exception
	{
		assertTrue(bloodMoon().isEmpty());
		state.start("PvM rebuild", List.of(), 123);
		assertTrue(QuestReward.scan(state, q -> QuestState.NOT_STARTED).isEmpty());
		assertEquals(2, bloodMoon().size());
		assertFalse(state.unlocked(ItemID.SUNSPEAR));
		bloodMoon().forEach(reward -> reward.grant(state));
		assertTrue(bloodMoon().isEmpty());
		StringWriter out = new StringWriter();
		ProfileStore.encode(out, "profile", state.history);
		Rebuild replay = ProfileStore.decode(new StringReader(out.toString()), "profile");
		assertTrue(replay.unlocked(ItemID.SUNSPEAR));
		assertTrue(replay.unlocked(ItemID.HALLOWED_FLAIL));
		assertEquals("The Blood Moon Rises", replay.permissions.get(ItemID.SUNSPEAR).note);
		assertEquals(123, replay.balance);
		assertTrue(replay.lots.isEmpty());
	}

	@Test
	public void partialSelectionAndStalePreviewRespectManualLocks()
	{
		state.start("Drop only", List.of(), 0);
		Reward spear = bloodMoon().stream().filter(r -> r.id == ItemID.SUNSPEAR).findFirst().get();
		spear.grant(state);
		assertFalse(state.unlocked(ItemID.HALLOWED_FLAIL));
		ItemAction.LOCK.apply(state, spear.id, "Sunspear", "challenge");
		spear.grant(state);
		assertFalse(state.unlocked(spear.id));
		assertEquals(1, bloodMoon().size());
		assertEquals(ItemID.HALLOWED_FLAIL, bloodMoon().get(0).id);
		state.clearRun();
		assertTrue(bloodMoon().isEmpty());
	}

	@Test
	public void scanWorksOnSingleEquipmentPage() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			AtomicReference<View> scanned = new AtomicReference<>();
			Dashboard dashboard = new Dashboard(null, scanned::set, ignored -> {});
			View view = DashboardTest.fixture();
			dashboard.update(view, "");
			JButton scan = DashboardTest.find(dashboard.content(), JButton.class).stream()
				.filter(button -> "Scan quest rewards".equals(button.getText())).findFirst().get();
			assertTrue(scan.getParent().isVisible());
			scan.doClick(0);
			assertSame(view, scanned.get());
		});
	}
}
