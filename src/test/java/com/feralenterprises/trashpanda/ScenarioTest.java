package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import java.util.function.IntFunction;
import com.google.gson.Gson;
import java.util.*;
import org.junit.Test;

/**
 * Whole play sessions replayed through {@link ActivityService} with a simulated clock: the same calls the plugin makes
 * from RuneLite events, in the order and at the pace the game sends them.
 */
public class ScenarioTest
{
	private static final long SEC = 1000;
	private static final long MIN = 60 * SEC;
	private static final Gson GSON = new Gson();
	private static final DropTable TABLE;

	static
	{
		try
		{
			TABLE = DropTable.load(GSON);
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}

	// Items and prices used below.
	static final int SHARK = 385, PRAYER_POT = 2434, DRAGON_BONES = 536, VISAGE = 11286, NECKLACE = 22111,
		YEW_LOGS = 1515, YEW_LONGBOW_U = 66, KNIFE = 946, MARK = 11849, RAW_TROUT = 335, FEATHER = 314,
		ABYSSAL_ASHES = 25775, BRONZE_AXE = 1351, COINS = 995;
	static final Map<Integer, Long> PRICE = Map.ofEntries(Map.entry(SHARK, 900L), Map.entry(PRAYER_POT, 8000L),
		Map.entry(DRAGON_BONES, 2500L), Map.entry(VISAGE, 3_000_000L), Map.entry(NECKLACE, 2_000_000L),
		Map.entry(YEW_LOGS, 300L), Map.entry(YEW_LONGBOW_U, 450L), Map.entry(MARK, 0L), Map.entry(RAW_TROUT, 40L),
		Map.entry(ABYSSAL_ASHES, 1500L), Map.entry(BRONZE_AXE, 50L), Map.entry(COINS, 1L));

	/** A simulated player: a clock, the service, and what the game shows. */
	static final Map<Integer, String> NAMES = Map.of(12900, "Uncharged toxic trident", 12899, "Trident of the swamp",
		12926, "Toxic blowpipe", 12924, "Toxic blowpipe (empty)");

	static final class Sim
	{
		long now = 1_000_000_000L;
		final List<String> said = new ArrayList<>();
		int changes;
		final ActivityService service;
		final Map<Integer, Long> inv = new HashMap<>();
		final Map<String, Integer> xp = new HashMap<>();

		Sim()
		{
			this(id -> null);
		}

		Sim(IntFunction<PotionDoses.Vial> identify)
		{
			service = new ActivityService(TABLE, id -> PRICE.getOrDefault(id, 10L), id -> NAMES.getOrDefault(id, "Item " + id),
				new ActivityService.Output()
				{
					@Override
					public void say(String text, int rgb)
					{
						said.add(text);
					}

					@Override
					public void changed()
					{
						changes++;
					}
				}, new ActivityService.Settings()
				{
					@Override
					public long pauseAfterMs()
					{
						return 5 * MIN;
					}

					@Override
					public long endAfterMs()
					{
						return 30 * MIN;
					}

					@Override
					public long minimumMs()
					{
						return MIN;
					}

					@Override
					public boolean dropMessages()
					{
						return true;
					}

					@Override
					public boolean logMessages()
					{
						return true;
					}
				}, identify);
		}

		/** Logs in: the game sends every skill's XP and the inventory once. */
		Sim login(Character c, Map<String, Integer> skills, Map<Integer, Long> items)
		{
			service.bind(c, "Tester", now);
			xp.putAll(skills);
			skills.forEach((k, v) -> service.xp(k, v, now));
			inv.clear();
			inv.putAll(items);
			service.inventory(new HashMap<>(inv), now);
			return this;
		}

		void pass(long ms)
		{
			long end = now + ms;
			while (now + 600 <= end)
			{
				now += 600;
				service.tick(now);
			}
			now = end;
			service.tick(now);
		}

		void gain(String skill, int amount)
		{
			xp.merge(skill, amount, Integer::sum);
			service.xp(skill, xp.get(skill), now);
		}

		void item(int id, long delta)
		{
			inv.merge(id, delta, Long::sum);
			inv.values().removeIf(v -> v <= 0);
			service.inventory(new HashMap<>(inv), now);
		}

		void chat(String msg)
		{
			service.chat(msg, now);
		}

		Session live()
		{
			return service.tracker().current().orElse(null);
		}

		Character data()
		{
			return service.data();
		}

		/** Saves and reloads the record the way the plugin does: through JSON. */
		Character roundTrip()
		{
			service.prepareSave();
			return GSON.fromJson(GSON.toJson(service.data()), Character.class);
		}
	}

	private static Map<String, Integer> main()
	{
		Map<String, Integer> m = new HashMap<>();
		for (String s : new String[]{"Attack", "Strength", "Defence", "Ranged", "Magic", "Hitpoints", "Prayer",
			"Slayer", "Woodcutting", "Fletching", "Agility", "Firemaking", "Cooking", "Fishing"})
		{
			m.put(s, 13_034_431);
		}
		return m;
	}

	/** One Vorkath kill: about a minute of fighting, food and a potion, the kill message, then the loot. */
	private static void vorkathKill(Sim p, int kc, Map<Integer, Long> loot, boolean lootFirst)
	{
		p.service.target("Vorkath", p.now);
		for (int i = 0; i < 20; i++)
		{
			p.pass(3 * SEC);
			p.gain("Ranged", 120);
			p.gain("Hitpoints", 40);
			if (i == 8)
			{
				p.item(SHARK, -1);
			}
			if (i == 15)
			{
				p.item(PRAYER_POT, -1);
			}
		}
		if (lootFirst)
		{
			p.service.npcLoot("Vorkath", loot, p.now);
			p.chat("Your Vorkath kill count is: <col=ff0000>" + kc + "</col>.");
		}
		else
		{
			p.chat("Your Vorkath kill count is: <col=ff0000>" + kc + "</col>.");
			p.chat("Fight duration: <col=ff0000>1:02.40</col>. Personal best: 0:58.20");
			p.service.npcLoot("Vorkath", loot, p.now);
		}
		p.pass(15 * SEC);
	}

	private static void bankTrip(Sim p)
	{
		p.service.bank(true, p.now);
		p.pass(30 * SEC);
		p.inv.put(SHARK, 10L);                // restocked inside the bank: not activity
		p.inv.put(PRAYER_POT, 4L);
		p.service.inventory(new HashMap<>(p.inv), p.now);
		p.service.bank(false, p.now);
		p.service.inventory(new HashMap<>(p.inv), p.now);
		p.pass(60 * SEC);                     // travel back
	}

	// ---- bossing --------------------------------------------------------------------------------------------------

	@Test
	public void vorkathTripWithBankingSuppliesAndADrop()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L, PRAYER_POT, 4L));
		Map<Integer, Long> bones = Map.of(DRAGON_BONES, 2L);
		vorkathKill(p, 1001, bones, true);    // loot arrives before the kill-count message on this one
		for (int k = 2; k <= 8; k++)
		{
			if (k == 5)
			{
				bankTrip(p);
			}
			vorkathKill(p, 1000 + k, k == 6 ? Map.of(DRAGON_BONES, 2L, VISAGE, 1L) : bones, false);
		}
		Session s = p.live();
		assertEquals(Kind.BOSS, s.getKind());
		assertEquals(Presentation.BOSS, Presentation.of(s));
		assertEquals("no kill counted twice, whichever event came first", 8, s.getKills());
		assertEquals(1, s.getTrips());
		assertEquals(7, s.getKillTimes().size());
		assertEquals(62, s.getKillTimes().get(0).intValue());
		assertEquals("8 sharks and 8 potions used", 8 * 900 + 8 * 8000, s.getCost());
		assertEquals(16 * 2500 + 3_000_000, s.getValue());
		assertEquals(30 * SEC, s.getBankMs());
		assertTrue("banking and travel count in elapsed time", s.elapsed() > 9 * MIN);
		assertTrue(s.getActiveMs() < s.elapsed());

		Boss b = p.data().getBosses().get("Vorkath");
		assertEquals(8, b.getTrackedKills());
		assertEquals(1008, b.getGameKc());
		assertEquals(1, b.getDrops().size());
		assertEquals(6, b.getDrops().get(0).getObservedKill());
		assertEquals(1006, b.getDrops().get(0).getKc());
		BossOdds o = BossOdds.of(TABLE.find("Vorkath").get(), b);
		assertEquals(BossOdds.Evidence.PARTIAL, o.getEvidence());
		assertEquals(8, o.getWindow());
		assertEquals(BossOdds.DryKind.EXACT, o.getDryKind());
		assertEquals(2, o.getDry());
		assertTrue(p.said.stream().anyMatch(m -> m.contains("Draconic visage") && m.contains("Vorkath") && m.contains("1,006 KC")));
	}

	@Test
	public void repeatedAndOverlappingEventsAreCountedOnce()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L));
		vorkathKill(p, 51, Map.of(DRAGON_BONES, 2L), false);
		p.chat("Your Vorkath kill count is: 51.");                           // the same message again
		p.service.chestLoot("Vorkath", Map.of(DRAGON_BONES, 2L), p.now);      // the Loot Tracker's copy of NPC loot
		assertEquals(1, p.live().getKills());
		assertEquals(5000, p.live().getValue());
		assertEquals(1, p.data().getBosses().get("Vorkath").getTrackedKills());
	}

	@Test
	public void unrelatedXpDoesNotSwitchTheActivity()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L));
		vorkathKill(p, 1, Map.of(DRAGON_BONES, 2L), false);
		p.gain("Prayer", 72);       // buried a bone
		p.gain("Magic", 35);        // teleported
		p.pass(10 * SEC);
		vorkathKill(p, 2, Map.of(DRAGON_BONES, 2L), false);
		assertEquals("Vorkath", p.live().getLabel());
		assertEquals(2, p.live().getKills());
		assertTrue(p.data().getSessions().isEmpty());
	}

	// ---- Slayer, gathering, production, agility, minigames -----------------------------------------------------------

	@Test
	public void slayerTaskProgress()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of());
		p.chat("Your new task is to kill 120 Abyssal demons.");
		p.service.slayer(120);
		for (int k = 0; k < 10; k++)
		{
			p.service.target("Abyssal demon", p.now);
			for (int i = 0; i < 6; i++)
			{
				p.pass(2400);
				p.gain("Attack", 160);
				p.gain("Hitpoints", 50);
			}
			p.gain("Slayer", 150);
			p.service.slayer(119 - k);
			p.service.npcLoot("Abyssal demon", Map.of(ABYSSAL_ASHES, 1L), p.now);
			p.pass(3 * SEC);
		}
		Session s = p.live();
		assertEquals(Presentation.SLAYER, Presentation.of(s));
		assertEquals(10, s.getKills());
		assertEquals(120, s.getSlayerStart());
		assertEquals(110, s.getSlayerLeft());
		assertEquals("Abyssal demons", s.getSlayerTask());
	}

	@Test
	public void gatheringWithBankingAShopVisitAndDroppedItems()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(BRONZE_AXE, 1L));
		for (int trip = 0; trip < 2; trip++)
		{
			for (int i = 0; i < 27; i++)
			{
				p.pass(6 * SEC);
				p.gain("Woodcutting", 175);
				p.item(YEW_LOGS, 1);
			}
			bankTrip(p);
			p.inv.remove(YEW_LOGS);
			p.inv.remove(SHARK);
			p.inv.remove(PRAYER_POT);
			p.service.inventory(new HashMap<>(p.inv), p.now);
		}
		p.service.shop(true);            // bought something: not yield
		p.item(FEATHER, 500);
		p.service.shop(false);
		p.service.inventory(new HashMap<>(p.inv), p.now);
		p.gain("Woodcutting", 175);
		p.item(YEW_LOGS, 1);
		p.item(YEW_LOGS, -1);            // dropped it
		Session s = p.live();
		assertEquals(Presentation.GATHERING, Presentation.of(s));
		assertEquals(Long.valueOf(55), s.getItems().get(YEW_LOGS));
		assertFalse(s.getItems().containsKey(FEATHER));
		assertEquals(0, s.getCost());
		assertEquals(2, s.getTrips());
	}

	@Test
	public void productionMaterialsAndProfit()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(KNIFE, 1L, YEW_LOGS, 27L));
		for (int i = 0; i < 27; i++)
		{
			p.pass(1800);
			p.gain("Fletching", 75);
			p.inv.merge(YEW_LOGS, -1L, Long::sum);
			p.inv.merge(YEW_LONGBOW_U, 1L, Long::sum);
			p.inv.values().removeIf(v -> v <= 0);
			p.service.inventory(new HashMap<>(p.inv), p.now);
		}
		Session s = p.live();
		assertEquals(Presentation.PRODUCTION, Presentation.of(s));
		assertEquals(27 * 300, s.getCost());
		assertEquals(27 * 450, s.getValue());
		assertFalse("the knife was not used up", s.getUsed().containsKey(KNIFE));
	}

	@Test
	public void agilityLapsLapTimesAndMarks()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of());
		for (int lap = 1; lap <= 6; lap++)
		{
			for (int obstacle = 0; obstacle < 6; obstacle++)
			{
				p.pass(8 * SEC);
				p.gain("Agility", 60);
			}
			if (lap % 3 == 0)
			{
				p.item(MARK, 1);
			}
			p.chat("Your Seers' Village Rooftop lap count is: <col=ff0000>" + (300 + lap) + "</col>.");
		}
		Session s = p.live();
		assertEquals(Presentation.AGILITY, Presentation.of(s));
		assertEquals(6, s.getLaps());
		assertEquals(5, s.getLapTimes().size());
		assertEquals(48 * SEC, s.getLapTimes().get(0).longValue());
		assertEquals(Long.valueOf(2), s.getItems().get(MARK));
	}

	@Test
	public void wintertodtIsAMinigameNotAGenericXpCounter()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of());
		for (int round = 1; round <= 3; round++)
		{
			for (int i = 0; i < 40; i++)
			{
				p.pass(3 * SEC);
				p.gain("Firemaking", 300);
			}
			p.chat("Your subdued Wintertodt count is: <col=ff0000>" + (40 + round) + "</col>.");
			p.pass(60 * SEC);
		}
		Session s = p.live();
		assertEquals(Presentation.MINIGAME, Presentation.of(s));
		assertEquals(Integer.valueOf(3), s.getCounts().get("Wintertodt"));
		assertTrue("not mistaken for a boss", p.data().getBosses().isEmpty());
	}

	// ---- idle, banking, transitions and recovery --------------------------------------------------------------------

	@Test
	public void idlePausesAndAReturnResumesWithHonestRates()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of());
		for (int i = 0; i < 100; i++)
		{
			p.pass(6 * SEC);
			p.gain("Fishing", 50);
		}
		long before = p.live().elapsed();
		p.pass(20 * MIN);                       // stepped away
		assertEquals(State.PAUSED, p.service.tracker().state(p.now));
		p.gain("Fishing", 50);
		Session s = p.live();
		assertEquals("the 20 minutes away are not in the elapsed time", before, s.elapsed());
		assertEquals(20 * MIN, s.getPausedMs(), 6 * SEC);
		p.pass(45 * MIN);
		assertNull(p.live());
		assertEquals(1, p.data().getSessions().size());
		assertEquals(1, p.data().getLifetime().getSessions());
	}

	@Test
	public void switchingCharactersKeepsEverythingSeparate()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of());
		for (int i = 0; i < 30; i++)
		{
			p.pass(6 * SEC);
			p.gain("Fishing", 50);
		}
		Character a = p.service.unbind();
		assertNotNull("the session is kept with A's record", a.getOpen());
		String savedA = GSON.toJson(a);

		p.login(new Character(), Map.of("Fishing", 0, "Woodcutting", 0), Map.of());
		for (int i = 0; i < 30; i++)
		{
			p.pass(6 * SEC);
			p.gain("Woodcutting", 25);
		}
		Character b = p.service.unbind();
		assertFalse("B never sees A's fishing", b.getOpen().getXp().containsKey("Fishing"));
		assertTrue(b.getSessions().isEmpty());

		p.pass(5 * MIN);
		p.login(GSON.fromJson(savedA, Character.class), main(), Map.of());
		p.gain("Fishing", 50);
		Session s = p.live();
		assertEquals("A's fishing carries on where it left off", "Fishing", s.getLabel());
		assertEquals(31 * 50, s.getXp().get("Fishing").longValue());
		assertFalse(s.getXp().containsKey("Woodcutting"));
	}

	@Test
	public void aCrashLosesNoMoreThanTheLastSave()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L));
		for (int k = 1; k <= 3; k++)
		{
			vorkathKill(p, k, Map.of(DRAGON_BONES, 2L), false);
		}
		Character saved = p.roundTrip();       // the periodic save, then the client is killed

		Sim back = new Sim();
		back.now = p.now + 2 * MIN;
		back.login(saved, main(), Map.of(SHARK, 7L));
		assertTrue(back.service.tracker().paused());
		vorkathKill(back, 4, Map.of(DRAGON_BONES, 2L), false);
		assertEquals("the crashed session continues", 4, back.live().getKills());

		Sim late = new Sim();
		late.now = p.now + 3 * 60 * MIN;
		late.login(p.roundTrip(), main(), Map.of());
		assertNull("too long ago: it is finished into history instead", late.live());
		assertEquals(1, late.data().getSessions().size());
		assertEquals(3, late.data().getSessions().get(0).getKills());
	}

	@Test
	public void worldHopChangesNothing()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(YEW_LOGS, 5L));
		for (int i = 0; i < 10; i++)
		{
			p.pass(6 * SEC);
			p.gain("Woodcutting", 175);
			p.item(YEW_LOGS, 1);
		}
		Session before = p.live();
		// Hopping: the game re-sends every skill and the inventory, unchanged.
		p.xp.forEach((k, v) -> p.service.xp(k, v, p.now));
		p.service.inventory(new HashMap<>(p.inv), p.now);
		Session after = p.live();
		assertEquals(before.totalXp(), after.totalXp());
		assertEquals(before.getItems(), after.getItems());
	}

	// ---- history and collection log ------------------------------------------------------------------------------

	@Test
	public void collectionLogImportOnALateInstall()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L));
		for (int k = 1; k <= 5; k++)
		{
			vorkathKill(p, 1000 + k, Map.of(DRAGON_BONES, 2L), false);
		}
		Boss b = p.data().getBosses().get("Vorkath");
		assertEquals(BossOdds.Evidence.PARTIAL, BossOdds.of(TABLE.find("Vorkath").get(), b).getEvidence());

		List<CollectionLog.Slot> slots = new ArrayList<>();
		slots.add(new CollectionLog.Slot(VISAGE, 1, true));
		slots.add(new CollectionLog.Slot(NECKLACE, 2, true));
		for (int id : new int[]{21907, 21992, 22106, 2425})
		{
			slots.add(new CollectionLog.Slot(id, 0, false));
		}
		Optional<CollectionLog.Page> page = CollectionLog.parse(List.of("Vorkath", "Obtained: 2/6",
			"Vorkath kills: 1005"), slots);
		p.service.collectionLog(page.get(), p.now);
		p.service.collectionLog(page.get(), p.now + 1000);
		BossOdds o = BossOdds.of(TABLE.find("Vorkath").get(), b);
		assertEquals(BossOdds.Evidence.VERIFIED, o.getEvidence());
		assertEquals(1005, o.getWindow());
		assertEquals(2, o.getReceived());
		assertEquals(1, com.feralenterprises.trashpanda.odds.UniqueCount.knownShared(p.data(), VISAGE));
		assertEquals(0, b.observed(VISAGE, false));
		assertEquals(1, p.said.stream().filter(m -> m.startsWith("Imported Vorkath")).count());
	}

	@Test
	public void lifetimeTotalsOutliveTrimmedSessions()
	{
		Character c = new Character();
		for (int i = 0; i < 5; i++)
		{
			Session s = new Session();
			s.setKey("skill:Fishing");
			s.setLabel("Fishing");
			s.setKind(Kind.SKILLING);
			s.setStart(i * 10 * MIN);
			s.setEnd(i * 10 * MIN + 5 * MIN);
			s.getXp().put("Fishing", 1000L);
			c.finish(s, 3);
		}
		assertEquals(3, c.getSessions().size());
		assertEquals(5, c.getLifetime().getSessions());
		assertEquals(5000, c.getLifetime().getXp());
		assertEquals(25 * MIN, c.getActivities().get("skill:Fishing").getElapsedMs());
	}

	@Test
	public void olderSaveFilesAreUpgraded()
	{
		String v1 = "{\"version\":1,\"sessions\":[{\"key\":\"skill:Mining\",\"label\":\"Mining\",\"kind\":\"SKILLING\","
			+ "\"start\":0,\"end\":600000,\"xp\":{\"Mining\":5000}}],\"bosses\":{\"Vorkath\":{\"encounter\":\"Vorkath\","
			+ "\"gameKc\":10,\"trackedKills\":10,\"drops\":[]}}}";
		Character c = GSON.fromJson(v1, Character.class);
		c.upgrade();
		assertEquals(1, c.getLifetime().getSessions());
		assertEquals(5000, c.getLifetime().getXp());
		assertEquals(-1, c.getBosses().get("Vorkath").getLogKc());
		assertNotNull(c.getTargets());
	}

	// ---- an extended, mixed session ----------------------------------------------------------------------------------

	@Test
	public void fourHoursOfMixedPlay()
	{
		Sim p = new Sim().login(new Character(), main(), Map.of(SHARK, 10L, PRAYER_POT, 4L));
		int kc = 0;
		for (int trip = 0; trip < 6; trip++)
		{
			for (int k = 0; k < 4; k++)
			{
				vorkathKill(p, ++kc, Map.of(DRAGON_BONES, 2L), false);
			}
			bankTrip(p);
		}
		p.pass(3 * MIN);                       // walked to the trees
		for (int i = 0; i < 400; i++)
		{
			p.pass(6 * SEC);
			p.gain("Woodcutting", 175);
		}
		p.pass(12 * MIN);                      // a break: pauses the woodcutting session
		for (int lap = 1; lap <= 40; lap++)
		{
			for (int o = 0; o < 6; o++)
			{
				p.pass(8 * SEC);
				p.gain("Agility", 60);
			}
			p.chat("Your Seers' Village Rooftop lap count is: " + lap + ".");
		}
		Character c = p.service.unbind();
		List<Session> sessions = c.getSessions();
		assertEquals("Vorkath, Woodcutting, then Agility once it ended", 2, sessions.size());
		assertEquals(24, sessions.get(0).getKills());
		assertEquals(6, sessions.get(0).getTrips());
		assertEquals(400 * 175, sessions.get(1).totalXp());
		long sum = sessions.stream().mapToLong(Session::totalXp).sum();
		assertEquals(sum, c.getLifetime().getXp());
		assertNotNull("agility is still open, paused", c.getOpen());
	}
	@Test
	public void ordinaryKbdKillsPublishTheConfirmedKcWithoutDoubleCounting()
	{
		Sim s = new Sim().login(new Character(), Map.of(), Map.of());
		Boss b = s.service.data().boss("King Black Dragon");
		s.service.npcLoot("King Black Dragon", Map.of(DRAGON_BONES, 1L), s.now);
		assertEquals(1, b.getTrackedKills());
		int beforeChat = s.changes;
		s.service.chat("Your King Black Dragon kill count is: <col=ff0000>94</col>.", s.now + 600);
		assertEquals(94, b.getGameKc());
		assertEquals(1, b.getTrackedKills());
		assertEquals(beforeChat + 1, s.changes);
		for (int kc = 95; kc <= 97; kc++)
		{
			s.now += 30 * SEC;
			int before = s.changes;
			s.service.chat("Your King Black Dragon kill count is: " + kc + ".", s.now);
			assertEquals(kc, b.getGameKc());
			assertEquals(before + 1, s.changes);
			s.service.chat("Your King Black Dragon kill count is: " + kc + ".", s.now + 600);
			assertEquals(before + 1, s.changes);
			s.service.npcLoot("King Black Dragon", Map.of(DRAGON_BONES, 1L), s.now + 600);
			assertEquals(before + 2, s.changes);
		}
		assertEquals(4, b.getTrackedKills());
		assertEquals(10_000, b.getLootValue());
	}
	@Test
	public void potionStrengthsRollIntoDosesAndBankingDoesNotCount()
	{
		int four = 2434, three = 139, two = 141, one = 143;
		Map<Integer, Integer> strengths = Map.of(four, 4, three, 3, two, 2, one, 1);
		Sim s = new Sim(id -> strengths.containsKey(id)
			? new PotionDoses.Vial("Prayer potion", strengths.get(id), one) : null);
		s.login(new Character(), Map.of(), Map.of(four, 1L, one, 1L, SHARK, 2L));
		s.service.target("King Black Dragon", s.now);
		s.service.chat("Your King Black Dragon kill count is: 94.", s.now);
		s.service.inventory(Map.of(three, 1L, one, 1L, SHARK, 2L), s.now + 600);
		assertEquals(Map.of("Prayer potion", one), s.service.tracker().current().get().getPotionIcons());
		s.service.inventory(Map.of(two, 1L, one, 1L, SHARK, 1L), s.now + 1200);
		s.service.inventory(Map.of(two, 1L, 229, 1L, SHARK, 1L), s.now + 1800);
		Session current = s.service.tracker().current().get();
		assertEquals(Map.of("Prayer potion", 3L), current.getPotionDoses());
		assertEquals(Map.of(SHARK, 1L), current.getUsed());
		assertEquals(2913L, current.getCost()); // 2000 + 3 + 10 + 900.
		s.service.bank(true, s.now + 2400);
		s.service.inventory(Map.of(four, 2L, SHARK, 5L), s.now + 3000);
		s.service.bank(false, s.now + 3600);
		assertEquals(Map.of("Prayer potion", 3L), s.service.tracker().current().get().getPotionDoses());
		Session persisted = GSON.fromJson(GSON.toJson(current), Session.class);
		assertEquals(current.getPotionDoses(), persisted.getPotionDoses());
		assertEquals(current.getPotionIcons(), persisted.getPotionIcons());
	}

	@Test
	public void finalDoseWithoutAVialRequiresADrinkAndDecantingDoesNotSpendDoses()
	{
		int a = 1, b = 2, c = 3;
		IntFunction<PotionDoses.Vial> types = id -> id >= a && id <= c ? new PotionDoses.Vial("Brew", id) : null;
		assertTrue(PotionDoses.take(new HashMap<>(Map.of(c, -1L, b, 1L, a, 1L)), types, id -> 100, -1).isEmpty());
		assertTrue(PotionDoses.take(new HashMap<>(Map.of(a, -1L)), types, id -> 100, -1).isEmpty());
		assertTrue(PotionDoses.take(new HashMap<>(Map.of(c, -1L)), types, id -> 100, -1).isEmpty());
		PotionDoses.Usage finalSip = PotionDoses.take(new HashMap<>(Map.of(a, -1L)), types, id -> 100, a).get("Brew");
		assertEquals(1, finalSip.getDoses());
		assertEquals(100, finalSip.getCost());
	}
	@Test
	public void kbdMissStreakAndBankRunKeepTheSameTripAndLoot()
	{
		Sim p = new Sim().login(new Character(), Map.of("Magic", 1000, "Prayer", 1000), Map.of());
		p.service.target("King Black Dragon", p.now);
		p.service.chat("Your King Black Dragon kill count is: 110.", p.now);
		p.service.npcLoot("King Black Dragon", Map.of(DRAGON_BONES, 1L, COINS, 3000L), p.now + 600);
		p.now += 600;
		Session first = p.live();
		for (int n = 0; n < 150; n++)
		{
			p.now += 600;
			p.service.engagement("King Black Dragon", p.now);
			p.service.tick(p.now); // 90 seconds of misses: no XP or loot events.
		}
		assertEquals(State.ACTIVE, p.service.tracker().state(p.now));
		assertEquals(first.getStart(), p.live().getStart());
		assertEquals(first.getItems(), p.live().getItems());

		p.pass(14_400);
		assertEquals(State.ACTIVE, p.service.tracker().state(p.now));
		p.pass(600);
		assertEquals(State.PAUSED, p.service.tracker().state(p.now));
		p.pass(45_000);
		p.gain("Magic", 35);
		p.gain("Prayer", 15);
		assertEquals(State.PAUSED, p.service.tracker().state(p.now));
		assertEquals(first.getItems(), p.live().getItems());
		assertTrue(p.data().getSessions().isEmpty());

		p.pass(600);
		p.service.engagement("King Black Dragon", p.now);
		assertEquals(State.ACTIVE, p.service.tracker().state(p.now));
		p.service.chat("Your King Black Dragon kill count is: 111.", p.now);
		p.service.npcLoot("King Black Dragon", Map.of(DRAGON_BONES, 1L), p.now + 600);
		Session resumed = p.live();
		assertEquals(first.getStart(), resumed.getStart());
		assertEquals(2, resumed.getKills());
		assertEquals(2L, resumed.getItems().get(DRAGON_BONES).longValue());
		assertEquals(3000L, resumed.getItems().get(COINS).longValue());
	}

	@Test
	public void confirmedNewActivityArchivesShortBossTripWithItsLoot()
	{
		Sim p = new Sim().login(new Character(), Map.of("Fishing", 1000), Map.of());
		p.service.chat("Your King Black Dragon kill count is: 110.", p.now);
		p.service.npcLoot("King Black Dragon", Map.of(COINS, 3000L), p.now);
		p.pass(17_000);
		for (int n = 0; n < 3; n++)
		{
			p.pass(600);
			p.gain("Fishing", 20);
		}
		assertEquals("Fishing", p.live().getLabel());
		assertEquals(1, p.data().getSessions().size());
		assertEquals(3000L, p.data().getSessions().get(0).getItems().get(COINS).longValue());
	}
}
