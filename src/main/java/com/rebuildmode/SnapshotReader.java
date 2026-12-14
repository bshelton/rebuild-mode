package com.rebuildmode;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.ItemManager;
import static com.rebuildmode.StartingItems.Source;

// Client-thread only. No script invocation, menu actions, or game input.
final class SnapshotReader
{
	// No named ScriptID in 1.13.10. Reverify this search callback after game updates.
	static final int LOG_SEARCH_ITEM = 4100;
	private final Client client;
	private final ItemManager items;
	private final Set<Integer> logIds = new HashSet<>();
	private Object draft;

	SnapshotReader(Client client, ItemManager items)
	{
		this.client = client;
		this.items = items;
	}

	void clear()
	{
		draft = null;
		logIds.clear();
	}

	private void useDraft(Object token)
	{
		if (draft != token)
		{
			draft = token;
			logIds.clear();
		}
	}

	void observe(ScriptPreFired event, Object token)
	{
		if (event.getScriptId() != LOG_SEARCH_ITEM || token == null || event.getScriptEvent() == null)
		{
			return;
		}
		Widget log = client.getWidget(InterfaceID.Collection.UNIVERSE);
		if (log == null || log.isHidden())
		{
			return;
		}
		useDraft(token);
		Object[] args = event.getScriptEvent().getArguments();
		if (args != null && args.length > 1 && args[1] instanceof Integer)
		{
			int raw = (Integer) args[1];
			if (raw > 0 && raw < client.getItemCount())
			{
				logIds.add(raw);
			}
		}
	}

	StartingItems.Result read(Source source, String query, Object token, Set<Integer> catalog)
	{
		useDraft(token);
		Map<Integer, String> result = new LinkedHashMap<>();
		switch (source)
		{
			case STARTER:
				if (query.isEmpty())
				{
					for (int id : catalog)
					{
						if (!Gear.STARTING_CATALOG.contains(id))
						{
							add(result, id, 1, 0);
						}
					}
					return new StartingItems.Result(result, "");
				}
				if (query.matches("[0-9]{1,8}"))
				{
					add(result, Integer.parseInt(query), 1, 0);
				}
				else if (query.length() >= 2)
				{
					for (var price : items.search(query))
					{
						add(result, price.getId(), 1, 0);
						if (result.size() >= 100)
						{
							break;
						}
					}
				}
				return new StartingItems.Result(result, "Gear only. Search by name for up to 100 results or enter an item ID.");
			case DIARY:
				for (Reward reward : DiaryReward.scan(client::getVarbitValue))
				{
					result.put(reward.id, items.getItemComposition(reward.id).getMembersName());
				}
				return new StartingItems.Result(result, "Check that you claimed each reward before selecting it.");
			case LOG:
				Widget page = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
				if (page != null && !page.isHidden())
				{
					for (Widget child : page.getDynamicChildren())
					{
						if (child != null && !child.isHidden())
						{
							add(result, child.getItemId(), child.getItemQuantity(), child.getOpacity());
						}
					}
				}
				for (int id : logIds)
				{
					add(result, id, 1, 0);
				}
				return new StartingItems.Result(result, "Partial coverage. Only observed gear is listed. Check each selection.");
			case BANK:
				Widget bank = client.getWidget(InterfaceID.Bankmain.ITEMS);
				if (bank == null || bank.isHidden())
				{
					return new StartingItems.Result(Map.of(), "Open your bank in game and scan again.");
				}
				break;
			default:
				break;
		}
		int id = source == Source.BANK ? InventoryID.BANK : source == Source.INVENTORY ? InventoryID.INV : InventoryID.WORN;
		ItemContainer container = client.getItemContainer(id);
		if (container == null)
		{
			return new StartingItems.Result(Map.of(), "Container unavailable. Open it in game and scan again.");
		}
		for (Item item : container.getItems())
		{
			add(result, item.getId(), item.getQuantity(), 0);
		}
		return new StartingItems.Result(result, "Gear only. Supplies and ammunition are excluded.");
	}

	private void add(Map<Integer, String> result, int raw, int quantity, int opacity)
	{
		if (raw <= 0 || raw >= client.getItemCount()
			|| !StartingItems.eligible(raw, quantity, items.getItemComposition(raw).getPlaceholderTemplateId(), opacity))
		{
			return;
		}
		int id = items.canonicalize(raw);
		if (id <= 0 || result.containsKey(id) || !Gear.matches(items, id))
		{
			return;
		}
		String name = items.getItemComposition(id).getMembersName();
		if (name != null && !name.equalsIgnoreCase("null"))
		{
			result.put(id, name);
		}
	}
}
