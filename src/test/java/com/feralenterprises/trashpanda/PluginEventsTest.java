package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.CharacterStore;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.google.gson.Gson;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.NPCComposition;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Filepath;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/** The plugin's own event methods, driven with simulated RuneLite events. */
public class PluginEventsTest
{
	@PluginDescriptor(name = "Activity shutdown test", internalName = "feral-activity-shutdown-test")
	private static class Fixture extends Plugin
	{
		Filepath temp() throws IOException
		{
			Filepath parent = getPluginDirectory();
			parent.createDirectories();
			return parent.createTempDir("shutdown-");
		}
	}

	private Item[] inventory;
	private int tick = 100;
	private int selectedWidget;
	private int selectedItem;
	private Sim sim;
	private TrashPandaPlugin plugin;
	private ClientThread thread;

	@Before public void start() throws Exception
	{
		ItemContainer bag = CallbackReplay.fake(ItemContainer.class, (m, a) ->
		{
			switch (m)
			{
				case "getItems": return inventory.clone();
				case "getItem": return inventory[(int) a[0]];
				case "size": return inventory.length;
				default: throw new AssertionError(m);
			}
		});
		Widget selected = CallbackReplay.fake(Widget.class, (m, a) ->
		{
			switch (m)
			{
				case "getId": return selectedWidget;
				case "getItemId": return selectedItem;
				default: throw new AssertionError(m);
			}
		});
		Client client = CallbackReplay.fake(Client.class, (m, a) ->
		{
			switch (m)
			{
				case "getItemContainer": return bag;
				case "getTickCount": return tick;
				case "getSelectedWidget": return selected;
				case "isClientThread": return true;
				case "getAccountHash": return 42L;
				case "getWorldType": return java.util.EnumSet.of(net.runelite.api.WorldType.MEMBERS);
				case "getGameState": return GameState.LOGGED_IN;
				case "getRealSkillLevel": return 0;
				case "getVarbitValue": case "getVarpValue": return 0; // not received yet
				case "getWidget": case "getLocalPlayer": return null;
				default: throw new AssertionError(m);
			}
		});
		inventory = new Item[]{new Item(1079, 1), new Item(561, 5), new Item(207, 1), new Item(ItemID.SLAYER_HERB_SACK, 1)};
		sim = new Sim();
		sim.now = System.currentTimeMillis();
		sim.login(new Character(), Map.of("Attack", 1000), Map.of());
		sim.service.inventory(inventory, sim.now);
		sim.service.npcTarget(415, "Abyssal demon", sim.now);
		sim.gain("Attack", 40);
		plugin = new TrashPandaPlugin();
		thread = new ClientThread();
		var field = ClientThread.class.getDeclaredField("client");
		field.setAccessible(true);
		field.set(thread, client);
		MenuReplay.inject(plugin, "service", sim.service);
		MenuReplay.inject(plugin, "client", client);
		MenuReplay.inject(plugin, "clientThread", thread);
		this.bag = bag;
	}

	private ItemContainer bag;

	private void changed(int slot, Item item)
	{
		inventory[slot] = item;
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, bag));
	}

	private void target(int slot)
	{
		plugin.onMenuOptionClicked(MenuReplay.click(selectedItem > 0 ? "Use" : "Cast", slot, inventory[slot].getId(),
			InterfaceID.Inventory.ITEMS, MenuAction.WIDGET_TARGET_ON_WIDGET));
	}

	@Test public void bothAlchemySpellsKeepTheItemOutOfSupplies()
	{
		for (int spell : new int[]{InterfaceID.MagicSpellbook.HIGH_ALCHEMY, InterfaceID.MagicSpellbook.LOW_ALCHEMY})
		{
			selectedWidget = spell;
			inventory[0] = new Item(1079, 1);
			plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, bag));
			target(0);
			changed(0, new Item(995, 38400));
			assertFalse(sim.live().getUsed().containsKey(1079));
		}
		selectedWidget = InterfaceID.MagicSpellbook.HIGH_ALCHEMY + 1;
		inventory[0] = new Item(1079, 1);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, bag));
		target(0);
		changed(0, new Item(-1, 0));
		assertEquals("another spell does use it up", 1L, sim.live().getUsed().get(1079).longValue());
	}

	@Test public void usingAHerbOnTheSackMovesIt()
	{
		selectedItem = 207;
		target(3);
		changed(2, new Item(-1, 0));
		assertTrue(sim.live().getUsed().isEmpty());
	}

	private void serverLoot()
	{
		NPCComposition npc = CallbackReplay.fake(NPCComposition.class, (m, a) ->
			m.equals("getId") ? (Object) 415 : m.equals("getName") ? "<col=00ffff>Abyssal demon</col>" : null);
		plugin.onServerNpcLoot(new ServerNpcLoot(npc, List.of(new ItemStack(995, 300))));
	}

	@Test public void pickpocketsAreNotKills()
	{
		serverLoot();
		assertEquals(1, sim.live().getKills());
		assertEquals("Abyssal demon", sim.live().getLabel());
		ChatMessage c = new ChatMessage();
		c.setType(ChatMessageType.SPAM);
		c.setMessage("You pick the man's pocket.");
		plugin.onChatMessage(c);
		serverLoot();
		assertEquals(1, sim.live().getKills());
		tick++;
		serverLoot();
		assertEquals(2, sim.live().getKills());
	}

	@Test public void closingTheWindowWaitsForTheLastDrop() throws Exception
	{
		Filepath root = new Fixture().temp();
		try
		{
			CharacterStore store = new CharacterStore(root, new Gson());
			MenuReplay.inject(plugin, "store", store);
			MenuReplay.inject(plugin, "running", true);
			MenuReplay.inject(plugin, "account", 42L);
			sim.service.npcLoot("Vorkath", Map.of(21992, 1L), sim.now);
			ClientShutdown closing = new ClientShutdown();
			plugin.onClientShutdown(closing);
			assertFalse("nothing is written before the client thread runs", root.joinSegment("42.json").exists());
			var run = ClientThread.class.getDeclaredMethod("invoke");
			run.setAccessible(true);
			run.invoke(thread);
			closing.waitForAllConsumers(Duration.ofSeconds(10));
			assertTrue(root.joinSegment("42.json").exists());
			CompletableFuture<Character> read = new CompletableFuture<>();
			store.load(42, read::complete);
			Character saved = read.get(10, TimeUnit.SECONDS);
			assertEquals(1, saved.getBosses().get("Vorkath").getDrops().size());
			assertNotNull("the open trip can carry on next time", saved.getOpen());
		}
		finally
		{
			root.deleteRecursively();
		}
	}

	private void state(GameState state)
	{
		GameStateChanged e = new GameStateChanged();
		e.setGameState(state);
		plugin.onGameStateChanged(e);
	}

	private void bounty(int value)
	{
		VarbitChanged v = new VarbitChanged();
		v.setVarbitId(VarbitID.BOUNTY_TASK_ITEM_COUNTER_1);
		v.setVarpId(-1);
		v.setValue(value);
		plugin.onVarbitChanged(v);
	}

	@Test public void anOldBountyTaskArrivingAfterAHopIsNotPlay() throws Exception
	{
		MenuReplay.inject(plugin, "account", 42L);
		state(GameState.HOPPING);
		state(GameState.LOGGED_IN);
		bounty(7);
		assertEquals("Abyssal demon", sim.live().getLabel());
		assertTrue(sim.data().getSessions().isEmpty());
		MenuReplay.inject(plugin, "settling", 0);
		bounty(8);
		assertEquals("real progress still counts", "Sailing · Bounty", sim.live().getLabel());
	}
}
