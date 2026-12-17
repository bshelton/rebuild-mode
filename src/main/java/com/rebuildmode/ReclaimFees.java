package com.rebuildmode;

import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.util.Text;

// A bank payment may be followed by the total including Death's Coffer.
// Keep bank-only reports until the server finishes reporting this reclaim.
final class ReclaimFees
{
	private static final String GP = "([0-9]{1,3}(?:,[0-9]{3}){1,3}|[0-9]{1,10}) (?:x )?coins?";
	private static final Pattern TOTAL = Pattern.compile("Death charges you " + GP + "[.].*", Pattern.CASE_INSENSITIVE);
	private static final Pattern BANK = Pattern.compile("Payment has been taken from your bank: " + GP + "[.]?", Pattern.CASE_INSENSITIVE);
	private static final String SUCCESS = "You successfully retrieved everything from your gravestone.";
	private int clicked = -1;
	private int bankTick;
	private long bank;
	private boolean confirmed;
	private int totalTick = -1;

	void clicked(int tick)
	{
		clicked = tick;
	}

	void reset()
	{
		clicked = -1;
		totalTick = -1;
		bank = 0;
	}

	long message(String text, int tick, BooleanSupplier reclaimVisible)
	{
		String line = Text.removeTags(text).replace('\u00a0', ' ').trim();
		if (line.startsWith("Death charges you "))
		{
			long fee = amount(TOTAL, line);
			if (fee > 0)
			{
				bank = 0;
				totalTick = tick;
				clicked = -1;
			}
			return fee;
		}
		if (line.startsWith("Payment has been taken from your bank:"))
		{
			long paid = amount(BANK, line);
			if (paid > 0 && tick != totalTick)
			{
				bank = paid;
				bankTick = tick;
				confirmed = (clicked >= 0 && tick >= clicked && tick - clicked <= 4) || reclaimVisible.getAsBoolean();
				clicked = -1;
			}
		}
		else if (bank > 0 && tick >= bankTick && tick - bankTick <= 3 && SUCCESS.equals(line))
		{
			confirmed = true;
		}
		return 0;
	}

	long poll(int tick)
	{
		if (bank == 0 || tick == bankTick || (!confirmed && tick >= bankTick && tick - bankTick <= 3))
		{
			return 0;
		}
		long fee = confirmed && tick > bankTick ? bank : 0;
		bank = 0;
		return fee;
	}

	private static long amount(Pattern format, String line)
	{
		Matcher match = format.matcher(line);
		if (!match.matches())
		{
			return 0;
		}
		long coins = Long.parseLong(match.group(1).replace(",", ""));
		return coins <= Integer.MAX_VALUE ? coins : 0;
	}
}
