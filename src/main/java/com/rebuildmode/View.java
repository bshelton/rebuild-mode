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
	final long shortfall;
	final long reserved;
	final long savedGp;
	final Map<String, Long> savings;
	final String loot;
	final String picked;
	final SessionProfit.Snapshot profit;
	final boolean wallet;
	final int grind;
	final List<Grinds.Goal> queue;
	final Grinds.Goal active;
	final String grindProgress;
	final String totalKc;
	final String sessionLoot;
	final String sessionKc;
	final Map<Integer, GearFilter> equipment;
	final List<Integer> catalog;
	final Set<Integer> goals;
	final Map<Integer, Rebuild.Event> permissions;
	final List<Rebuild.Event> pending;
	final Map<String, LootLot> lots;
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
		wallet = state.wallet();
		catalog = List.copyOf(state.catalog);
		progress = catalog.stream().filter(state::unlocked).count() + " / " + catalog.size();
		balance = state.availableGp();
		shortfall = state.shortfall();
		reserved = state.exchange.reserved();
		savedGp = state.savedGp;
		savings = Map.copyOf(state.savings);
		gp = String.format("%,d", balance);
		loot = session.estimate();
		profit = session.possessions.profit.snapshot();
		picked = profit.pickedText();
		grind = state.grind;
		queue = state.grinds.snapshot(state);
		active = queue.stream().filter(g -> g.getId() == grind).findFirst().orElse(null);
		// Format once per snapshot, outside the overlay render loop.
		totalKc = active == null ? "" : active.tracksKc() ? active.getTotal().kc() : "—";
		grindProgress = active == null ? "" : !active.tracksKc() && active.getTarget() >= 0
			? "KC unavailable" : active.getTarget() != 0
			? String.format("%,d / %s", active.progress(balance), active.targetText())
			: totalKc + (grind >= 0 ? " KC" : active.getTotal().getKills() == 1 ? " chest" : " chests");
		sessionLoot = active == null ? "" : active.getSession().estimate();
		sessionKc = active == null ? "" : active.tracksKc() ? active.getSession().kc() : "—";
		equipment = Map.copyOf(session.equipment);
		goals = Set.copyOf(state.goals);
		permissions = Map.copyOf(state.permissions);
		pending = state.pendingSnapshot();
		lots = state.lotSnapshot();
		possessions = session.possessions.snapshot();
		history = state.historySnapshot();
	}

	String name(int id)
	{
		Chest chest = Chest.goal(id);
		return chest != null ? chest.title : names.getOrDefault(id, "Item #" + id);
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
