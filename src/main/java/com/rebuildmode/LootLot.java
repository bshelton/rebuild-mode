package com.rebuildmode;

import lombok.Value;

// A confirmed quantity with its own provenance. Never represents spendable GP.
@Value
final class LootLot
{
	Rebuild.Event drop;
	long confirmed;
	long remaining;

	LootLot remove(long quantity)
	{
		Rebuild.require(quantity > 0 && quantity <= remaining);
		return new LootLot(drop, confirmed, remaining - quantity);
	}
}
