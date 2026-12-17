package com.rebuildmode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// One account's append-only history. A START boundary also identifies the run.
final class Rebuild
{
	enum Kind
	{
		START, CLEAR, TRACK, STARTER, BANK_IMPORT, COLLECTION_LOG_IMPORT, MANUAL_UNLOCK, REVOKE, PENDING, CONFIRM_DROP, DISMISS,
		CHEST_GOAL, GOAL, GRIND, PAUSE, REMOVE_GOAL, ADJUST_GP, LOOT, PICKUP, PICKUP_VALUE, SUPPLY_COST, REMOVE_LOOT,
		GE_RESERVE, GE_BASELINE, GE_UPDATE, GE_IGNORE, GE_SELL, GE_BUY, CREDIT_COINS, QUEST_REWARD, DIARY_REWARD,
		GOAL_SETTINGS, COMPLETE_GOAL, PRIORITIZE, GRIND_LOOT, ACTIVE_TICKS, BOSS_KC, RESET_GRIND_SESSION
	}

	static final class Event
	{
		final long time;
		final Kind kind;
		final int id;
		final int raw;
		final long amount;
		final String reference;
		final String note;

		Event(long time, Kind kind, int id, int raw, long amount, String reference, String note)
		{
			this.time = time;
			this.kind = kind;
			this.id = id;
			this.raw = raw;
			this.amount = amount;
			this.reference = reference;
			this.note = note;
		}

		static Event action(Kind kind, int id, long amount, String reference, String note)
		{
			return new Event(System.currentTimeMillis(), kind, id, id, amount, reference, note);
		}
	}

	final EventJournal history = new EventJournal();
	final DropSources dropSources;
	final Set<Integer> catalog = new LinkedHashSet<>();
	final Set<Integer> goals = new LinkedHashSet<>();
	final Map<Integer, Event> permissions = new HashMap<>();
	final Map<String, Event> pending = new LinkedHashMap<>();
	final Set<String> quantityOnly = new LinkedHashSet<>();
	final Map<String, LootLot> lots = new LinkedHashMap<>();
	final Map<String, Long> savings = new LinkedHashMap<>();
	private static final String POT = "savings/";
	long savedGp;
	// The client thread publishes immutable collections to Swing and the save queue.
	// Timer, sprite and inventory changes can reuse the last loot snapshots.
	private List<Event> savedPending;
	private Map<String, LootLot> savedLots;
	private final Set<String> observations = new LinkedHashSet<>();
	Grinds grinds = new Grinds();
	Exchange exchange = new Exchange();
	int run;
	int runCount;
	int grind;
	long balance;
	String rule;

	Rebuild()
	{
		this(new DropSources());
	}

	Rebuild(DropSources dropSources)
	{
		this.dropSources = dropSources;
		resetCatalog();
	}

	private void resetCatalog()
	{
		catalog.clear();
		catalog.addAll(Gear.STARTING_CATALOG);
	}

	List<Event> historySnapshot()
	{
		return history.snapshot();
	}

	List<Event> pendingSnapshot()
	{
		if (savedPending == null)
		{
			savedPending = List.copyOf(pending.values());
		}
		return savedPending;
	}

	Map<String, LootLot> lotSnapshot()
	{
		if (savedLots == null)
		{
			savedLots = Collections.unmodifiableMap(new LinkedHashMap<>(lots));
		}
		return savedLots;
	}

	long availableGp()
	{
		return Math.max(0, balance - exchange.reserved());
	}

	long shortfall()
	{
		return Math.max(0, exchange.reserved() - balance);
	}

	// Reuse the signed cost event so earlier clients can replay the same wallet.
	static boolean reclaim(Event e)
	{
		return e.kind == Kind.SUPPLY_COST && "reclaim".equals(e.reference);
	}

	void chargeReclaim(long cost)
	{
		apply(Event.action(Kind.SUPPLY_COST, 0, Math.negateExact(cost), "reclaim", "Death reclaim fee"));
	}

	void chargeSupplies(long cost)
	{
		if (wallet() && cost > 0)
		{
			apply(Event.action(Kind.SUPPLY_COST, 0, -cost, "", "Supplies"));
		}
	}

	boolean wallet()
	{
		return run > 0 && "PvM rebuild".equals(rule);
	}

