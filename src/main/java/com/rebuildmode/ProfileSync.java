package com.rebuildmode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Filepath;

// Used only on the serial profile I/O queue. Each installation writes its own
// slot so an offline client cannot replace another computer's newer history.
final class ProfileSync
{
	private static final String DECISION = "saveChoice1";
	private static final String PREFIX = "history1_";
	private static final String GROUP = RebuildModeConfig.GROUP;
	// Plugin budgets, not server guarantees. Never upload a truncated journal.
	static final int MAX_VALUE = 60 * 1024;
	private static final int MAX_JSON = 8 * 1024 * 1024;
	static final String CONFLICT = "Different saves found. Sync paused. Both histories kept.";
	static final String INVALID = "Cannot read synced save. Sync paused.";
	static final String LARGE = "History too large to sync. Saving locally.";
	static final String CHANGED = "Sync data changed. Restart RuneLite before switching computers.";

	private final ConfigManager configs;
	private final String profile;
	private final Map<String, String> known = new HashMap<>();
	private String slot;
	private String decision;
	SaveConflict conflict;
	String warning;

	ProfileSync(ConfigManager configs, String profile)
	{
		this.configs = configs;
		this.profile = profile;
	}

	private Map<String, String> read()
	{
		Map<String, String> values = new HashMap<>();
		for (String key : configs.getRSProfileConfigurationKeys(GROUP, profile, PREFIX))
		{
			String header = configs.getConfiguration(GROUP, profile, key);
			values.put(key, SyncParts.read(header, i -> configs.getConfiguration(GROUP, profile, partKey(key, i))));
		}
		return values;
	}

	Rebuild load(Filepath dir, Rebuild local) throws IOException
	{
		Rebuild selected;
		try
		{
			known.putAll(read());
			decision = configs.getConfiguration(GROUP, profile, DECISION);
			selected = select(local, known, decision);
		}
		catch (RuntimeException ex)
		{
			warning = INVALID;
			return local;
		}
		if (selected != local)
		{
			if (!compatible(local.history, selected.history))
			{
				ProfileStore.archive(dir, profile, local.history);
			}
			ProfileStore.save(dir, profile, selected.history);
		}
		return selected;
	}

	Rebuild select(Rebuild local, Map<String, String> values)
	{
		return select(local, values, null);
	}

	Rebuild select(Rebuild local, Map<String, String> values, String choice)
	{
		List<Rebuild> candidates = new ArrayList<>();
		candidates.add(local);
		Rebuild best = local;
		boolean diverged = false;
		try
		{
			for (String value : new LinkedHashSet<>(values.values()))
			{
				Rebuild other = unpack(profile, value);
				candidates.add(other);
				diverged |= !compatible(best.history, other.history);
				if (other.history.size() > best.history.size())
				{
					best = other;
				}
			}
			if (!diverged)
			{
				return best;
			}
			SaveConflict comparison = new SaveConflict(local, candidates);
			Rebuild accepted = comparison.accepted(choice);
			if (accepted != null)
			{
				return accepted;
			}
			conflict = comparison;
			warning = CONFLICT;
		}
		catch (IOException | RuntimeException ex)
		{
			warning = INVALID;
		}
		return local;
	}

	private boolean unchanged()
	{
		return known.equals(read()) && Objects.equals(decision, configs.getConfiguration(GROUP, profile, DECISION));
	}

	Rebuild resolve(Filepath dir, int index) throws IOException
	{
		Rebuild winner = conflict.choices.get(index);
		String value = pack(profile, winner.history);
		String choice = conflict.decision(winner);
		if (value == null || choice.length() > MAX_VALUE)
		{
			warning = "Selected history too large to sync. Both copies kept.";
			return null;
		}
		if (!unchanged())
		{
			warning = CHANGED;
			return null;
		}
		for (Rebuild other : conflict.choices)
		{
			if (other != winner)
			{
				ProfileStore.archive(dir, profile, other.history);
			}
		}
		slot = PREFIX + installation(dir);
		if (!conflict.sameLocal(ProfileStore.load(dir, profile)) || !unchanged())
		{
			warning = CHANGED;
			return null;
		}
		ProfileStore.save(dir, profile, winner.history);
		// Never rewrite a different installation's slot, even on explicit resolution.
		writeSlot(value);
		configs.setConfiguration(GROUP, profile, DECISION, choice);
		decision = choice;
		conflict = null;
		warning = null;
		return winner;
	}

