package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class RewardOrderingTest
{
	private static final String BOSS = "Hueycoatl";
	private static final String COUNT = "Your Hueycoatl kill count is: ";
	private static final Map<Integer, Long> FLOOR = Map.of(995, 784L, ItemID.HUEY_HIDE, 3L);
	/** A pile without anything rare. The server's list replaces it; a rare drop on the ground is always kept. */
	private static final Map<Integer, Long> COMMON = Map.of(995, 784L, 385, 2L);
	private static final Map<Integer, Long> PERSONAL = Map.of(995, 7000L);

	private static Sim fight()
	{
		Sim s = new Sim().login(new Character(), Map.of("Magic", 100), Map.of(385, 3L));
		s.service.seedSignals(i -> i == VarbitID.HUEY_IN_AREA ? 1 : 0);
		s.service.npcTarget(HUEY_BODY_PART, null, s.now);
		return s;
	}

	private static void floor(Sim s)
	{
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, FLOOR, s.now, false);
	}

	private static void award(Sim s)
	{
		s.service.reportLoot(HUEY_HEAD, BOSS, PERSONAL, s.now, true);
	}

	private static void switchBoss(Sim s)
	{
		s.service.npcTarget(SLAYER_KRAKEN_BOSS, "Kraken", s.now);
	}

	private static void assertFinishedAward(Sim s)
	{
		Character saved = s.roundTrip();
		assertEquals("Kraken", saved.getOpen().getEncounter());
		assertTrue(saved.getOpen().getItems().isEmpty());
		assertEquals(1, saved.getSessions().size());
		Session old = saved.getSessions().get(0);
		assertEquals(1, old.getKills());
		assertEquals(Integer.valueOf(1), old.getRewardsSeen());
		assertEquals(PERSONAL, old.getItems());
		assertTrue(old.getDrops().isEmpty());
		assertTrue(saved.boss(BOSS).getDrops().isEmpty());
		assertEquals(7000, old.getValue());
		assertEquals(7000, saved.boss(BOSS).getLootValue());
		assertEquals(7000, saved.getLifetime().getValue());
		assertEquals(7000, saved.getActivities().get(old.getKey()).getValue());
	}

	@Test public void personalAwardCorrectsFinishedHistoryAndBothTotals()
	{
		Sim s = fight();
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, COMMON, s.now, false);
		s.pass(600);
		s.chat(COUNT + "393.");
		switchBoss(s);
		s.pass(4200);
		award(s);
		award(s);
		assertFinishedAward(s);
		assertTrue("A provisional drop was announced", s.said.isEmpty());
	}

	@Test public void chatFirstThenSwitchDoesNotSplitLootFromItsKill()
	{
		Sim s = fight();
		s.chat(COUNT + "393.");
		switchBoss(s);
		s.pass(4200);
		award(s);
		assertFinishedAward(s);
	}

	@Test public void pendingGroundAtSwitchCannotStealTheNewSession()
	{
		Sim s = fight();
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, COMMON, s.now, false);
		switchBoss(s);
		s.pass(600);
		award(s);
		assertFinishedAward(s);
	}

	@Test public void worldHopSavesTheLastGroundPileAndDropsThePairing()
	{
		Sim s = fight();
		floor(s);
		s.service.worldChanged();
		assertEquals(FLOOR, s.live().getItems());
		s.pass(1200);
		award(s);
		s.chat(COUNT + "394.");
		assertEquals(2, s.live().getKills());
		assertEquals(7814, s.live().getValue());
		assertEquals(394, s.data().boss(BOSS).kc());
	}

	@Test public void hopAfterLootDoesNotPairTheNextWorldCount()
	{
		Sim s = fight();
		award(s);
		s.service.worldChanged();
		s.pass(1200);
		s.chat(COUNT + "394.");
		assertEquals(2, s.live().getKills());
	}

	@Test public void dropsAreAnnouncedOnceAndOnlyAfterTheyAreConfirmed()
	{
		Sim s = fight();
		floor(s);
		s.pass(600);
		assertTrue(s.said.isEmpty());
		s.chat(COUNT + "393.");
		s.service.reportLoot(HUEY_HEAD, null, FLOOR, s.now, true);
		s.pass(15000);
		assertEquals(1, s.said.size());
		assertTrue(s.said.get(0).contains("393 KC"));
	}

	@Test public void unmatchedGroundIsAnnouncedOnceAfterTheWait()
	{
		Sim s = fight();
		floor(s);
		s.pass(600);
		assertTrue(s.said.isEmpty());
		s.pass(15000);
		assertEquals(1, s.said.size());
		assertEquals(FLOOR, s.live().getItems());
	}

	@Test public void anotherConfirmedKillStartsANewRewardPair()
	{
		Sim s = fight();
		s.chat(COUNT + "393.");
		floor(s);
		s.pass(600);
		s.chat(COUNT + "394.");
		award(s);
		s.pass(600);
		assertEquals(2, s.live().getKills());
		assertEquals(7814, s.live().getValue());
		assertEquals(Integer.valueOf(2), s.live().getRewardsSeen());
	}

	@Test public void phaseGapKeepsMagicAndFoodButExpiresWithoutFurtherContact()
	{
		Sim s = fight();
		s.pass(24000);
		s.item(385, -1);
		for (int i = 0; i < 3; i++) s.gain("Magic", 20);
		assertEquals(BOSS, s.live().getEncounter());
		assertEquals(60, s.live().totalXp());
		assertEquals(900, s.live().getCost());
		s.pass(48000);
		assertTrue(s.service.tracker().paused());
	}

	@Test public void anOlderFloorObservationCannotRewindTheSessionClock()
	{
		Sim s = fight();
		floor(s);
		s.now += 300;
		s.chat(COUNT + "393.");
		s.service.tick(s.now);
		assertEquals(s.now, s.live().getEnd());
		assertEquals(300, s.live().getActiveMs());
	}

	@Test public void delayedServerAfterIncorrectGroundUsesTheOriginalUniqueKc()
	{
		Sim s = fight();
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, PERSONAL, s.now, false);
		s.pass(600);
		s.chat(COUNT + "393.");
		switchBoss(s);
		s.service.reportLoot(HUEY_HEAD, null, FLOOR, s.now, true);
		assertEquals(1, s.data().boss(BOSS).getDrops().size());
		assertEquals(393, s.data().getSessions().get(0).getDrops().get(0).getKc());
		assertEquals(3, s.data().boss(BOSS).observed(ItemID.HUEY_HIDE, false));
		assertEquals(814, s.data().getLifetime().getValue());
	}
}
