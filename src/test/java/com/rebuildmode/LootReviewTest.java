package com.rebuildmode;

import java.util.List;
import java.util.Map;
import javax.swing.JComboBox;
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
	public void viewSeparatesPendingFromConfirmedAndClearsOnLogout() throws Exception
	{
		state.start("PvM rebuild", List.of(), 0);
		loot.receive(state, 3, 1000, "Test NPC", List.of(new LootSession.Stack(id, id, 4, 50, true)));
		String ref = state.pending.keySet().iterator().next();
		SwingUtilities.invokeAndWait(() ->
		{
			LootReview panel = new LootReview();
			View before = view();
			panel.showView(before);
			assertTrue(shows(panel, "Rune full helm × 4"));
			assertTrue(shows(panel, "Awaiting confirmation"));
			javax.swing.JButton dismiss = DashboardTest.find(panel, javax.swing.JButton.class).stream()
				.filter(b -> b.getText().equals("Dismiss all matching (1)")).findFirst().get();
			assertTrue(dismiss.isVisible());
			javax.swing.JTextField filter = DashboardTest.find(panel, javax.swing.JTextField.class).get(0);
			filter.setText("bones");
			assertFalse(dismiss.isVisible());
			filter.setText("");
			state.confirmPickup(ref, 2);
			assertTrue(before.lots.isEmpty());
			panel.showView(view());
			assertTrue(shows(panel, "No drops awaiting review"));
			assertFalse(dismiss.isVisible());
			DashboardTest.find(panel, JComboBox.class).get(0).setSelectedIndex(1);
			assertTrue(shows(panel, "2 of 2 eligible"));
			state.apply(Rebuild.Event.action(Rebuild.Kind.REMOVE_LOOT, id, 1, ref, "lost"));
			panel.showView(view());
			assertTrue(shows(panel, "1 of 2 eligible"));
			panel.showView(null);
			assertFalse(shows(panel, "Rune full helm"));
		});
	}
}
