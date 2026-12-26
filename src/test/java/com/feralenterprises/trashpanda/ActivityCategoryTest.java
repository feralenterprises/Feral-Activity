package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.feralenterprises.trashpanda.ui.SessionOutputChecks;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import static com.feralenterprises.trashpanda.ScenarioTest.*;
import static org.junit.Assert.*;

@RunWith(Parameterized.class)
public class ActivityCategoryTest
{
	@Parameterized.Parameters(name = "{0}")
	public static Iterable<Presentation> categories()
	{
		return Arrays.asList(Presentation.values());
	}

	private final Presentation category;

	public ActivityCategoryTest(Presentation category)
	{
		this.category = category;
	}

	private static PotionDoses.Vial vial(int id)
	{
		return id == 139 || id == 2434 ? new PotionDoses.Vial("Prayer potion", id == 139 ? 3 : 4, 143) : null;
	}

	private Sim player()
	{
		Sim s = new Sim(ActivityCategoryTest::vial).login(new Character(),
			Map.of("Mining", 1000, "Fletching", 1000, "Agility", 1000, "Magic", 1000,
				"Slayer", 1000, "Firemaking", 1000, "Attack", 1000),
			Map.of(139, 4L, SHARK, 3L, YEW_LOGS, 2L, BRONZE_AXE, 1L));
		for (int i = 0; i < 2; i++)
		{
			if (i > 0)
			{
				s.pass(61_200);
			}
			switch (category)
			{
				case GATHERING:
					s.gain("Mining", 35);
					break;
				case PRODUCTION:
					s.gain("Fletching", 75);
					break;
				case AGILITY:
					s.gain("Agility", 40);
					s.service.tracker().lap(s.now);
					break;
				case MINIGAME:
					s.gain("Firemaking", 300);
					s.service.tracker().completion("Wintertodt", s.now);
					break;
				case BOSS:
					s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL, "Whirlpool", s.now);
					s.service.npcEngagement(NpcID.SLAYER_KRAKEN_BOSS_TENTACLE, "Enormous Tentacle", s.now);
					s.gain("Magic", 100);
					break;
				case SLAYER:
					s.service.slayer(50 - i);
					s.service.target("Abyssal demon", s.now);
					s.gain("Slayer", 20);
					break;
				case COMBAT:
					s.service.target("Cow", s.now);
					s.gain("Attack", 40);
					break;
			}
		}
		assertEquals(category, Presentation.of(s.live()));
		return s;
	}

	private void earn(Sim s)
	{
		switch (category)
		{
			case GATHERING:
				s.item(ItemID.IRON_ORE, 1);
				break;
			case PRODUCTION:
				s.item(YEW_LOGS, -1);
				s.item(YEW_LONGBOW_U, 1);
				break;
			case AGILITY:
				s.service.take(MARK, s.now);
				s.item(MARK, 1);
				break;
			case MINIGAME:
				s.item(COINS, 31);
				break;
			default:
				s.item(SHARK, -1);
				if (category == Presentation.BOSS)
				{
					s.service.npcLoot(NpcID.SLAYER_KRAKEN_BOSS_TENTACLE, "Enormous Tentacle", Map.of(COINS, 77L), s.now);
					s.service.npcLoot(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", Map.of(COINS, 31L), s.now);
					s.chat("Your Kraken kill count is: 101.");
					assertEquals(1, s.live().getKills());
					assertEquals(31, s.data().boss("Kraken").getLootValue());
				}
				else
				{
					s.service.npcLoot(category == Presentation.SLAYER ? "Abyssal demon" : "Cow", Map.of(COINS, 31L), s.now);
				}
		}
		assertEquals(category, Presentation.of(s.live()));
		assertFalse(s.live().getItems().isEmpty());
		assertEquals(category == Presentation.PRODUCTION ? 300 : s.live().getKills() > 0 ? 900 : 0, s.live().getCost());
		assertEquals(category == Presentation.PRODUCTION ? 450 : category == Presentation.GATHERING ? 10
			: category == Presentation.AGILITY ? 0 : 31, s.live().getValue());
	}

	private static void sameLedger(Session expected, Session actual)
	{
		assertEquals(expected.getKey(), actual.getKey());
		assertEquals(expected.getItems(), actual.getItems());
		assertEquals(expected.getUsed(), actual.getUsed());
		assertEquals(expected.getValue(), actual.getValue());
		assertEquals(expected.getCost(), actual.getCost());
		assertEquals(expected.getPotionDoses(), actual.getPotionDoses());
		assertEquals(expected.getXp(), actual.getXp());
		assertEquals(expected.getKills(), actual.getKills());
		assertEquals(expected.getCounts(), actual.getCounts());
		assertEquals(expected.getLaps(), actual.getLaps());
	}

	@Test
	public void npcServicesCannotBecomeOutputMaterialsOrCombatSupplies()
	{
		for (int id : new int[]{NpcID.MISC_ADVISOR_GHRIM, NpcID.MISC_ADVISOR_GHRIM_1OP,
			NpcID.MISC_ADVISOR_GHRIM_2OPS, NpcID.GE_EXPERT_HERBS})
		{
			Sim s = player();
			earn(s);
			Session before = s.live();
			s.service.npcTarget(id, "Service NPC", s.now);
			s.item(200, 64);
			s.item(ItemID.COAL, 109);
			s.item(139, -4);
			s.item(PRAYER_POT, 3);
			s.item(229, 1);
			s.item(SHARK, -1);
			sameLedger(before, s.live());
			assertEquals(State.PAUSED, s.service.tracker().state(s.now));
		}
	}

	@Test
	public void interfaceOnlyIncludingDeliveryAfterClosing()
	{
		for (int group : new int[]{InterfaceID.MISC_BOTH_MANAGE, InterfaceID.MISC_COLLECTION, InterfaceID.DECANT})
		{
			Sim s = player();
			Session before = s.live();
			assertTrue(s.service.serviceScreen(group, true));
			s.item(139, -4);
			s.item(ItemID.COAL, 25);
			assertTrue(s.service.serviceScreen(group, false));
			s.pass(600);
			s.item(PRAYER_POT, 3);
			s.item(229, 1);
			s.item(200, 190);
			sameLedger(before, s.live());
		}
	}

	@Test
	public void dropsAndRetakesDoNotChangeEarnedItemsOrCosts()
	{
		Sim s = player();
		earn(s);
		Session before = s.live();
		s.service.inventoryOption(0, new Item(BRONZE_AXE, 1), "Drop", s.now);
		s.item(BRONZE_AXE, -1);
		s.service.take(BRONZE_AXE, s.now);
		s.item(BRONZE_AXE, 1);
		s.service.take(SHARK, s.now);
		s.item(SHARK, 1);
		s.service.take(ItemID.IRON_ORE, s.now);
		s.item(ItemID.IRON_ORE, 1);
		sameLedger(before, s.live());
	}

	@Test
	public void shopAndBankTransfersDoNotChangeTheBill()
	{
		Sim s = player();
		earn(s);
		Session before = s.live();
		s.service.shop(true);
		s.item(SHARK, -1);
		s.item(229, 15);
		s.service.shop(false);
		s.service.bank(true, s.now);
		s.item(SHARK, 25);
		s.item(ItemID.COAL, 25);
		s.item(YEW_LOGS, -1);
		s.service.bank(false, s.now);
		sameLedger(before, s.live());
	}

	@Test
	public void decantInOneSnapshotWithoutAnNpcIsDoseNeutral()
	{
		Sim s = player();
		earn(s);
		Session before = s.live();
		s.inv.remove(139);
		s.inv.put(PRAYER_POT, 3L);
		s.inv.put(229, 1L);
		s.service.inventory(new HashMap<>(s.inv), s.now);
		sameLedger(before, s.live());
	}

	@Test
	public void liveSaveHistoryAggregatesAndCsvAgreeAfterTransfers() throws Exception
	{
		Sim s = player();
		earn(s);
		Session earned = s.live();
		s.service.npcTarget(NpcID.MISC_ADVISOR_GHRIM_2OPS, "Advisor Ghrim", s.now);
		s.item(200, 156);
		s.service.serviceScreen(InterfaceID.DECANT, true);
		s.item(139, -4);
		s.item(PRAYER_POT, 3);
		s.service.serviceScreen(InterfaceID.DECANT, false);
		sameLedger(earned, s.live());
		Character open = s.roundTrip();
		sameLedger(earned, open.getOpen());
		assertTrue(open.isOpenPaused());
		s.service.tracker().stop();
		Character saved = s.roundTrip();
		assertEquals(1, saved.getSessions().size());
		sameLedger(earned, saved.getSessions().get(0));
		assertEquals(earned.getValue(), saved.getLifetime().getValue());
		assertEquals(earned.getValue(), saved.getActivities().get(earned.getKey()).getValue());
		assertEquals(earned.totalXp(), saved.getLifetime().getXp());
		assertEquals(earned.getKills(), saved.getLifetime().getKills());
		SessionOutputChecks.verify(open, saved);
	}

	@Test
	public void everyStorageAndTradeScreenIgnoresTransfers()
	{
		for (int group : new int[]{InterfaceID.BANKMAIN, InterfaceID.BANK_DEPOSITBOX, InterfaceID.SHARED_BANK,
			InterfaceID.BANK_DEPOSIT_IMP, InterfaceID.SHOPMAIN, InterfaceID.GE_OFFERS, InterfaceID.GE_COLLECT,
			InterfaceID.TRADEMAIN, InterfaceID.TRADECONFIRM, InterfaceID.SEED_VAULT, InterfaceID.SEED_VAULT_DEPOSIT,
			InterfaceID.FARMING_TOOLS, InterfaceID.TACKLE_BOX_MAIN, InterfaceID.WILDERNESS_LOOTINGBAG,
			InterfaceID.POH_COSTUMES, InterfaceID.PREPOT_DEVICE})
		{
			Sim s = player();
			earn(s);
			Session before = s.live();
			assertTrue(s.service.transferScreen(group, true, s.now));
			s.item(ItemID.COAL, 25);
			s.item(SHARK, -1);
			s.item(139, -4);
			s.item(PRAYER_POT, 3);
			assertTrue(s.service.transferScreen(group, false, s.now));
			sameLedger(before, s.live());
		}
	}
}
