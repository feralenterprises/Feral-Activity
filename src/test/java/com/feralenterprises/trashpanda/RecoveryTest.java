package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import java.util.EnumSet;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class RecoveryTest
{
	private static Sim start()
	{
		return new Sim().login(new Character(), Map.of("Strength", 1000, "Hitpoints", 1000),
			Map.of(385, 3L, 12899, 1L, 560, 101L, 562, 100L, 12934, 100L));
	}

	@Test public void missingAreaAndSparseTargetsStillRequireLocalConfirmation()
	{
		for (boolean area : new boolean[]{false, true})
		for (boolean head : new boolean[]{false, true})
		{
			Sim s = start();
			long start = s.now;
			s.service.seedSignals(i -> area && i == VarbitID.HUEY_IN_AREA ? 1 : 0);
			for (int i = 0; i < 12; i++)
			{
				s.service.damage(HUEY_BODY_PART, 17, false, s.now);
				s.gain("Strength", 120);
				s.pass(36000);
				s.gain("Strength", 100);
				s.pass(36000);
				if (i > 0) assertEquals("Unconfirmed XP", i * 293, s.live().totalXp());
				if (head) s.service.npcTarget(HUEY_HEAD_ENRAGED, null, false, s.now);
				s.gain("Hitpoints", 73);
				s.pass(9000);
				s.chat("Your The Hueycoatl kill count is: " + (382 + i) + ".");
				s.pass(39000);
			}
			Character saved = s.roundTrip();
			assertTrue(saved.getSessions().isEmpty());
			assertEquals(start, saved.getOpen().getStart());
			assertEquals(3516, saved.getOpen().totalXp());
			assertEquals(12, saved.getOpen().getKills());
		}
	}

	@Test public void leavingAndReenteringStartsAnotherVisit()
	{
		Sim s = start();
		s.service.progress(VarbitID.HUEY_IN_AREA, 1, s.now);
		s.chat("Your Hueycoatl kill count is: 41.");
		s.service.progress(VarbitID.HUEY_IN_AREA, 0, s.now);
		s.pass(18000);
		s.service.progress(VarbitID.HUEY_IN_AREA, 1, s.now);
		s.service.npcTarget(HUEY_HEAD, null, s.now);
		s.chat("Your Hueycoatl kill count is: 42.");
		assertEquals(1, s.live().getKills());
		assertEquals(1, s.data().getSessions().get(0).getKills());
	}

	@Test public void anonymousXpCannotChangeAccountsOrCrossIntoAnotherBoss()
	{
		Sim s = start();
		s.chat("Your Hueycoatl kill count is: 11.");
		s.pass(40000);
		s.gain("Strength", 80);
		s.pass(35000);
		s.gain("Strength", 10);
		s.service.damage(HUEY_BODY_PART, 90, false, s.now);
		assertEquals(0, s.live().totalXp());
		s.service.npcTarget(SLAYER_KRAKEN_BOSS, "Kraken", s.now);
		assertEquals("Kraken", s.live().getEncounter());
		assertEquals(0, s.live().totalXp());
		s.login(new Character(), Map.of("Strength", 10), Map.of());
		s.chat("Your Hueycoatl kill count is: 1.");
		s.gain("Strength", 8);
		assertEquals(8, s.live().totalXp());
	}

	@Test public void staleTotalsDoNotLowerTheBaseline()
	{
		for (Object[] row : RegistrationTest.entries())
		{
			if (!"skill".equals(row[2])) continue;
			String skill = (String) row[1];
			Sim s = new Sim().login(new Character(), Map.of(skill, 1000), Map.of());
			s.service.xp(skill, 900, s.now);
			s.service.baseline(skill, 900, s.now);
			s.service.xp(skill, 1000, s.now);
			assertNull(skill, s.live());
			s.service.xp(skill, 1007, s.now);
			assertEquals(skill, 7, s.live().totalXp());
		}
	}

	@Test public void pendingChargeCannotHideASharkOrASingleRune()
	{
		int bosses = 0;
		for (Object[] row : RegistrationTest.entries())
		{
			if (!"boss".equals(row[2])) continue;
			bosses++;
			for (boolean hop : new boolean[]{false, true})
			{
				Sim s = start();
				s.service.useOn(560, 12899, s.now);
				if (hop)
				{
					s.service.worldChanged();
					s.service.inventory(Map.copyOf(s.inv), s.now);
				}
				s.service.npcTarget((int) row[3], (String) row[4], s.now);
				s.pass(4200);
				s.service.inventory(Map.of(385, 2L, 12899, 1L, 560, 100L, 562, 100L, 12934, 100L), s.now);
				assertEquals((String) row[0], 910, s.live().getCost());
			}
		}
		assertEquals(62, bosses);
	}

	@Test public void reloadConsumesOnlyTheMatchingBundle()
	{
		Sim s = start();
		s.service.npcTarget(2042, "Zulrah", s.now);
		s.service.useOn(12899, 560, s.now);
		s.pass(4200);
		s.service.inventory(Map.of(385, 2L, 12899, 1L), s.now);
		assertEquals(Map.of(560, 1L, 385, 1L), s.live().getUsed());
		assertEquals(910, s.live().getCost());
	}

	@Test public void cancellationClearsTheUseOnIntent()
	{
		Sim s = start();
		s.service.npcTarget(2042, "Zulrah", s.now);
		s.service.useOn(12899, 560, s.now);
		s.service.cancelCharge();
		s.service.inventory(Map.of(385, 3L, 12899, 1L, 560, 100L, 562, 99L, 12934, 99L), s.now);
		assertEquals(30, s.live().getCost());
	}

	@Test public void floorOnlyLootIsMarkedAsEstimatedAfterThePairingWindow()
	{
		Sim s = start();
		s.service.reportLoot(HUEY_HEAD_DEFEATED, null, Map.of(995, 784L), s.now, false);
		s.pass(15000);
		assertTrue(s.roundTrip().getOpen().isEstimatedLoot());
	}

	@Test public void temporaryWorldsCannotBindToTheMainProfile()
	{
		for (WorldType type : new WorldType[]{WorldType.MEMBERS, WorldType.SEASONAL, WorldType.TOURNAMENT_WORLD,
			WorldType.BETA_WORLD, WorldType.DEADMAN, WorldType.NOSAVE_MODE, WorldType.QUEST_SPEEDRUNNING})
		{
			Client client = CallbackReplay.fake(Client.class, (method, args) ->
			{
				if (method.equals("getWorldType")) return EnumSet.of(type);
				if (method.equals("getAccountHash")) return 42L;
				throw new AssertionError(method);
			});
			assertEquals(type.name(), type == WorldType.MEMBERS ? 42L : -1L, TrashPandaPlugin.profile(client));
		}
	}
}
