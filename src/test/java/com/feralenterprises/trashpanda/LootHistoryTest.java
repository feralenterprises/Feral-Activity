package com.feralenterprises.trashpanda;

import static org.junit.Assert.*;
import com.feralenterprises.trashpanda.log.LootHistory;
import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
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
}
