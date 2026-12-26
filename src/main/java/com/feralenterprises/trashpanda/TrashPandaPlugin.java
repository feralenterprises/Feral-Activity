package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.log.BulkLogScan;
import com.feralenterprises.trashpanda.log.LootHistory;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.CharacterStore;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import com.feralenterprises.trashpanda.tracker.Tidy;
import com.feralenterprises.trashpanda.ui.Art;
import com.feralenterprises.trashpanda.ui.Dresser;
import com.feralenterprises.trashpanda.ui.Theme;
import com.feralenterprises.trashpanda.ui.TrashPandaPanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Text;

/**
 * Translates RuneLite events into {@link ActivityService} calls on the client thread, saves the character's record
 * and keeps the sidebar up to date.
 */
@Slf4j
@PluginDescriptor(
	name = "Feral Activity",
	internalName = "trash-panda-activity",
	description = "Live activity tracking, session history, a boss kill and drop log, and drop odds",
	tags = {"activity", "session", "xp", "boss", "drops", "odds", "dry", "kc", "loot", "tracker"}
)
public class TrashPandaPlugin extends Plugin
{
	/** Saved every this many ticks while something changed, so a crash loses at most about half a minute. */
	private static final int SAVE_TICKS = 50;

	@Inject
	private Client client;
	@Inject
	private ConfigManager configManager;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ItemManager itemManager;
	@Inject
	private SkillIconManager skillIconManager;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private Gson gson;
	@Inject
	private TrashPandaConfig config;

	@Getter
	private DropTable dropTable;
	private ActivityService service;
	private final NightmareRoom nightmare = new NightmareRoom();
	private CharacterStore store;
	private TrashPandaPanel panel;
	private NavigationButton navButton;
	private Dresser dresser;
	// Written by the client thread; Swing only reads this price cache.
	private final Map<Integer, Long> itemPrices = new ConcurrentHashMap<>();
	private final Map<Integer, Optional<PotionDoses.Vial>> potionTypes = new ConcurrentHashMap<>();

	private volatile long account = -1;
	private long loadSequence;
	private volatile boolean running;
	private boolean dirty;
	private boolean saveSoon;
	/** The server also reports pickpocketed loot as if the target had died. RuneLite's Loot Tracker skips it too. */
	private static final Pattern PICKPOCKET = Pattern.compile("^You pick .+ pocket.*");
	private int pickpocketTick = -1;
	/** The server sends saved task counters just after a login or hop. They are old progress, not something happening now. */
	private static final int SETTLE_TICKS = 5;
	private boolean joining;
	private int settling;
	private boolean panelRecordPending;
	/** Ticks left to find this character's Loot Tracker after login. */
	private int lootTries;
	/** Items read from the Loot Tracker whose name or price is not known yet. */
	private final Set<Integer> unread = new LinkedHashSet<>();
	private int ticks;
	private BulkLogScan bulkLog;
	private static final int COLLECTION_SEARCH_SCRIPT = 2240;
	private static final int COLLECTION_SEARCH_ITEM = 4100;

