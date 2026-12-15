package com.rebuildmode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Filepath;

// Used only on the serial profile I/O queue. Each installation writes its own
// slot so an offline client cannot replace another computer's newer history.
final class ProfileSync
{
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
			values.put(key, configs.getConfiguration(GROUP, profile, key));
		}
		return values;
	}

	Rebuild load(Filepath dir, Rebuild local) throws IOException
	{
		Rebuild selected;
		try
		{
			known.putAll(read());
			selected = select(local, known);
		}
		catch (RuntimeException ex)
		{
			warning = INVALID;
			return local;
		}
		if (selected != local)
		{
			ProfileStore.save(dir, profile, selected.history);
		}
		return selected;
	}

	Rebuild select(Rebuild local, Map<String, String> values)
	{
		Rebuild best = local;
		for (String value : values.values())
		{
			Rebuild other;
			try
			{
				other = unpack(profile, value);
			}
			catch (IOException | RuntimeException ex)
			{
				warning = INVALID;
				return local;
			}
			if (!compatible(best.history, other.history))
			{
				warning = CONFLICT;
				return local;
			}
			if (other.history.size() > best.history.size())
			{
				best = other;
			}
		}
		return best;
	}

	private static boolean compatible(List<Rebuild.Event> left, List<Rebuild.Event> right)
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
			if (known.containsValue(value))
			{
				return;
			}
			if (slot == null)
			{
				slot = PREFIX + installation(dir);
			}
			if (!known.equals(read()))
			{
				warning = CHANGED;
				return;
			}
			configs.setConfiguration(GROUP, profile, slot, value);
			known.put(slot, value);
		}
		catch (IOException | RuntimeException ex)
		{
			warning = "Sync unavailable. Saving locally.";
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
		return json.size() > MAX_JSON || bytes.size() > MAX_VALUE * 3 / 4
			? null : Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	static Rebuild unpack(String profile, String value) throws IOException
	{
		Rebuild.require(value.length() <= MAX_VALUE);
		try (var gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(value))))
		{
			byte[] json = gzip.readNBytes(MAX_JSON + 1);
			Rebuild.require(json.length <= MAX_JSON);
			return ProfileStore.decode(new StringReader(new String(json, StandardCharsets.UTF_8)), profile);
		}
	}
}
