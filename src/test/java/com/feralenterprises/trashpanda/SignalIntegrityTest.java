package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.tracker.Activity;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.*;
import org.junit.Test;

import static org.junit.Assert.*;

public class SignalIntegrityTest
{
	private static final Map<Integer, Long> COINS = Map.of(995, 45L);

	private static Sim start()
	{
		Sim s = new Sim().login(new Character(), Map.of("Magic", 100, "Attack", 100, "Mining", 100,
			"Agility", 100, "Firemaking", 100, "Woodcutting", 100, "Construction", 100, "Sailing", 100), Map.of());
		s.service.seedSignals(i -> 0);
		return s;
	}

	@Test
	public void nothingInEitherCatalogCanBeSkipped() throws Exception
	{
		Gson gson = new Gson();
		DropTable table = DropTable.load(gson);
		Set<String> themes = new HashSet<>();
		Set<String> bosses = new HashSet<>();
		Set<String> activities = new HashSet<>();
		for (Object[] row : RegistrationTest.entries())
		{
			String name = (String) row[0];
			if (row[2].equals("boss"))
			{
				assertTrue(bosses.add(name));
				name = table.find(name).orElseThrow().getBoss();
			}
			else if (!row[2].equals("skill"))
			{
				assertTrue(activities.add(name));
			}
			themes.add(DropTable.slug(name));
		}
		for (DropTable.Encounter enc : table.getEncounters())
		{
			assertTrue(enc.getEncounter(), bosses.remove(enc.getEncounter()));
		}
		assertTrue(bosses.isEmpty());
		for (Activity a : Activity.values())
		{
			assertTrue(a.label, activities.remove(a.label));
		}
		assertTrue(activities.isEmpty());
		Set<String> bossPlaces = new HashSet<>();
		table.getEncounters().forEach(e -> bossPlaces.add(DropTable.slug(e.getEncounter())));
		try (java.io.BufferedReader reader = new java.io.BufferedReader(new InputStreamReader(
			getClass().getResourceAsStream("places.tsv"), StandardCharsets.UTF_8)))
		{
			for (String line; (line = reader.readLine()) != null; )
			{
				String key = DropTable.slug(line.split("\t")[0]);
				assertTrue(key, themes.contains(key) || bossPlaces.contains(key));
			}
		}
	}

	@Test
	public void firstKillAfterMiningAndFutureLootOnlyKills() throws Exception
	{
		for (DropTable.Encounter enc : DropTable.load(new Gson()).getEncounters())
		{
			String name = enc.getEncounter();
			Sim s = start();
			s.gain("Mining", 1);
			s.chat("Your " + name + " kill count is: 56.");
			assertEquals(name, s.live().getEncounter());
			assertEquals(name, 1, s.live().getKills());
			s.service.npcLoot(name, COINS, s.now);
			s.pass(20_000);
			s.service.npcLoot(name, COINS, s.now);
			assertEquals(name, 2, s.live().getKills());
			s.chat("Your " + name + " kill count is: 57.");
			assertEquals(name, 2, s.live().getKills());
			assertEquals(name, 90, s.live().getValue());
			assertEquals(name, 2, s.data().boss(name).getTrackedKills());
		}
	}

	@Test
	public void contextRemainsStableForAllMappedHelpers() throws Exception
	{
		DropTable table = DropTable.load(new Gson());
		Set<String> seen = new HashSet<>();
		int parts = 0;
		for (int id = 0; id < 30_000; id++)
		{
			String owner = EncounterParts.owner(id);
			if (owner == null)
			{
				continue;
			}
			assertTrue(owner, table.find(owner).isPresent());
			Sim s = start();
			s.service.npcTarget(id, "Helper", s.now);
			s.gain("Magic", 15);
			s.service.npcEngagement(id, "Helper", s.now);
			s.service.npcLoot(id, "Helper", COINS, s.now);
			assertEquals(owner, s.live().getEncounter());
			assertEquals(0, s.live().getKills());
			assertTrue(s.data().getBosses().isEmpty());
			assertEquals(45, s.live().getValue());
			assertEquals(15, s.live().totalXp());
			seen.add(owner);
			parts++;
		}
		assertEquals(77, parts);
		assertEquals(26, seen.size());
	}

