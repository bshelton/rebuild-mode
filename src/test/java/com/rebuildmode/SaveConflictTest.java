package com.rebuildmode;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class SaveConflictTest
{
	private static final String KEY = "rsprofile.test";
	private final Rebuild mac = new Rebuild();
	private final ProfileSync sync = new ProfileSync(null, KEY);
	private Rebuild pc;
	private String common;
	private String choice;

	private String pack(Rebuild state) throws IOException
	{
		return ProfileSync.pack(KEY, state.history);
	}

	@Before
	public void branch() throws IOException
	{
		mac.start("PvM rebuild", List.of(), 1000);
		common = pack(mac);
		pc = ProfileSync.unpack(KEY, common);
		mac.moveSavings("Boots", 200, false);
		pc.moveSavings("Whip", 500, false);
		pc.moveSavings("Bow", 100, false);
		assertSame(mac, sync.select(mac, Map.of("pc", pack(pc), "mac", pack(mac), "old", common)));
		assertEquals(ProfileSync.CONFLICT, sync.warning);
		assertEquals(2, sync.conflict.choices.size());
		choice = sync.conflict.decision(sync.conflict.choices.get(1));
	}

	@Test
	public void anotherClientChangingTheLocalFileInvalidatesReview() throws IOException
	{
		Rebuild current = ProfileSync.unpack(KEY, pack(mac));
		assertTrue(sync.conflict.sameLocal(current));
		current.moveSavings("Boots", 1, true);
		assertFalse(sync.conflict.sameLocal(current));
		assertFalse(sync.conflict.sameLocal(new Rebuild()));
	}

	@Test
	public void twoDescendantsOfSelectedSaveStillNeedReview() throws IOException
	{
		Rebuild other = ProfileSync.unpack(KEY, pack(pc));
		other.moveSavings("Bow", 10, true);
		pc.moveSavings("Whip", 10, true);
		ProfileSync next = new ProfileSync(null, KEY);
		next.select(pc, Map.of("old", pack(mac), "other", pack(other)), choice);
		assertEquals(ProfileSync.CONFLICT, next.warning);
	}

	@Test
	public void compareTipsIncludesSpendableBalance()
	{
		List<String> labels = sync.conflict.summaries();
		assertTrue(labels.get(0).startsWith("This computer"));
		assertTrue(labels.get(0).contains("800 available GP"));
		assertTrue(labels.get(1).contains("600 saved"));
	}

	@Test
	public void remoteWinsWithStaleSlotAndContinuesOnThirdMachine() throws IOException
	{
		ProfileSync next = new ProfileSync(null, KEY);
		Rebuild recovered = next.select(mac, Map.of("pc", pack(pc), "mac", pack(mac)), choice);
		assertNull(next.warning);
		assertEquals(pack(pc), pack(recovered));
		recovered.moveSavings("Bow", 50, true);
		Rebuild third = next.select(new Rebuild(), Map.of("mac", pack(mac), "pc", pack(recovered)), choice);
		assertEquals(pack(recovered), pack(third));
		assertEquals(450, third.availableGp());
		assertNull(next.warning);
	}

	@Test
	public void shorterLocalSaveCanWinOnOtherComputer() throws IOException
	{
		String keepLocal = sync.conflict.decision(mac);
		ProfileSync other = new ProfileSync(null, KEY);
		assertEquals(pack(mac), pack(other.select(pc, Map.of("mac", pack(mac)), keepLocal)));
		assertNull(other.warning);
	}

	@Test
	public void newEventsOnRejectedBranchRequireFreshDecision() throws IOException
	{
		mac.moveSavings("Boots", 20, true);
		ProfileSync next = new ProfileSync(null, KEY);
		assertSame(mac, next.select(mac, Map.of("pc", pack(pc)), choice));
		assertEquals(ProfileSync.CONFLICT, next.warning);
	}

	@Test
	public void unrelatedOrDamagedChoiceCannotSelectSave() throws IOException
	{
		for (String invalid : List.of("broken", "-1:a:b", choice + "x", "123456:a:b"))
		{
			ProfileSync next = new ProfileSync(null, KEY);
			assertSame(mac, next.select(mac, Map.of("pc", pack(pc)), invalid));
			assertEquals(ProfileSync.CONFLICT, next.warning);
		}
	}

	@Test
	public void thirdBranchAndInvalidDataCannotBeHidden() throws IOException
	{
		Rebuild other = ProfileSync.unpack(KEY, common);
		other.clearRun();
		ProfileSync next = new ProfileSync(null, KEY);
		assertSame(mac, next.select(mac, Map.of("pc", pack(pc), "third", pack(other)), choice));
		assertEquals(3, next.conflict.choices.size());
		ProfileSync invalid = new ProfileSync(null, KEY);
		assertSame(mac, invalid.select(mac, Map.of("pc", pack(pc), "third", "!"), choice));
		assertEquals(ProfileSync.INVALID, invalid.warning);
		assertNull(invalid.conflict);
	}
}
