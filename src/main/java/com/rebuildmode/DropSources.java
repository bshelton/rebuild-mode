package com.rebuildmode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Value;

// Read once off the EDT. The bundled table is sorted by item name and then highest rate first.
final class DropSources
{
	private static DropSources bundled;

	@Value
	static class Source
	{
		String monster;
		String variant;
		String rate;
		int rolls;
	}

	static final class Item
	{
		final int id;
		final String name;
		final String search;
		private final StringBuilder rows = new StringBuilder();

		Item(int id, String name)
		{
			this.id = id;
			this.name = name;
			search = name.toLowerCase(Locale.ROOT);
		}

		// Only the currently selected item needs objects for its individual rolls.
		List<Source> sources()
		{
			if (rows.length() == 0)
			{
				return List.of();
			}
			List<Source> result = new ArrayList<>();
			for (String line : rows.toString().split("\n"))
			{
				String[] fields = line.split("\t");
				result.add(new Source(fields[0], fields[1], fields[2], Integer.parseInt(fields[3])));
			}
			return result;
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	final Map<Integer, Item> items = new LinkedHashMap<>();
	String attribution;

	Set<String> monsters(int id)
	{
		Item item = items.get(id);
		return item == null ? Set.of() : item.sources().stream()
			.map(source -> Grinds.normalize(source.getMonster()))
			.collect(Collectors.toUnmodifiableSet());
	}

	static synchronized DropSources load() throws IOException
	{
		if (bundled != null)
		{
			return bundled;
		}
		DropSources data = new DropSources();
		InputStream input = DropSources.class.getResourceAsStream("drop-sources.tsv");
		if (input == null)
		{
			throw new IOException("Missing drop sources");
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)))
		{
			data.attribution = reader.readLine().substring(2);
			String line;
			Item item = null;
			while ((line = reader.readLine()) != null)
			{
				int first = line.indexOf('\t');
				int second = line.indexOf('\t', first + 1);
				int id = Integer.parseInt(line, 0, first, 10);
				if (item == null || id != item.id)
				{
					item = new Item(id, line.substring(first + 1, second));
					if (data.items.put(id, item) != null)
					{
						throw new IOException("Expected rows grouped by item");
					}
				}
				item.rows.append(line, second + 1, line.length()).append('\n');
			}
			data.items.values().forEach(entry -> entry.rows.trimToSize());
		}
		bundled = data;
		return data;
	}

	List<Item> search(String query)
	{
		String term = query.trim().toLowerCase(Locale.ROOT);
		if (!term.isEmpty() && term.length() <= 8 && term.chars().allMatch(Character::isDigit))
		{
			Item item = items.get(Integer.parseInt(term));
			return item == null ? List.of() : List.of(item);
		}
		List<Item> results = new ArrayList<>();
		for (Item item : items.values())
		{
			if (item.search.contains(term))
			{
				results.add(item);
			}
		}
		return results;
	}
}