	boolean dropOnly()
	{
		return run > 0 && "Drop only".equals(rule);
	}

	void acquired(int id)
	{
		if (dropOnly() && id > 0 && !unlocked(id))
		{
			if (!catalog.contains(id))
			{
				apply(Event.action(Kind.TRACK, id, 0, "", "Inventory gain"));
			}
			apply(Event.action(Kind.MANUAL_UNLOCK, id, 0, "inventory", "Obtained during Drop only"));
		}
	}

	// A transfer is a signed adjustment to spendable GP. Keep the existing
	// journal format so older clients still respect the reduced budget.
	static boolean transfer(Event event)
	{
		return event.kind == Kind.ADJUST_GP && event.reference.startsWith(POT);
	}

	void moveSavings(String name, long amount, boolean withdraw)
	{
		String pot = name.strip();
		require(wallet() && amount > 0 && !pot.isBlank() && pot.length() <= 40);
		for (String existing : savings.keySet())
		{
			if (existing.equalsIgnoreCase(pot))
			{
				pot = existing;
				break;
			}
		}
		apply(Event.action(Kind.ADJUST_GP, 0, withdraw ? amount : -amount, POT + pot,
			(withdraw ? "Withdraw from " : "Save for ") + pot));
	}

	boolean unlocked(int id)
	{
		Event last = permissions.get(id);
		return last != null && last.kind != Kind.REVOKE;
	}

	void clearRun()
	{
		apply(Event.action(Kind.CLEAR, 0, 0, "", "Run cleared"));
	}

	void start(String rule, List<Integer> starters, long allowance)
	{
		List<StartingItems.Choice> choices = new ArrayList<>();
		for (int id : starters)
		{
			choices.add(new StartingItems.Choice(id, "", StartingItems.Source.STARTER));
		}
		startRun(rule, choices, allowance);
	}

