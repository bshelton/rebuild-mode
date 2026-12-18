package com.rebuildmode;

import com.google.inject.Provides;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.Player;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.ItemStats;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.loottracker.LootRecordType;

@PluginDescriptor(name = "Rebuild Mode", internalName = "rebuild-mode",
	description = "Track gear unlocks, goals, loot and eligible GP during a self-imposed rebuild.",
	tags = {"rebuild", "gear", "progress", "loot", "challenge"})
public class RebuildModePlugin extends Plugin
{
	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ConfigManager configs;
	@Inject private RebuildModeConfig config;
	@Inject private ItemManager items;
	@Inject private ClientToolbar toolbar;
	@Inject private OverlayManager overlays;
	@Inject private ScheduledExecutorService executor;

	private NavigationButton button;
	private volatile Session active;
	// Chained on the client thread. Pending writes finish before any subsequent login reads.
	private CompletableFuture<Void> io = CompletableFuture.completedFuture(null);

	@Provides
	RebuildModeConfig provideConfig(ConfigManager manager)
	{
		return manager.getConfig(RebuildModeConfig.class);
	}

	@Override
	protected void startUp()
	{
		Session session = new Session();
		active = session;
		button = NavigationButton.builder().tooltip("Rebuild Mode").icon(ImageUtil.loadImageResource(RebuildModePlugin.class, "icon.png"))
			.panel(session.panel).build();
		toolbar.addNavigation(button);
		overlays.add(session.overlay);
		overlays.add(session.gearOverlay);
		overlays.add(session.unlocks);
		session.display(null, "Log in to start");
		reload();
	}

