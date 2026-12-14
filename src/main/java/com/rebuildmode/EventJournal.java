package com.rebuildmode;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;

// Only the client thread appends after profile load. Completed pages never change,
// so publishing to Swing and the writer needs only a page index and the open tail.
final class EventJournal extends AbstractList<Rebuild.Event> implements RandomAccess
{
	private static final int PAGE_SIZE = 256;
	private final List<Rebuild.Event[]> pages = new ArrayList<>();
	private int size;
	private List<Rebuild.Event> saved = List.of();

	void append(Rebuild.Event event)
	{
		int offset = size % PAGE_SIZE;
		if (offset == 0)
		{
			pages.add(new Rebuild.Event[PAGE_SIZE]);
		}
		pages.get(size / PAGE_SIZE)[offset] = event;
		size++;
		modCount++;
	}

	@Override
	public int size()
	{
		return size;
	}

	@Override
	public Rebuild.Event get(int index)
	{
		Objects.checkIndex(index, size);
		return pages.get(index / PAGE_SIZE)[index % PAGE_SIZE];
	}

	List<Rebuild.Event> snapshot()
	{
		if (saved.size() != size)
		{
			Rebuild.Event[][] copy = pages.toArray(new Rebuild.Event[0][]);
			if (size % PAGE_SIZE != 0)
			{
				int last = copy.length - 1;
				copy[last] = Arrays.copyOf(copy[last], size % PAGE_SIZE);
			}
			saved = new Snapshot(copy, size);
		}
		return saved;
	}

	private static final class Snapshot extends AbstractList<Rebuild.Event> implements RandomAccess
	{
		private final Rebuild.Event[][] pages;
		private final int size;

		Snapshot(Rebuild.Event[][] pages, int size)
		{
			this.pages = pages;
			this.size = size;
		}

		@Override
		public int size()
		{
			return size;
		}

		@Override
		public Rebuild.Event get(int index)
		{
			Objects.checkIndex(index, size);
			return pages[index / PAGE_SIZE][index % PAGE_SIZE];
		}
	}
}