	void startRun(String rule, List<StartingItems.Choice> choices, long allowance)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		for (StartingItems.Choice choice : choices)
		{
			require(choice.getId() > 0 && ids.add(choice.getId()) && choice.getSource() != null && choice.getName() != null);
		}
		apply(Event.action(Kind.START, 0, allowance, "", rule));
		for (StartingItems.Choice choice : choices)
		{
			int id = choice.getId();
			if (!catalog.contains(id))
			{
				apply(Event.action(Kind.TRACK, id, 0, "", choice.getName()));
			}
			StartingItems.Source source = choice.getSource();
			Kind kind = source == StartingItems.Source.LOG ? Kind.COLLECTION_LOG_IMPORT
				: source == StartingItems.Source.DIARY ? Kind.DIARY_REWARD
				: source == StartingItems.Source.STARTER ? Kind.STARTER : Kind.BANK_IMPORT;
			apply(Event.action(kind, id, 0, source.name(), source.label));
		}
	}

	static void require(boolean valid)
	{
		if (!valid)
		{
			throw new IllegalArgumentException("Invalid or outdated rebuild action");
		}
	}

	void apply(Event e)
	{
		applyEvent(e);
		switch (e.kind)
		{
			case START:
			case CLEAR:
			case PICKUP_VALUE:
			case PICKUP:
				savedLots = null;
				savedPending = null;
				break;
			case LOOT:
			case PENDING:
			case REVOKE:
			case MANUAL_UNLOCK:
			case CONFIRM_DROP:
			case DISMISS:
				savedPending = null;
				break;
			case GE_SELL:
			case CREDIT_COINS:
			case REMOVE_LOOT:
				savedLots = null;
				break;
		}
		if ((permissions.get(e.id) == e || e.kind == Kind.GOAL_SETTINGS) && grinds.shouldComplete(this, e.id))
		{
			grinds.apply(this, Event.action(Kind.COMPLETE_GOAL, e.id, 0, "", "Unlocked"));
		}
	}

	private void applyEvent(Event e)
	{
		require(e.time > 0 && e.note != null && e.reference != null && e.kind != null);
		require(run > 0 || e.kind == Kind.START);
		switch (e.kind)
		{
			case BOSS_KC:
			case CHEST_GOAL:
			case GOAL:
			case GRIND:
			case PAUSE:
			case REMOVE_GOAL:
			case GOAL_SETTINGS:
			case PRIORITIZE:
			case COMPLETE_GOAL:
			case GRIND_LOOT:
			case RESET_GRIND_SESSION:
			case ACTIVE_TICKS:
				grinds.apply(this, e);
				history.append(e);
				return;
		}
		if (e.kind == Kind.GE_RESERVE)
		{
			exchange.hold(this, e);
			history.append(e);
			return;
		}
		if (e.kind == Kind.GE_BASELINE || e.kind == Kind.GE_UPDATE)
		{
			exchange.record(e, history.size(), balance);
			history.append(e);
			return;
		}
		if (e.kind == Kind.GE_BUY || e.kind == Kind.GE_SELL || e.kind == Kind.GE_IGNORE)
		{
			exchange.review(this, e);
			history.append(e);
			return;
		}
		if (e.kind == Kind.QUEST_REWARD || e.kind == Kind.DIARY_REWARD)
		{
			require(e.id > 0 && e.amount == 0 && !e.note.isBlank() && !e.reference.isBlank()
				&& !permissions.containsKey(e.id));
			catalog.add(e.id);
			permissions.put(e.id, e);
			history.append(e);
			return;
		}
		if (e.kind == Kind.SUPPLY_COST)
		{
			require(wallet() && e.amount < 0 && e.id == 0);
			// Keep the net signed so a trip that starts with supplies still pays
			// for them. Reserve room to settle all outstanding buy offers.
			long net = Math.addExact(balance, e.amount);
			require(net >= exchange.reserved() - Long.MAX_VALUE);
			balance = net;
			history.append(e);
			return;
		}
		if (e.kind == Kind.CREDIT_COINS)
		{
			LootLot coins = lots.get(e.reference);
			require(coins != null && e.id == net.runelite.api.gameval.ItemID.COINS && coins.getDrop().raw == e.id);
			long credited = Math.addExact(balance, e.amount);
			lots.put(e.reference, coins.remove(e.amount));
			balance = credited;
			history.append(e);
			return;
		}
		if (e.kind != Kind.START && e.kind != Kind.CLEAR && e.kind != Kind.ADJUST_GP && e.kind != Kind.TRACK
			&& e.kind != Kind.LOOT && e.kind != Kind.PICKUP && e.kind != Kind.PICKUP_VALUE && e.kind != Kind.REMOVE_LOOT && e.kind != Kind.DISMISS)
		{
			require(catalog.contains(e.id));
		}
		switch (e.kind)
		{
			case START:
			case CLEAR:
				require(e.kind == Kind.CLEAR ? e.id == 0 && e.amount == 0
					: e.amount >= 0 && (e.note.equals("PvM rebuild") || e.note.equals("Drop only")));
				boolean starting = e.kind == Kind.START;
				run = starting ? ++runCount : 0;
				rule = starting ? e.note : null;
				resetCatalog();
				permissions.clear();
				goals.clear();
				grinds = new Grinds();
				pending.clear();
				lots.clear();
				savings.clear();
				savedGp = 0;
				exchange = new Exchange();
				quantityOnly.clear();
				grind = 0;
				balance = starting ? e.amount : 0;
				break;
			case TRACK:
				require(e.id > 0 && catalog.add(e.id));
				break;
			case BANK_IMPORT:
			case COLLECTION_LOG_IMPORT:
			case STARTER:
				require(!permissions.containsKey(e.id));
				permissions.put(e.id, e);
				break;
			case MANUAL_UNLOCK:
			case REVOKE:
				require(unlocked(e.id) == (e.kind == Kind.REVOKE));
				permissions.put(e.id, e);
				if (e.kind == Kind.REVOKE)
				{
					exchange.revoked(e.id);
				}
				// Keep M2 quantity reviews, but they cannot undo this permission decision.
				pending.values().removeIf(p -> p.id == e.id && p.kind == Kind.PENDING);
				for (Event drop : pending.values())
				{
					if (drop.id == e.id)
					{
						quantityOnly.add(drop.reference);
					}
				}
				break;
			case LOOT:
			case PENDING:
				require((e.kind == Kind.LOOT || !unlocked(e.id)) && e.id > 0 && e.amount > 0 && e.raw > 0 && !e.reference.isBlank()
					&& observations.add(e.reference));
				pending.put(e.reference, e);
				break;
			case REMOVE_LOOT:
				LootLot lot = lots.get(e.reference);
				require(lot != null && lot.getDrop().id == e.id && !e.note.isBlank());
				lots.put(e.reference, lot.remove(e.amount));
				break;
			case PICKUP_VALUE:
			case PICKUP:
			case CONFIRM_DROP:
			case DISMISS:
				Event candidate = pending.get(e.reference);
				require(candidate != null && candidate.id == e.id);
				if (e.kind == Kind.PICKUP || e.kind == Kind.PICKUP_VALUE)
				{
					// PICKUP_VALUE stores stack count in raw and the frozen total in amount.
					// The original item variant stays on the referenced LOOT event.
					boolean valued = e.kind == Kind.PICKUP_VALUE;
					long quantity = valued ? e.raw : e.amount;
					require(quantity > 0 && quantity <= candidate.amount);
					if (valued)
					{
						require(wallet() && candidate.kind == Kind.LOOT && e.amount >= 0 && e.amount % quantity == 0);
						balance = Math.addExact(balance, e.amount);
					}
					else
					{
						require(e.raw == candidate.raw);
					}
					lots.put(e.reference, new LootLot(candidate, quantity, valued ? 0 : quantity, valued ? e.amount : -1));
					pending.remove(e.reference);
					if (catalog.contains(e.id) && !unlocked(e.id) && !quantityOnly.contains(e.reference))
					{
						permissions.put(e.id, e);
					}
				}
				else if (e.kind == Kind.CONFIRM_DROP)
				{
					// Original M1 confirmations granted permission and closed sibling reviews.
					// Never infer historical eligible quantities from those records.
					require(candidate.kind == Kind.PENDING && catalog.contains(e.id));
					permissions.put(e.id, e);
					pending.values().removeIf(p -> p.id == e.id && p.kind == Kind.PENDING);
				}
				else
				{
					pending.remove(e.reference);
				}
				quantityOnly.remove(e.reference);
				break;
			case ADJUST_GP:
				require(e.amount != 0 && !e.note.isBlank());
				long next = Math.addExact(balance, e.amount);
				require(e.amount > 0 || next >= exchange.reserved());
				if (transfer(e))
				{
					String pot = e.reference.substring(POT.length());
					require(!pot.isBlank() && pot.length() <= 40 && e.id == 0);
					long remaining = Math.subtractExact(savings.getOrDefault(pot, 0L), e.amount);
					require(remaining >= 0);
					savedGp = Math.subtractExact(savedGp, e.amount);
					if (remaining == 0)
					{
						savings.remove(pot);
					}
					else
					{
						savings.put(pot, remaining);
					}
				}
				if (e.amount < 0)
				{
					exchange.spent(-e.amount);
				}
				balance = next;
				break;
		}
		history.append(e);
	}

	void collect(Event drop, long quantity, long price)
	{
		if (!wallet())
		{
			confirmPickup(drop.reference, quantity);
			return;
		}
		require(quantity > 0 && quantity <= Integer.MAX_VALUE);
		if (drop.raw == net.runelite.api.gameval.ItemID.COINS)
		{
			price = 1;
		}
		long value = price > 0 && price <= Long.MAX_VALUE / quantity ? price * quantity : 0;
		if (value > Long.MAX_VALUE - Math.max(0, balance))
		{
			value = 0;
		}
		apply(new Event(System.currentTimeMillis(), Kind.PICKUP_VALUE, drop.id, (int) quantity,
			value, drop.reference, drop.note));
	}

	void confirmPickup(String reference, long quantity)
	{
		Event drop = pending.get(reference);
		require(drop != null && quantity > 0 && quantity <= drop.amount);
		if (dropOnly() && !catalog.contains(drop.id))
		{
			apply(Event.action(Kind.TRACK, drop.id, 0, "", drop.note));
		}
		apply(new Event(System.currentTimeMillis(), Kind.PICKUP, drop.id, drop.raw, quantity, reference, drop.note));
	}

	boolean observed(String reference)
	{
		return observations.contains(reference);
	}

	boolean observe(Event drop)
	{
		require(drop.kind == Kind.PENDING || drop.kind == Kind.LOOT);
		if (run == 0 || observed(drop.reference)
			|| (drop.kind == Kind.PENDING && (!catalog.contains(drop.id) || unlocked(drop.id))))
		{
			return false;
		}
		apply(drop);
		return true;
	}
}