	@Test
	public void pairedBossPhasesDoNotGiveTwoKills()
	{
		for (String[] pair : new String[][]{{"Dawn", "Dusk"}, {"Branda the Fire Queen", "Eldric the Ice King"}})
		{
			Sim s = start();
			s.service.npcLoot(pair[0], COINS, s.now);
			s.service.npcLoot(pair[1], Map.of(385, 1L), s.now);
			assertEquals(1, s.live().getKills());
			assertEquals(945, s.live().getValue());
		}
	}

	@Test
	public void ordinaryLootAndLunarChestsCannotLeakIntoThePreviousBoss()
	{
		Sim s = start();
		s.service.npcLoot("Kraken", COINS, s.now);
		s.service.npcLoot("Cow", COINS, s.now);
		// One stray kill does not end the trip, and none of its loot reaches it.
		assertEquals("Kraken", s.live().getLabel());
		assertEquals(1, s.live().getKills());
		assertEquals(45, s.live().getValue());
		s.service.npcLoot("Kraken", COINS, s.now + 6000);
		assertEquals(90, s.live().getValue());
		assertEquals("Cow", s.data().getSessions().get(0).getLabel());
		assertEquals(1, s.data().getSessions().get(0).getKills());
		assertEquals(45, s.data().getSessions().get(0).getValue());
		s.service.chestLoot("Lunar Chest", COINS, s.now + 6500);
		assertEquals("Lunar Chest", s.live().getLabel());
		assertEquals(0, s.live().getKills());
		assertEquals(90, s.data().boss("Kraken").getLootValue());
	}

	@Test
	public void chestOnlyReportsAndMirrorsInBothOrders()
	{
		for (String name : Set.of("Maggot King", "Doom of Mokhaiotl", "Barrows", "Obor", "Bryophyta"))
		{
			for (boolean chestFirst : new boolean[]{true, false})
			{
				Sim s = start();
				if (chestFirst)
				{
					s.service.chestLoot(name, COINS, s.now);
					assertEquals(name, s.live().getEncounter());
				}
				s.service.npcLoot(name, COINS, s.now);
				if (!chestFirst)
				{
					s.service.chestLoot(name, COINS, s.now);
				}
				assertEquals(name, 1, s.live().getKills());
				assertEquals(name, 45, s.live().getValue());
			}
		}
	}

	@Test
	public void aCompletionCanStartAndSaveAShortSession()
	{
		for (String[] pair : new String[][]{
			{"Wintertodt", "Your subdued Wintertodt count is: <col=abc123>1,234</col>."},
			{"Tempoross", "Your Tempoross kill count is: 22."},
			{"Guardians of the Rift", "Total elemental energy: 40 Total catalytic energy: 25"},
			{"Hallowed Sepulchre", "You have completed Floor 3 of the Hallowed Sepulchre! Total completions: 2"},
			{"Mahogany Homes", "You have completed 42 contracts with a total of 87 points."},
			{"Herbiboar", "You harvest herbs from the herbiboar, whereupon it escapes."}})
		{
			Sim s = start();
			s.chat(pair[1]);
			s.chat(pair[1]);
			assertEquals(pair[0], s.live().getLabel());
			assertEquals(Map.of(pair[0], 1), s.live().getCounts());
			assertEquals(0, s.live().getKills());
			s.service.tick(s.now + 1_900_000);
			assertEquals(pair[0], s.data().getSessions().get(0).getLabel());
		}
	}

	@Test
	public void passiveWidgetsOverlapsAndIncompatibleSkills()
	{
		Sim s = start();
		for (int id : new int[]{InterfaceID.TEMPOROSS_LOBBY_HUD, InterfaceID.PEST_LANDER_OVERLAY,
			InterfaceID.CASTLEWARS_WAITINGROOM, InterfaceID.PORT_TASK_BOARD, InterfaceID.MOTHERLODE_HUD})
		{
			s.service.activityScreen(id, true, s.now);
		}
		assertNull(s.live());
		s.gain("Woodcutting", 10);
		assertEquals("Woodcutting", s.live().getLabel());
		s.gain("Mining", 20);
		assertEquals("Motherlode Mine", s.live().getLabel());
		s.service.activityScreen(InterfaceID.MOTHERLODE_HUD, false, s.now);
		s.service.activityScreen(InterfaceID.GOTR_HUD, true, s.now);
		s.service.activityScreen(InterfaceID.GOTR_OVERLAY, true, s.now);
		s.service.activityScreen(InterfaceID.GOTR_HUD, false, s.now);
		s.gain("Mining", 20);
		assertEquals("Guardians of the Rift", s.live().getLabel());
		s.service.worldChanged();
		for (int i = 0; i < 3; i++) s.gain("Mining", 10);
		assertEquals("Mining", s.live().getLabel());
	}