	static boolean compatible(List<Rebuild.Event> left, List<Rebuild.Event> right)
	{
		for (int i = 0; i < Math.min(left.size(), right.size()); i++)
		{
			Rebuild.Event a = left.get(i);
			Rebuild.Event b = right.get(i);
			if (a.time != b.time || a.kind != b.kind || a.id != b.id || a.raw != b.raw
				|| a.amount != b.amount || !a.reference.equals(b.reference) || !a.note.equals(b.note))
			{
				return false;
			}
		}
		return true;
	}

	// After accepting a remote history, retire a stale slot of our own. Avoid
	// creating a duplicate slot for a machine that has only read the save.
	private boolean needsRefresh(Filepath dir, String value) throws IOException
	{
		if (slot == null && dir.joinSegment("sync-id").exists())
		{
			slot = PREFIX + installation(dir);
		}
		return slot != null && known.containsKey(slot) && !value.equals(known.get(slot));
	}

	void publish(Filepath dir, List<Rebuild.Event> history)
	{
		if (warning != null || history.isEmpty())
		{
			return;
		}
		try
		{
			String value = pack(profile, history);
			if (value == null)
			{
				warning = LARGE;
				return;
			}
			if (known.containsValue(value) && !needsRefresh(dir, value))
			{
				return;
			}
			if (slot == null)
			{
				slot = PREFIX + installation(dir);
			}
			if (!unchanged())
			{
				warning = CHANGED;
				return;
			}
			writeSlot(value);
		}
		catch (IOException | RuntimeException ex)
		{
			warning = "Sync unavailable. Saving locally.";
		}
	}

	private static String partKey(String key, int index)
	{
		return "historyPart1_" + key.substring(PREFIX.length()) + "_" + index;
	}

	private void writeSlot(String value)
	{
		String previous = known.getOrDefault(slot, "");
		int oldCount = SyncParts.count(previous);
		int count = SyncParts.count(value);
		// Write the descriptor last. A growing journal normally only changes its tail.
		for (int i = 0; i < count; i++)
		{
			String part = SyncParts.part(value, i);
			if (i >= oldCount || !part.equals(SyncParts.part(previous, i)))
			{
				configs.setConfiguration(GROUP, profile, partKey(slot, i), part);
			}
		}
		configs.setConfiguration(GROUP, profile, slot, SyncParts.descriptor(value));
		known.put(slot, value);
		for (int i = count; i < oldCount; i++)
		{
			configs.unsetConfiguration(GROUP, profile, partKey(slot, i));
		}
	}

	private static UUID installation(Filepath dir) throws IOException
	{
		Filepath file = dir.joinSegment("sync-id");
		if (!file.exists())
		{
			UUID id = UUID.randomUUID();
			try (var out = file.openBufferedWriter(StandardOpenOption.CREATE_NEW))
			{
				out.write(id.toString());
			}
			return id;
		}
		try (var in = file.openBufferedReader())
		{
			return UUID.fromString(in.readLine());
		}
	}

	static String pack(String profile, List<Rebuild.Event> events) throws IOException
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		// Count UTF-8 bytes before compression without buffering a second copy of the journal.
		DataOutputStream json = new DataOutputStream(new GZIPOutputStream(bytes));
		try (var writer = new OutputStreamWriter(json, StandardCharsets.UTF_8))
		{
			ProfileStore.encode(writer, profile, events);
		}
		return json.size() > MAX_JSON || bytes.size() > SyncParts.LIMIT * 3 / 4
			? null : Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	static Rebuild unpack(String profile, String value) throws IOException
	{
		Rebuild.require(value.length() <= SyncParts.LIMIT);
		try (var gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(value))))
		{
			byte[] json = gzip.readNBytes(MAX_JSON + 1);
			Rebuild.require(json.length <= MAX_JSON);
			return ProfileStore.decode(new StringReader(new String(json, StandardCharsets.UTF_8)), profile);
		}
	}
}
