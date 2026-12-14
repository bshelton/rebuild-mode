package com.rebuildmode;

import net.runelite.api.GameState;
import org.junit.Test;
import static com.rebuildmode.LoginCheck.*;
import static net.runelite.api.GameState.LOGGED_IN;
import static org.junit.Assert.assertEquals;

public class LoginCheckTest
{
	@Test
	public void loginBeforePlayerRecoversOnNextTick()
	{
		assertEquals(WAITING, next(LOGGED_IN, "a", null, null, false, false));
		assertEquals(WAITING, next(LOGGED_IN, "a", "", null, false, false));
		assertEquals(LOAD, next(LOGGED_IN, "a", "Player", null, false, false));
		assertEquals(NONE, next(LOGGED_IN, "a", "Player", "a", false, false));
		assertEquals(PUBLISH, next(LOGGED_IN, "a", "Player", "a", true, false));
		assertEquals(NONE, next(LOGGED_IN, "a", "Player", "a", true, true));
	}

	@Test
	public void lateProfileAndSwitchNeverPublishOldData()
	{
		assertEquals(WAITING, next(LOGGED_IN, null, "Player", "a", true, true));
		assertEquals(LOAD, next(LOGGED_IN, "b", "Player", "a", true, true));
		assertEquals(SIGNED_OUT, next(GameState.HOPPING, "a", "Player", "a", true, true));
		assertEquals(SIGNED_OUT, next(GameState.LOGIN_SCREEN, null, null, "a", true, true));
		assertEquals(NONE, next(GameState.LOADING, "a", null, "a", true, true));
	}
}
