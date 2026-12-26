package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import com.google.gson.Gson;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.*;

/** One regression test for each defect fixed in 1.1.8. */
public class AuditFixesTest
{
	private static final Map<Integer, Long> COINS = Map.of(995, 300L);
	private static final int SHARK = 385, HERB = 207, LEGS = 1079, NATURE = 561;

	private static Sim start(Item... inventory)
	{
		Sim s = new Sim();
		Map<String, Integer> skills = new HashMap<>();
		for (String k : new String[]{"Attack", "Hitpoints", "Magic", "Slayer", "Strength", "Mining", "Prayer"}) skills.put(k, 1_000_000);
		s.login(new Character(), skills, Map.of());
		if (inventory.length > 0) s.service.inventory(inventory, s.now);
		return s;
	}

	private static void hit(Sim s, int id, String name)
	{
		s.service.npcTarget(id, name, s.now);
		s.gain("Attack", 40);
		s.gain("Hitpoints", 13);
	}

	private static Item[] bag(int... pairs)
	{
		Item[] items = new Item[pairs.length / 2];
		for (int i = 0; i < items.length; i++) items[i] = new Item(pairs[2 * i], pairs[2 * i + 1]);
		return items;
	}

	private static DropTable table() throws Exception
	{
		return DropTable.load(new Gson());
	}

	// ---- odds ---------------------------------------------------------------------------------------------------

	@Test public void sireCountsOnlyTheUnsiredPerKill() throws Exception
	{
		DropTable.Encounter e = table().find("Abyssal Sire").orElseThrow();
		Boss b = new Boss();
		b.setTrackedKills(100);
		b.setGameKc(100);
		b.setKillsAtGameKc(100);
		BossOdds o = BossOdds.of(e, b);
		assertEquals(0.01, o.getNextKill(), 1e-9);
		assertEquals(100, o.getKillsPerUnique(), 1e-6);
		assertEquals(1, o.getExpected(), 1e-9);
		assertEquals(1 - Math.pow(0.99, 100), o.getByKc(), 1e-9);
		assertEquals("Wiki: dagger 1/492 per kill", 492.3, 1 / e.drop(13265).orElseThrow().perKill(), 0.1);
		assertEquals("Wiki: orphan 1/2,560 per kill", 2560, 1 / e.drop(13262).orElseThrow().perKill(), 0.1);
		assertTrue("whole table needs the rarer offerings", o.getCompletion() < 0.02);
	}

	@Test public void anUnsiredAndItsDaggerAreOnePieceOfLuck() throws Exception
	{
		DropTable.Encounter e = table().find("Abyssal Sire").orElseThrow();
		Boss b = new Boss();
		b.setLogRead(1);
		b.setLogKc(100);
		b.setLogged(new HashMap<>(Map.of(13273, 1, 13265, 1)));
		assertEquals(1, BossOdds.of(e, b).getReceived());
	}

	@Test public void rowsStayInsideAPlausiblePerKillRange() throws Exception
	{
		for (DropTable.Encounter e : table().getEncounters())
		{
			assertTrue(e.getEncounter(), DropOdds.perKillAny(e.direct()) < 0.13);
			for (DropTable.Drop d : e.getDrops())
				if (d.chained()) assertTrue(e.getDrops().stream().anyMatch(x -> x.getName().equals(d.getPer())
					&& d.perKill() < x.perKill()));
		}
	}

	@Test public void missingPetsAreListedAndDelveOddsAreNotGuessed() throws Exception
	{
		DropTable t = table();
		assertEquals(2500, t.find("Phantom Muspah").orElseThrow().drop(27590).orElseThrow().getDen(), 0);
		assertEquals(3000, t.find("Alchemical Hydra").orElseThrow().drop(22746).orElseThrow().getDen(), 0);
		assertEquals(2500, t.find("Duke Sucellus").orElseThrow().drop(28250).orElseThrow().getDen(), 0);
		DropTable.Encounter doom = t.find("Doom of Mokhaiotl").orElseThrow();
		assertTrue(doom.variableOdds());
		assertEquals("how deep you delve", doom.variesWith());
	}

	// ---- supplies -----------------------------------------------------------------------------------------------

