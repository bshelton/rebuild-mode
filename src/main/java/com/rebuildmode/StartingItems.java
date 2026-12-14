package com.rebuildmode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import lombok.Value;

final class StartingItems
{
	enum Source
	{
		STARTER("Starter"), INVENTORY("Inventory"), EQUIPMENT("Equipment"), BANK("Bank"), LOG("Collection log"), DIARY("Achievement diaries");

		final String label;

		Source(String label)
		{
			this.label = label;
		}
	}

	@Value
	static class Choice
	{
		int id;
		String name;
		Source source;
	}

	@Value
	static class Result
	{
		Map<Integer, String> items;
		String message;
	}

	interface Reader
	{
		void read(Source source, String query, Consumer<Result> callback);
	}

	static boolean eligible(int raw, int quantity, int placeholderTemplate, int opacity)
	{
		return raw > 0 && quantity > 0 && placeholderTemplate == -1 && opacity == 0;
	}

	// One canonical item may appear in several snapshots. The first explicit selection wins.
	private final Map<Integer, Choice> selected = new LinkedHashMap<>();

	void select(Choice item, boolean include)
	{
		if (include)
		{
			selected.putIfAbsent(item.id, item);
		}
		else
		{
			selected.remove(item.id);
		}
	}

	boolean contains(int id)
	{
		return selected.containsKey(id);
	}

	java.util.List<Choice> snapshot()
	{
		return java.util.List.copyOf(selected.values());
	}
}
