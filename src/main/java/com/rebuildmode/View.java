package com.rebuildmode;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.client.util.AsyncBufferedImage;

final class View
{
	final String player;
	final int run;
	final int runCount;
	final String rule;
	final String progress;
	final String gp;
	final long balance;
	final long reserved;
	final List<Exchange.Fill> fills;
	final String loot;
	final int grind;
	final List<Grinds.Goal> queue;
	final Grinds.Goal active;
	final Map<Integer, GearFilter> equipment;
	final List<Integer> catalog;
	final Set<Integer> goals;
	final Map<Integer, Rebuild.Event> permissions;
	final List<Rebuild.Event> pending;
	final Set<String> quantityOnly;
	final Map<String, LootLot> lots;
	final Map<String, Long> suggestions;
	final Possessions.Snapshot possessions;
	final List<Rebuild.Event> history;
	final Map<Integer, String> names;
	final Map<Integer, AsyncBufferedImage> images;
	final Consumer<Consumer<Rebuild>> edit;
	final Consumer<String> search;
	final StartingItems.Reader reader;
	final Consumer<List<Integer>> loadImages;

	View(String player, Rebuild state, LootSession session, Map<Integer, String> names,
		Map<Integer, AsyncBufferedImage> images, Consumer<Consumer<Rebuild>> edit, Consumer<String> search, StartingItems.Reader reader, Consumer<List<Integer>> loadImages)
	{
		this.player = player;
		this.names = Map.copyOf(names);
		this.images = Map.copyOf(images);
		this.edit = edit;
		this.search = search;
		this.reader = reader;
		this.loadImages = loadImages;
		run = state.run;
		runCount = state.runCount;
		rule = state.rule;
		catalog = List.copyOf(state.catalog);
		progress = catalog.stream().filter(state::unlocked).count() + " / " + catalog.size();
		balance = state.availableGp();
		reserved = state.exchange.reserved();
		fills = List.copyOf(state.exchange.pending.values());
		gp = String.format("%,d", balance);
		loot = session.estimate();
		grind = state.grind;
		queue = state.grinds.snapshot(state);
		active = queue.stream().filter(g -> g.getId() == grind).findFirst().orElse(null);
		equipment = Map.copyOf(session.equipment);
		goals = Set.copyOf(state.goals);
		permissions = Map.copyOf(state.permissions);
		pending = List.copyOf(state.pending.values());
		quantityOnly = Set.copyOf(state.quantityOnly);
		lots = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(state.lots));
		suggestions = session.possessions.suggestions(state);
		possessions = session.possessions.snapshot();
		history = List.copyOf(state.history);
	}

	String name(int id)
	{
		return names.getOrDefault(id, "Item #" + id);
	}

	String current()
	{
		return grind == 0 ? "No active grind" : name(grind);
	}

	boolean unlocked(int id)
	{
		Rebuild.Event event = permissions.get(id);
		return event != null && event.kind != Rebuild.Kind.REVOKE;
	}
}
