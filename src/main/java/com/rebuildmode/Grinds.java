package com.rebuildmode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.client.util.Text;
import static com.rebuildmode.Rebuild.Kind.*;
import static com.rebuildmode.Rebuild.require;

final class Grinds
{
	static final String NPC_LOOT_PREFIX = "npc/";
	private static final Pattern KILL = Pattern.compile("^Your (.{1,80}?) kill count is: *([0-9,]+)[.]?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern COLOR = Pattern.compile("@[^@ ]+@");
	private static final Pattern NUMBER = Pattern.compile("[0-9]+|[0-9]{1,3}(,[0-9]{3})+");
	private static final Pattern SPACE = Pattern.compile("\\s+");

	static String normalize(String name)
	{
		return SPACE.matcher(Text.removeTags(name).replace('\u00a0', ' ').trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
	}

	@Value
	static class Stats
	{
		static final Stats ZERO = new Stats(0, 0, 0, 0);
		long kills;
		long drops;
		long value;
		long unknown;

		Stats add(Stats other)
		{
			return new Stats(kills + other.kills, drops + other.drops,
				Math.addExact(value, other.value), unknown + other.unknown);
		}

		Stats since(Stats before)
		{
			return new Stats(kills - before.kills, drops - before.drops, value - before.value, unknown - before.unknown);
		}

		String kc()
		{
			return String.format("%,d", kills);
		}

		String estimate()
		{
			return String.format("%,d", value) + (unknown > 0 ? " + unknown" : "");
		}
	}

	@Value
	static class Goal
	{
		int id;
		long choices;
		int winner;
		int key;
		long created;
		long started;
		long ticks;
		String source;
		long target;
		int rate;
		boolean auto;
		boolean completed;
		long closingBalance;
		Stats total;
		Stats session;
		long sessionTicks;
		Set<String> monsters;

		int sprite()
		{
			return winner != 0 ? winner : Chest.sprite(id, choices);
		}

		boolean tracksKc()
		{
			return source.isEmpty() ? !monsters.isEmpty() : monsters.contains(source);
		}

		String probability()
		{
			if (source.isEmpty() || total.kills == 0 || rate <= 0)
			{
				return "";
			}
			double chance = -Math.expm1(total.kills * Math.log1p(-1d / rate));
			return String.format(Locale.ROOT, "%.2f%%", chance * 100);
		}

		String targetText()
		{
			if (choices != 0)
			{
				return Long.bitCount(choices) == 1 ? "1 piece" : "Any of " + Long.bitCount(choices);
			}
			return target > 0 ? String.format("%,d KC", target)
				: target < 0 ? String.format("%,d GP", -target) : "Item goal";
		}

		long progress(long balance)
		{
			return target < 0 ? (completed ? closingBalance : balance) : total.kills;
		}
	}

	// Chat and loot can arrive in either order. Consume each observation once,
	// using journal timestamps so replay produces the same count.
	private static final class KillPairs
	{
		private static final long WINDOW_MS = 5_000;
		private final ArrayDeque<Long> chat = new ArrayDeque<>();
		private final ArrayDeque<Long> loot = new ArrayDeque<>();

		int observe(long time, boolean fromChat)
		{
			expire(chat, time);
			expire(loot, time);
			if ((fromChat ? loot : chat).pollFirst() != null)
			{
				return 0;
			}
			(fromChat ? chat : loot).addLast(time);
			return 1;
		}

		private static void expire(ArrayDeque<Long> times, long time)
		{
			while (!times.isEmpty() && (time < times.peekFirst() || time - times.peekFirst() > WINDOW_MS))
			{
				times.removeFirst();
			}
		}
	}

	private static final class Entry
	{
		long choices;
		int winner;
		final int key;
		final long created;
		final Set<String> monsters;
		long started;
		long ticks;
		long initialTicks;
		String source = "";
		long target;
		int rate;
		boolean auto;
		boolean completed;
		long closingBalance;
		final Map<String, Stats> totals = new HashMap<>();
		final Map<String, Stats> before = new HashMap<>();

		Entry(int key, long created, Set<String> monsters)
		{
			this.key = key;
			this.created = created;
			this.monsters = monsters;
		}

		Goal snapshot(int id)
		{
			Stats all = totals.getOrDefault(source, Stats.ZERO);
			return new Goal(id, choices, winner, key, created, started, ticks, source, target, rate, auto, completed, closingBalance,
				all, all.since(before.getOrDefault(source, Stats.ZERO)), ticks - initialTicks, monsters);
		}

		void baseline()
		{
			initialTicks = ticks;
			before.clear();
			before.putAll(totals);
		}

		void record(String name, Stats change)
		{
			for (String bucket : List.of("", name))
			{
				Stats old = totals.getOrDefault(bucket, Stats.ZERO);
				try
				{
					totals.put(bucket, old.add(change));
				}
				catch (ArithmeticException overflow)
				{
					totals.put(bucket, old.add(new Stats(change.kills, change.drops, 0, 1)));
				}
			}
		}
	}

	private final Map<Integer, Entry> entries = new HashMap<>();
	private final List<Goal> completed = new ArrayList<>();
	private final Map<String, Long> lastCount = new HashMap<>();
	private final Set<String> lootRefs = new HashSet<>();
	private final Map<String, KillPairs> pairs = new HashMap<>();

	void newSession()
	{
		for (Entry entry : entries.values())
		{
			entry.baseline();
		}
	}

	List<Goal> snapshot(Rebuild state)
	{
		List<Goal> result = new ArrayList<>();
		state.goals.forEach(id -> result.add(entries.get(id).snapshot(id)));
		result.addAll(completed);
		return List.copyOf(result);
	}

	boolean message(Rebuild state, String message)
	{
		if (state.run == 0 || message == null)
		{
			return false;
		}
		Matcher matcher = KILL.matcher(COLOR.matcher(normalize(message)).replaceAll(""));
		if (!matcher.matches() || !NUMBER.matcher(matcher.group(2)).matches())
		{
			return false;
		}
		String source = matcher.group(1);
		long count;
		try
		{
			count = Long.parseLong(matcher.group(2).replace(",", ""));
		}
		catch (NumberFormatException ex)
		{
			return false;
		}
		if (count <= lastCount.getOrDefault(source, 0L))
		{
			return false;
		}
		state.apply(Rebuild.Event.action(BOSS_KC, state.grind, count, source, source));
		return true;
	}

	static Rebuild.Event settings(int id, String source, long target, int rate, boolean auto)
	{
		return new Rebuild.Event(System.currentTimeMillis(), GOAL_SETTINGS, id, rate, target,
			auto ? "auto" : "manual", normalize(source));
	}

	void change(Rebuild state, Goal snapshot, Rebuild.Event event)
	{
		Entry current = entries.get(event.id);
		require(current != null && current.key == snapshot.key && !current.completed);
		state.apply(event);
	}

	void apply(Rebuild s, Rebuild.Event e)
	{
		Entry entry = entries.get(e.id);
		switch (e.kind)
		{
			case CHEST_GOAL:
				Chest pool = Chest.goal(e.id);
				require(pool != null && e.amount > 0 && e.amount < (1L << pool.rewards.size()) && s.goals.add(e.id));
				entry = new Entry(s.history.size(), e.time, Set.of(normalize(pool.event)));
				entry.choices = e.amount;
				entry.source = normalize(pool.event);
				entries.put(e.id, entry);
				break;
			case GOAL:
				require(s.catalog.contains(e.id) && s.goals.add(e.id));
				entries.put(e.id, new Entry(s.history.size(), e.time, s.dropSources.monsters(e.id)));
				break;
			case GRIND:
				require(s.goals.contains(e.id));
				if (s.grind != e.id)
				{
					pairs.clear();
				}
				s.grind = e.id;
				if (entry.started == 0)
				{
					entry.started = e.time;
				}
				break;
			case PAUSE:
				require(s.grind == e.id && entry != null);
				s.grind = 0;
				break;
			case COMPLETE_GOAL:
			case REMOVE_GOAL:
				require(s.goals.remove(e.id));
				entry.completed = e.kind == COMPLETE_GOAL;
				if (entry.completed)
				{
					if (entry.choices != 0 && e.raw > 0)
					{
						require(Chest.goal(e.id).selected(entry.choices, e.raw));
						entry.winner = e.raw;
					}
					entry.closingBalance = s.availableGp();
					completed.add(0, entry.snapshot(e.id));
				}
				entries.remove(e.id);
				if (s.grind == e.id)
				{
					s.grind = 0;
				}
				break;
			case PRIORITIZE:
				require(s.goals.contains(e.id));
				List<Integer> order = new ArrayList<>(s.goals);
				s.goals.clear();
				s.goals.add(e.id);
				s.goals.addAll(order);
				break;
			case GOAL_SETTINGS:
				require(s.catalog.contains(e.id) && s.goals.contains(e.id) && e.note.length() <= 80 && e.amount != Long.MIN_VALUE
					&& e.raw >= 0 && (e.raw == 0 || !e.note.isBlank())
					&& ("manual".equals(e.reference) || "auto".equals(e.reference)));
				entry.source = e.note;
				entry.target = e.amount;
				entry.rate = e.raw;
				entry.auto = "auto".equals(e.reference);
				break;
			case BOSS_KC:
				require(s.grind == e.id && !e.reference.isBlank() && e.amount > lastCount.getOrDefault(e.reference, 0L));
				lastCount.put(e.reference, e.amount);
				if (entry != null && entry.choices == 0 && entry.monsters.contains(e.reference))
				{
					int kills = pairs.computeIfAbsent(e.reference, k -> new KillPairs()).observe(e.time, true);
					entry.record(e.reference, new Stats(kills, 0, 0, 0));
				}
				break;
			case GRIND_LOOT:
				require(entry != null && s.grind == e.id && e.amount >= 0 && (e.raw == 0 || e.raw == 1) && !e.note.isBlank()
					&& !e.reference.isBlank() && lootRefs.add(e.reference));
				if (entry.choices != 0)
				{
					require(entry.source.equals(e.note) && e.reference.startsWith("chest/"));
					entry.record(e.note, new Stats(1, 1, e.amount, e.raw));
					break;
				}
				// Preserve the original chat-only counts of older journals.
				int kills = e.reference.startsWith(NPC_LOOT_PREFIX) && entry.monsters.contains(e.note)
					? pairs.computeIfAbsent(e.note, k -> new KillPairs()).observe(e.time, false) : 0;
				entry.record(e.note, new Stats(kills, 1, e.amount, e.raw));
				break;
			case RESET_GRIND_SESSION:
				require(s.goals.contains(e.id));
				if (s.grind == e.id)
				{
					pairs.clear();
				}
				entry.baseline();
				break;
			case ACTIVE_TICKS:
				require(entry != null && s.grind == e.id && e.amount > 0);
				entry.ticks = Math.addExact(entry.ticks, e.amount);
				break;
			default:
				throw new IllegalArgumentException();
		}
	}

	int activeSprite(int key)
	{
		return Chest.sprite(key, entries.get(key).choices);
	}

	boolean wanted(int key, int id)
	{
		return Chest.goal(key).selected(entries.get(key).choices, id);
	}

	boolean shouldComplete(Rebuild state, int id)
	{
		Entry entry = entries.get(id);
		return state.goals.contains(id) && entry.auto && state.unlocked(id);
	}
}