	@Test
	public void minigameWinsOverMonstersAndUnrelatedCounters()
	{
		Sim s = start();
		s.service.activityScreen(InterfaceID.NZONE_GAME, true, s.now);
		s.service.npcTarget(1, "King Black Dragon", s.now);
		s.gain("Attack", 21);
		s.service.npcLoot(1, "King Black Dragon", COINS, s.now);
		assertEquals("Nightmare Zone", s.live().getLabel());
		assertTrue(s.data().getBosses().isEmpty());
		s.service.activityScreen(InterfaceID.NZONE_GAME, false, s.now);
		s.service.npcTarget(1, "King Black Dragon", s.now);
		s.chat("Your random thing count is: 12.");
		s.chat("Your Vorkath kill count is: 999999999999.");
		assertEquals("King Black Dragon", s.live().getLabel());
		assertTrue(s.live().getCounts().isEmpty());
	}

	@Test
	public void noTaskOrStaleBaselineLeaksBetweenCharacters()
	{
		Sim s = start();
		s.chat("Your new task is to kill 120 Abyssal demons.");
		s.service.slayer(120);
		s.service.npcTarget(1, "Vorkath", s.now);
		s.service.unbind();
		s.login(new Character(), Map.of("Attack", 12), Map.of());
		s.gain("Attack", 15);
		assertNull(s.live().getSlayerTask());
		assertEquals(-1, s.live().getSlayerLeft());
		assertEquals(Presentation.COMBAT, Presentation.of(s.live()));
	}

	@Test
	public void agilityNeedsPositiveXpAtTheFinishAndCountsTheLapOnlyOnce()
	{
		Sim s = start();
		WorldPoint finish = new WorldPoint(2704, 3464, 0);
		s.service.xp("Agility", 100, s.now, finish);
		assertNull(s.live());
		s.service.xp("Agility", 102, s.now, new WorldPoint(2704, 3464, 1));
		assertEquals(0, s.live().getLaps());
		s.service.xp("Agility", 110, s.now, finish);
		s.chat("Your Seers' Village Rooftop lap count is: 10.");
		s.pass(5000);
		s.chat("Your Seers' Village Rooftop lap count is: 10.");
		assertEquals(1, s.live().getLaps());
		for (int id : new int[]{VarbitID.VARLAMORE_WYRM_AGILITY_BASIC_PROGRESS,
			VarbitID.VARLAMORE_WYRM_AGILITY_ADVANCED_PROGRESS})
		{
			s.pass(45_000);
			s.service.progress(id, 5, s.now);
			s.service.progress(id, 6, s.now);
		}
		assertEquals(3, s.live().getLaps());
	}

	@Test
	public void theFirstObservedCounterAndStoredCargoAreNotNewWork()
	{
		Sim s = start();
		s.service.seedSignals(id -> 3);
		s.service.progress(VarbitID.PORT_TASK_SLOT_3_CARGO_TAKEN, 3, s.now);
		s.service.progress(VarbitID.BOUNTY_TASK_ITEM_COUNTER_2, 2, s.now);
		s.service.progress(VarbitID.ENT_TOTEMS_SITE_8_POINTS, 0, s.now);
		assertNull(s.live());
		s.service.progress(VarbitID.PORT_TASK_SLOT_3_CARGO_TAKEN, 4, s.now);
		assertEquals("Sailing · Courier", s.live().getLabel());
		s.service.worldChanged();
		s.service.progress(VarbitID.PORT_TASK_SLOT_3_CARGO_TAKEN, 8, s.now);
		for (int i = 0; i < 3; i++) s.gain("Sailing", 5);
		assertEquals("Sailing", s.live().getLabel());
	}
}
