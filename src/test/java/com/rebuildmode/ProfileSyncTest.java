package com.rebuildmode;

import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProfileSyncTest
{
	private static final String KEY = "rsprofile.test";
	private final ProfileSync sync = new ProfileSync(null, KEY);

	private static Rebuild start()
	{
		Rebuild state = new Rebuild();
		state.start("PvM rebuild", List.of(Gear.STARTING_CATALOG.get(0)), 123);
		return state;
	}

	private static void adjust(Rebuild state, long amount)
	{
		state.apply(new Rebuild.Event(100, Rebuild.Kind.ADJUST_GP, 0, 0, amount, "", "manual"));
	}

	private static String pack(Rebuild state) throws IOException
	{
		return ProfileSync.pack(KEY, state.history);
	}

	@Test
	public void walletHandoffPreservesOldBalanceAndNewNetEarnings() throws IOException
	{
		Rebuild pc = start();
		int id = net.runelite.api.gameval.ItemID.DRAGON_BONES;
		pc.observe(Rebuild.Event.action(Rebuild.Kind.LOOT, id, 10, "legacy", "Dragon"));
		pc.confirmPickup("legacy", 10);
		String old = pack(pc);
		Rebuild mac = ProfileSync.unpack(KEY, old);
		assertEquals(123, mac.availableGp());
		Rebuild.Event drop = Rebuild.Event.action(Rebuild.Kind.LOOT, id, 10, "current", "Dragon");
		mac.observe(drop);
		mac.collect(drop, 4, 500);
		mac.chargeSupplies(125);
		Rebuild back = sync.select(pc, Map.of("pc", old, "mac", pack(mac)));
		assertEquals(1998, back.availableGp());
		assertEquals(2000, back.lots.get("current").getCreditedGp());
		try
		{
			back.collect(drop, 4, 800);
			fail("A second pickup credit must be rejected");
		}
		catch (IllegalArgumentException expected)
		{
			// The original pickup already consumed this reference.
		}
		assertEquals(1998, back.availableGp());
	}

	@Test
	public void migrateAndSwitchBack() throws IOException
	{
		Rebuild first = start();
		assertSame(first, sync.select(first, Map.of()));
		String original = pack(first);
		Rebuild second = sync.select(new Rebuild(), Map.of("a", original));
		assertEquals(first.permissions.keySet(), second.permissions.keySet());
		assertEquals(original, pack(second));
		adjust(second, 200);
		String updated = pack(second);
		Rebuild back = sync.select(first, Map.of("a", original, "b", updated));
		assertEquals(323, back.balance);
		assertEquals(updated, pack(back));
		assertSame(back, sync.select(back, Map.of("a", original)));
		assertNull(sync.warning);
	}

	@Test
	public void sameLengthDifferentAmountsKeepLocal() throws IOException
	{
		Rebuild local = start();
		Rebuild other = ProfileSync.unpack(KEY, pack(local));
		adjust(local, 1);
		adjust(other, 2);
		assertSame(local, sync.select(local, Map.of("b", pack(other))));
		assertEquals(ProfileSync.CONFLICT, sync.warning);
		assertEquals(124, local.balance);
	}

	@Test
	public void longerDivergentCopyCannotWinOnFreshComputer() throws IOException
	{
		Rebuild a = start();
		Rebuild b = ProfileSync.unpack(KEY, pack(a));
		adjust(a, 1);
		adjust(b, 2);
		adjust(b, 3);
		Rebuild empty = new Rebuild();
		assertSame(empty, sync.select(empty, Map.of("a", pack(a), "b", pack(b))));
		assertEquals(ProfileSync.CONFLICT, sync.warning);
	}

	@Test
	public void damagedOrWrongCharacterDataNeverReplacesLocal() throws IOException
	{
		Rebuild local = start();
		String encoded = pack(local);
		for (String invalid : List.of("!", encoded.substring(0, encoded.length() - 8),
			ProfileSync.pack("rsprofile.other", local.history), "A".repeat(ProfileSync.MAX_VALUE + 1)))
		{
			ProfileSync attempt = new ProfileSync(null, KEY);
			assertSame(local, attempt.select(local, Map.of("a", invalid)));
			assertEquals(ProfileSync.INVALID, attempt.warning);
		}
	}

	@Test
	public void uncompressedBudgetCountsUtf8BytesEvenWhenNotesCompressWell() throws IOException
	{
		Rebuild local = start();
		String note = "é".repeat(2 * 1024 * 1024);
		adjustWithNote(local, note);
		assertEquals(124, ProfileSync.unpack(KEY, pack(local)).balance);
		adjustWithNote(local, note);
		assertNull(pack(local));
		assertEquals(125, local.balance);
	}

	private static void adjustWithNote(Rebuild state, String note)
	{
		state.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, 1, "", note));
	}

	@Test
	public void oversizedHistoryIsNeverTruncated() throws IOException
	{
		Rebuild local = start();
		byte[] bytes = new byte[ProfileSync.MAX_VALUE];
		new Random(1).nextBytes(bytes);
		local.apply(Rebuild.Event.action(Rebuild.Kind.ADJUST_GP, 0, 1, "",
			Base64.getEncoder().encodeToString(bytes)));
		assertNull(pack(local));
		assertEquals(124, local.balance);
	}
}
