package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

import static com.feralenterprises.trashpanda.ScenarioTest.*;
import static org.junit.Assert.*;

public class SkillAttributionTest
{
	private static final int ORE = ItemID.IRON_ORE;

	private static Sim start(String skill)
	{
		return new Sim().login(new Character(), Map.of(skill, 1000), Map.of());
	}

	@Test
	public void kingdomMiningToCollectionToBankToBobAndBack()
	{
		Sim s = start("Mining");
		for (int i = 0; i < 12; i++)
		{
			s.pass(6000);
			s.gain("Mining", 50);
		}
		long minedFor = s.live().elapsed();
		s.service.npcTarget(NpcID.MISC_ADVISOR_GHRIM_2OPS, "Advisor Ghrim", s.now);
		s.service.serviceScreen(InterfaceID.MISC_COLLECTION, true);
		s.item(200, 64);
		s.item(202, 109);
		s.service.serviceScreen(InterfaceID.MISC_COLLECTION, false);
		s.pass(30000);
		s.service.bank(true, s.now);
		s.item(200, -64);
		s.item(202, -109);
		s.item(140, 4);
		s.pass(208000);
		s.service.bank(false, s.now);
		s.service.npcTarget(NpcID.GE_EXPERT_HERBS, "Bob Barter (herbs)", s.now);
		s.service.serviceScreen(InterfaceID.DECANT, true);
		s.item(140, -4);
		s.service.serviceScreen(InterfaceID.DECANT, false);
		s.item(2435, 3);
		s.item(230, 1);
		assertEquals(600, s.live().totalXp());
		assertEquals(0, s.live().getValue());
		assertEquals(0, s.live().getCost());
		assertEquals(0, s.live().getBankMs());
		assertEquals(0, s.live().getTrips());
		assertEquals(minedFor, s.live().elapsed());
		assertTrue(s.live().getItems().isEmpty());
		assertEquals(State.PAUSED, s.service.tracker().state(s.now));
		s.pass(1200);
		s.gain("Mining", 35);
		s.item(ORE, 1);
		assertEquals(State.ACTIVE, s.service.tracker().state(s.now));
		assertEquals(635, s.live().totalXp());
		assertEquals(Map.of(ORE, 1L), s.live().getItems());
		assertEquals(minedFor, s.live().elapsed());
	}

	@Test
	public void miningRejectsMixedHerbsPotionsAndNotedStacksEvenWithFreshXp()
	{
		Sim s = start("Mining");
		s.gain("Mining", 35);
		s.service.inventory(Map.of(200, 64L, 199, 5L, 441, 800L, 139, 4L, 2435, 3L, 229, 1L,
			ORE, 1L, ItemID.UNCUT_SAPPHIRE, 1L, ItemID.MINING_CLUE_GEODE_HARD, 1L), s.now);
		assertEquals(Map.of(ORE, 1L, ItemID.UNCUT_SAPPHIRE, 1L, ItemID.MINING_CLUE_GEODE_HARD, 1L),
			s.live().getItems());
		assertEquals(30, s.live().getValue());
	}

	@Test
	public void miningKeepsAlternativeResourcesAndMultipleUnits()
	{
		Sim s = start("Mining");
		for (int id : new int[] {ItemID.PAYDIRT, ItemID.STAR_DUST, ItemID.MOTHERLODE_NUGGET, ItemID.AMETHYST,
			ItemID.CALCIFIED_DEPOSIT, ItemID.BLESSED_BONE_SHARD, ItemID.BLANKRUNE_HIGH,
			ItemID.ENAKH_GRANITE_MEDIUM, ItemID.UNCUT_RED_TOPAZ, ItemID.RED_SALT, ItemID.LEAD_ORE})
		{
			s.pass(2400);
			s.gain("Mining", 25);
			s.item(id, 2);
			assertEquals(Long.valueOf(2), s.live().getItems().get(id));
		}
	}

	@Test
	public void bankingIsNotXpAndInventoryBeforeXpSurvivesUntilTick()
	{
		Sim s = start("Mining");
		s.item(ORE, 1);
		s.gain("Mining", 35);
		s.service.bank(true, s.now);
		s.item(ORE, -1);
		s.service.bank(false, s.now);
		s.item(ORE, 10);
		s.pass(600);
		assertEquals(Map.of(ORE, 1L), s.live().getItems());
		s.item(ORE, 1);
		s.gain("Mining", 35);
		assertEquals(Map.of(ORE, 2L), s.live().getItems());
		s.pass(3000);
		s.item(ORE, 100);
		s.pass(600);
		s.gain("Mining", 35);
		assertEquals(Map.of(ORE, 2L), s.live().getItems());
	}

	@Test
	public void newSkillGetsItsOwnProductsBeforeItBecomesTheHeadline()
	{
		Sim s = new Sim().login(new Character(), Map.of("Mining", 1000, "Fletching", 1000), Map.of(YEW_LOGS, 3L));
		s.gain("Mining", 35);
		s.item(ORE, 1);
		s.pass(60000);
		s.gain("Mining", 35);
		for (int i = 0; i < 3; i++)
		{
			s.pass(1200);
			s.gain("Fletching", 50);
			s.item(YEW_LOGS, -1);
			s.item(YEW_LONGBOW_U, 1);
		}
		assertEquals("Fletching", s.live().getLabel());
		assertEquals(Map.of(YEW_LONGBOW_U, 3L), s.live().getItems());
		assertEquals(900, s.live().getCost());
		assertEquals(Map.of(ORE, 1L), s.data().getSessions().get(0).getItems());
	}

