package com.rebuildmode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Value;

final class LootSession
{
	@Value
	static class Stack
	{
		int raw;
		int id;
		int quantity;
		long price;
		boolean gear;
	}

	final Possessions possessions = new Possessions();
	private final Set<String> recent = new HashSet<>();
	private int tick = -1;
	private long estimate;
	private boolean incomplete;

	String estimate()
	{
		return String.format("%,d", estimate) + (incomplete ? " + unknown" : "");
	}

	boolean receive(Rebuild state, int tick, long time, String source, List<Stack> stacks)
	{
		if (state.run == 0 || source == null || source.isBlank())
		{
			return false;
		}
		List<Stack> sorted = new ArrayList<>(stacks);
		sorted.removeIf(s -> s.quantity <= 0 || s.raw <= 0 || s.id <= 0);
		if (sorted.isEmpty())
		{
			return false;
		}
		if (this.tick != tick)
		{
			this.tick = tick;
			recent.clear();
		}
		sorted.sort(Comparator.comparingInt(Stack::getRaw).thenComparingInt(Stack::getQuantity));
		StringBuilder key = new StringBuilder(source);
		for (Stack stack : sorted)
		{
			key.append('/').append(stack.raw).append('x').append(stack.quantity);
		}
		String prefix = time + "/" + tick + "/" + key + "/";
		if (state.observed(prefix + 0) || !recent.add(key.toString()))
		{
			return false;
		}
		int index = 0;
		for (Stack stack : sorted)
		{
			String ref = prefix + index++;
			if (stack.gear && !state.catalog.contains(stack.id))
			{
				state.apply(new Rebuild.Event(time, Rebuild.Kind.TRACK, stack.id, stack.raw, 0, ref, "NPC drop"));
			}
			Rebuild.Event drop = new Rebuild.Event(time, Rebuild.Kind.LOOT, stack.id, stack.raw,
				stack.quantity, ref, source);
			if (!state.observe(drop))
			{
				continue;
			}
			possessions.candidate(drop, tick);
			if (stack.price <= 0)
			{
				incomplete = true;
			}
			else
			{
				try
				{
					estimate = Math.addExact(estimate, Math.multiplyExact(stack.price, stack.quantity));
				}
				catch (ArithmeticException ex)
				{
					incomplete = true;
				}
			}
		}
		return true;
	}
}
