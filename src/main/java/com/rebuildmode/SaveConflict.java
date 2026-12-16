package com.rebuildmode;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

// Only built for divergent, fully replayed histories on the profile I/O queue.
final class SaveConflict
{
	private final List<Rebuild> candidates;
	final List<Rebuild> choices = new ArrayList<>();
	private final Rebuild local;

	SaveConflict(Rebuild local, List<Rebuild> candidates)
	{
		this.local = local;
		this.candidates = candidates;
		// Show only the tip of each branch. A shorter prefix cannot add progress.
		for (Rebuild state : candidates)
		{
			if (!state.history.isEmpty() && candidates.stream().noneMatch(other ->
				other.history.size() > state.history.size() && ProfileSync.compatible(state.history, other.history))
				&& choices.stream().noneMatch(other -> ProfileSync.compatible(state.history, other.history)))
			{
				choices.add(state);
			}
		}
	}

	boolean sameLocal(Rebuild current)
	{
		return current.history.size() == local.history.size() && ProfileSync.compatible(current.history, local.history);
	}

	List<String> summaries()
	{
		return choices.stream().map(state ->
		{
			String origin = state == local ? "This computer" : "Synced copy";
			Rebuild.Event last = state.history.get(state.history.size() - 1);
			String when = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(new Date(last.time));
			String details = state.run == 0 ? "Run cleared" : state.rule + " · "
				+ state.catalog.stream().filter(state::unlocked).count() + "/" + state.catalog.size() + " unlocked";
			if (state.wallet())
			{
				details += String.format(" · %,d available GP · %,d saved", state.availableGp(), state.savedGp);
			}
			String grind = state.grinds.snapshot(state).stream().filter(g -> g.getId() == state.grind)
				.map(g -> (g.getId() < 0 ? Chest.goal(g.getId()).title : "Grind #" + g.getId()) + (g.tracksKc() ? " · " + g.getTotal().kc() + (g.getId() < 0 ? " chests" : " KC") : ""))
				.findFirst().orElse("No active grind");
			return origin + " · " + when + "\n" + details + "\n" + grind + " · " + state.history.size() + " events";
		}).collect(Collectors.toList());
	}

	// Hash canonical JSON, independent of gzip implementations. Keep a fingerprint of
	// the chosen prefix and ONLY the exact snapshots the user agreed to set aside.
	private static final int SHA256_BASE64_LENGTH = 43;

	private static String fingerprint(List<Rebuild.Event> events) throws IOException
	{
		MessageDigest digest;
		try
		{
			digest = MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException impossible)
		{
			throw new IllegalStateException(impossible);
		}
		try (var writer = new OutputStreamWriter(new DigestOutputStream(OutputStream.nullOutputStream(), digest),
			StandardCharsets.UTF_8))
		{
			ProfileStore.encode(writer, "", events);
		}
		return Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest());
	}

	String decision(Rebuild winner) throws IOException
	{
		Rebuild.require(choices.contains(winner));
		LinkedHashSet<String> excluded = new LinkedHashSet<>();
		for (Rebuild state : candidates)
		{
			if (!ProfileSync.compatible(state.history, winner.history))
			{
				excluded.add(fingerprint(state.history));
			}
		}
		return winner.history.size() + ":" + fingerprint(winner.history) + ":" + String.join(":", excluded);
	}

	Rebuild accepted(String decision) throws IOException
	{
		if (decision == null || decision.length() > ProfileSync.MAX_VALUE)
		{
			return null;
		}
		String[] parts = decision.split(":", -1);
		if (parts.length < 3)
		{
			return null;
		}
		for (int i = 1; i < parts.length; i++)
		{
			if (parts[i].length() != SHA256_BASE64_LENGTH)
			{
				return null;
			}
		}
		int length;
		try
		{
			length = Integer.parseInt(parts[0]);
		}
		catch (NumberFormatException invalid)
		{
			return null;
		}
		for (Rebuild state : choices)
		{
			if (length <= 0 || length > state.history.size()
				|| !parts[1].equals(fingerprint(state.history.subList(0, length))))
			{
				continue;
			}
			List<String> excluded = List.of(parts).subList(2, parts.length);
			boolean valid = true;
			for (Rebuild other : candidates)
			{
				if (!ProfileSync.compatible(state.history, other.history) && !excluded.contains(fingerprint(other.history)))
				{
					valid = false;
					break;
				}
			}
			if (valid)
			{
				return state;
			}
		}
		return null;
	}
}