	@Provides
	TrashPandaConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TrashPandaConfig.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		account = -1;
		bulkLog = null;
		dirty = panelRecordPending = saveSoon = false;
		dropTable = DropTable.load(gson);
		store = new CharacterStore(getPluginDirectory().joinSegment("characters"), gson);
		service = new ActivityService(dropTable, this::readItemPrice,
			id -> itemManager.getItemComposition(id).getName(), new ActivityService.Output()
		{
			@Override
			public void say(String text, int rgb)
			{
				TrashPandaPlugin.this.say(new Color(rgb), text);
			}

			@Override
			public void changed()
			{
				dirty = true;
				panelRecordPending = true;
			}

			@Override
			public void important()
			{
				saveSoon = true;
			}
		}, settings(), this::potionType);
		service.gear(this::gear);
		Art.load();
		Theme.load(dropTable);
		panel = new TrashPandaPanel(itemManager, skillIconManager, dropTable, this::cachedItemPrice,
			id -> potionTypes.getOrDefault(id, Optional.empty()).isPresent(), new TrashPandaPanel.Actions()
		{
			@Override
			public void mark(String encounter, int itemId, boolean add)
			{
				long owner = account;
				clientThread.invokeLater(() ->
				{
					if (running && owner != -1 && owner == account && owner == profile(client))
					{
						service.markDrop(encounter, itemId, add, System.currentTimeMillis());
					}
				});
			}
			@Override
			public void syncLog()
			{
				clientThread.invokeLater(TrashPandaPlugin.this::startLogSync);
			}

			@Override
			public void importLoot()
			{
				clientThread.invokeLater(TrashPandaPlugin.this::importLootHistory);
			}

			@Override
			public void closeChat()
			{
				configManager.setConfiguration(TrashPandaConfig.GROUP, "chatbox", false);
			}

		});
		navButton = NavigationButton.builder()
			.tooltip("Feral Activity")
			.icon(Art.ICON)
			.priority(6)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		dresser = new Dresser(client, clientThread, panel, config::clickSound);
		TrashPandaPanel shown = panel;
		Dresser dressing = dresser;
		SwingUtilities.invokeLater(() ->
		{
			shown.effects(config.effects());
			shown.chat(config.chatbox());
			dressing.start();
		});
		running = true;
		CharacterStore started = store;
		clientThread.invokeLater(() ->
		{
			if (running && store == started && client.getGameState() == GameState.LOGGED_IN)
			{
				bind();
			}
		});
	}

	@Override
	protected void shutDown()
	{
		running = false;
		clientToolbar.removeNavigation(navButton);
		dresser.stop();
		ActivityService closing = service;
		CharacterStore destination = store;
		long owner = account;
		account = -1;
		clientThread.invokeLater(() ->
		{
			try
			{
				Character record = closing.unbind();
				if (owner != -1 && record != null) destination.save(owner, record);
			}
			finally
			{
				destination.close();
			}
		});
	}

	/** Closing the window does not log out first. Save now and let RuneLite wait for the file. */
	@Subscribe
	public void onClientShutdown(ClientShutdown e)
	{
		if (!running) return;
		CharacterStore destination = store;
		CompletableFuture<Void> saved = new CompletableFuture<>();
		e.waitFor(saved);
		clientThread.invokeLater(() ->
		{
			try
			{
				Character data = service.data();
				if (data != null)
				{
					service.prepareSave();
					save(data);
				}
			}
			finally
			{
				destination.afterWrites(() -> saved.complete(null));
			}
		});
	}

	private PotionDoses.Vial potionType(int id)
	{
		return potionTypes.computeIfAbsent(id, key ->
		{
			ItemComposition item = itemManager.getItemComposition(key);
			String[] actions = item == null ? null : item.getInventoryActions();
			if (actions == null || Arrays.stream(actions).noneMatch("Drink"::equalsIgnoreCase))
			{
				return Optional.empty();
			}
			PotionDoses.Vial vial = PotionDoses.identify(item.getName());
			if (vial == null)
			{
				return Optional.empty();
			}
			int base = net.runelite.client.game.ItemVariationMapping.map(key);
			int icon = vial.getDoses() == 1 ? key : net.runelite.client.game.ItemVariationMapping.getVariations(base)
				.stream().filter(variant -> {
					ItemComposition candidate = itemManager.getItemComposition(variant);
					PotionDoses.Vial dose = candidate == null ? null : PotionDoses.identify(candidate.getName());
					return dose != null && dose.getDoses() == 1 && dose.getFamily().equals(vial.getFamily())
						&& candidate.getInventoryActions() != null
						&& Arrays.stream(candidate.getInventoryActions()).anyMatch("Drink"::equalsIgnoreCase);
				}).findFirst().orElse(0);
			return Optional.of(new PotionDoses.Vial(vial.getFamily(), vial.getDoses(), icon));
		}).orElse(null);
	}

	/** A custom menu label can obscure the underlying inventory operation. */
	private String discardOption(MenuOptionClicked e, int item, String option)
	{
		if (item <= 0 || InventoryMoves.discardAmount(option) >= 0 || e.getMenuEntry() == null
			|| !e.isItemOp()) return option;
		int op = e.getItemOp() - 1;
		if (op < 0 || op >= 5) return option;
		ItemComposition definition = client.getItemDefinition(item);
		String[] actions = definition == null ? null : definition.getInventoryActions();
		return actions != null && op < actions.length && InventoryMoves.discardAmount(actions[op]) >= 0
			? actions[op] : option;
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked e)
	{
		if (e.isConsumed())
		{
			return;
		}
		long now = System.currentTimeMillis();
		String option = e.getMenuOption() == null ? "" : Text.removeTags(e.getMenuOption()).trim();
		switch (e.getMenuAction())
		{
			case CANCEL:
				service.cancelCharge();
				break;
			case GAME_OBJECT_FIRST_OPTION:
			case GAME_OBJECT_SECOND_OPTION:
			case GAME_OBJECT_THIRD_OPTION:
			case GAME_OBJECT_FOURTH_OPTION:
			case GAME_OBJECT_FIFTH_OPTION:
				service.courseObject(e.getId(), now);
				break;
		}
		if (option.equalsIgnoreCase("Decant") || option.equalsIgnoreCase("Collect")
			|| option.equalsIgnoreCase("Collect-resources"))
		{
			NPC npc = e.getMenuEntry().getNpc();
			if (npc != null && ActivityService.serviceNpc(npc.getId()))
			{
				service.interruptForService();
			}
		}
		if (e.getParam1() == InterfaceID.Confirmdestroy.NO || e.getParam1() == InterfaceID.Confirmdestroy.NO_MODEL0)
		{
			service.declineDiscard();
			return;
		}
		if (e.getParam1() == InterfaceID.Inventory.ITEMS && e.getParam0() >= 0)
		{
			// Normal, shift-click and swapped left-click options share this inventory slot.
			ItemContainer inv = client.getItemContainer(InventoryID.INV);
			int slot = e.getParam0();
			Item item = inv != null && slot < inv.size() ? inv.getItem(slot) : null;
			if (item != null && item.getId() > 0 && e.getItemId() > 0 && e.getItemId() != item.getId()) return;
			int id = item != null && item.getId() > 0 ? item.getId() : e.getItemId();
			option = discardOption(e, id, option);
			if ((item == null || item.getId() <= 0) && InventoryMoves.discardAmount(option) >= 0)
				item = service.lastSlot(slot, e.getItemId());
			if (item != null && item.getId() > 0)
			{
				service.inventoryOption(slot, item, option, now);
				if (e.getMenuAction() == MenuAction.WIDGET_TARGET_ON_WIDGET)
				{
					Widget selected = client.getSelectedWidget();
					if (selected != null && (selected.getId() == InterfaceID.MagicSpellbook.HIGH_ALCHEMY
						|| selected.getId() == InterfaceID.MagicSpellbook.LOW_ALCHEMY))
					{
						service.alch(item.getId(), now);
					}
					else if (selected != null && selected.getItemId() > 0)
					{
						service.useOn(selected.getItemId(), item.getId(), now);
					}
				}
			}
		}
		else if ("Take".equalsIgnoreCase(option))
		{
			switch (e.getMenuAction())
			{
				case GROUND_ITEM_FIRST_OPTION:
				case GROUND_ITEM_SECOND_OPTION:
				case GROUND_ITEM_THIRD_OPTION:
				case GROUND_ITEM_FOURTH_OPTION:
				case GROUND_ITEM_FIFTH_OPTION:
					service.take(e.getId(), now);
					break;
			}
		}
		if (e.getMenuAction() == MenuAction.WIDGET_TARGET_ON_NPC)
		{
			NPC npc = e.getMenuEntry().getNpc();
			Widget item = client.getSelectedWidget();
			if (npc != null && item != null && item.getItemId() == ItemID.FISHING_EXPLOSIVE)
			{
				service.explosiveTarget(npc.getId(), now);
			}
		}
		if (e.getItemId() > 0 && "Drink".equalsIgnoreCase(option))
		{
			service.drink(e.getItemId(), now);
		}
	}

	private long readItemPrice(int id)
	{
		long price = itemManager.getItemPrice(itemManager.canonicalize(id));
		itemPrices.put(id, price);
		return price;
	}

	private long cachedItemPrice(int id)
	{
		return itemPrices.getOrDefault(id, -1L);
	}

	private ActivityService.Settings settings()
	{
		return new ActivityService.Settings()
		{
			@Override
			public long pauseAfterMs()
			{
				return config.idleMinutes() * 60_000L;
			}

			@Override
			public long endAfterMs()
			{
				return config.endMinutes() * 60_000L;
			}

			@Override
			public long minimumMs()
			{
				return config.minimumMinutes() * 60_000L;
			}

			@Override
			public boolean dropMessages()
			{
				return config.dropMessages();
			}

			@Override
			public boolean logMessages()
			{
				return config.logMessages();
			}
		};
	}

	// ---- character lifecycle -------------------------------------------------------------------------------------

	private static final Set<WorldType> TEMPORARY = EnumSet.of(WorldType.SEASONAL, WorldType.TOURNAMENT_WORLD,
		WorldType.BETA_WORLD, WorldType.DEADMAN, WorldType.NOSAVE_MODE, WorldType.QUEST_SPEEDRUNNING);

	static long profile(Client client)
	{
		Set<WorldType> types = client.getWorldType();
		return types != null && Collections.disjoint(types, TEMPORARY) ? client.getAccountHash() : -1;
	}

	private void bind()
	{
		long hash = profile(client);
		if (hash == account && hash != -1 && service.data() != null)
		{
			baseline(System.currentTimeMillis());
			return;
		}
		if (hash == account) return;
		if (account != -1) signOut();
		if (hash == -1) return;
		account = hash;
		long request = ++loadSequence;
		CharacterStore source = store;
		source.load(hash, loaded -> clientThread.invokeLater(() ->
		{
			if (!running || account != hash || request != loadSequence || source != store)
			{
				return;
			}
			if (profile(client) != hash)
			{
				account = -1;
				return;
			}
			Player me = client.getLocalPlayer();
			for (int id : loaded.getItemNames().keySet())
			{
				if (!itemPrices.containsKey(id))
				{
					try
					{
						readItemPrice(id);
					}
					catch (RuntimeException | AssertionError e)
					{
						// An old or unavailable item must not prevent the character from loading.
						log.debug("No cached price for item {}", id, e);
					}
				}
			}
			for (Map.Entry<Integer, String> item : loaded.getItemNames().entrySet())
			{
				if (PotionDoses.identify(item.getValue()) != null)
				{
					try
					{
						potionType(item.getKey());
					}
					catch (RuntimeException | AssertionError e)
					{
						log.debug("Could not classify older supply {}", item.getKey(), e);
					}
				}
			}
			long now = System.currentTimeMillis();
			nightmare.clear();
			unread.clear();
			lootTries = 50;
			service.bind(loaded, me == null ? null : me.getName(), now);
			baseline(now);
		}));
	}

	/** Bind can run after RuneLite sent the initial StatChanged events, including enabling mid-session. */
	void baseline(long now)
	{
		for (Skill skill : Skill.values())
		{
			if (skill != Skill.OVERALL && client.getRealSkillLevel(skill) > 0)
			{
				service.baseline(skill.getName(), client.getSkillExperience(skill), now);
			}
		}
		service.seedSignals(client::getVarbitValue);
		int left = client.getVarpValue(VarPlayerID.SLAYER_COUNT);
		if (left > 0)
		{
			service.slayer(left);
		}
		ItemContainer inv = client.getItemContainer(InventoryID.INV);
		service.resetInventory();
		if (inv != null)
		{
			service.inventory(inv.getItems(), now);
		}
		for (int group : ActivitySignals.screenIds())
		{
			Widget root = client.getWidget(group, 0);
			if (root != null && !root.isHidden())
			{
				service.activityScreen(group, true, now);
			}
		}
		Player player = client.getLocalPlayer();
		if (player != null && player.getInteracting() instanceof NPC)
		{
			NPC npc = (NPC) player.getInteracting();
			if (!npc.isDead() && (npc.getCombatLevel() > 0 || Hueycoatl.active(npc.getId())))
			{
				service.npcTarget(npc.getId(), npc.getName(), true, now);
			}
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.HOPPING || e.getGameState() == GameState.CONNECTION_LOST
			|| e.getGameState() == GameState.LOGIN_SCREEN) nightmare.clear();
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			// Loading a new part of the map also ends in LOGGED_IN. Only a fresh connection resends the counters.
			if (joining) settling = SETTLE_TICKS;
			joining = false;
		}
		else if (e.getGameState() != GameState.LOADING) joining = true;
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			bulkLog = null;
			bind();
		}
		else if (e.getGameState() == GameState.HOPPING || e.getGameState() == GameState.CONNECTION_LOST)
		{
			service.worldChanged();
		}
		else if (e.getGameState() == GameState.LOGIN_SCREEN && account != -1)
		{
			// Logged out: the session pauses and is saved; logging back in soon carries on with it.
			signOut();
		}
	}

	private void signOut()
	{
		save(service.unbind());
		bulkLog = null;
		account = -1;
		clearPanel();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (TrashPandaConfig.GROUP.equals(e.getGroup()))
		{
			service.configure();
			TrashPandaPanel shown = panel;
			SwingUtilities.invokeLater(() ->
			{
				shown.effects(config.effects());
				shown.chat(config.chatbox());
			});
		}
		else if (LootHistory.GROUP.equals(e.getGroup()) && e.getNewValue() != null && e.getKey().startsWith(LootHistory.PREFIX))
		{
			// The Loot Tracker saves every few minutes. Follow it, so the totals here never fall behind.
			String key = e.getKey();
			clientThread.invokeLater(() ->
			{
				String profile = running ? lootProfile() : null;
				if (profile != null && profile.equals(e.getProfile())) readLoot(profile, List.of(key));
			});
		}
	}

	// ---- observations -------------------------------------------------------------------------------------------

	@Subscribe
	public void onStatChanged(StatChanged e)
	{
		if (e.getSkill() != Skill.OVERALL && e.getLevel() > 0)
		{
			long now = System.currentTimeMillis();
			Player player = e.getSkill() == Skill.AGILITY ? client.getLocalPlayer() : null;
			service.xp(e.getSkill().getName(), e.getXp(), now, player == null ? null : player.getWorldLocation());
		}
	}

	@Subscribe
	public void onActorDeath(net.runelite.api.events.ActorDeath e)
	{
		if (e.getActor() != null && e.getActor() == client.getLocalPlayer())
		{
			service.died(System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged e)
	{
		if (e.getActor() != null && e.getActor() == client.getLocalPlayer())
		{
			service.animation(e.getActor().getAnimation(), System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onInteractingChanged(InteractingChanged e)
	{
		if (e.getSource() == client.getLocalPlayer() && e.getTarget() instanceof NPC)
		{
			NPC npc = (NPC) e.getTarget();
			if (!npc.isDead())
			{
				service.npcTarget(npc.getId(), npc.getName(), npc.getCombatLevel() > 0, System.currentTimeMillis());
			}
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded e)
	{
		interfaceChanged(e.getGroupId(), true);
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed e)
	{
		interfaceChanged(e.getGroupId(), false);
	}

	private void interfaceChanged(int group, boolean open)
	{
		long now = System.currentTimeMillis();
		service.activityScreen(group, open, now);
		if (service.serviceScreen(group, open) || !service.transferScreen(group, open, now))
		{
			return;
		}
		if (!open)
		{
			// Start comparing afresh from what the inventory holds now.
			ItemContainer inv = client.getItemContainer(InventoryID.INV);
			service.resetInventory();
			if (inv != null)
			{
				service.inventory(inv.getItems(), now);
			}
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (e.getContainerId() == InventoryID.MISC_RESOURCES_COLLECTED && e.getItemContainer().count() > 0)
		{
			service.interruptForService();
		}
		else if (e.getContainerId() == InventoryID.INV)
		{
			service.inventory(e.getItemContainer().getItems(), System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
		if (e.getVarbitId() >= 0)
		{
			service.progress(e.getVarbitId(), e.getValue(), System.currentTimeMillis(), settling == 0);
		}
		if (e.getVarpId() == VarPlayerID.SLAYER_COUNT)
		{
			service.slayer(e.getValue());
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage e)
	{
		if (e.getType() == ChatMessageType.GAMEMESSAGE || e.getType() == ChatMessageType.SPAM)
		{
			if (PICKPOCKET.matcher(Text.removeTags(e.getMessage())).matches())
			{
				pickpocketTick = client.getTickCount();
			}
			service.chat(e.getMessage(), System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned e)
	{
		if (service != null) service.newAttempt(e.getNpc().getId());
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied e)
	{
		if (!(e.getActor() instanceof NPC) || e.getHitsplat().getAmount() <= 0) return;
		int id = ((NPC) e.getActor()).getId();
		boolean mine = e.getHitsplat().isMine();
		if (!mine && (Hueycoatl.active(id) || !e.getHitsplat().isOthers())) return;
		service.damage(id, e.getHitsplat().getAmount(), mine, System.currentTimeMillis());
	}

	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot e)
	{
		NPCComposition npc = e.getComposition();
		if (npc != null && (pickpocketTick < 0 || client.getTickCount() != pickpocketTick))
		{
			service.reportLoot(npc.getId(), npc.getName() == null ? null : Text.removeTags(npc.getName()), stacks(e.getItems()), System.currentTimeMillis(), true);
		}
	}

	@Subscribe
	public void onNpcLootReceived(NpcLootReceived e)
	{
		NPC npc = e.getNpc();
		if (npc != null)
		{
			service.reportLoot(npc.getId(), npc.getName(), stacks(e.getItems()), System.currentTimeMillis(), false);
		}
	}

	/** Reward chests (Barrows, the Lunar Chest and others) arrive through the Loot Tracker's event. */
	@Subscribe
	public void onLootReceived(LootReceived e)
	{
		if (e.getType() == net.runelite.http.api.loottracker.LootRecordType.EVENT)
		{
			service.chestLoot(e.getName(), stacks(e.getItems()), System.currentTimeMillis());
		}
	}

	private static Map<Integer, Long> stacks(Collection<ItemStack> items)
	{
		Map<Integer, Long> m = new LinkedHashMap<>();
		for (ItemStack s : items)
		{
			m.merge(s.getId(), (long) s.getQuantity(), Long::sum);
		}
		return m;
	}

	/** The RuneLite profile whose Loot Tracker belongs to the character being recorded, or null. */
	private String lootProfile()
	{
		long hash = profile(client);
		String profile = configManager.getRSProfileKey();
		return client.getGameState() != GameState.LOGGED_IN || service.data() == null || hash == -1 || hash != account
			|| profile == null || configManager.getRSProfiles().stream().noneMatch(p ->
				profile.equals(p.getKey()) && p.getAccountHash() == hash
					&& p.getType() == net.runelite.client.config.RuneScapeProfileType.STANDARD) ? null : profile;
	}

	/** Reads the Loot Tracker's saved totals, and queues the names and prices of anything new in them. */
	private int readLoot(String profile, Iterable<String> keys)
	{
		Character data = service.data();
		service.prepareSave();
		int changed = LootHistory.apply(data, dropTable, gson, keys,
			key -> configManager.getConfiguration(LootHistory.GROUP, profile, key), System.currentTimeMillis());
		if (changed > 0)
		{
			data.getBosses().values().forEach(b -> b.pastItems().keySet().stream()
				.filter(id -> !data.getItemNames().containsKey(id) || !itemPrices.containsKey(id)).forEach(unread::add));
			dirty = true;
			panelRecordPending = true;
		}
		return changed;
	}

	private void importLootHistory()
	{
		String profile = lootProfile();
		if (profile == null)
		{
			say(Art.GOLD, "Log in to your regular character and wait for its RuneLite profile before importing.");
			return;
		}

		List<String> keys = configManager.getRSProfileConfigurationKeys(LootHistory.GROUP, profile, LootHistory.PREFIX);
		int changed = readLoot(profile, keys);
		if (changed > 0)
		{
			save(service.data());
			say(Art.GOLD, "Loot Tracker: updated kills and loot for " + changed + (changed == 1 ? " boss." : " bosses."));
		}
		else
		{
			say(Art.GOLD, "Your Loot Tracker's boss kills and loot are already up to date here.");
		}
	}

	/**
	 * RuneLite explicitly permits use of the native collection-log Search control to fetch log data.
	 * No other game actions and no network export; one bounded scan only after the player requests it.
	 */
	private void startLogSync()
	{
		if (bulkLog != null || account == -1 || service.data() == null)
		{
			return;
		}
		Widget toggle = client.getWidget(InterfaceID.Collection.SEARCH_TOGGLE);
		if (client.getGameState() != GameState.LOGGED_IN || toggle == null || toggle.isHidden()
			|| client.getVarbitValue(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN) != 0)
		{
			say(Art.GOLD, "Open your own Collection Log in-game, then press Sync log.");
			return;
		}
		Widget search = client.getWidget(InterfaceID.Collection.CONTENT_SEARCH);
		if (search != null && !search.isHidden())
		{
			say(Art.GOLD, "Close Collection Log search first, then press Sync log.");
			return;
		}

		bulkLog = new BulkLogScan(account);
		try
		{
			client.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null);
			client.runScript(COLLECTION_SEARCH_SCRIPT);
			// Leave search open. The player controls the Back action.
		}
		catch (RuntimeException ex)
		{
			bulkLog = null;
			log.debug("Native Collection Log search did not run", ex);
			say(Art.GOLD, "Collection Log couldn't sync. Your existing counts are unchanged.");
		}
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (bulkLog != null && event.getScriptId() == COLLECTION_SEARCH_ITEM && event.getScriptEvent() != null
			&& client.getVarbitValue(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN) == 0)
		{
			bulkLog.accept(event.getScriptEvent().getArguments());
		}
	}

	private void finishLogSync(long now)
	{
		if (bulkLog == null)
		{
			return;
		}
		Character data = service.data();
		Optional<Map<Integer, Integer>> result = bulkLog.tick(data == null ? -1 : account);
		if (!result.isPresent())
		{
			return;
		}
		bulkLog = null;
		if (data == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		int count = CollectionLog.applyBulk(result.get(), data, dropTable, now);
		if (count == 0)
		{
			say(Art.GOLD, "No new usable boss drop counts came back. Your existing counts are unchanged.");
			return;
		}
		dirty = true;
		panelRecordPending = true;
		say(Art.GOLD, "Collection Log synced: " + count + " boss item counts. Kill counts are unchanged.");
	}

	/** The game has drawn a collection log page: import it once it has settled. */
	@Subscribe
	public void onScriptPostFired(ScriptPostFired e)
	{
		if (e.getScriptId() == ScriptID.COLLECTION_DRAW_LIST)
		{
			clientThread.invokeLater(this::readCollectionLog);
		}
	}

	private void readCollectionLog()
	{
		// Only the player's own log: not one viewed on another player's house bookcase.
		if (client.getVarbitValue(VarbitID.COLLECTION_POH_HOST_BOOK_OPEN) != 0)
		{
			return;
		}
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		Widget items = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
		if (header == null || items == null || header.isHidden() || items.isHidden()
			|| header.getChildren() == null || items.getChildren() == null)
		{
			return;
		}
		List<String> lines = new ArrayList<>();
		for (Widget w : header.getChildren())
		{
			if (w != null && w.getText() != null && !w.getText().isEmpty())
			{
				lines.add(w.getText());
			}
		}
		List<CollectionLog.Slot> slots = new ArrayList<>();
		for (Widget w : items.getChildren())
		{
			if (w != null && w.getItemId() > 0)
			{
				slots.add(new CollectionLog.Slot(w.getItemId(), w.getItemQuantity(), w.getOpacity() == 0));
			}
		}
		CollectionLog.parse(lines, slots).ifPresent(p -> service.collectionLog(p, System.currentTimeMillis()));
	}

	/** After login: one quiet read of the Loot Tracker, then a few item names and prices a tick so nothing stutters. */
	private void followLoot()
	{
		if (lootTries > 0 && settling == 0)
		{
			lootTries--;
			String profile = lootProfile();
			if (profile != null)
			{
				lootTries = 0;
				try
				{
					readLoot(profile, configManager.getRSProfileConfigurationKeys(LootHistory.GROUP, profile, LootHistory.PREFIX));
				}
				catch (RuntimeException e)
				{
					// Old loot is worth less than the trip going on now: the rest of this tick must still run.
					log.warn("Could not read the Loot Tracker", e);
				}
			}
		}
		if (unread.isEmpty() || service.data() == null) return;
		Iterator<Integer> next = unread.iterator();
		for (int i = 0; i < 40 && next.hasNext(); i++)
		{
			int id = next.next();
			next.remove();
			try
			{
				service.learn(Set.of(id));
			}
			catch (RuntimeException | AssertionError e)
			{
				log.debug("No name or price for item {}", id, e);
			}
		}
		if (unread.isEmpty()) panelRecordPending = dirty = true;
	}

	/** Old trips are only looked at once, as soon as the game can tell what can be worn. */
	private void tidy()
	{
		Character data = service.data();
		if (data == null || data.getTidied() >= Tidy.VERSION || settling > 0 || itemManager.getItemStats(ItemID.ABYSSAL_WHIP) == null) return;
		try
		{
			long owner = account;
			int changed = service.tidy(() -> store.keep(owner, "before-tidy-" + Tidy.VERSION));
			if (changed == 0) return;
			log.info("Took gear off the supplies of {} older trips", changed);
			panelRecordPending = dirty = saveSoon = true;
		}
		catch (RuntimeException e)
		{
			// The trip going on now matters more than old ones.
			data.setTidied(Tidy.VERSION);
			log.warn("Could not put older trips right", e);
		}
	}

	/** Worn things that do not wear out. Charges in brackets, like a ring of dueling's, are really used up. */
	private boolean gear(int id)
	{
		net.runelite.client.game.ItemStats stats = itemManager.getItemStats(id);
		ItemComposition item = itemManager.getItemComposition(id);
		// An empty trident is not worn, and turns into a full one instead of being used up.
		if ((stats == null || !stats.isEquipable()) && !item.getName().startsWith("Uncharged ")) return false;
		return !item.isStackable() && !item.getName().matches(".*[(]\\d+[)]");
	}

	@Subscribe(priority = -1)
	public void onGameTick(GameTick e)
	{
		if (!running) return;
		if (settling > 0) settling--;
		// The account hash may arrive a tick after LOGGED_IN. Retry without reloading an active profile.
		if (client.getGameState() == GameState.LOGGED_IN && profile(client) != account)
		{
			bind();
		}
		long now = System.currentTimeMillis();
		finishLogSync(now);
		followLoot();
		tidy();
		Player player = client.getLocalPlayer();
		if (player != null)
		{
			service.sampleAnimation(player.getAnimation(), now);
		}
		Actor target = player == null ? null : player.getInteracting();
		if (target instanceof NPC && !target.isDead())
		{
			service.npcEngagement(((NPC) target).getId(), target.getName(), now);
		}
		if (service.tracker().fighting(NightmareRoom.NAME))
		{
			if (player != null && client.getGameState() == GameState.LOGGED_IN)
			{
				service.nightmareRoom(!player.isDead() && nightmare.inside(player), now);
				int hp = client.getVarbitValue(VarbitID.NIGHTMARE_TOTEM_1_BASEHP);
				if (hp > 0) service.progress(VarbitID.NIGHTMARE_TOTEM_1_BASEHP, hp, now);
			}
		}
		else nightmare.clear();
		service.tick(now);
		ActivityTracker tracker = service.tracker();
		Character data = service.data();
		ticks++;
		if (data != null && (panelRecordPending || ticks % 2 == 0))
		{
			Session live = tracker.current().orElse(null);
			ActivityTracker.State state = tracker.state(now);
			Map<String, Long> xp = new HashMap<>();
			if (live != null)
			{
				for (String skill : live.getXp().keySet())
				{
					tracker.totalXp(skill).ifPresent(v -> xp.put(skill, v));
				}
			}
			TrashPandaPanel destination = panel;
			if (panelRecordPending)
			{
				// A kill's chat and loot can both arrive before this tick. Publish one coherent frame.
				panelRecordPending = false;
				Character copy = data.snapshot();
				SwingUtilities.invokeLater(() -> destination.show(copy, live, state, xp));
			}
			else
			{
				SwingUtilities.invokeLater(() -> destination.live(live, state, xp));
			}
		}
		String problem = data == null ? null : store.takeProblem();
		if (problem != null)
		{
			say(Art.RED, problem);
		}
		if (data != null && (saveSoon || ticks % SAVE_TICKS == 0 && (dirty || tracker.hasSession())))
		{
			saveSoon = false;
			// Saving with the session in progress lets a crash pick it up again.
			service.prepareSave();
			save(data);
		}
	}

	private void clearPanel()
	{
		panelRecordPending = false;
		TrashPandaPanel destination = panel;
		SwingUtilities.invokeLater(() -> destination.show(null, null, ActivityTracker.State.PAUSED, Map.of()));
	}

	private void save(Character data)
	{
		if (data != null && account != -1)
		{
			dirty = false;
			store.save(account, data);
		}
	}

	private void say(Color color, String text)
	{
		String msg = new ChatMessageBuilder()
			.append(new Color(0xC89B5A), "[Feral Activity] ")
			.append(color, text)
			.build();
		chatMessageManager.queue(QueuedMessage.builder().type(ChatMessageType.GAMEMESSAGE)
			.runeLiteFormattedMessage(msg).build());
	}

	static String percent(double p)
	{
		if (p < 0.001)
		{
			return "under 0.1%";
		}
		if (p > 0.999)
		{
			return "over 99.9%";
		}
		return p < 0.1 ? String.format("%.1f%%", p * 100) : String.format("%.0f%%", p * 100);
	}
}