	@Override
	protected void shutDown()
	{
		Session session = active;
		active = null;
		toolbar.removeNavigation(button);
		overlays.remove(session.overlay);
		overlays.remove(session.gearOverlay);
		overlays.remove(session.unlocks);
		session.dashboard.dispose();
		SwingUtilities.invokeLater(() -> session.panel.syncWarning(null));
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		Session session = active;
		if (session != null && session.loot != null && event.getGameState() != GameState.LOGGED_IN)
		{
			session.loot.raid = null;
			session.loot.possessions.lunar.reset();
			if (event.getGameState() != GameState.LOADING)
			{
				session.loot.fees.reset();
			}
		}
		if (event.getGameState() != GameState.LOADING)
		{
			reload();
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		Session session = active;
		if (session == null || !session.ready()
			|| (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM))
		{
			return;
		}
		if (event.getType() == ChatMessageType.GAMEMESSAGE && session.state.wallet())
		{
			long fee = session.loot.fees.message(event.getMessage(), client.getTickCount(), session.containers::reclaimVisible);
			if (session.loot.possessions.profit.reclaim(session.state, fee))
			{
				session.publish(true);
				return;
			}
		}
		if (session.state.grinds.message(session.state, event.getMessage()))
		{
			session.publish(true);
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		Session session = active;
		if (session != null && session.containers != null && event.getVarbitId() == VarbitID.PLAYER_IN_GAUNTLET)
		{
			session.inGauntlet();
		}
		if (session != null && session.containers != null && session.state.wallet()
			&& SupplyTracker.pouchChanged(event.getVarbitId()))
		{
			session.containers.supplies.changed(false);
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		Session session = active;
		if (session != null && session.containers != null && event.getActor() == client.getLocalPlayer())
		{
			session.containers.supplies.death();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		Session session = active;
		if (session == null)
		{
			return;
		}
		if (session.overlay.view == null || !session.ready())
		{
			session.load();
			return;
		}
		session.checkGauntlet();
		if (session.state.wallet())
		{
			boolean fee = session.loot.possessions.profit.reclaim(session.state, session.loot.fees.poll(client.getTickCount()));
			boolean supplies = !session.insideGauntlet && session.containers.supplies.flush(session.loot.possessions, session.state);
			if (fee || supplies)
			{
				session.publish(true);
			}
		}
		if (session.state.wallet() && session.baselineTicks > 0
			&& --session.baselineTicks == 0)
		{
			GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
			int before = session.state.history.size();
			for (int slot = 0; slot < offers.length; slot++)
			{
				session.observeOffer(slot, offers[slot], true);
			}
			if (before != session.state.history.size())
			{
				session.publish(true);
			}
		}
		if (!session.confirmations.isEmpty())
		{
			session.checkConfirmations();
		}
		if (session.state.grind != 0 && ++session.activeTicks >= 50)
		{
			session.flushTicks();
			session.publish(true);
		}
		else if (session.activeTicks > 0 && session.activeTicks % 10 == 0)
		{
			session.overlay.updateRate(session.overlay.view, session.activeTicks);
		}
		if (session.dirty)
		{
			session.publish(false);
		}
	}

	@Subscribe
	public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
	{
		Session session = active;
		if (session != null && session.ready() && session.state.wallet() && session.baselineTicks == 0)
		{
			int before = session.state.history.size();
			session.observeOffer(event.getSlot(), event.getOffer(), false);
			if (session.state.history.size() != before)
			{
				session.publish(true);
			}
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		Session session = active;
		if (session != null && session.ready() && session.state.run > 0 && !session.inGauntlet())
		{
			int before = session.state.history.size();
			if (event.getContainerId() == InventoryID.PMOON_REWARDINV)
			{
				Possessions held = session.loot.possessions;
				if (config.autoPickups() || session.state.dropOnly())
				{
					held.lunar.changed(session.state, held.profit, client.getTickCount(), event.getItemContainer()::count);
				}
				if (session.state.history.size() != before)
				{
					session.publish(true);
				}
				return;
			}
			RaidRewards raid = session.loot.raid;
			if (raid != null && raid.watching(event.getContainerId()))
			{
				session.flushTicks();
				if (raid.changed(session.loot, session.state, client.getTickCount(), System.currentTimeMillis(),
					event.getItemContainer()::count, config.autoPickups()))
				{
					session.publish(true);
				}
				return;
			}
			session.dirty |= session.containers.update(event.getContainerId(), event.getItemContainer(),
				session.loot.possessions, session.state);
			int coins = session.loot.possessions.claimCoins();
			if (coins > 0 && config.autoPickups())
			{
				session.loot.receive(session.state, client.getTickCount(), System.currentTimeMillis(),
					"Pickpocket coin pouches", List.of(new LootSession.Stack(ItemID.COINS, ItemID.COINS, coins, 1, false)),
					RewardSource.CLAIMED, true);
			}
			if (session.state.history.size() != before)
			{
				session.publish(true);
			}
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		reload();
	}

	private void reload()
	{
		Session session = active;
		clientThread.invokeLater(() ->
		{
			if (session != null && session == active)
			{
				session.load();
			}
		});
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		Session session = active;
		if (session != null && event.getScriptId() == SnapshotReader.LOG_SEARCH_ITEM
			&& session.dashboard.draft != null && session.ready())
		{
			session.snapshots.observe(event, session.dashboard.draft);
		}
	}

	private int menuItem(MenuEntry entry)
	{
		int raw = ItemMenu.rawId(entry);
		if (raw <= 0 || raw >= client.getItemCount() || items.getItemComposition(raw).getPlaceholderTemplateId() != -1)
		{
			return -1;
		}
		return items.canonicalize(raw);
	}

	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		Session session = active;
		if (session == null || !session.ready() || session.state.run == 0 || session.inGauntlet())
		{
			return;
		}
		View view = session.overlay.view;
		if (view == null || view.run != session.state.run)
		{
			return;
		}
		MenuEntry[] entries = event.getMenuEntries();
		for (int index = entries.length - 1; index >= 0; index--)
		{
			MenuEntry entry = entries[index];
			if (!ItemMenu.supported(entry.getType(), entry.getParam1()))
			{
				continue;
			}
			int id = menuItem(entry);
			if (id <= 0)
			{
				continue;
			}
			String name = items.getItemComposition(id).getMembersName();
			Menu menu = client.getMenu().createMenuEntry(1).setOption("Rebuild Mode")
				.setTarget(name).setType(MenuAction.RUNELITE).createSubMenu();
			for (ItemAction action : ItemAction.options(view, id))
			{
				menu.createMenuEntry(0).setOption(action.label).setType(MenuAction.RUNELITE)
					.onClick(ignored -> view.edit.accept(state -> action.applyFromMenu(state, id, name,
						message -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", message, null))));
			}
			return;
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		Session session = active;
		if (event.isConsumed() || session == null || session.inGauntlet())
		{
			return;
		}
		MenuAction action = event.getMenuAction();
		if ((action == MenuAction.GAME_OBJECT_FIRST_OPTION || action == MenuAction.GAME_OBJECT_SECOND_OPTION)
			&& session.ready() && session.state.run > 0 && client.getVarbitValue(VarbitID.GAUNTLET_REWARD_AVAILABLE) != 0)
		{
			session.loot.gauntlet.click(event.getId(), client.getTickCount());
		}
		if (session.loot != null && (action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY)
			&& (event.getParam1() == InterfaceID.DeathOffice.TAKEALL
			|| event.getParam1() == InterfaceID.DeathOffice.ITEMS || event.getParam1() == InterfaceID.GravestoneGeneric.PAYBUTTON
			|| event.getParam1() == InterfaceID.GravestoneRetrieval.BUTTON || event.getParam1() == InterfaceID.GravestoneRetrieval.BUTTON_BANK))
		{
			session.loot.fees.clicked(client.getTickCount());
		}
		if (session.loot != null)
		{
			session.loot.possessions.lunar.click(event.getParam1(), event.getMenuOption(),
				event.getMenuEntry().getItemId(), client.getTickCount());
		}
		if (session.loot != null && session.loot.raid != null)
		{
			session.loot.raid.click(event.getParam1(), event.getMenuOption(),
				event.getMenuEntry().getItemId(), client.getTickCount());
		}
		if (event.getParam1() == InterfaceID.Inventory.ITEMS
			&& (action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY)
			&& session.ready() && session.state.wallet())
		{
			String option = event.getMenuOption();
			if ("Open-all".equalsIgnoreCase(option) || "Open".equalsIgnoreCase(option))
			{
				session.loot.possessions.pouches.open(ItemMenu.rawId(event.getMenuEntry()), client.getTickCount());
			}
			boolean drink = "Drink".equalsIgnoreCase(option);
			if (drink || "Eat".equalsIgnoreCase(option))
			{
				session.containers.supplies.consume(session.loot.possessions.profit, ItemMenu.rawId(event.getMenuEntry()), drink);
			}
			else if ("Drop".equalsIgnoreCase(option))
			{
				session.containers.supplies.dropping();
			}
		}
		if ("Take".equalsIgnoreCase(event.getMenuOption()) && (action == MenuAction.GROUND_ITEM_FIRST_OPTION
			|| action == MenuAction.GROUND_ITEM_SECOND_OPTION || action == MenuAction.GROUND_ITEM_THIRD_OPTION
			|| action == MenuAction.GROUND_ITEM_FOURTH_OPTION || action == MenuAction.GROUND_ITEM_FIFTH_OPTION))
		{
			if (session.ready() && session.state.run > 0)
			{
				int raw = event.getId();
				session.loot.possessions.take(raw, items.canonicalize(raw), client.getTickCount(), config.autoPickups(),
					session.containers.sackCount(raw));
			}
			return;
		}
		if (config.blockLocked() && ItemMenu.equip(action, event.getParam1(), event.getMenuOption())
			&& session.ready() && session.state.run > 0)
		{
			int id = menuItem(event.getMenuEntry());
			if (ItemMenu.block(event, session.state, id, id > 0 && Gear.matches(items, id)))
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Rebuild Mode: "
					+ items.getItemComposition(id).getMembersName() + " is locked. Equip blocked.", null);
			}
			return;
		}
		if (!GeRestriction.isConfirmation(action, event.getParam1()))
		{
			return;
		}
		GeRestriction restriction = config.geRestriction();
		if (!session.ready() || session.state.run == 0 || (restriction == GeRestriction.OFF && session.state.wallet()))
		{
			return;
		}
		int type = client.getVarbitValue(VarbitID.GE_NEWOFFER_TYPE);
		int raw = client.getVarpValue(VarPlayerID.TRADINGPOST_SEARCH);
		if (type != 0 || raw <= 0 || raw >= client.getItemCount())
		{
			return;
		}
		int id = items.canonicalize(raw);
		boolean gear = Gear.matches(items, id);
		if (!restriction.blocks(session.state, type, id, gear))
		{
			return;
		}
		String name = items.getItemComposition(id).getMembersName();
		String reason = name + " is locked in run " + session.state.run + ".";
		if (session.state.dropOnly())
		{
			reason = "Obtain " + name + " before buying it on the GE.";
		}
		else if (gear && session.state.wallet())
		{
			int slot = client.getVarbitValue(VarbitID.GE_SELECTEDSLOT) - 1;
			int quantity = client.getVarbitValue(VarbitID.GE_NEWOFFER_QUANTITY);
			long price = client.getVarpLongValue(VarPlayerID.GE_NEWOFFER_PRICE);
			if (session.baselineTicks == 0 && session.state.exchange.reserve(session.state, slot, raw, id, quantity, price))
			{
				session.confirmations.put(slot, client.getTickCount() + 10);
				session.publish(true);
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
					String.format("Rebuild Mode: Reserved %,d eligible GP for %s. Unlocks on purchase.", quantity * price, name), null);
				return;
			}
			if (quantity > 0 && price > 0 && price <= Long.MAX_VALUE / quantity && price * quantity > session.state.availableGp())
			{
				reason = String.format("%s needs %,d GP. You have %,d eligible GP available.",
					name, price * quantity, session.state.availableGp());
			}
			else
			{
				reason = "Cannot verify a new offer. Wait for GE updates and use an empty slot.";
			}
		}
		event.consume();
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Rebuild Mode: " + reason + " Buy offer blocked.", null);
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		Session session = active;
		if (session == null || !session.ready() || session.state.run == 0 || session.inGauntlet())
		{
			return;
		}
		RewardSource type = RewardSource.from(event.getType(), event.getName());
		RaidRewards.Raid raid = event.getType() == LootRecordType.EVENT ? RaidRewards.Raid.source(event.getName()) : null;
		if (type == null && raid == null)
		{
			return;
		}
		List<LootSession.Stack> stacks = new ArrayList<>();
		for (ItemStack stack : event.getItems())
		{
			int raw = stack.getId();
			if (raw > 0 && stack.getQuantity() > 0 && items.getItemComposition(raw).getPlaceholderTemplateId() == -1)
			{
				int id = items.canonicalize(raw);
				stacks.add(new LootSession.Stack(raw, id, stack.getQuantity(), items.getItemPrice(id),
					Gear.matches(items, id)));
			}
		}
		if (raid != null)
		{
			if (session.loot.raid == null)
			{
				session.loot.raid = new RaidRewards();
			}
			session.loot.raid.preview(raid, stacks);
			return;
		}
		int before = session.state.history.size();
		if (type == RewardSource.DIRECT || (type == RewardSource.PICKPOCKET && !session.state.goals.isEmpty()
			&& stacks.stream().anyMatch(stack -> session.state.goals.contains(stack.getId()))))
		{
			session.flushTicks();
		}
		if (session.loot.receive(session.state, client.getTickCount(), System.currentTimeMillis(), event.getName(), stacks, type,
			type != RewardSource.NPC && config.autoPickups()))
		{
			session.publish(before != session.state.history.size());
		}
	}

	private final class Session
	{
		final UnlockOverlay unlocks = new UnlockOverlay(RebuildModePlugin.this, config);
		final Map<Integer, Integer> confirmations = new HashMap<>();
		final GearOverlay gearOverlay = new GearOverlay(config);
		ContainerTracker containers;
		private boolean insideGauntlet;
		boolean dirty;
		final ProgressOverlay overlay = new ProgressOverlay(RebuildModePlugin.this, config);
		final SnapshotReader snapshots = new SnapshotReader(client, items);
		final Dashboard dashboard = new Dashboard(configs, v -> scanRewards(v, false), v -> scanRewards(v, true));
		final RebuildPanel panel = new RebuildPanel(dashboard::open,
			() -> configs.setConfiguration(RebuildModeConfig.GROUP, "overlay", !config.overlay()));
		final Map<Integer, AsyncBufferedImage> images = new HashMap<>();
		final Map<Integer, String> names = new HashMap<>();
		String profile;
		ProfileStore.PendingSave pendingSave;
		ProfileSync sync;
		LoginCheck lastStatus;
		Rebuild state;
		LootSession loot;
		volatile int generation;

		private String playerName()
		{
			Player player = client.getLocalPlayer();
			return player == null ? null : player.getName();
		}

		boolean ready()
		{
			return active == this && state != null && profile.equals(configs.getRSProfileKey())
				&& client.getGameState() == GameState.LOGGED_IN && !java.util.Objects.toString(playerName(), "").isBlank();
		}

		void display(View view, String message)
		{
			if (view == null || overlay.view == null || overlay.view.run != view.run)
			{
				unlocks.clear();
			}
			else if (config.unlockNotifications() && overlay.view.history.size() != view.history.size())
			{
				unlocks.update(overlay.view, view, items::getImage);
			}
			overlay.updateRate(view, activeTicks);
			overlay.view = view;
			gearOverlay.view = view;
			SwingUtilities.invokeLater(() ->
			{
				if (active == this && (view == null || overlay.view == view))
				{
					panel.update(view, message);
					dashboard.receive(view, message);
				}
			});
		}

		void load()
		{
			String key = configs.getRSProfileKey();
			LoginCheck check = LoginCheck.next(client.getGameState(), key, playerName(), profile,
				state != null, overlay.view != null);
			if (check == LoginCheck.WAITING || check == LoginCheck.SIGNED_OUT)
			{
				if (profile != null || lastStatus != check)
				{
					if (state != null && activeTicks > 0)
					{
						flushTicks();
						save();
					}
					generation++;
					showSyncWarning(generation, null);
					profile = null;
					releaseProfile();
					display(null, check == LoginCheck.WAITING ? "Waiting for player profile…" : "Log in to start");
				}
				lastStatus = check;
				return;
			}
			if (check == LoginCheck.PUBLISH)
			{
				if (state.run > 0)
				{
					baseline();
				}
				publish(false);
			}
			if (check != LoginCheck.LOAD)
			{
				return;
			}
			lastStatus = check;
			int token = ++generation;
			showSyncWarning(token, null);
			profile = key;
			pendingSave = new ProfileStore.PendingSave();
			ProfileSync channel = new ProfileSync(configs, key);
			sync = channel;
			releaseProfile();
			display(null, "Loading profile…");
			io = io.handleAsync((unused, error) ->
			{
				try
				{
					var dir = getPluginDirectory();
					Rebuild local = ProfileStore.load(dir, key);
					Rebuild loaded = channel.load(dir, local);
					if (channel.conflict != null)
					{
						List<String> copies = channel.conflict.summaries();
						List<Integer> grinds = channel.conflict.choices.stream().map(c -> c.grind).collect(Collectors.toList());
						clientThread.invokeLater(() -> compare(token, key, channel, copies, grinds));
						return null;
					}
					channel.publish(dir, loaded.history);
					showSyncWarning(token, channel.warning);
					if (loaded.history.isEmpty() && channel.warning != null)
					{
						fail(token, "Sync paused");
						return null;
					}
					activate(token, key, loaded);
				}
				catch (IOException | RuntimeException ex)
				{
					fail(token, "Cannot read profile. Original kept.");
				}
				return null;
			}, executor);
		}

		void compare(int token, String key, ProfileSync channel, List<String> copies, List<Integer> grinds)
		{
			if (active != this || generation != token || channel != sync || !key.equals(configs.getRSProfileKey()))
			{
				return;
			}
			for (int i = 0; i < grinds.size(); i++)
			{
				int id = grinds.get(i);
				if (id > 0 && id < client.getItemCount())
				{
					String name = items.getItemComposition(id).getMembersName();
					copies.set(i, copies.get(i).replace("Grind #" + id, name));
				}
			}
			SwingUtilities.invokeLater(() ->
			{
				if (active == this && generation == token)
				{
					displayConflict(token, key, channel, copies);
				}
			});
		}

		private void displayConflict(int token, String key, ProfileSync channel, List<String> copies)
		{
			panel.update(null, "Different saves found");
			dashboard.receive(null, "Compare saves in the Rebuild Mode sidebar");
			panel.compare(copies, index -> clientThread.invokeLater(() -> resolve(token, key, channel, index)));
		}

		void resolve(int token, String key, ProfileSync channel, int index)
		{
			if (active != this || generation != token || channel != sync || !key.equals(configs.getRSProfileKey()))
			{
				return;
			}
			int selectedToken = ++generation;
			showSyncWarning(selectedToken, "Saving your selection…");
			io = io.handleAsync((unused, error) ->
			{
				if (active != this || generation != selectedToken)
				{
					return null;
				}
				try
				{
					Rebuild selected = channel.resolve(getPluginDirectory(), index);
					showSyncWarning(selectedToken, channel.warning);
					if (selected != null)
					{
						activate(selectedToken, key, selected);
					}
					else
					{
						fail(selectedToken, "Tracking paused. Reopen RuneLite.");
					}
				}
				catch (IOException | RuntimeException ex)
				{
					showSyncWarning(selectedToken, "Could not finish saving. Restart RuneLite to check your copies.");
					fail(selectedToken, "Tracking paused");
				}
				return null;
			}, executor);
		}

		void activate(int token, String key, Rebuild loaded)
		{
			clientThread.invokeLater(() ->
			{
				if (active == this && token == generation && key.equals(configs.getRSProfileKey()))
				{
					state = loaded;
					resetSession();
					if (ready())
					{
						publish(false);
					}
				}
			});
		}

		void showSyncWarning(int token, String message)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (active == this && generation == token)
				{
					panel.syncWarning(message);
				}
			});
		}

		void fail(int token, String message)
		{
			clientThread.invokeLater(() ->
			{
				if (active == this && generation == token)
				{
					releaseProfile();
					display(null, message);
				}
			});
		}

		void save()
		{
			int token = generation;
			String key = profile;
			ProfileStore.PendingSave queue = pendingSave;
			ProfileSync channel = sync;
			if (!queue.offer(state.historySnapshot()))
			{
				return;
			}
			io = io.handleAsync((unused, error) ->
			{
				try
				{
					var dir = getPluginDirectory();
					List<Rebuild.Event> history = queue.claim();
					ProfileStore.save(dir, key, history);
					if (channel.warning == null)
					{
						channel.publish(dir, history);
						if (channel.warning != null)
						{
							showSyncWarning(token, channel.warning);
						}
					}
				}
				catch (IOException | RuntimeException ex)
				{
					fail(token, "Save failed. Changes may be lost.");
				}
				return null;
			}, executor);
		}

		void scanRewards(View source, boolean diaries)
		{
			int token = generation;
			clientThread.invokeLater(() ->
			{
				if (!ready() || generation != token || state.run == 0 || source.run != state.run)
				{
					return;
				}
				List<Reward> rewards = diaries ? DiaryReward.scan(client::getVarbitValue)
					: QuestReward.scan(state, quest -> quest.getState(client));
				rewards.removeIf(reward -> state.permissions.containsKey(reward.id));
				Map<Integer, String> labels = new HashMap<>();
				Map<Integer, AsyncBufferedImage> sprites = new HashMap<>();
				for (Reward reward : rewards)
				{
					labels.put(reward.id, items.getItemComposition(reward.id).getMembersName());
					sprites.put(reward.id, images.computeIfAbsent(reward.id, i -> items.getImage(i)));
				}
				SwingUtilities.invokeLater(() ->
				{
					if (active == this && generation == token)
					{
						dashboard.rewardPreview(source, diaries, rewards, labels, sprites);
					}
				});
			});
		}

		private int baselineTicks;

		// A rejected or interrupted confirmation may never produce an offer event.
		// Re-read the slot before releasing its hold.
		void checkConfirmations()
		{
			int before = state.history.size();
			confirmations.entrySet().removeIf(entry ->
			{
				int slot = entry.getKey();
				if (!state.exchange.awaiting(slot))
				{
					return true;
				}
				if (client.getTickCount() >= entry.getValue())
				{
					GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
					if (slot < offers.length)
					{
						observeOffer(slot, offers[slot], false);
					}
				}
				return !state.exchange.awaiting(slot);
			});
			if (before != state.history.size())
			{
				publish(true);
			}
		}

		void observeOffer(int slot, GrandExchangeOffer offer, boolean baseline)
		{
			if (offer == null || slot < 0)
			{
				return;
			}
			Exchange.Snapshot snapshot = Exchange.Snapshot.read(slot, offer);
			if (!snapshot.buy() && snapshot.getState() != net.runelite.api.GrandExchangeOfferState.EMPTY)
			{
				return;
			}
			int raw = snapshot.getId();
			if (snapshot.getState() == net.runelite.api.GrandExchangeOfferState.EMPTY
				|| (raw > 0 && raw < client.getItemCount()))
			{
				if (state.grind != 0 && snapshot.buy() && snapshot.getFilled() > 0)
				{
					flushTicks();
				}
				state.exchange.observe(state, snapshot, raw == 0 ? 0 : items.canonicalize(raw), baseline);
			}
		}

		private int activeTicks;

		void flushTicks()
		{
			if (activeTicks > 0 && state.grind != 0)
			{
				state.apply(Rebuild.Event.action(Rebuild.Kind.ACTIVE_TICKS, state.grind, activeTicks, "", ""));
			}
			activeTicks = 0;
		}

		void releaseProfile()
		{
			state = null;
			loot = null;
			containers = null;
			snapshots.clear();
			gearOverlay.setGear(Map.of());
			confirmations.clear();
			names.clear();
			images.clear();
		}

		void resetSession()
		{
			activeTicks = 0;
			images.clear();
			snapshots.clear();
			confirmations.clear();
			state.grinds.newSession();
			baselineTicks = 3;
			loot = new LootSession();
			insideGauntlet = false;
			containers = new ContainerTracker(client, items, gearOverlay);
			if (state.run > 0 && ready())
			{
				baseline();
			}
		}

		boolean inGauntlet()
		{
			if (!insideGauntlet && client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET) != 0)
			{
				insideGauntlet = true;
				gearOverlay.setGear(Map.of());
			}
			return insideGauntlet;
		}

		private void baseline()
		{
			if (!inGauntlet())
			{
				containers.baseline(loot.possessions, state);
			}
		}

		void checkGauntlet()
		{
			if (inGauntlet())
			{
				// Wait until the end of the exit tick for both real containers to return.
				if (client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET) == 0)
				{
					insideGauntlet = false;
					containers = new ContainerTracker(client, items, gearOverlay);
					if (state.run > 0)
					{
						baseline();
						dirty = true;
					}
				}
				return;
			}
			if (!loot.gauntlet.watching())
			{
				return;
			}
			int tick = client.getTickCount();
			String source = loot.gauntlet.claim(tick, client.getVarbitValue(VarbitID.GAUNTLET_REWARD_AVAILABLE) != 0);
			if (source == null)
			{
				return;
			}
			List<LootSession.Stack> stacks = new ArrayList<>();
			loot.possessions.deposits(tick).forEach((raw, quantity) ->
			{
				int id = items.canonicalize(raw);
				stacks.add(new LootSession.Stack(raw, id, quantity, items.getItemPrice(id), Gear.matches(items, id)));
			});
			if (!stacks.isEmpty())
			{
				flushTicks();
				if (loot.receive(state, tick, System.currentTimeMillis(), source, stacks, RewardSource.DIRECT, config.autoPickups()))
				{
					publish(true);
				}
			}
		}

		void publish(boolean persist)
		{
			dirty = false;
			if (state.run > 0)
			{
				Set<Integer> warnings = insideGauntlet ? Set.of() : loot.possessions.warnings(containers.locked(state), client.getTickCount());
				if (config.warnLocked() && !warnings.isEmpty())
				{
					String worn = warnings.stream().map(i -> items.getItemComposition(i).getMembersName())
						.collect(Collectors.joining(", "));
					client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Rebuild Mode: Locked equipment — " + worn, null);
				}
			}
			if (persist)
			{
				save();
			}
			images.computeIfAbsent(ItemID.COINS, i -> items.getImage(i, 10000, false));
			for (int id : state.catalog)
			{
				names.computeIfAbsent(id, i -> items.getItemComposition(i).getMembersName());
				if (!loot.equipment.containsKey(id))
				{
					ItemStats stats = items.getItemStats(id);
					if (stats != null)
					{
						loot.equipment.put(id, GearFilter.of(stats));
					}
				}
				if (Gear.STARTING_CATALOG.contains(id))
				{
					images.computeIfAbsent(id, i -> items.getImage(i));
				}
			}
			if (state.grind != 0)
			{
				images.computeIfAbsent(state.grinds.activeSprite(state.grind), items::getImage);
			}
			View previous = overlay.view;
			if (previous == null || previous.pending != state.pendingSnapshot() || previous.lots != state.lotSnapshot())
			{
				// A pickup moves an already named item between lists. Only new
				// observations need a lookup after the initial profile load.
				if (previous == null)
				{
					for (Rebuild.Event drop : state.pending.values())
					{
						names.computeIfAbsent(drop.id, i -> items.getItemComposition(i).getMembersName());
					}
					for (LootLot lot : state.lots.values())
					{
						names.computeIfAbsent(lot.getDrop().id, i -> items.getItemComposition(i).getMembersName());
					}
				}
				else
				{
					for (int i = previous.history.size(); i < state.history.size(); i++)
					{
						Rebuild.Event event = state.history.get(i);
						if (event.kind == Rebuild.Kind.LOOT || event.kind == Rebuild.Kind.PENDING)
						{
							names.computeIfAbsent(event.id, item -> items.getItemComposition(item).getMembersName());
						}
					}
				}
			}
			int token = generation;
			int run = state.run;
			Consumer<Consumer<Rebuild>> edit = action -> clientThread.invokeLater(() ->
			{
				if (ready() && generation == token && state.run == run)
				{
					try
					{
						flushTicks();
						action.accept(state);
						if (state.run != run)
						{
							resetSession();
						}
						publish(true);
					}
					catch (IllegalArgumentException | ArithmeticException ex)
					{
						alert(token, "Action rejected. Check the current state and available eligible GP.");
					}
				}
			});
			// These caches only gain entries during a run. Reuse their immutable snapshots
			// when inventory, GP or timers changed without discovering new items.
			boolean sameRun = previous != null && previous.run == state.run;
			View view = new View(client.getLocalPlayer().getName(), state, loot,
				sameRun && previous.names.size() == names.size() ? previous.names : names,
				sameRun && previous.images.size() == images.size() ? previous.images : images, edit,
				query -> clientThread.invokeLater(() ->
				{
					if (ready() && generation == token && state.run == run)
					{
						search(query, edit);
					}
				}), (source, query, callback) ->
				{
					Object draft = dashboard.draft;
					clientThread.invokeLater(() ->
					{
						if (ready() && generation == token && state.run == run && draft != null && draft == dashboard.draft)
						{
							StartingItems.Result result = snapshots.read(source, query, draft, state.catalog);
							SwingUtilities.invokeLater(() ->
							{
								if (active == this && generation == token && draft == dashboard.draft)
								{
									callback.accept(result);
								}
							});
						}
					});
				}, ids -> clientThread.invokeLater(() ->
				{
					if (ready() && generation == token && state.run == run)
					{
						int before = images.size();
						for (int id : ids)
						{
							names.computeIfAbsent(id, i -> items.getItemComposition(i).getMembersName());
							images.computeIfAbsent(id, i -> items.getImage(i));
						}
						if (images.size() > before)
						{
							publish(false);
						}
					}
				}));
			display(view, "Start a run");
		}

		void alert(int token, String message)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (active == this && generation == token)
				{
					dashboard.alert(message);
				}
			});
		}

		void search(String query, Consumer<Consumer<Rebuild>> edit)
		{
			Map<Integer, String> matches = new LinkedHashMap<>();
			if (query.matches("[0-9]{1,8}"))
			{
				int raw = Integer.parseInt(query);
				if (raw > 0 && raw < client.getItemCount())
				{
					int id = items.canonicalize(raw);
					String name = items.getItemComposition(id).getMembersName();
					if (name != null && !name.equalsIgnoreCase("null"))
					{
						matches.put(id, name);
					}
				}
			}
			else if (query.length() >= 2)
			{
				items.search(query).stream().limit(40).forEach(p -> matches.put(items.canonicalize(p.getId()), p.getName()));
			}
			Map<Integer, AsyncBufferedImage> sprites = new HashMap<>();
			for (int id : matches.keySet())
			{
				sprites.computeIfAbsent(id, i -> items.getImage(i));
			}
			int token = generation;
			SwingUtilities.invokeLater(() ->
			{
				if (active == this && generation == token)
				{
					dashboard.choose(matches, sprites, edit);
				}
			});
		}
	}
}
