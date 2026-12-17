package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.BossOdds.DryKind;
import com.feralenterprises.trashpanda.odds.BossOdds.Evidence;
import com.feralenterprises.trashpanda.odds.DropOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.google.gson.Gson;
import org.junit.Test;

/** Luck, expected drops and dry streaks are only computed from the kills the evidence covers. */
public class BossEvidenceTest
{
	private final Encounter zulrah;

	public BossEvidenceTest() throws Exception
	{
		zulrah = DropTable.load(new Gson()).find("Zulrah").get();
	}

	@Test
	public void unseenKillsAreNotCountedAsMisses()
	{
		Boss b = new Boss();
		b.setGameKc(1200);          // lifetime count from the game, but the plugin only watched 10 kills
		b.setTrackedKills(10);
		BossOdds o = BossOdds.of(zulrah, b);
		assertEquals(Evidence.PARTIAL, o.getEvidence());
		assertEquals(1200, o.getKc());
		assertEquals("luck is judged over the 10 watched kills", 10, o.getWindow());
		assertEquals(DropOdds.expected(zulrah.getDrops(), 10), o.getExpected(), 1e-12);
		assertTrue("10 kills without a drop is not 'bone dry'", o.getLuck() > 0.3);
		assertEquals(DryKind.AT_LEAST, o.getDryKind());
		assertEquals(10, o.getDry());
		assertEquals("the cumulative chance still uses the lifetime count",
			DropOdds.chanceAny(zulrah.getDrops(), 1200), o.getByKc(), 1e-12);
	}

	@Test
	public void aStreakIsExactWhenThePluginSawEveryKill()
	{
		Boss b = new Boss();
		b.setGameKc(10);
		b.setTrackedKills(10);
		assertEquals(DryKind.EXACT, BossOdds.of(zulrah, b).getDryKind());
	}

	@Test
	public void aDatedDropMakesTheStreakExact()
	{
		Boss b = new Boss();
		b.setGameKc(1200);
		b.setTrackedKills(50);
		Drop d = new Drop();
		d.setItemId(12922);
		d.setObservedKill(30);
		b.getDrops().add(d);
		BossOdds o = BossOdds.of(zulrah, b);
		assertEquals(DryKind.EXACT, o.getDryKind());
		assertEquals(20, o.getDry());
		assertEquals(1, o.getReceived());
	}

	@Test
	public void aCollectionLogMakesTheWholeHistoryCount()
	{
		Boss b = new Boss();
		b.setLogKc(1200);
		b.setLogRead(1);
		b.getLogged().put(12922, 2);
		BossOdds o = BossOdds.of(zulrah, b);
		assertEquals(Evidence.VERIFIED, o.getEvidence());
		assertEquals(1200, o.getWindow());
		assertEquals(2, o.getReceived());
		assertEquals("the log has no dates, so the streak is unknown", DryKind.UNKNOWN, o.getDryKind());

		Boss none = new Boss();
		none.setLogKc(300);
		none.setLogRead(1);
		BossOdds dry = BossOdds.of(zulrah, none);
		assertEquals("nothing ever received over a known history: exact", DryKind.EXACT, dry.getDryKind());
		assertEquals(300, dry.getDry());
	}

	@Test
	public void handEntriesDoNotCountTowardsLuck()
	{
		Boss b = new Boss();
		b.setTrackedKills(5);
		Drop d = new Drop();
		d.setItemId(12922);
		d.setManual(true);
		b.getDrops().add(d);
		BossOdds o = BossOdds.of(zulrah, b);
		assertEquals("received from before tracking is shown", 1, o.getRows().get(0).getReceived());
		assertEquals("but luck only weighs drops within the watched kills", 0, o.getReceived());
	}

	@Test
	public void nothingIsKnownBeforeAnyKill()
	{
		BossOdds o = BossOdds.of(zulrah, new Boss());
		assertEquals(Evidence.UNKNOWN, o.getEvidence());
		assertFalse(o.luckKnown());
		assertEquals(DryKind.UNKNOWN, o.getDryKind());
		assertTrue(o.getNextKill() > 0);
	}
}
