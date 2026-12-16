package com.rebuildmode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.Item;
import net.runelite.api.NPC;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemVariationMapping;

// Reads changed containers only. Rune pouch contents can change without an inventory event.
final class SupplyTracker
{
	private static final int[] TYPES = {VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2,
		VarbitID.RUNE_POUCH_TYPE_3, VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6};
	private static final int[] QUANTITIES = {VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2,
		VarbitID.RUNE_POUCH_QUANTITY_3, VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6};
	private static final Pattern DOSES = Pattern.compile("\\(([1-9])\\)$");
	private final Client client;
	private final ItemManager items;
	private final Set<Integer> runes = new HashSet<>();
	private boolean dirty;
	private boolean transfer = true;
	private int ammo;
	private int suppressUntil = -1;

	SupplyTracker(Client client, ItemManager items)
	{
		this.client = client;
		this.items = items;
	}

	static boolean pouchChanged(int varbit)
	{
		for (int i = 0; i < TYPES.length; i++)
		{
			if (varbit == TYPES[i] || varbit == QUANTITIES[i])
			{
				return true;
			}
		}
		return false;
	}

	void changed(boolean moving)
	{
		dirty = true;
		transfer |= moving;
	}

	void death()
	{
		suppressUntil = client.getTickCount() + 8;
		changed(true);
	}

	void dropping()
	{
		// Dropping a small stack during combat must not look like a cast.
		suppressUntil = Math.max(suppressUntil, client.getTickCount() + 2);
		changed(true);
	}

	void worn(Item item)
	{
		ammo = item != null && item.getId() > 0 && items.getItemComposition(item.getId()).isStackable()
			? items.canonicalize(item.getId()) : 0;
	}

	void consume(SessionProfit profit, int raw, boolean drink)
	{
		if (raw <= 0 || raw >= client.getItemCount() || items.getItemComposition(raw).getNote() != -1)
		{
			return;
		}
		int id = items.canonicalize(raw);
		long price = drink ? drinkPrice(id) : items.getItemPrice(id);
		profit.click(id, drink ? SessionProfit.Cost.DRINK : SessionProfit.Cost.FOOD, price, client.getTickCount());
	}

	private long drinkPrice(int id)
	{
		String name = items.getItemComposition(id).getMembersName();
		Matcher doses = DOSES.matcher(name);
		if (!doses.find())
		{
			return items.getItemPrice(id);
		}
		// Prefer a consistent four-dose replacement cost over thinly traded partial vials.
		String full = name.substring(0, doses.start()) + "(4)";
		for (int variant : ItemVariationMapping.getVariations(ItemVariationMapping.map(id)))
		{
			if (full.equals(items.getItemComposition(variant).getMembersName()))
			{
				long price = items.getItemPrice(variant);
				if (price > 0)
				{
					return perDose(price, 4);
				}
			}
		}
		return perDose(items.getItemPrice(id), Integer.parseInt(doses.group(1)));
	}

	static long perDose(long price, int doses)
	{
		return price <= 0 ? 0 : Math.max(1, Math.round((double) price / doses));
	}

	boolean flush(Possessions possessions, Rebuild state)
	{
		if (!dirty)
		{
			return false;
		}
		dirty = false;
		Possessions.Snapshot current = possessions.snapshot();
		if (current.getInventory() == null)
		{
			transfer = true;
			return false;
		}
		Map<Integer, Long> held = new HashMap<>(current.getInventory());
		if (current.getEquipment() != null)
		{
			current.getEquipment().forEach((id, count) -> held.merge(id, count, Long::sum));
		}
		boolean pouch = held.containsKey(ItemID.BH_RUNE_POUCH) || held.containsKey(ItemID.DIVINE_RUNE_POUCH)
			|| held.containsKey(ItemID.BH_RUNE_POUCH_TROUVER) || held.containsKey(ItemID.DIVINE_RUNE_POUCH_TROUVER);
		EnumComposition mapping = pouch || runes.isEmpty() ? client.getEnum(EnumID.RUNEPOUCH_RUNE) : null;
		if (mapping != null && runes.isEmpty() && mapping.getIntVals() != null)
		{
			for (int id : mapping.getIntVals())
			{
				if (id > 0)
				{
					runes.add(id);
				}
			}
		}
		if (pouch && mapping != null)
		{
			for (int i = 0; i < TYPES.length; i++)
			{
				int quantity = client.getVarbitValue(QUANTITIES[i]);
				if (quantity > 0)
				{
					int rune = mapping.getIntValue(client.getVarbitValue(TYPES[i]));
					if (rune > 0)
					{
						held.merge(rune, (long) quantity, Long::sum);
					}
				}
			}
		}
		int tick = client.getTickCount();
		boolean moving = transfer || tick <= suppressUntil || visible(InterfaceID.RunePouch.UNIVERSE)
			|| visible(InterfaceID.WildernessLootingbag.UNIVERSE) || visible(InterfaceID.BankDepositImp.UNIVERSE)
			|| visible(InterfaceID.BankDepositbox.UNIVERSE) || visible(InterfaceID.Shopmain.UNIVERSE)
			|| visible(InterfaceID.GravestoneRetrieval.UNIVERSE) || visible(InterfaceID.DeathOffice.UNIVERSE);
		transfer = false;
		SessionProfit.Snapshot before = possessions.profit.snapshot();
		possessions.profit.observe(held, ammo, runes, tick, client.getLocalPlayer().getInteracting() instanceof NPC,
			moving, items::getItemPrice);
		return possessions.profit.postCosts(state, before);
	}

	private boolean visible(int component)
	{
		var widget = client.getWidget(component);
		return widget != null && !widget.isHidden();
	}
}
