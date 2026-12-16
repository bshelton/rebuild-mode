package com.rebuildmode;

import java.util.List;
import java.util.function.Consumer;
import static com.rebuildmode.Rebuild.Kind.*;

enum ItemAction
{
	UNLOCK("Unlock manually", MANUAL_UNLOCK),
	LOCK("Re-lock", REVOKE),
	ADD("Add goal", GOAL),
	START_GRIND("Set current grind", GRIND),
	STOP_GRIND("Pause grind", PAUSE),
	REMOVE("Remove goal", REMOVE_GOAL);

	final String label;
	private final Rebuild.Kind kind;

	ItemAction(String label, Rebuild.Kind kind)
	{
		this.label = label;
		this.kind = kind;
	}

	static List<ItemAction> options(View view, int id)
	{
		ItemAction permission = view.unlocked(id) ? LOCK : UNLOCK;
		return view.goals.contains(id)
			? List.of(permission, view.grind == id ? STOP_GRIND : START_GRIND, REMOVE)
			: List.of(permission, ADD);
	}

	void applyFromMenu(Rebuild state, int id, String name, Consumer<String> chat)
	{
		// A pickup may have changed the permission while the menu was open.
		if ((this == UNLOCK && state.unlocked(id)) || (this == LOCK && !state.unlocked(id)))
		{
			return;
		}
		apply(state, id, name, "");
		if (this == UNLOCK || this == LOCK)
		{
			chat.accept("Rebuild Mode: " + (this == UNLOCK ? "Unlocked " : "Re-locked ") + name + ".");
		}
	}

	void apply(Rebuild state, int id, String name, String note)
	{
		if ((this == ADD || this == UNLOCK) && !state.catalog.contains(id))
		{
			state.apply(Rebuild.Event.action(TRACK, id, 0, "", name));
		}
		state.apply(Rebuild.Event.action(kind, id, 0, "", note));
	}
}
