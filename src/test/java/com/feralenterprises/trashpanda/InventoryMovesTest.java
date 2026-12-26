package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

import static com.feralenterprises.trashpanda.ScenarioTest.*;
import static org.junit.Assert.*;

/** Replay inventory updates with their actual slot identity and item quantities. */
public class InventoryMovesTest
{
	private static final int RUNE = 560;
	private static final Item EMPTY = new Item(-1, 0);
	private static final Item FOOD = new Item(SHARK, 1);
	private static final Item AXE = new Item(BRONZE_AXE, 1);
	private static final Item STACK = new Item(RUNE, 800);

	private static void update(Sim s, Item... items)
	{
		s.service.inventory(items, s.now);
	}

	private static Sim fight(Item... items)
	{
		Sim s = new Sim().login(new Character(), Map.of("Magic", 1000), Map.of());
		update(s, items);
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		return s;
	}

	private static void drop(Sim s, int slot, Item item)
	{
		s.service.inventoryOption(slot, item, "Drop", s.now);
	}

	@Test
	public void droppedLootStaysInLootAndPickupDoesNotRefundEarlierFood()
	{
		Sim s = fight(FOOD, FOOD);
		update(s, FOOD, EMPTY);
		assertEquals(900, s.live().getCost());

		Map<Integer, Long> loot = Map.of(RUNE, 800L, BRONZE_AXE, 1L, SHARK, 1L);
		s.service.npcLoot(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", loot, s.now);
		for (int id : loot.keySet())
		{
			s.service.take(id, s.now);
		}
		update(s, FOOD, STACK, AXE, FOOD);
		assertEquals(900, s.live().getCost());
		drop(s, 1, STACK);
		drop(s, 2, AXE);
		s.pass(600);
		update(s, FOOD, EMPTY, EMPTY, FOOD);
		assertEquals(loot, s.live().getItems());
		assertEquals(8950, s.live().getValue());
		assertEquals(1, s.live().getKills());
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		assertEquals(900, s.live().getCost());
		s.service.prepareSave();
		assertEquals(900, s.data().getOpen().getCost());
		assertEquals(8950, s.data().boss("Kraken").getLootValue());
	}

	@Test
	public void rapidDropsOnlyExcludeTheClickedSlots()
	{
		Sim s = fight(FOOD, FOOD, FOOD, STACK);
		drop(s, 0, FOOD);
		drop(s, 0, FOOD);
		drop(s, 2, FOOD);
		s.service.inventoryOption(1, FOOD, "Eat", s.now);
		update(s, EMPTY, EMPTY, EMPTY, new Item(RUNE, 799));
		assertEquals(Map.of(SHARK, 1L, RUNE, 1L), s.live().getUsed());
		assertEquals(910, s.live().getCost());
	}

	@Test
	public void unrelatedUpdatesAndNormalCastsWhileAwaitingConfirmationStillCount()
	{
		Sim s = fight(STACK, FOOD);
		drop(s, 0, STACK);
		s.pass(600);
		update(s, new Item(RUNE, 799), EMPTY);
		assertEquals(910, s.live().getCost());
		s.pass(2400);
		update(s, EMPTY, EMPTY);
		assertEquals(Map.of(SHARK, 1L, RUNE, 1L), s.live().getUsed());
		assertEquals(910, s.live().getCost());
	}

	@Test
	public void canceledDropCannotHideAnEatOrAFutureLoss()
	{
		Sim s = fight(FOOD, FOOD);
		drop(s, 0, FOOD);
		update(s, FOOD, EMPTY);
		assertEquals(900, s.live().getCost());
		s.service.inventoryOption(0, FOOD, "Eat", s.now);
		update(s, EMPTY, EMPTY);
		assertEquals(1800, s.live().getCost());

		Sim expired = fight(FOOD);
		drop(expired, 0, FOOD);
		expired.pass(11_000);
		update(expired, EMPTY);
		assertEquals(900, expired.live().getCost());
	}

	@Test
	public void movingAnItemAndReusingItsSlotNeverLeavesADropPending()
	{
		Sim s = fight(FOOD, EMPTY);
		drop(s, 0, FOOD);
		update(s, EMPTY, FOOD);
		update(s, FOOD, EMPTY);
		update(s, EMPTY, EMPTY);
		assertEquals(900, s.live().getCost());
	}

	@Test
	public void droppingAndRecoveringRunesDoesNotUndoSpellCosts()
	{
		Sim s = fight(STACK);
		Item rest = new Item(RUNE, 797);
		update(s, rest);
		drop(s, 0, rest);
		update(s, EMPTY);
		s.service.take(RUNE, s.now);
		update(s, rest);
		assertEquals(Map.of(RUNE, 3L), s.live().getUsed());
		assertEquals(30, s.live().getCost());
		update(s, new Item(RUNE, 795));
		assertEquals(50, s.live().getCost());
	}

	@Test
	public void droppedPotionAndSimultaneousSipAreDifferent()
	{
		Item dose = new Item(139, 1);
		Sim s = new Sim(id -> id == 139 ? new PotionDoses.Vial("Prayer potion", 1) : null)
			.login(new Character(), Map.of(), Map.of(139, 2L));
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		drop(s, 0, dose);
		s.service.drink(139, s.now);
		update(s, EMPTY, new Item(229, 1));
		assertEquals(Map.of("Prayer potion", 1L), s.live().getPotionDoses());
		assertEquals(10, s.live().getCost());
		assertTrue(s.live().getUsed().isEmpty());
	}

	@Test
	public void droppingAnExplosiveCannotStartKraken()
	{
		Item explosive = new Item(ItemID.FISHING_EXPLOSIVE, 1);
		Sim s = new Sim().login(new Character(), Map.of(), Map.of(explosive.getId(), 1L));
		s.service.explosiveTarget(NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL, s.now);
		drop(s, 0, explosive);
		update(s, EMPTY);
		assertNull(s.live());
		update(s, explosive);
		update(s, EMPTY);
		assertNull("a dropped explosive clears a canceled throw", s.live());
	}

	@Test
	public void bankTradeAndNewAccountClearPendingMoves()
	{
		Sim s = fight(FOOD, FOOD, FOOD);
		drop(s, 0, FOOD);
		s.service.bank(true, s.now);
		s.service.bank(false, s.now);
		update(s, EMPTY, FOOD, FOOD);
		assertEquals(900, s.live().getCost());
		drop(s, 1, FOOD);
		s.service.shop(true);
		s.service.shop(false);
		update(s, EMPTY, EMPTY, FOOD);
		assertEquals(1800, s.live().getCost());
		drop(s, 2, FOOD);
		s.service.unbind();
		s.login(new Character(), Map.of(), Map.of(SHARK, 1L));
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		update(s, EMPTY, EMPTY, EMPTY);
		assertEquals(900, s.live().getCost());
	}

	@Test
	public void slayerDropAndDestroyNeverChangeCostOrKillCount()
	{
		Sim s = new Sim().login(new Character(), Map.of("Slayer", 100), Map.of(BRONZE_AXE, 2L));
		s.service.target("Abyssal demon", s.now);
		s.gain("Slayer", 20);
		s.service.npcLoot("Abyssal demon", Map.of(BRONZE_AXE, 2L), s.now);
		drop(s, 0, AXE);
		s.service.inventoryOption(1, AXE, "Destroy", s.now);
		update(s, EMPTY, EMPTY);
		assertEquals(0, s.live().getCost());
		assertTrue(s.live().getUsed().isEmpty());
		assertEquals(1, s.live().getKills());
		assertEquals(100, s.live().getValue());
	}

	@Test
	public void droppedMaterialsDoNotRaiseProductionCost()
	{
		Sim s = new Sim().login(new Character(), Map.of("Fletching", 100), Map.of(YEW_LOGS, 2L));
		s.gain("Fletching", 50);
		drop(s, 0, new Item(YEW_LOGS, 1));
		update(s, EMPTY, new Item(YEW_LONGBOW_U, 1));
		assertEquals(300, s.live().getCost());
		assertEquals(450, s.live().getValue());
	}

	@Test
	public void pendingDropCannotCarryOverAWorldHop()
	{
		Sim s = fight(FOOD, STACK);
		drop(s, 0, FOOD);
		s.service.resetInventory();
		update(s, FOOD);
		assertEquals(0, s.live().getCost());
		update(s, EMPTY);
		assertEquals(900, s.live().getCost());
	}

	@Test
	public void ordinaryGearSwapStillNetsToZero()
	{
		Sim s = fight(AXE);
		s.service.inventoryOption(0, AXE, "Wield", s.now);
		update(s, EMPTY);
		update(s, AXE);
		assertEquals(0, s.live().getCost());
		assertTrue(s.live().getUsed().isEmpty());
	}

	/** A whole outfit was put away while crafting, and became 25M of materials with 9M of it "made" on the way back. */
	@Test
	public void gearPutAwayWhileSkillingIsNeitherMaterialNorProduct()
	{
		Sim s = new Sim().login(new Character(), Map.of("Fletching", 100), Map.of(YEW_LOGS, 3L, AXE.getId(), 1L));
		s.service.gear(id -> id == AXE.getId() || id == YEW_LONGBOW_U);
		s.gain("Fletching", 50);
		update(s, new Item(YEW_LOGS, 1), new Item(YEW_LOGS, 1), new Item(YEW_LONGBOW_U, 1), AXE);
		assertEquals("a bow is gear, and still made from its log", 450, s.live().getValue());
		assertEquals(300, s.live().getCost());
		update(s, new Item(YEW_LOGS, 1), new Item(YEW_LOGS, 1), new Item(YEW_LONGBOW_U, 1), EMPTY);
		assertEquals(300, s.live().getCost());
		update(s, new Item(YEW_LOGS, 1), new Item(YEW_LOGS, 1), new Item(YEW_LONGBOW_U, 1), AXE);
		assertEquals(450, s.live().getValue());
	}

	/** A 33M staff was swapped in without a click the plugin saw, and became the trip's supply cost. */
	@Test
	public void gearThatLeavesTheBagIsNeverASupply()
	{
		Sim s = fight(AXE);
		s.service.gear(id -> id == AXE.getId());
		update(s, EMPTY);
		assertEquals(0, s.live().getCost());
		assertTrue(s.live().getUsed().isEmpty());
		update(s, AXE);
		assertEquals(0, s.live().getCost());
		update(s, FOOD);
		update(s, EMPTY);
		assertEquals("food still counts", 900, s.live().getCost());
	}
}