	@Test
	public void everyProductionSkillRequiresWorkAcrossBankAndTradeBoundaries()
	{
		for (String skill : ActivityTracker.PRODUCTION)
		{
			Sim s = start(skill);
			s.gain(skill, 20);
			s.service.bank(true, s.now);
			s.item(YEW_LOGS, 10);
			s.service.bank(false, s.now);
			s.item(YEW_LOGS, -1);
			s.item(200, 55);
			s.service.shop(true);
			s.item(SHARK, 6);
			s.service.shop(false);
			s.item(PRAYER_POT, 3);
			s.pass(600);
			assertTrue(skill, s.live().getItems().isEmpty());
			assertTrue(skill, s.live().getUsed().isEmpty());
			assertEquals(skill, 0, s.live().getCost());
			assertEquals(skill, 0, s.live().getValue());
		}
	}

	@Test
	public void staleGainsCannotLeakIntoGatheringOrAgility()
	{
		for (String skill : new String[]{"Fishing", "Woodcutting", "Mining", "Hunter", "Farming", "Thieving",
			"Sailing", "Agility"})
		{
			Sim s = start(skill);
			s.gain(skill, 50);
			s.pass(2400);
			s.item(200, 190);
			s.item(PRAYER_POT, 4);
			s.pass(600);
			s.gain(skill, 20);
			assertTrue(skill, s.live().getItems().isEmpty());
		}
	}

	@Test
	public void delayedMarksAndMinigameRewardsHaveTheirOwnEvidence()
	{
		Sim s = start("Agility");
		s.gain("Agility", 50);
		s.pass(5000);
		s.service.take(MARK, s.now);
		s.item(MARK, 1);
		assertEquals(Map.of(MARK, 1L), s.live().getItems());
		Sim game = start("Firemaking");
		game.gain("Firemaking", 100);
		game.service.tracker().completion("Wintertodt", game.now);
		game.pass(3000);
		game.item(COINS, 100);
		assertEquals(100, game.live().getValue());
		game.service.bank(true, game.now);
		game.service.bank(false, game.now);
		game.item(COINS, 500);
		assertEquals(100, game.live().getValue());
	}

	@Test
	public void manualDecantDoesNotHideRealHerbloreOutput()
	{
		Sim s = new Sim(id -> id == 139 || id == PRAYER_POT
			? new PotionDoses.Vial("Prayer potion", id == 139 ? 3 : 4) : null)
			.login(new Character(), Map.of("Herblore", 1000), Map.of(139, 4L, 91, 1L));
		s.gain("Herblore", 100);
		s.service.inventory(Map.of(PRAYER_POT, 3L, 229, 1L, 121, 1L), s.now);
		assertEquals(Map.of(121, 1L), s.live().getItems());
		assertEquals(Map.of(91, 1L), s.live().getUsed());
		assertEquals(10, s.live().getCost());
		assertEquals(10, s.live().getValue());
	}

	@Test
	public void splittingDosesDoesNotMaskAnotherFamilyBeingDrunk()
	{
		Map<Integer, Long> delta = new HashMap<>(Map.of(2434, -1L, 141, 2L, 229, -1L, 121, -1L, 123, 1L));
		PotionDoses.removeDecants(delta, id -> id == 2434 || id == 141
			? new PotionDoses.Vial("Prayer", id == 2434 ? 4 : 2)
			: new PotionDoses.Vial("Attack", id == 121 ? 3 : 2));
		assertEquals(Map.of(121, -1L, 123, 1L), delta);
	}

	@Test
	public void serviceDoesNotStartAFalseFightOrCarryOverBetweenAccounts()
	{
		Sim s = start("Magic");
		s.service.npcTarget(NpcID.GE_EXPERT_HERBS, "Bob Barter (herbs)", s.now);
		assertNull(s.live());
		s.gain("Magic", 30);
		assertEquals("skill:Magic", s.live().getKey());
		s.service.serviceScreen(InterfaceID.DECANT, true);
		s.service.unbind();
		s.login(new Character(), Map.of("Mining", 10), Map.of());
		s.gain("Mining", 35);
		s.item(ORE, 1);
		assertEquals(Map.of(ORE, 1L), s.live().getItems());
	}

	@Test
	public void nestedWindowsDoNotReleaseAnotherTransferOrSplitABankTrip()
	{
		Sim s = start("Mining");
		s.gain("Mining", 35);
		s.service.transferScreen(InterfaceID.BANKMAIN, true, s.now);
		s.pass(1200);
		s.service.transferScreen(InterfaceID.SHARED_BANK, true, s.now);
		s.service.transferScreen(InterfaceID.BANKMAIN, false, s.now);
		s.pass(1200);
		assertEquals(State.BANKING, s.service.tracker().state(s.now));
		s.service.transferScreen(InterfaceID.SHARED_BANK, false, s.now);
		assertEquals(2400, s.live().getBankMs());
		assertEquals(1, s.live().getTrips());
		s.service.transferScreen(InterfaceID.GE_OFFERS, true, s.now);
		s.service.transferScreen(InterfaceID.GE_COLLECT, true, s.now);
		s.service.transferScreen(InterfaceID.GE_COLLECT, false, s.now);
		s.gain("Mining", 35);
		s.item(ORE, 100);
		assertTrue(s.live().getItems().isEmpty());
		s.service.worldChanged();
		s.service.inventory(Map.of(), s.now);
		s.gain("Mining", 35);
		s.service.inventory(Map.of(ORE, 1L), s.now);
		assertEquals(Map.of(ORE, 1L), s.live().getItems());
	}
}
