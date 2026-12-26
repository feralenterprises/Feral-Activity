package com.feralenterprises.trashpanda;

import static org.junit.Assert.*;
import com.feralenterprises.trashpanda.log.LootHistory;
import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import com.google.gson.Gson;
import java.time.Instant;
import java.util.Map;
import org.junit.Test;

public class LootHistoryTest
{
	private static final int PICK = 11920;
	private static final String NAME = "King Black Dragon";
	private static final String KEY = "drops_NPC_" + NAME;
	private static final Gson GSON = new Gson();

	private static String entry(int n, long through)
	{
		return "{\"type\":\"NPC\",\"name\":\"King Black Dragon\",\"kills\":90,\"last\":\""
			+ Instant.ofEpochMilli(through) + "\",\"drops\":[11920," + n + ",995,30000]}";
	}

	private static void seen(Boss boss, long time)
	{
		Drop drop = new Drop();
		drop.setItemId(PICK);
		drop.setTime(time);
		boss.getDrops().add(drop);
	}

	private static int apply(Character c, DropTable table, Map<String, String> config)
	{
		return LootHistory.apply(c, table, GSON, config.keySet(), config::get, 5000);
	}

	@Test
	public void importedBossCountDoesNotDoubleCountObservedDropsOrMoveKc()
		throws Exception
	{
		DropTable table = DropTable.load(GSON);
		Character c = new Character();
		c.getSharedUniques().put(PICK, new UniqueSnapshot(5, 1200));
		Boss boss = c.boss(NAME);
		boss.setGameKc(112);
		seen(boss, 850);
		seen(boss, 1100);
		assertEquals(1, apply(c, table, Map.of(KEY, entry(2, 1000))));
		assertEquals(3, boss.confirmed(PICK)); // first event overlaps, second follows saved snapshot
		assertEquals(0, apply(c, table, Map.of(KEY, entry(2, 1000))));
		assertEquals(0, apply(c, table, Map.of(KEY, entry(3, 1200))));
		assertEquals(3, boss.confirmed(PICK));
		assertEquals(0, apply(c, table, Map.of(KEY, entry(1, 2000)))); // history reset, keep what we already knew
		assertEquals(3, boss.confirmed(PICK));
		assertEquals(112, boss.kc());
		assertTrue(c.getSessions().isEmpty());
		assertEquals(2, boss.getDrops().size()); // no invented live events
		Character restored = GSON.fromJson(GSON.toJson(c), Character.class);
		DropTable.Encounter encounter = table.find(NAME).get();
		BossOdds.Row row = BossOdds.of(encounter, boss).getRows().stream().filter(r -> r.getDrop().getId() == PICK)
			.findFirst().get();
		UniqueCount count = UniqueCount.of(table, restored, restored.boss(NAME), row);
		assertEquals(5, count.getAccountOrBoss());
		assertEquals("3 confirmed here", count.bossLabel());
		assertEquals(0, new Character().boss(NAME).confirmed(PICK));
	}

	@Test
	public void malformedPvpAndUnrelatedRowsAreIgnored()
		throws Exception
	{
		DropTable table = DropTable.load(GSON);
		Character c = new Character();
		assertEquals(0, apply(c, table, Map.of(KEY, entry(2, 1000).replace("NPC", "PLAYER"),
			"drops_NPC_Calvar'ion", "{", "drops_PLAYER_King Black Dragon", entry(99, 1000),
			"drops_EVENT_Clue scroll", entry(5, 1000))));
		assertTrue(c.getBosses().isEmpty());
	}

	private static final String DEMON = "Tormented Demons";

	private static String demon(int kills, int synapses, long through)
	{
		return "{\"type\":\"NPC\",\"name\":\"Tormented Demon\",\"kills\":" + kills + ",\"last\":\""
			+ Instant.ofEpochMilli(through) + "\",\"drops\":[29580," + synapses + ",29574,1,25778," + kills + ",565,3064]}";
	}

	/** The Loot Tracker said 718 kills and 145M; the boss page said 97 and showed two uniques. */
	@Test
	public void theWholeLootTrackerEntryIsRead() throws Exception
	{
		DropTable table = DropTable.load(GSON);
		Character c = new Character();
		Boss boss = c.boss(DEMON);
		boss.setTrackedKills(97);
		Drop drop = new Drop();
		drop.setItemId(29580);
		drop.setEncounter(DEMON);
		drop.setKc(91);
		drop.setObservedKill(91);
		drop.setTime(900);
		boss.getDrops().add(drop);
		Session trip = new Session();
		trip.getDrops().add(drop);
		c.getSessions().add(trip);
		String key = "drops_NPC_Tormented Demon";
		assertEquals(1, apply(c, table, Map.of(key, demon(718, 4, 1000))));
		assertEquals(718, boss.kc());
		assertTrue(boss.kcFromPast());
		assertEquals(Long.valueOf(3064), boss.pastItems().get(565));
		assertEquals(Long.valueOf(718), boss.pastItems().get(25778));
		assertEquals("the trip's drop gets its real number", 712, trip.getDrops().get(0).getKc());
		assertEquals(97, boss.getTrackedKills());

		// 5 uniques in 718 kills, not 1 in 97.
		BossOdds o = BossOdds.of(table.find(DEMON).get(), boss);
		assertEquals(718, o.getWindow());
		assertEquals(5, o.getReceived());
		assertEquals("dry since the one it saw", 6, o.getDry());

		// Two more kills count at once, and are not counted again when the Loot Tracker saves them.
		boss.setTrackedKills(99);
		assertEquals(720, boss.kc());
		assertEquals(0, apply(c, table, Map.of(key, demon(718, 4, 1000))));
		assertEquals(720, boss.kc());
		assertEquals(1, apply(c, table, Map.of(key, demon(720, 4, 1100))));
		assertEquals(720, boss.kc());
		assertEquals(Long.valueOf(720), boss.pastItems().get(25778));
		assertEquals(712, trip.getDrops().get(0).getKc());

		// Clearing the Loot Tracker does not take anything away here.
		assertEquals(0, apply(c, table, Map.of(key, demon(3, 1, 1200))));
		assertEquals(720, boss.kc());
		Character saved = GSON.fromJson(GSON.toJson(c.snapshot()), Character.class);
		assertEquals(720, saved.boss(DEMON).kc());
		assertEquals(boss.pastItems(), saved.boss(DEMON).pastItems());
	}

	@Test
	public void theGamesOwnKillCountStillWins() throws Exception
	{
		DropTable table = DropTable.load(GSON);
		Character c = new Character();
		c.boss(NAME).setGameKc(60);
		c.boss(NAME).setKillsAtGameKc(0);
		assertEquals(1, apply(c, table, Map.of(KEY, entry(2, 1000))));
		assertEquals(60, c.boss(NAME).kc());
		assertFalse(c.boss(NAME).kcFromPast());
		assertEquals(Long.valueOf(30000), c.boss(NAME).pastItems().get(995));
	}

	@Test
	public void aSaveFromBeforeThisStillLoads()
	{
		Boss old = GSON.fromJson("{\"encounter\":\"X\",\"trackedKills\":4,\"past\":null}", Boss.class);
		assertEquals(4, old.kc());
		assertTrue(old.pastItems().isEmpty());
		assertEquals(0, old.pastKills());
	}
}
