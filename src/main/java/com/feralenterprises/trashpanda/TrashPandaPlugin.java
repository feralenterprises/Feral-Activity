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
import com.feralenterprises.trashpanda.ui.ActivityOverlay;
import com.feralenterprises.trashpanda.ui.Art;
import com.feralenterprises.trashpanda.ui.Theme;
import com.feralenterprises.trashpanda.ui.TrashPandaPanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * Translates RuneLite events into {@link ActivityService} calls on the client thread, saves the character's record
 * and keeps the sidebar and overlay up to date.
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
	private OverlayManager overlayManager;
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
	@Inject
	private ActivityOverlay overlay;

	@Getter
	private DropTable dropTable;
	private ActivityService service;
	private CharacterStore store;
	private TrashPandaPanel panel;
	private NavigationButton navButton;
	// Written by the client thread; Swing only reads this price cache.
	private final Map<Integer, Long> itemPrices = new ConcurrentHashMap<>();
	private final Map<Integer, Optional<PotionDoses.Vial>> potionTypes = new ConcurrentHashMap<>();

	private long account = -1;
	private boolean dirty;
	private boolean panelRecordPending;
	private int ticks;
	private BulkLogScan bulkLog;
	private static final int COLLECTION_SEARCH_SCRIPT = 2240;
	private static final int COLLECTION_SEARCH_ITEM = 4100;

	@Getter
	private volatile Session live;
	@Getter
	private volatile ActivityTracker.State state = ActivityTracker.State.PAUSED;

	@Provides
	TrashPandaConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TrashPandaConfig.class);
	}

	@Override
	protected void startUp() throws Exception
	{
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
		}, settings(), this::potionType);
		Art.load();
		Theme.load(gson, dropTable);
		panel = new TrashPandaPanel(itemManager, skillIconManager, dropTable, this::cachedItemPrice,
			id -> potionTypes.getOrDefault(id, Optional.empty()).isPresent(), new TrashPandaPanel.Actions()
		{
			@Override
			public void mark(String encounter, int itemId, boolean add)
			{
				clientThread.invokeLater(() -> service.markDrop(encounter, itemId, add, System.currentTimeMillis()));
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

		});
		navButton = NavigationButton.builder()
			.tooltip("Feral Activity")
			.icon(Art.ICON)
			.priority(6)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				bind();
			}
		});
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
		clientThread.invokeLater(() ->
		{
			save(service.suspend());
			store.close();
			account = -1;
			live = null;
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

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked e)
	{
		if (e.getItemId() > 0 && "Drink".equalsIgnoreCase(e.getMenuOption()))
		{
			service.drink(e.getItemId(), System.currentTimeMillis());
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

	private void bind()
	{
		long hash = client.getAccountHash();
		if (hash == -1 || hash == account)
		{
			return;
		}
		if (account != -1)
		{
			save(service.unbind());
			clearPanel();
		}
		account = hash;
		store.load(hash, loaded -> clientThread.invokeLater(() ->
		{
			if (account != hash)
			{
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
			service.bind(loaded, me == null ? null : me.getName(), System.currentTimeMillis());
		}));
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			bulkLog = null;
			bind();
		}
		else if (e.getGameState() == GameState.LOGIN_SCREEN && account != -1)
		{
			// Logged out: the session pauses and is saved; logging back in soon carries on with it.
			save(service.unbind());
			account = -1;
			live = null;
			clearPanel();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (TrashPandaConfig.GROUP.equals(e.getGroup()))
		{
			service.configure();
		}
	}

	// ---- observations -------------------------------------------------------------------------------------------

	@Subscribe
	public void onStatChanged(StatChanged e)
	{
		service.xp(e.getSkill().getName(), e.getXp(), System.currentTimeMillis());
	}

	@Subscribe
	public void onInteractingChanged(InteractingChanged e)
	{
		if (e.getSource() == client.getLocalPlayer() && e.getTarget() instanceof NPC)
		{
			service.target(e.getTarget().getName(), System.currentTimeMillis());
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
		if (group == InterfaceID.BANKMAIN || group == InterfaceID.BANK_DEPOSITBOX || group == InterfaceID.SHARED_BANK)
		{
			service.bank(open, now);
		}
		else if (group == InterfaceID.SHOPMAIN || group == InterfaceID.GE_OFFERS || group == InterfaceID.TRADEMAIN
			|| group == InterfaceID.TRADECONFIRM || group == InterfaceID.SEED_VAULT)
		{
			service.shop(open);
		}
		else
		{
			return;
		}
		if (!open)
		{
			// Start comparing afresh from what the inventory holds now.
			ItemContainer inv = client.getItemContainer(InventoryID.INV);
			service.inventory(inv == null ? Map.of() : counts(inv), now);
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (e.getContainerId() == InventoryID.INV)
		{
			service.inventory(counts(e.getItemContainer()), System.currentTimeMillis());
		}
	}

	private static Map<Integer, Long> counts(ItemContainer c)
	{
		Map<Integer, Long> m = new HashMap<>();
		for (Item i : c.getItems())
		{
			if (i.getId() > 0 && i.getQuantity() > 0)
			{
				m.merge(i.getId(), (long) i.getQuantity(), Long::sum);
			}
		}
		return m;
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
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
			service.chat(e.getMessage(), System.currentTimeMillis());
		}
	}

	@Subscribe
	public void onNpcLootReceived(NpcLootReceived e)
	{
		if (e.getNpc() != null && e.getNpc().getName() != null)
		{
			service.npcLoot(e.getNpc().getName(), stacks(e.getItems()), System.currentTimeMillis());
		}
	}

	/** Reward chests (Barrows, the Lunar Chest and others) arrive through the Loot Tracker's event. */
	@Subscribe
	public void onLootReceived(LootReceived e)
	{
		service.chestLoot(e.getName(), stacks(e.getItems()), System.currentTimeMillis());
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

	private void importLootHistory()
	{
		Character data = service.data();
		long hash = client.getAccountHash();
		String profile = configManager.getRSProfileKey();
		if (client.getGameState() != GameState.LOGGED_IN || data == null || hash == -1 || hash != account
			|| profile == null || configManager.getRSProfiles().stream().noneMatch(p ->
				profile.equals(p.getKey()) && p.getAccountHash() == hash
					&& p.getType() == net.runelite.client.config.RuneScapeProfileType.STANDARD))
		{
			say(Art.GOLD, "Log in to your regular character and wait for its RuneLite profile before importing.");
			return;
		}

		List<String> keys = configManager.getRSProfileConfigurationKeys(LootHistory.GROUP, profile, LootHistory.PREFIX);
		int changed = LootHistory.apply(data, dropTable, gson, keys,
			key -> configManager.getConfiguration(LootHistory.GROUP, profile, key), System.currentTimeMillis());
		if (changed > 0)
		{
			dirty = true;
			panelRecordPending = true;
			save(data);
			say(Art.GOLD, "Loot Tracker: updated saved drop sources for " + changed + (changed == 1 ? " boss." : " bosses."));
		}
		else
		{
			say(Art.GOLD, "No new saved boss drop sources to import. Existing counts are unchanged.");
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
			say(Art.GOLD, "Open your own Collection Log in-game, then press Sync collection log.");
			return;
		}
		Widget search = client.getWidget(InterfaceID.Collection.CONTENT_SEARCH);
		if (search != null && !search.isHidden())
		{
			say(Art.GOLD, "Close Collection Log search first, then press Sync collection log.");
			return;
		}

		bulkLog = new BulkLogScan(account);
		try
		{
			client.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Search", null);
			client.runScript(COLLECTION_SEARCH_SCRIPT);
			Widget opened = client.getWidget(InterfaceID.Collection.CONTENT_SEARCH);
			if (opened != null && !opened.isHidden())
			{
				client.menuAction(-1, InterfaceID.Collection.SEARCH_TOGGLE, MenuAction.CC_OP, 1, -1, "Back", null);
			}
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

	@Subscribe
	public void onGameTick(GameTick e)
	{
		long now = System.currentTimeMillis();
		finishLogSync(now);
		Player player = client.getLocalPlayer();
		Actor target = player == null ? null : player.getInteracting();
		if (target instanceof NPC && !target.isDead())
		{
			service.engagement(target.getName(), now);
		}
		service.tick(now);
		ActivityTracker tracker = service.tracker();
		live = tracker.current().orElse(null);
		state = tracker.state(now);
		Character data = service.data();
		ticks++;
		if (data != null && (panelRecordPending || ticks % 2 == 0))
		{
			Session s = live;
			ActivityTracker.State st = state;
			Map<String, Long> xp = new HashMap<>();
			if (s != null)
			{
				for (String skill : s.getXp().keySet())
				{
					tracker.totalXp(skill).ifPresent(v -> xp.put(skill, v));
				}
			}
			if (panelRecordPending)
			{
				// A kill's chat and loot can both arrive before this tick. Publish one coherent frame.
				panelRecordPending = false;
				Character copy = gson.fromJson(gson.toJson(data), Character.class);
				SwingUtilities.invokeLater(() -> panel.show(copy, s, st, xp));
			}
			else
			{
				SwingUtilities.invokeLater(() -> panel.live(s, st, xp));
			}
		}
		if (ticks % SAVE_TICKS == 0 && (dirty || live != null))
		{
			// Saving with the session in progress lets a crash pick it up again.
			service.prepareSave();
			save(data);
		}
	}

	private void clearPanel()
	{
		panelRecordPending = false;
		SwingUtilities.invokeLater(() -> panel.show(null, null, ActivityTracker.State.PAUSED, Map.of()));
	}

	private void save(Character data)
	{
		if (data != null && account != -1)
		{
			dirty = false;
			store.save(account, gson.fromJson(gson.toJson(data), Character.class));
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
