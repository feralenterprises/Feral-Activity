package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class HueycoatlTest
{
	private static final String NAME = "Hueycoatl";
	private static final Map<Integer, Long> FLOOR = Map.of(995, 784L);
	private static final Map<Integer, Long> AWARD = Map.of(995, 7_000L, ItemID.HUEY_HIDE, 3L);

	private static Sim login()
	{
		Sim s = new Sim().login(new Character(), Map.of("Strength", 100, "Hitpoints", 100, "Mining", 100),
			Map.of(385, 14L, 1351, 1L));
		s.service.seedSignals(id -> id == VarbitID.HUEY_IN_AREA ? 1 : 0);
		return s;
	}

	private static void confirm(Sim s, int kc)
	{
		s.chat("Your The Hueycoatl kill count is: <col=ff0000>" + kc + "</col>.");
	}

	private static void floor(Sim s)
	{
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, FLOOR, s.now, false);
	}

	private static void award(Sim s)
	{
		s.service.reportLoot(HUEY_HEAD, "The Hueycoatl", AWARD, s.now, true);
	}

	@Test
	public void twelveKillsInOneVisitSurviveAllPhasesPausesAndSave()
	{
		Sim s = login();
		long start = s.now;
		for (int i = 0; i < 12; i++)
		{
			s.service.npcEngagement(HUEY_BODY_PART, null, s.now);
			s.gain("Strength", 100);
			s.item(385, -1);
			s.pass(24_000);
			assertFalse(s.service.tracker().paused());
			s.gain("Strength", 200);
			s.gain("Hitpoints", 100);
			s.gain("Strength", 100);
			s.service.npcTarget(HUEY_TAIL, "Hueycoatl tail", false, s.now);
			s.pass(23_000);
			s.service.npcEngagement(HUEY_HEAD_INVULNERABLE, "The Hueycoatl", s.now);
			s.pass(22_000);
			s.service.npcTarget(HUEY_HEAD_ENRAGED, null, false, s.now);
			s.gain("Strength", 119);
			s.gain("Hitpoints", 73);
			assertEquals(i, s.live().getKills());
			s.pass(12_000);
			String duration = "Team size: 5 players. Fight Duration: 1:21.20. Personal best: 1:10";
			s.chat(duration);
			s.chat(duration);
			if (i % 2 == 0)
			{
				confirm(s, 382 + i);
				s.pass(4_800);
				floor(s);
				award(s);
			}
			else
			{
				award(s);
				s.pass(4_800);
				floor(s);
				confirm(s, 382 + i);
			}
			confirm(s, 382 + i);
			s.pass(20_000);
			assertTrue(s.service.tracker().paused());
			assertEquals(NAME, s.live().getEncounter());
			assertEquals(i + 1, s.live().getKills());
			assertTrue(s.data().getSessions().isEmpty());
		}
		assertEquals(1_269_600L, s.now - start);
		Session live = s.roundTrip().getOpen();
		assertEquals(12, live.getKills());
		assertEquals(12, live.getKillTimes().size());
		assertTrue(live.getKillTimes().stream().allMatch(n -> n == 81));
		assertEquals(Integer.valueOf(12), live.getRewardsSeen());
		assertEquals(12 * 692, live.totalXp());
		assertEquals(12 * 900, live.getCost());
		assertEquals(12 * 7030, live.getValue());
		assertEquals(36L, (long) live.getItems().get(ItemID.HUEY_HIDE));
		assertTrue(live.elapsed() >= 12 * 81_000);
		Boss b = s.data().boss(NAME);
		assertEquals(393, b.kc());
		assertEquals(12, b.getTrackedKills());
		assertEquals(36, b.observed(ItemID.HUEY_HIDE, false));
		assertEquals(12, b.getDrops().size());
		assertEquals(393, b.getDrops().get(11).getKc());
		s.service.tick(s.now + 1_900_000);
		Character saved = s.roundTrip();
		assertEquals(1, saved.getSessions().size());
		assertEquals(12, saved.getLifetime().getKills());
		assertEquals(live.getValue(), saved.getSessions().get(0).getValue());
	}

	@Test
	public void serverCorrectsGroundOnceAndKeepsARareDropItLeftOut()
	{
		Sim s = login();
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, AWARD, s.now, false);
		s.pass(600);
		assertEquals(1, s.live().getDrops().size());
		s.pass(4_000);
		confirm(s, 393);
		s.service.reportLoot(HUEY_HEAD, null, FLOOR, s.now, true);
		floor(s);
		s.pass(600);
		assertEquals(Map.of(995, 784L, 30085, 3L), s.live().getItems());
		assertEquals(1, s.live().getDrops().size());
		assertEquals(1, s.data().boss(NAME).getDrops().size());
		assertEquals(814, s.live().getValue());
		assertEquals(814, s.data().boss(NAME).getLootValue());
		assertEquals(1, s.live().getKills());
		assertEquals(393, s.data().boss(NAME).kc());
	}

	@Test
	public void groundFirstThenDelayedServerAddsOnlyRealNotables()
	{
		Sim s = login();
		floor(s);
		s.pass(4_200);
		award(s);
		award(s);
		s.pass(3_000);
		confirm(s, 393);
		assertEquals(AWARD, s.live().getItems());
		assertEquals(1, s.live().getDrops().size());
		assertEquals(393, s.data().boss(NAME).getDrops().get(0).getKc());
		assertEquals(7030, s.data().boss(NAME).getLootValue());
		assertEquals(1, s.live().getKills());
	}

	@Test
	public void emptyLootAndRepeatedChatDoNotInventRevenue()
	{
		Sim s = login();
		confirm(s, 393);
		confirm(s, 393);
		s.service.reportLoot(HUEY_HEAD, NAME, Map.of(), s.now, true);
		s.pass(600);
		assertEquals(1, s.live().getKills());
		assertEquals(Integer.valueOf(0), s.live().getRewardsSeen());
		assertTrue(s.live().getItems().isEmpty());
		assertTrue(s.live().getKillTimes().isEmpty());
		s.pass(4_200);
		floor(s);
		s.pass(600);
		assertEquals(Integer.valueOf(1), s.live().getRewardsSeen());
		assertEquals(784, s.live().getValue());
		s.pass(70_000);
		award(s);
		assertEquals(394, s.data().boss(NAME).kc());
		confirm(s, 394);
		assertEquals(394, s.data().boss(NAME).kc());
		assertEquals(2, s.live().getKills());
	}

	@Test
	public void sceneryPetsAndBrokenTargetsCannotKeepAVisitAlive()
	{
		Sim s = login();
		for (int id : new int[]{HUEY_HEAD_RESPAWN_PLACEHOLDER, HUEY_TAIL_PROJECTILE,
			HUEY_P2_PILLAR_HEADBAR_INVIS, HUEY_PET, POH_HUEY_PET})
		{
			s.service.npcTarget(id, NAME, true, s.now);
			s.service.npcEngagement(id, NAME, s.now);
			s.service.reportLoot(id, NAME, FLOOR, s.now, true);
		}
		s.service.npcTarget(HUEY_HEAD_DEFEATED, NAME, s.now);
		assertNull(s.live());
		s.service.npcTarget(HUEY_BODY_PART, null, false, s.now);
		s.service.reportLoot(HUEY_TAIL, NAME, FLOOR, s.now, true);
		s.service.npcLoot("Hueycoatl tail", FLOOR, s.now);
		for (int i = 0; i < 90; i++)
		{
			s.service.npcEngagement(HUEY_TAIL_BROKEN, NAME, s.now);
			s.pass(600);
		}
		assertTrue(s.service.tracker().paused());
		assertEquals(0, s.live().getKills());
		assertEquals(784, s.live().getValue());
	}

	@Test
	public void evidenceEndsOnExitAndOtherActivitiesStillTakeOver()
	{
		Sim s = login();
		s.service.npcTarget(HUEY_HEAD, NAME, false, s.now);
		s.service.progress(VarbitID.HUEY_IN_AREA, 0, s.now);
		s.pass(16_000);
		assertTrue(s.service.tracker().paused());
		for (int i = 0; i < 3; i++) s.gain("Strength", 10);
		assertNull(s.live().getEncounter());
		s.service.progress(VarbitID.HUEY_IN_AREA, 1, s.now);
		s.service.npcTarget(HUEY_HEAD, NAME, false, s.now);
		s.service.npcTarget(SLAYER_KRAKEN_BOSS_WHIRLPOOL, "Whirlpool", false, s.now);
		assertEquals("Kraken", s.live().getEncounter());
		for (int i = 0; i < 3; i++) s.gain("Mining", 10);
		assertEquals("Mining", s.live().getLabel());
	}

	@Test
	public void equipmentAndDiscardedLootAreSeparateFromFood()
	{
		for (String option : new String[]{"Wield", "Wear", "Equip", "Drop", "Destroy"})
		{
			Sim s = login();
			s.service.npcTarget(HUEY_TAIL, null, s.now);
			s.service.inventoryOption(0, new Item(1351, 1), option, s.now);
			s.item(1351, -1);
			s.item(385, -1);
			assertEquals(option, Map.of(385, 1L), s.live().getUsed());
			assertEquals(option, 900, s.live().getCost());
		}
	}

	@Test
	public void characterAndWorldChangesClearUnpairedSources()
	{
		Sim s = login();
		floor(s);
		s.login(new Character(), Map.of(), Map.of());
		s.pass(600);
		assertNull(s.live());
		award(s);
		s.service.worldChanged();
		s.pass(60_000);
		floor(s);
		s.pass(600);
		assertEquals(2, s.live().getKills());
		assertEquals(7814, s.live().getValue());
	}
}
