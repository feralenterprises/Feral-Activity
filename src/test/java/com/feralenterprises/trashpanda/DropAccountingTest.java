package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;
import static com.feralenterprises.trashpanda.ScenarioTest.*;
import static org.junit.Assert.*;

/** Drop intent is slot-specific. Only the matching removal is free. */
public class DropAccountingTest
{
	private static final Item EMPTY = new Item(-1, 0);
	private static final Item FOOD = new Item(SHARK, 1);
	private static final Item RUNES = new Item(560, 800);

	private static Sim fight(Item... bag)
	{
		Sim s = new Sim().login(new Character(), Map.of(), Map.of());
		s.service.inventory(bag, s.now);
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		return s;
	}

	private static void discard(Sim s, int slot, Item item)
	{
		s.service.inventoryOption(slot, item, "Drop", s.now);
	}

	@Test public void dropWarningMayStayOpenLongerThanTheClickTimeout()
	{
		Sim s = fight(FOOD, FOOD);
		discard(s, 0, FOOD);
		s.service.activityScreen(InterfaceID.CONFIRMDESTROY, true, s.now);
		s.pass(18000);
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		s.service.activityScreen(InterfaceID.CONFIRMDESTROY, false, s.now);
		s.pass(600);
		s.service.inventoryOption(1, FOOD, "Eat", s.now);
		s.service.inventory(new Item[]{EMPTY, EMPTY}, s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		assertEquals(900, s.roundTrip().getOpen().getCost());
	}

	@Test public void thePageShowsExactlyTheOneSharkThatWasEaten() throws Exception
	{
		Sim s = fight(FOOD, FOOD);
		discard(s, 0, FOOD);
		s.service.inventoryOption(1, FOOD, "Eat", s.now);
		s.service.inventory(new Item[]{EMPTY, EMPTY}, s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		String page = com.feralenterprises.trashpanda.ui.SessionOutputChecks.now(s.roundTrip(), s.live());
		assertTrue(page, page.contains("Supplies used (est.)") && page.contains("900 gp"));
		assertTrue(page, page.contains("Food and other items") && page.contains("× 1"));
		assertFalse(page, page.contains("× 2"));
	}

	@Test public void warningDoesNotProtectEveryPendingLoss()
	{
		Sim s = fight(FOOD, RUNES);
		discard(s, 0, FOOD);
		discard(s, 1, RUNES);
		s.service.activityScreen(InterfaceID.CONFIRMDESTROY, true, s.now);
		s.pass(12000);
		s.service.inventory(new Item[]{EMPTY, EMPTY}, s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void inspectingAnItemDoesNotReplaceAnInFlightDrop()
	{
		Sim s = fight(FOOD);
		discard(s, 0, FOOD);
		s.service.inventoryOption(0, FOOD, "Examine", s.now);
		s.service.inventory(new Item[]{EMPTY}, s.now);
		assertEquals(0, s.live().getCost());
	}

	@Test public void aStackCanGrowWhileTheWarningIsOpen()
	{
		Sim s = fight(RUNES);
		discard(s, 0, RUNES);
		s.service.take(560, s.now);
		s.service.inventory(new Item[]{new Item(560, 825)}, s.now);
		s.service.inventory(new Item[]{new Item(560, 824)}, s.now);
		s.service.inventory(new Item[]{EMPTY}, s.now);
		assertEquals(Map.of(560, 1L), s.live().getUsed());
		assertEquals(10, s.live().getCost());
	}

	@Test public void unrelatedCountOnlyInventoryUpdateDoesNotConsumeIntent()
	{
		Sim s = fight(FOOD, RUNES);
		discard(s, 1, RUNES);
		s.service.inventory(Map.of(560, 800L), s.now);
		s.service.inventory(Map.of(), s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void countedStackDropOnlyRemovesTheSpecifiedQuantity()
	{
		Sim s = fight(RUNES);
		s.service.inventoryOption(0, RUNES, "Drop-10", s.now);
		s.service.inventory(new Item[]{new Item(560, 789)}, s.now);
		assertEquals(Map.of(560, 1L), s.live().getUsed());
	}

	@Test public void missingContainerNeedsAMatchingLastKnownSlot() throws Exception
	{
		Sim s = fight(FOOD, FOOD, RUNES);
		s.now = System.currentTimeMillis();
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		TrashPandaPlugin plugin = new TrashPandaPlugin();
		MenuReplay.inject(plugin, "service", s.service);
		MenuReplay.inject(plugin, "client", CallbackReplay.fake(Client.class, (m, args) -> null));
		for (int slot = 0; slot < 3; slot++)
		{
			plugin.onMenuOptionClicked(MenuReplay.click("Drop", slot, slot == 1 ? 560 : slot == 2 ? 560 : SHARK,
				InterfaceID.Inventory.ITEMS, MenuAction.CC_OP_LOW_PRIORITY));
		}
		s.service.inventory(new Item[]{EMPTY, EMPTY, EMPTY}, System.currentTimeMillis());
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void swappedLabelStillUsesTheOriginalInventoryOperation() throws Exception
	{
		Sim s = fight(FOOD, FOOD);
		s.now = System.currentTimeMillis();
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		TrashPandaPlugin plugin = new TrashPandaPlugin();
		MenuReplay.inject(plugin, "service", s.service);
		ItemComposition info = CallbackReplay.fake(ItemComposition.class, (m, args) ->
			m.equals("getInventoryActions") ? new String[]{"Eat", null, null, null, "Drop"} : null);
		net.runelite.api.ItemContainer bag = CallbackReplay.fake(net.runelite.api.ItemContainer.class,
			(m, args) -> m.equals("size") ? (Object) 2 : FOOD);
		MenuReplay.inject(plugin, "client", CallbackReplay.fake(Client.class, (m, args) ->
			m.equals("getItemContainer") ? bag : info));
		for (int slot = 0; slot < 2; slot++)
		{
			final int index = slot;
			MenuEntry entry = CallbackReplay.fake(MenuEntry.class, (m, args) ->
			{
				switch (m)
				{
					case "getOption": return "Custom label";
					case "isItemOp": return true;
					case "getItemOp": return index == 0 ? 5 : 1;
					case "getType": return MenuAction.CC_OP;
					case "getParam0": return index;
					case "getParam1": return InterfaceID.Inventory.ITEMS;
					case "getItemId": return SHARK;
					default: throw new AssertionError(m);
				}
			});
			plugin.onMenuOptionClicked(new MenuOptionClicked(entry));
		}
		s.service.inventory(new Item[]{EMPTY, EMPTY}, System.currentTimeMillis());
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void productionDropsBeforeXpDoNotBecomeMaterials()
	{
		Sim s = new Sim().login(new Character(), Map.of("Fletching", 50), Map.of(YEW_LOGS, 2L));
		Item log = new Item(YEW_LOGS, 1);
		discard(s, 0, log);
		s.service.inventory(new Item[]{EMPTY, new Item(YEW_LONGBOW_U, 1)}, s.now);
		s.gain("Fletching", 50);
		assertEquals(Map.of(YEW_LOGS, 1L), s.live().getUsed());
		assertEquals(300, s.live().getCost());
		assertEquals(450, s.live().getValue());
	}

	@Test public void eachBossKeepsOnlyRealConsumptionWhenLootIsDropped()
	{
		int checked = 0;
		for (Object[] row : RegistrationTest.entries())
		{
			if (!"boss".equals(row[2])) continue;
			Sim s = new Sim().login(new Character(), Map.of(), Map.of());
			s.service.inventory(new Item[]{FOOD, FOOD, RUNES}, s.now);
			s.service.npcTarget((int) row[3], (String) row[4], s.now);
			discard(s, 0, FOOD);
			discard(s, 2, RUNES);
			s.service.inventoryOption(1, FOOD, "Eat", s.now);
			s.service.inventory(new Item[]{EMPTY, EMPTY, EMPTY}, s.now);
			assertEquals((String) row[0], Map.of(SHARK, 1L), s.live().getUsed());
			assertEquals((String) row[0], 900, s.roundTrip().getOpen().getCost());
			checked++;
		}
		assertEquals(62, checked);
	}

	@Test public void canceledWarningDoesNotSuppressTheNextSupplyLoss() throws Exception
	{
		Sim s = fight(FOOD);
		s.now = System.currentTimeMillis();
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		TrashPandaPlugin plugin = new TrashPandaPlugin();
		MenuReplay.inject(plugin, "service", s.service);
		discard(s, 0, FOOD);
		net.runelite.api.events.WidgetLoaded loaded = new net.runelite.api.events.WidgetLoaded();
		loaded.setGroupId(InterfaceID.CONFIRMDESTROY);
		plugin.onWidgetLoaded(loaded);
		plugin.onMenuOptionClicked(MenuReplay.click("No", -1, -1, InterfaceID.Confirmdestroy.NO, MenuAction.CC_OP));
		plugin.onWidgetClosed(new net.runelite.api.events.WidgetClosed(InterfaceID.CONFIRMDESTROY, 0, true));
		s.service.inventory(new Item[]{EMPTY}, System.currentTimeMillis());
		assertEquals(900, s.live().getCost());
	}

	@Test public void aCountOnlyCastCannotConsumeAnEntirePendingStackDrop()
	{
		Sim s = fight(RUNES);
		discard(s, 0, RUNES);
		s.service.inventory(Map.of(560, 799L), s.now);
		s.service.inventory(Map.of(), s.now);
		assertEquals(Map.of(560, 1L), s.live().getUsed());
	}

	@Test public void historyAndLifetimeRetainTheLootAndOnlyTheEatenShark()
	{
		Sim s = fight(FOOD, FOOD, RUNES);
		s.service.npcLoot(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", Map.of(560, 800L), s.now);
		discard(s, 0, FOOD);
		discard(s, 2, RUNES);
		s.service.inventoryOption(1, FOOD, "Eat", s.now);
		s.service.inventory(new Item[]{EMPTY, EMPTY, EMPTY}, s.now);
		s.service.take(SHARK, s.now);
		s.service.inventory(new Item[]{FOOD, EMPTY, EMPTY}, s.now);
		s.service.npcTarget(2042, "Zulrah", s.now);
		Character saved = s.roundTrip();
		assertEquals(Map.of(SHARK, 1L), saved.getSessions().get(0).getUsed());
		assertEquals(900, saved.getSessions().get(0).getCost());
		assertEquals(8000, saved.getLifetime().getValue());
		assertEquals(8000, saved.boss("Kraken").getLootValue());
	}

	@Test public void differentAccountCannotBorrowCachedSlotsOrLongWarnings() throws Exception
	{
		Sim s = fight(FOOD);
		s.now = System.currentTimeMillis();
		discard(s, 0, FOOD);
		s.service.activityScreen(InterfaceID.CONFIRMDESTROY, true, s.now);
		s.login(new Character(), Map.of(), Map.of(SHARK, 1L));
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		TrashPandaPlugin plugin = new TrashPandaPlugin();
		MenuReplay.inject(plugin, "service", s.service);
		MenuReplay.inject(plugin, "client", CallbackReplay.fake(Client.class, (m, args) -> null));
		plugin.onMenuOptionClicked(MenuReplay.click("Drop", 0, SHARK, InterfaceID.Inventory.ITEMS, MenuAction.CC_OP));
		s.service.inventory(new Item[]{EMPTY}, System.currentTimeMillis());
		assertEquals(900, s.live().getCost());
	}
}
