package com.rebuildmode;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class EventJournalTest
{
	@Test
	public void partialAndFullPagesCanBeSavedAfterMoreAppends() throws Exception
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(), 0);
		List<Rebuild.Event> initial = state.historySnapshot();
		for (int i = 1; i < 256; i++)
		{
			state.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, 1, "", "income"));
		}
		List<Rebuild.Event> full = state.historySnapshot();
		for (int i = 0; i < 800; i++)
		{
			state.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, 1, "", "income"));
		}
		List<Rebuild.Event> latest = state.historySnapshot();
		assertEquals(1, initial.size());
		assertEquals(256, full.size());
		assertEquals(1056, latest.size());
		assertSame(latest, state.historySnapshot());
		for (List<Rebuild.Event> events : List.of(initial, full, latest))
		{
			assertEquals(state.history.subList(0, events.size()), events);
			StringWriter encoded = new StringWriter();
			ProfileStore.encode(encoded, "test", events);
			Rebuild replay = ProfileStore.decode(new StringReader(encoded.toString()), "test");
			assertEquals(events.size() - 1, replay.balance);
		}
	}

	@Test(expected = UnsupportedOperationException.class)
	public void publishedPageCannotBeMutated()
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(), 0);
		state.historySnapshot().clear();
	}
}
