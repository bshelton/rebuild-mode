package com.rebuildmode;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class Reward
{
	final int id;
	final Rebuild.Kind kind;
	final int reference;
	final String label;

	void grant(Rebuild state)
	{
		if (state.run > 0 && !state.permissions.containsKey(id))
		{
			state.apply(Rebuild.Event.action(kind, id, 0, Integer.toString(reference), label));
		}
	}
}
