package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.log.CollectionLog.Page;
import com.feralenterprises.trashpanda.log.CollectionLog.Slot;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class CollectionLogTest
{
	private final DropTable table;

	public CollectionLogTest() throws Exception
	{
		table = DropTable.load(new Gson());
	}

	/** The Abyssal Sire page: 9 items, 2 obtained (9 whips, {@code unsired} Unsired), 12 kills. */
	private static List<Slot> sireSlots(int unsired)
	{
		List<Slot> s = new ArrayList<>();
		int[] ids = {13262, 13273, 13265, 13274, 13275, 13276, 13277, 7979, 4151};
		for (int id : ids)
		{
			boolean got = id == 4151 || unsired > 0 && id == 13273;
			s.add(new Slot(id, id == 4151 ? 9 : id == 13273 ? unsired : 0, got));
		}
		return s;
	}

	private static Page sire(int kills, int unsired)
	{
		return CollectionLog.parse(List.of("<col=ff981f>Abyssal Sire</col>", "Obtained: <col=ffff00>"
			+ (unsired > 0 ? 2 : 1) + "/9</col>", "Abyssal Sire kills: <col=ffffff>" + kills + "</col>"),
			sireSlots(unsired)).get();
	}

	@Test
	public void readsTheSirePage()
	{
		Page p = sire(12, 3);
		assertEquals("Abyssal Sire", p.getTitle());
		assertEquals(12, p.getKillCounts().get("Abyssal Sire").intValue());
		assertEquals(9, p.getObtained().get(4151).intValue());
		Character c = new Character();
		assertTrue(CollectionLog.apply(p, c, table, 1).isChanged());
		Boss b = c.getBosses().get("Abyssal Sire");
		assertEquals(12, b.kc());
		assertEquals(3, b.received(13273));
		assertEquals(2, b.getLogObtained());
		assertFalse("the whip is not one of the Sire's notable drops", b.getLogged().containsKey(4151));
	}

	@Test
	public void importsAreIdempotent()
	{
		Character c = new Character();
		CollectionLog.apply(sire(12, 3), c, table, 1);
		assertFalse(CollectionLog.apply(sire(12, 3), c, table, 2).isChanged());
		assertFalse(CollectionLog.apply(sire(12, 3), c, table, 3).isChanged());
		assertEquals(3, c.getBosses().get("Abyssal Sire").received(13273));
	}

	@Test
	public void observedDropsAfterAnImportAreNeitherLostNorCountedTwice()
	{
		Character c = new Character();
		CollectionLog.apply(sire(12, 3), c, table, 1000);
		Boss b = c.getBosses().get("Abyssal Sire");
		b.setTrackedKills(1);
		Drop d = new Drop();
		d.setItemId(13273);
		d.setObservedKill(1);
		d.setTime(2000);
		b.getDrops().add(d);
		assertEquals("log 3 + seen 1", 4, b.received(13273));
		CollectionLog.apply(sire(13, 4), c, table, 3000);   // the log now shows the new one too
		assertEquals(4, b.received(13273));
		assertEquals("the observed drop is still on record", 1, b.getDrops().size());
		CollectionLog.apply(sire(13, 2), c, table, 4000);   // a stale or partial page never lowers a count
		assertEquals(4, b.received(13273));
	}

	@Test
	public void handEntriesAreReplacedByTheLogRatherThanAdded()
	{
		Character c = new Character();
		Boss b = c.boss("Abyssal Sire");
		Drop manual = new Drop();
		manual.setItemId(13273);
		manual.setManual(true);
		b.getDrops().add(manual);
		assertEquals(1, b.received(13273));
		CollectionLog.apply(sire(12, 3), c, table, 10);
		assertEquals(3, b.received(13273));
		assertEquals("the hand entry is kept, just not double counted", 1, b.getDrops().size());
	}

	@Test
	public void aHalfDrawnPageIsIgnored()
	{
		assertFalse(CollectionLog.parse(List.of("Abyssal Sire", "Obtained: 2/9", "Abyssal Sire kills: 12"),
			sireSlots(3).subList(0, 5)).isPresent());
		assertFalse(CollectionLog.parse(List.of("Abyssal Sire", "Obtained: 2/9", "Abyssal Sire kills: 12"),
			sireSlots(0)).isPresent());
	}

	@Test
	public void sharedItemsAreNotAssignedToTheBossFoughtMost()
	{
		List<Slot> slots = new ArrayList<>();
		slots.add(new Slot(12603, 1, true));
		slots.add(new Slot(27667, 0, false));
		Page p = CollectionLog.parse(List.of("Callisto and Artio", "Obtained: 1/2", "Callisto kills: 40",
			"Artio kills: 300"), slots).get();
		Character c = new Character();
		CollectionLog.apply(p, c, table, 1);
		assertEquals(1, UniqueCount.knownShared(c, 12603));
		assertEquals(0, c.getBosses().get("Artio").received(12603));
		assertEquals(0, c.getBosses().get("Callisto").received(12603));
	}

	@Test
	public void pickaxeAccountTotalAndKbdDropsAreSeparateAcrossImports()
	{
		Character c = new Character();
		int pick = 11920;
		assertTrue(table.shared(pick));
		Page kbd = CollectionLog.parse(List.of("King Black Dragon", "Obtained: 1/1", "King Black Dragon kills: 112"),
			List.of(new Slot(pick, 3, true))).get();
		Page other = CollectionLog.parse(List.of("Other collection log page", "Obtained: 1/1"),
			List.of(new Slot(pick, 3, true))).get();
		CollectionLog.apply(kbd, c, table, 100);
		CollectionLog.apply(other, c, table, 200);
		Boss b = c.boss("King Black Dragon");
		assertEquals(3, UniqueCount.knownShared(c, pick));
		assertEquals(0, b.observed(pick, false));
		assertEquals(0, b.received(pick));
		Drop d = new Drop();
		d.setItemId(pick);
		d.setTime(300);
		b.getDrops().add(d);
		assertEquals(4, UniqueCount.knownShared(c, pick));
		assertEquals(1, b.observed(pick, false));
		CollectionLog.apply(other, c, table, 400); // stale read must not swallow the observed drop
		assertEquals(4, UniqueCount.knownShared(c, pick));
		Page latest = CollectionLog.parse(List.of("Other collection log page", "Obtained: 1/1"),
			List.of(new Slot(pick, 4, true))).get();
		CollectionLog.apply(latest, c, table, 500);
		Character restored = new Gson().fromJson(new Gson().toJson(c), Character.class);
		assertEquals(4, UniqueCount.knownShared(restored, pick));
		assertEquals(1, restored.boss("King Black Dragon").observed(pick, false));
		assertEquals(0, UniqueCount.knownShared(new Character(), pick));
	}

	@Test
	public void olderSharedSnapshotsAreNotAddedTogetherOrAttributedToKbd()
	{
		Character c = new Character();
		c.boss("King Black Dragon").getLogged().put(11920, 3);
		c.boss("Chaos Elemental").getLogged().put(11920, 3);
		assertEquals(3, UniqueCount.knownShared(c, 11920));
		assertEquals(0, c.boss("King Black Dragon").observed(11920, false));
	}

	@Test
	public void bulkSearchImportsQuantitiesButDoesNotInventBossKillsOrSources()
	{
		Character c = new Character();
		Boss kbd = c.boss("King Black Dragon");
		kbd.setGameKc(112);
		int pick = 11920;
		com.feralenterprises.trashpanda.log.BulkLogScan scan =
			new com.feralenterprises.trashpanda.log.BulkLogScan(123);
		scan.accept(new Object[]{0, pick, 3});
		scan.accept(new Object[]{0, pick, 2}); // same item can appear more than once
		scan.accept(new Object[]{0, 11286, 1});
		scan.accept(new Object[]{0, 0, 6});
		assertFalse(scan.tick(123).isPresent());
		assertFalse(scan.tick(123).isPresent());
		assertEquals(2, CollectionLog.applyBulk(scan.tick(123).get(), c, table, 1000));
		assertEquals(3, UniqueCount.knownShared(c, pick));
		assertEquals(0, kbd.observed(pick, false));
		assertEquals(112, kbd.kc());
		assertFalse(kbd.logImported());
		assertEquals(0, CollectionLog.applyBulk(java.util.Map.of(pick, 1), c, table, 2000));
		assertEquals(3, UniqueCount.knownShared(c, pick));
		assertEquals(1000, c.getBulkLogRead());
		assertTrue(scan.tick(234).get().isEmpty());
	}
}
