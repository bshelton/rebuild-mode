package com.rebuildmode;

import net.runelite.api.MenuAction;
import net.runelite.api.gameval.InterfaceID;

public enum GeRestriction
{
	GEAR("All locked gear"),
	TRACKED("Locked dashboard items"),
	ALL("Every locked item"),
	OFF("Off");

	private final String label;

	GeRestriction(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	static boolean isConfirmation(MenuAction action, int component)
	{
		return component == InterfaceID.GeOffers.SETUP_CONFIRM
			&& (action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY);
	}

	boolean blocks(Rebuild state, int offerType, int id, boolean gear)
	{
		// GE_NEWOFFER_TYPE is 0 for buy and 1 for sell. Ignore unknown types.
		if (state.run == 0 || offerType != 0 || id <= 0 || state.unlocked(id))
		{
			return false;
		}
		if (state.dropOnly())
		{
			return true;
		}
		switch (this)
		{
			case GEAR:
				return gear || Gear.STARTING_CATALOG.contains(id);
			case TRACKED:
				return state.catalog.contains(id);
			case ALL:
				return true;
			default:
				return false;
		}
	}
}
