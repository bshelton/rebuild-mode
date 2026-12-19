package com.rebuildmode;

import java.nio.charset.StandardCharsets;
import java.util.function.IntFunction;
import java.util.zip.CRC32;
import static com.rebuildmode.Rebuild.require;

// Small histories retain the original Base64 value. A larger slot contains
// a descriptor. Never replay a partial or mixed set of configuration updates.
final class SyncParts
{
	static final int LIMIT = 16 * ProfileSync.MAX_VALUE;
	private static final String MARKER = "parts1:";

	static int count(String value)
	{
		return value.length() <= ProfileSync.MAX_VALUE ? 0 : (value.length() - 1) / ProfileSync.MAX_VALUE + 1;
	}

	static String part(String value, int index)
	{
		int start = index * ProfileSync.MAX_VALUE;
		return value.substring(start, Math.min(value.length(), start + ProfileSync.MAX_VALUE));
	}

	static String descriptor(String value)
	{
		require(value.length() <= LIMIT);
		if (count(value) == 0)
		{
			return value;
		}
		CRC32 crc = new CRC32();
		crc.update(value.getBytes(StandardCharsets.US_ASCII));
		return MARKER + value.length() + ":" + crc.getValue();
	}

	static String read(String header, IntFunction<String> fetch)
	{
		require(header != null && header.length() <= ProfileSync.MAX_VALUE);
		if (!header.startsWith(MARKER))
		{
			return header;
		}
		int end = header.indexOf(':', MARKER.length());
		require(end > MARKER.length() && end <= MARKER.length() + 7);
		int length = Integer.parseInt(header.substring(MARKER.length(), end));
		require(length > ProfileSync.MAX_VALUE && length <= LIMIT);
		StringBuilder result = new StringBuilder(length);
		for (int i = 0; result.length() < length; i++)
		{
			String part = fetch.apply(i);
			require(part != null && part.length() == Math.min(ProfileSync.MAX_VALUE, length - result.length()));
			result.append(part);
		}
		String value = result.toString();
		require(header.equals(descriptor(value)));
		return value;
	}
}
