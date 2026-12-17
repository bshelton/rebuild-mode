package com.rebuildmode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.ItemManager;

// Per-run client-thread cache. Rendering uses only an immutable copy of gear IDs.
final class ContainerTracker
{
	final SupplyTracker supplies;
	private final Client client;
	private final ItemManager items;
	private final GearOverlay overlay;
	private final Map<Integer, Integer> canonical = new HashMap<>();
	private final Map<Integer, Integer> gear = new HashMap<>();
	private Set<Integer> wornGear = Set.of();

	ContainerTracker(Client client, ItemManager items, GearOverlay overlay)
	{
		this.client = client;
		supplies = new SupplyTracker(client, items);
		this.items = items;
		this.overlay = overlay;
		overlay.setGear(Map.of());
	}

	private boolean bankOpen()
	{
		return visible(InterfaceID.Bankmain.ITEMS);
	}

	private boolean visible(int component)
	{
		Widget widget = client.getWidget(component);
		return widget != null && !widget.isHidden();
	}

	int sackCount(int raw)
	{
		ItemContainer sack = client.getItemContainer(InventoryID.BONESACK_INV);
		return sack == null ? 0 : sack.count(raw);
	}

	void baseline(Possessions possessions, Rebuild state)
	{
		possessions.resetInventory();
		supplies.changed(true);
		update(InventoryID.INV, client.getItemContainer(InventoryID.INV), possessions, state);
		update(InventoryID.WORN, client.getItemContainer(InventoryID.WORN), possessions, state);
		if (bankOpen())
		{
			update(InventoryID.BANK, client.getItemContainer(InventoryID.BANK), possessions, state);
		}
	}

	boolean reclaimVisible()
	{
		return visible(InterfaceID.DeathOffice.UNIVERSE) || visible(InterfaceID.GravestoneGeneric.UNIVERSE)
			|| visible(InterfaceID.GravestoneRetrieval.UNIVERSE);
	}

	private boolean transferOpen()
	{
		return bankOpen() || visible(InterfaceID.GeOffers.UNIVERSE) || visible(InterfaceID.GeCollect.UNIVERSE)
			|| visible(InterfaceID.Trademain.UNIVERSE) || visible(InterfaceID.Tradeconfirm.UNIVERSE);
	}

	boolean update(int containerId, ItemContainer container, Possessions possessions, Rebuild state)
	{
		if (container == null)
		{
			return false;
		}
		Possessions.Location location;
		switch (containerId)
		{
			case InventoryID.BONESACK_INV:
				return possessions.sackChanged(container::count, client.getTickCount(), transferOpen(), state);
			case InventoryID.INV: location = Possessions.Location.INVENTORY; break;
			case InventoryID.WORN: location = Possessions.Location.EQUIPMENT; break;
			case InventoryID.BANK: location = Possessions.Location.BANK; break;
			default: return false;
		}
		int knownGear = gear.size();
		Map<Integer, Long> counts = new HashMap<>();
		Map<Integer, Long> rawCounts = new HashMap<>();
		for (Item item : container.getItems())
		{
			int raw = item.getId();
			if (raw <= 0 || item.getQuantity() <= 0 || Gauntlet.temporary(raw))
			{
				continue;
			}
			int id = canonical.computeIfAbsent(raw, this::identify);
			if (id <= 0)
			{
				continue;
			}
			counts.merge(id, (long) item.getQuantity(), Long::sum);
			if (containerId == InventoryID.INV)
			{
				rawCounts.merge(raw, (long) item.getQuantity(), Long::sum);
			}
		}
		if (knownGear != gear.size())
		{
			overlay.setGear(gear);
		}
		if (containerId == InventoryID.WORN)
		{
			wornGear = new HashSet<>(counts.keySet());
			wornGear.removeIf(id -> !gear.containsKey(id));
		}
		boolean transfer = transferOpen();
		if (state.wallet())
		{
			if (containerId == InventoryID.WORN)
			{
				supplies.worn(container.getItem(EquipmentInventorySlot.AMMO.getSlotIdx()));
			}
			supplies.changed(transfer || containerId == InventoryID.BANK);
		}
		return possessions.update(location, counts, rawCounts, client.getTickCount(), transfer, state);
	}

	private int identify(int raw)
	{
		if (items.getItemComposition(raw).getPlaceholderTemplateId() != -1)
		{
			return -1;
		}
		int id = items.canonicalize(raw);
		if (Gear.matches(items, id))
		{
			gear.put(raw, id);
			gear.put(id, id);
		}
		return id;
	}

	Set<Integer> locked(Rebuild state)
	{
		Set<Integer> locked = new HashSet<>(wornGear);
		locked.removeIf(state::unlocked);
		return locked;
	}
}