	@Test public void alchingLootCostsOnlyTheRunes()
	{
		Item[] before = bag(SHARK, 1, LEGS, 1, NATURE, 5);
		Sim s = start(before);
		hit(s, 415, "Abyssal demon");
		s.pass(1200);
		hit(s, 415, "Abyssal demon");
		s.service.alch(LEGS, s.now);
		s.service.inventory(bag(SHARK, 1, 995, 38400, NATURE, 4), s.now);
		assertEquals(Map.of(NATURE, 1L), s.live().getUsed());
	}

	@Test public void alchingOneOfAStackLeavesARealLossVisible()
	{
		Sim s = start(bag(SHARK, 3));
		hit(s, 415, "Abyssal demon");
		s.service.alch(SHARK, s.now);
		s.service.inventory(bag(SHARK, 1), s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void fillingASackMovesHerbsButFoodStillCounts()
	{
		Item sack = new Item(ItemID.SLAYER_HERB_SACK, 1);
		Sim s = start(new Item(HERB, 1), new Item(HERB, 1), new Item(SHARK, 1), sack);
		hit(s, 415, "Abyssal demon");
		s.service.inventoryOption(2, new Item(SHARK, 1), "Eat", s.now);
		s.service.inventoryOption(3, sack, "Fill", s.now);
		s.service.inventory(new Item[]{null, null, null, sack}, s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		s.service.inventory(new Item[]{new Item(SHARK, 1), null, null, sack}, s.now);
		s.pass(600);
		s.service.inventory(new Item[]{null, null, null, sack}, s.now);
		assertEquals("a fill explains one update only", 1L, s.live().getUsed().get(SHARK).longValue());
	}

	@Test public void usingAnItemOnAPouchInEitherOrderIsNotASupply()
	{
		for (boolean pouchFirst : new boolean[]{true, false})
		{
			Sim s = start(bag(NATURE, 500, ItemID.BH_RUNE_POUCH, 1));
			hit(s, 415, "Abyssal demon");
			if (pouchFirst) s.service.useOn(ItemID.BH_RUNE_POUCH, NATURE, s.now);
			else s.service.useOn(NATURE, ItemID.BH_RUNE_POUCH, s.now);
			s.service.inventory(bag(-1, 0, ItemID.BH_RUNE_POUCH, 1), s.now);
			assertTrue(s.live().getUsed().isEmpty());
			assertEquals(0, s.live().getCost());
		}
	}

	@Test public void runesCastWhileFillingASackStillCount()
	{
		Item sack = new Item(ItemID.SLAYER_HERB_SACK, 1);
		Sim s = start(new Item(HERB, 1), new Item(560, 10), sack);
		hit(s, 415, "Abyssal demon");
		s.service.inventoryOption(2, sack, "Fill", s.now);
		s.service.inventory(new Item[]{null, new Item(560, 8), sack}, s.now);
		assertEquals(Map.of(560, 2L), s.live().getUsed());
	}

	// ---- kills and trips ----------------------------------------------------------------------------------------

	@Test public void serverLootAloneCountsOrdinaryKills()
	{
		Sim s = start();
		for (int i = 0; i < 5; i++)
		{
			hit(s, 415, "Abyssal demon");
			s.pass(6000);
			s.service.reportLoot(415, "Abyssal demon", COINS, s.now, true);
		}
		assertEquals(5, s.live().getKills());
		assertEquals(1500, s.live().getValue());
	}

	@Test public void bothLootReportsCountOnceInEitherOrderAndTheServerWins()
	{
		for (boolean serverFirst : new boolean[]{true, false})
		{
			Sim s = start();
			// Three killed on the same tick, as with a barrage.
			hit(s, 415, "Dust devil");
			for (int i = 0; i < 3; i++) s.service.reportLoot(423, "Dust devil", serverFirst ? COINS : Map.of(995, 1L), s.now, serverFirst);
			for (int i = 0; i < 3; i++) s.service.reportLoot(423, "Dust devil", serverFirst ? Map.of(995, 1L) : COINS, s.now, !serverFirst);
			assertEquals(3, s.live().getKills());
			assertEquals(900, s.live().getValue());
			assertEquals(COINS.get(995) * 3, s.live().getItems().get(995).longValue());
			s.pass(3000);
			s.service.reportLoot(423, "Dust devil", COINS, s.now, false);
			assertEquals("a later ground-only kill still counts", 4, s.live().getKills());
		}
	}

	@Test public void superiorsStayOnTheTask()
	{
		Sim s = start();
		s.service.slayer(150);
		for (int i = 0; i < 10; i++)
		{
			String name = i == 5 ? "Greater abyssal demon" : "Abyssal demon";
			for (int h = 0; h < 6; h++) hit(s, 415, name);
			s.pass(6000);
			s.gain("Slayer", 150);
			s.service.npcLoot(name, COINS, s.now);
			s.pass(1800);
		}
		assertEquals(0, s.data().getSessions().size());
		assertEquals("Abyssal demon", s.live().getLabel());
		assertEquals(10, s.live().getKills());
	}

	@Test public void aSuperiorSharedByTwoMonstersFollowsTheTask()
	{
		Sim s = start();
		s.service.npcLoot("Greater Nechryael", COINS, s.now);
		s.service.npcLoot("Nechryarch", COINS, s.now + 5000);
		assertEquals("Greater Nechryael", s.live().getLabel());
		assertEquals(2, s.live().getKills());
	}

	@Test public void aStrayKillKeepsTheBossTripWhole()
	{
		Sim s = start();
		for (int i = 0; i < 6; i++)
		{
			boolean stray = i == 3;
			String name = stray ? "Hobgoblin" : "General Graardor";
			for (int h = 0; h < 5; h++)
			{
				hit(s, stray ? 3049 : 2215, name);
				s.pass(3000);
			}
			s.service.npcLoot(name, COINS, s.now);
			if (!stray) s.chat("Your General Graardor kill count is: " + (100 + i) + ".");
		}
		assertEquals("General Graardor", s.live().getLabel());
		assertEquals(5, s.live().getKills());
		assertEquals(1500, s.live().getValue());
		assertEquals(1, s.data().getSessions().size());
		assertEquals("Hobgoblin", s.data().getSessions().get(0).getLabel());
		assertEquals(300, s.data().getSessions().get(0).getValue());
	}

	@Test public void leavingTheBossForGoodStillStartsANewSessionWithNothingLost()
	{
		Sim s = start();
		hit(s, 2215, "General Graardor");
		s.service.npcLoot("General Graardor", COINS, s.now);
		for (int i = 0; i < 6; i++)
		{
			s.pass(9000);
			hit(s, 3049, "Hobgoblin");
			s.service.npcLoot("Hobgoblin", COINS, s.now);
		}
		assertEquals("Hobgoblin", s.live().getLabel());
		assertEquals(6, s.live().getKills());
		assertEquals(1800, s.live().getValue());
		assertEquals(1, s.data().getSessions().size());
		assertEquals(1, s.data().getSessions().get(0).getKills());
	}

	@Test public void everyRaidDifficultyCounts()
	{
		for (String[] c : new String[][]{
			{"Your completed Tombs of Amascut: Expert Mode count is: <col=ff0000>1</col>.", "Tombs of Amascut"},
			{"Your completed Tombs of Amascut: Entry Mode count is: <col=ff0000>3</col>.", "Tombs of Amascut"},
			{"Your completed Theatre of Blood: Hard Mode count is: <col=ff0000>73</col>.", "Theatre of Blood"},
			{"Your completed Chambers of Xeric Challenge Mode count is: <col=ff0000>13</col>.", "Chambers of Xeric"},
			{"Your Corrupted Gauntlet completion count is: <col=ff0000>4729</col>.", "The Gauntlet"}})
		{
			Sim s = start();
			s.chat(c[0]);
			assertNotNull(c[0], s.live());
			assertEquals(c[0], Map.of(c[1], 1), s.live().getCounts());
		}
	}

	// ---- a real missed drop: Hueycoatl KC 414, 24 December 2026 --------------------------------------------------

	private static final int WAND = 30070, PAGE = 30068, BIG_BONES = 532;
	private static final int HEAD = net.runelite.api.gameval.NpcID.HUEY_HEAD;
	private static final Map<Integer, Long> MAIN = Map.of(BIG_BONES, 1L, PAGE, 37L);
	private static final Map<Integer, Long> UNIQUE = Map.of(WAND, 1L);
	private static final Map<Integer, Long> PILE = Map.of(BIG_BONES, 1L, PAGE, 37L, WAND, 1L);

	private static void wandOnce(String order, Sim s)
	{
		s.pass(15_000);
		assertEquals(order, PILE, s.live().getItems());
		assertEquals(order, 1, s.live().getKills());
		assertEquals(order, 390, s.live().getValue());
		Boss b = s.data().boss("Hueycoatl");
		assertEquals(order, 390, b.getLootValue());
		assertEquals(order, 1, b.getDrops().size());
		assertEquals(order, 1, s.live().getDrops().size());
		assertEquals(order, 1, b.getTrackedKills());
		assertEquals(order, 1, s.said.stream().filter(x -> x.contains("Dragon hunter wand")).count());
	}

	@Test public void theWandSurvivesEveryOrderOfReports()
	{
		// g: ground pile. m: server reward without the unique. u: the unique on its own. k: kill count. a: all at once.
		for (String order : new String[]{"gmk", "mgk", "kgm", "kmg", "gmuk", "mugk", "umgk", "mguk", "gumk", "ugmk",
			"kmu", "muk", "mku", "gkmu", "mmgk", "gmmuu", "gak", "agk", "a", "g"})
		{
			Sim s = start();
			s.service.npcTarget(HEAD, "The Hueycoatl", s.now);
			s.gain("Attack", 40);
			for (char c : order.toCharArray())
			{
				s.now += 600;
				if (c == 'k') s.chat("Your Hueycoatl kill count is: 414.");
				else s.service.reportLoot(HEAD, "The Hueycoatl", c == 'm' ? MAIN : c == 'u' ? UNIQUE : PILE, s.now, c != 'g');
			}
			wandOnce(order, s);
		}
	}

	@Test public void groundLeftoversThatAreNotRareStillYieldToTheServer()
	{
		Sim s = start();
		s.service.reportLoot(HEAD, "The Hueycoatl", Map.of(PAGE, 80L), s.now, false);
		s.service.reportLoot(HEAD, "The Hueycoatl", MAIN, s.now, true);
		assertEquals(MAIN, s.live().getItems());
	}

	@Test public void theLastDepositBeforeClosingTheBankIsNotASupply()
	{
		int bank = net.runelite.api.gameval.InterfaceID.BANKMAIN;
		Sim s = start(bag(13263, 1, SHARK, 2));
		hit(s, 415, "Abyssal demon");
		s.service.transferScreen(bank, true, s.now);
		s.service.transferScreen(bank, false, s.now);
		s.service.resetInventory();
		s.service.inventory(bag(13263, 1, SHARK, 2), s.now);
		s.now += 600;
		s.service.inventory(bag(-1, 0, SHARK, 2), s.now);
		assertTrue(s.live().getUsed().isEmpty());
		s.now += 1800;
		hit(s, 415, "Abyssal demon");
		s.service.inventory(bag(-1, 0, SHARK, 1), s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	// ---- copies -------------------------------------------------------------------------------------------------

	@Test public void snapshotHoldsEverythingAndIsIndependent() throws Exception
	{
		Gson gson = new Gson();
		DropTable.Encounter huey = table().find("Hueycoatl").orElseThrow();
		Character c = new Character();
		c.setName("Tester");
		c.setBulkLogRead(77);
		c.setOpenPaused(true);
		c.getItemNames().put(1, "One");
		c.getSharedUniques().put(3, new UniqueSnapshot(4, 5));
		Boss b = c.boss("Hueycoatl");
		int n = 2;
		for (java.lang.reflect.Method m : Boss.class.getMethods())
		{
			if (!m.getName().startsWith("set")) continue;
			if (m.getParameterTypes()[0] == int.class) m.invoke(b, n++);
			else if (m.getParameterTypes()[0] == long.class) m.invoke(b, (long) n++);
			else if (m.getParameterTypes()[0] == boolean.class) m.invoke(b, true);
		}
		b.getLogged().put(8, 9);
		b.getLootTrackerUniques().put(8, new UniqueSnapshot(1, 2));
		TeamOdds team = new TeamOdds();
		team.append(huey, new TeamOdds.Kill(100, 50, 400, 3, true, false));
		team.append(huey, new TeamOdds.Kill(200, 50, 400, 3, false, false));
		b.setTeamOdds(team);
		Drop d = new Drop();
		d.setItemId(8);
		b.getDrops().add(d);
		for (int i = 0; i < 30; i++)
		{
			Session s = new Session();
			s.setKey("boss:Hueycoatl");
			s.setLabel("Hueycoatl");
			s.setKind(Kind.BOSS);
			s.setStart(i * 1000L);
			s.setEnd(i * 1000L + 500);
			s.setValue(10);
			c.finish(s, 2000);
		}
		c.setOpen(c.getSessions().get(0).copy());

		Character copy = c.snapshot();
		String frozen = gson.toJson(copy);
		assertEquals(gson.toJsonTree(c), gson.toJsonTree(copy));
		Session last = c.getSessions().get(29);
		last.getItems().put(995, 1L);
		c.adjustFinishedValue(last, 500);
		b.setGameKc(9999);
		b.getDrops().clear();
		team.append(huey, new TeamOdds.Kill(1, 1, 1, 1, false, false));
		c.getItemNames().clear();
		assertEquals("later changes must not reach the copy", frozen, gson.toJson(copy));
	}

	// ---- burying ------------------------------------------------------------------------------------------------

	private static final int LAVA = 11943;

	private static Sim lavaTrip(int bones)
	{
		Item[] inv = new Item[bones];
		java.util.Arrays.fill(inv, new Item(LAVA, 1));
		Sim s = start(inv);
		for (int i = 0; i < bones; i++)
		{
			hit(s, 6593, "Lava dragon");
			s.pass(600);
			s.service.npcLoot("Lava dragon", Map.of(LAVA, 1L), s.now);
		}
		return s;
	}

	private static void bury(Sim s, int left, boolean xpFirst)
	{
		s.service.inventoryOption(0, new Item(LAVA, 1), "Bury", s.now);
		s.pass(600);
		if (xpFirst) s.gain("Prayer", 340);
		Item[] inv = new Item[left];
		java.util.Arrays.fill(inv, new Item(LAVA, 1));
		s.service.inventory(inv, s.now);
		if (!xpFirst) s.gain("Prayer", 340);
		s.pass(1200);
	}

	@Test public void buriedLootStaysInTheFightWhicheverEventComesFirst()
	{
		for (boolean xpFirst : new boolean[]{true, false})
		{
			Sim s = lavaTrip(4);
			for (int left = 3; left >= 0; left--) bury(s, left, xpFirst);
			Session trip = s.live();
			assertEquals("Lava dragon", trip.getLabel());
			assertEquals(4 * 340L, trip.getXp().get("Prayer").longValue());
			assertEquals(Map.of(LAVA, 4L), trip.getBuried());
			assertEquals("the loot is still what dropped", 4L, trip.getItems().get(LAVA).longValue());
			assertTrue("buried bones are not supplies", trip.getUsed().isEmpty());
			assertNotEquals("Prayer", trip.primarySkill());
			assertTrue(s.data().getSessions().isEmpty());
			hit(s, 6593, "Lava dragon");
			assertEquals(Map.of(LAVA, 4L), s.live().getBuried());
		}
	}

	@Test public void buryingAfterTheFightPausesCountsOnlyThatFightsBones()
	{
		for (boolean xpFirst : new boolean[]{true, false})
		{
			Sim s = lavaTrip(1);
			s.pass(60_000);
			assertTrue(s.service.tracker().paused());
			bury(s, 0, xpFirst);
			assertEquals(Map.of(LAVA, 1L), s.live().getBuried());
			assertEquals(340L, s.live().getXp().get("Prayer").longValue());
			// Old bones from the bank are training, not this trip.
			s.pass(60_000);
			s.service.inventory(bag(LAVA, 1, LAVA, 1), s.now);
			bury(s, 1, xpFirst);
			assertEquals(Map.of(LAVA, 1L), s.live().getBuried());
			assertEquals(340L, s.live().getXp().get("Prayer").longValue());
		}
	}

	@Test public void bonecrusherXpJoinsTheFightAndPrayerTrainingDoesNot()
	{
		Sim s = lavaTrip(1);
		s.gain("Prayer", 42);
		assertEquals(42L, s.live().getXp().get("Prayer").longValue());
		assertTrue(s.live().getBuried().isEmpty());

		Sim altar = start(bag(LAVA, 1, LAVA, 1));
		bury(altar, 1, true);
		assertEquals("Prayer", altar.live().getLabel());
		assertEquals(Kind.SKILLING, altar.live().getKind());
	}

	@Test public void buriedBonesSurviveASaveAndOldSavesStillLoad()
	{
		Sim s = lavaTrip(1);
		bury(s, 0, true);
		Gson gson = new Gson();
		assertEquals(Map.of(LAVA, 1L), gson.fromJson(gson.toJson(s.live()), Session.class).copy().getBuried());
		assertTrue(gson.fromJson("{\"key\":\"combat:x\"}", Session.class).getBuried().isEmpty());
	}

	// ---- charging and dying -------------------------------------------------------------------------------------

	private static final int DEATH_RUNE = 560, CHAOS = 562, SCALES = 12934, EMPTY_TRIDENT = 12900, TRIDENT = 12899;

	@Test public void chargingAWeaponIsNotASupplyCostButFoodStillIs()
	{
		Sim s = start(bag(EMPTY_TRIDENT, 1, DEATH_RUNE, 2000, CHAOS, 2000, SCALES, 2000, SHARK, 2));
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(TRIDENT, 1, SHARK, 2), s.now);
		assertTrue(s.live().getUsed().toString(), s.live().getUsed().isEmpty());
		assertEquals(0, s.live().getCost());
		s.pass(600);
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(TRIDENT, 1, SHARK, 1), s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		// Emptying it hands the runes back.
		s.service.inventory(bag(EMPTY_TRIDENT, 1, DEATH_RUNE, 2000, CHAOS, 2000, SCALES, 2000, SHARK, 1), s.now);
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
	}

	@Test public void toppingUpAChargedWeaponIsOneFreeUpdate()
	{
		Sim s = start(bag(TRIDENT, 1, DEATH_RUNE, 500, CHAOS, 500, SCALES, 500));
		hit(s, 2042, "Zulrah");
		s.service.useOn(DEATH_RUNE, TRIDENT, s.now);
		s.pass(4000);
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(TRIDENT, 1), s.now);
		assertTrue(s.live().getUsed().isEmpty());
		s.service.inventory(bag(TRIDENT, 1, CHAOS, 5), s.now);
		s.pass(600);
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(TRIDENT, 1, CHAOS, 3), s.now);
		assertEquals(Map.of(CHAOS, 2L), s.live().getUsed());
	}

	@Test public void aDeathIsCountedOnceAndLostItemsAreNotSupplies()
	{
		Sim s = start(bag(SHARK, 10, LEGS, 1));
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(SHARK, 8, LEGS, 1), s.now);
		s.service.died(s.now);
		s.chat("Oh dear, you are dead!");
		assertEquals(1, s.live().getDeaths());
		s.pass(3000);
		s.service.inventory(new Item[0], s.now);
		s.pass(20_000);
		s.service.inventory(bag(SHARK, 8, LEGS, 1), s.now);       // collected from the grave
		assertEquals(Map.of(SHARK, 2L), s.live().getUsed());
		hit(s, 2042, "Zulrah");
		s.service.inventory(bag(SHARK, 7, LEGS, 1), s.now);
		assertEquals("supplies count again in the next fight", Map.of(SHARK, 3L), s.live().getUsed());
		s.service.died(s.now);
		assertEquals(2, s.live().getDeaths());
		Gson gson = new Gson();
		assertEquals(2, gson.fromJson(gson.toJson(s.live()), Session.class).copy().getDeaths());
	}

	@Test public void aDeathLongAfterATripIsNotBlamedOnIt()
	{
		Sim s = start();
		hit(s, 2042, "Zulrah");
		s.pass(5 * 60_000);
		s.service.died(s.now);
		assertEquals(0, s.live().getDeaths());
	}
}
