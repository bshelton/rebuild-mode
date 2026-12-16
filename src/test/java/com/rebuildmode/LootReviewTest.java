package com.rebuildmode;

import java.util.List;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class LootReviewTest
{
	private final Rebuild state = new Rebuild();
	private final LootSession loot = new LootSession();
	private final int id = Gear.STARTING_CATALOG.get(0);

	private View view()
	{
		return new View("Test", state, loot, Map.of(id, "Rune full helm"), Map.of(),
			action -> action.accept(state), query -> {}, (source, query, callback) -> {}, ids -> {});
	}

	private static boolean shows(LootReview panel, String text)
	{
		return DashboardTest.find(panel, JLabel.class).stream().anyMatch(l -> l.getText().contains(text));
	}

	@Test
	public void sessionSeparatesDroppedAndPickedUpFromWallet() throws Exception
	{
		state.start("PvM rebuild", List.of(), 500);
		loot.possessions.update(Possessions.Location.INVENTORY, Map.of(), Map.of(), 1, false, state);
		loot.receive(state, 2, 1000, "NPC", List.of(new LootSession.Stack(id, id, 2, 1000000, true)));
		loot.possessions.take(id, 3, true);
		loot.possessions.update(Possessions.Location.INVENTORY, Map.of(id, 1L), Map.of(id, 1L), 4, false, state);
		View current = view();
		assertEquals(500, current.balance);
		assertEquals(String.format("%,d", 2000000), current.loot);
		assertEquals(String.format("%,d", 1000000), current.picked);
		SwingUtilities.invokeAndWait(() ->
		{
			LootReview panel = new LootReview();
			panel.showView(current);
			assertTrue(shows(panel, "Rune full helm × 1"));
			assertTrue(shows(panel, "Picked up " + current.picked));
			assertFalse(shows(panel, "Awaiting confirmation"));
			panel.showView(null);
			assertFalse(shows(panel, "Rune full helm"));
		});
	}

	@Test
	public void uncollectedDropsNeverCreateAReviewQueue() throws Exception
	{
		state.start("PvM rebuild", List.of(), 0);
		for (int tick = 1; tick <= 229; tick++)
		{
			loot.receive(state, tick, tick, "Slayer", List.of(new LootSession.Stack(id, id, 1, 50, true)));
		}
		SwingUtilities.invokeAndWait(() ->
		{
			LootReview panel = new LootReview();
			panel.showView(view());
			assertTrue(shows(panel, "No matched pickups"));
			assertFalse(shows(panel, "Slayer"));
			assertFalse(DashboardTest.find(panel, javax.swing.JButton.class).stream()
				.anyMatch(button -> button.getText().contains("Confirm")));
		});
		assertEquals(0, state.balance);
		assertFalse(state.unlocked(id));
	}
}
