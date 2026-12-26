package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;
import static org.junit.Assert.*;

public class RewardOverlapTest
{
	private static final String HUEY = "Hueycoatl";
	private static final int WAND = 30070;
	private static final Map<Integer, Long> COMMON = Map.of(532, 1L, 30068, 37L);
	private static final Map<Integer, Long> UNIQUE = Map.of(WAND, 1L);
	private static final Map<Integer, Long> FULL = Map.of(532, 1L, 30068, 37L, WAND, 1L);

	private Sim start()
	{
		return new Sim().login(new Character(), Map.of(), Map.of());
	}

	private void replay(Sim s, String order)
	{
		for (char part : order.toCharArray())
		{
			s.pass(600);
			if (part == 'k') s.chat("Your Hueycoatl kill count is: 414.");
			else if (part == 'x') s.service.npcTarget(NpcID.SLAYER_KRAKEN_BOSS, "Kraken", s.now);
			else s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, part == 'm' ? COMMON : part == 'u' ? UNIQUE : FULL,
				s.now, part != 'g');
		}
		s.pass(15_000);
	}

	@Test public void splitAndFullReportsNeverDuplicateTheWandOrItsAlert()
	{
		for (String order : new String[]{"mumk", "umuk", "mak", "uak", "amk", "auk", "muak", "mugumk",
			"gkamu", "kugma", "kgugma", "gumak", "mamuk", "gumauk"})
		{
			Sim s = start();
			replay(s, order);
			Character data = s.roundTrip();
			Session live = data.getOpen();
			assertEquals(order, FULL, live.getItems());
			assertEquals(order, 390, live.getValue());
			assertEquals(order, 1, live.getKills());
			assertEquals(order, 1, live.getDrops().size());
			assertEquals(order, 414, live.getDrops().get(0).getKc());
			assertEquals(order, 390, data.boss(HUEY).getLootValue());
			assertEquals(order, 1, data.boss(HUEY).observed(WAND, false));
			assertEquals(order, 1, s.said.size());
		}
	}

	@Test public void repeatedGroundReportsStayProvisionalUntilTheServerCorrectsThePile()
	{
		Sim s = start();
		for (int i = 0; i < 2; i++)
		{
			s.service.reportLoot(NpcID.HUEY_HEAD_DEFEATED, HUEY, FULL, s.now, false);
			s.pass(600);
		}
		assertTrue(s.said.isEmpty());
		s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, Map.of(995, 80L), s.now, true);
		s.pass(15000);
		assertEquals(Map.of(WAND, 1L, 995, 80L), s.live().getItems());
		assertEquals(1, s.live().getDrops().size());
		assertEquals(1, s.said.size());
	}

	@Test public void overlappingReportsAfterSwitchCorrectTheOriginalTripOnly()
	{
		Sim s = start();
		replay(s, "mkxau");
		Character data = s.roundTrip();
		assertEquals("Kraken", data.getOpen().getEncounter());
		assertEquals(0, data.getOpen().getValue());
		assertEquals(1, data.getSessions().size());
		Session old = data.getSessions().get(0);
		assertEquals(FULL, old.getItems());
		assertEquals(390, data.getLifetime().getValue());
		assertEquals(390, data.getActivities().get(old.getKey()).getValue());
		assertEquals(1, old.getDrops().size());
		assertEquals(1, s.said.size());
	}

	@Test public void mergingIsLimitedToOneKillAndPreservesDistinctMultiTargetKills()
	{
		Set<String> groups = Set.of("Demonic Gorillas", "Tormented Demons", "Lizardman Shamans");
		int singles = 0, multiple = 0;
		for (Object[] row : RegistrationTest.entries())
		{
			String label = (String) row[0];
			if (!"boss".equals(row[2]) || label.equals("Barrows") || label.endsWith(" Moon")) continue;
			int id = (int) row[3];
			String name = (String) row[4];
			Sim s = start();
			s.service.npcTarget(id, name, s.now);
			s.service.reportLoot(id, name, Map.of(995, 12L), s.now, true);
			if (groups.contains(label))
			{
				multiple++;
				s.service.reportLoot(id, name, Map.of(995, 12L), s.now, true);
				assertEquals(label, 24, s.live().getValue());
			}
			else
			{
				singles++;
				s.service.reportLoot(id, name, Map.of(995, 12L, 385, 1L), s.now, true);
				assertEquals(label, 912, s.live().getValue());
				s.pass(20000);
				s.service.reportLoot(id, name, Map.of(995, 12L), s.now, true);
				assertEquals(label, 924, s.live().getValue());
			}
			assertEquals(label, 2, s.live().getKills());
		}
		assertEquals(55, singles);
		assertEquals(3, multiple);
	}

	@Test public void onlyAMatchingUniqueCanCorroborateMissingCommonLoot()
	{
		for (String order : new String[]{"guuk", "ukg", "ugkx", "kgug"})
		{
			Sim s = start();
			replay(s, order);
			Character saved = s.roundTrip();
			Session record = order.contains("x") ? saved.getSessions().get(0) : saved.getOpen();
			assertTrue(order, record.isEstimatedLoot());
			assertEquals(order, FULL, record.getItems());
			assertEquals(order, 390L, saved.boss(HUEY).getLootValue());
			assertEquals(order, 1, s.said.size());
			assertEquals(order, 1, record.getDrops().size());
			if (order.contains("x")) assertEquals(390L, saved.getLifetime().getValue());
		}
	}

	@Test public void noInferredCommonsFromAnUnmatchedOrConflictingPileOrAfterAPersonalReward()
	{
		for (int i = 0; i < 3; i++)
		{
			Sim s = start();
			if (i != 0) s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, FULL, s.now, false);
			if (i != 2) s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, COMMON, s.now, false);
			s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, UNIQUE, s.now, true);
			s.pass(10800);
			if (i == 2) s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, Map.of(995, 44L), s.now, true);
			s.pass(2000);
			assertFalse(s.live().isEstimatedLoot());
			assertEquals(i == 2 ? Map.of(995, 44L, WAND, 1L) : UNIQUE, s.live().getItems());
		}
	}

	@Test public void updatedStackHasOneDropAndOneAnnouncement()
	{
		Sim s = start();
		for (long amount : new long[]{1, 3, 1, 3})
		{
			s.service.reportLoot(NpcID.HUEY_HEAD, HUEY, Map.of(30085, amount), s.now, true);
			s.pass(600);
		}
		assertEquals(1, s.said.size());
		assertEquals(1, s.live().getDrops().size());
		assertEquals(3, s.live().getDrops().get(0).getQuantity());
		assertEquals(3, s.roundTrip().boss(HUEY).observed(30085, false));
		assertEquals(30, s.live().getValue());
	}
}
