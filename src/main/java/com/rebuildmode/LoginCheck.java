package com.rebuildmode;

import net.runelite.api.GameState;

// RuneLite can announce LOGGED_IN before either the RS profile or player is available.
enum LoginCheck
{
	SIGNED_OUT, WAITING, LOAD, PUBLISH, NONE;

	static LoginCheck next(GameState game, String key, String playerName, String requestedKey,
		boolean loaded, boolean displayed)
	{
		if (game == GameState.LOADING)
		{
			return NONE;
		}
		if (game != GameState.LOGGED_IN)
		{
			return SIGNED_OUT;
		}
		if (key == null || playerName == null || playerName.isBlank())
		{
			return WAITING;
		}
		if (!key.equals(requestedKey))
		{
			return LOAD;
		}
		return loaded && !displayed ? PUBLISH : NONE;
	}
}
