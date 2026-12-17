package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.odds.DropOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.google.gson.Gson;
import java.util.List;
import org.junit.Test;

public class DropOddsTest
{
	private static DropTable table() throws Exception
	{
		return DropTable.load(new Gson());
	}

	private static Encounter encounter(String name) throws Exception
	{
		return table().find(name).orElseThrow(() -> new AssertionError(name));
	}

	private static Drop drop(Encounter e, int id)
	{
		return e.drop(id).orElseThrow(() -> new AssertionError(id));
	}

	@Test
	public void singleDropMatchesTheClosedForm() throws Exception
	{
		Drop jar = drop(encounter("Zulrah"), 12936); // Jar of swamp, 1/3000
		double expected = 1 - Math.pow(1 - 1 / 3000d, 3000);
		assertEquals(expected, DropOdds.chanceAny(List.of(jar), 3000), 1e-12);
		assertEquals(0, DropOdds.chanceAny(List.of(jar), 0), 0);
	}

	@Test
	public void exclusiveRollsAreNotTreatedAsIndependent() throws Exception
	{
		Encounter zulrah = encounter("Zulrah");
		Drop fang = drop(zulrah, 12922);
		Drop visage = drop(zulrah, 12927);
		// Same group, two rolls a kill: P(none on a kill) = (1 - 2/1024)^2.
		double none = Math.pow(1 - 2 / 1024d, 2);
		assertEquals(1 - none, DropOdds.chanceAny(List.of(fang, visage), 1), 1e-12);
		assertEquals(2 * 2 / 1024d, DropOdds.expected(List.of(fang, visage), 1), 1e-12);
	}

	@Test
	public void completionUsesInclusionExclusion() throws Exception
	{
		Encounter rex = encounter("Dagannoth Rex");
		Drop berserker = drop(rex, 6737);
		Drop warrior = drop(rex, 6735);
		long n = 300;
		double a = Math.pow(1 - 1 / 128d, n);
		double both = Math.pow(1 - 2 / 128d, n);
		assertEquals(1 - 2 * a + both, DropOdds.chanceAll(List.of(berserker, warrior), n), 1e-12);
	}

	@Test
	public void killsForReachesTheTarget() throws Exception
	{
		Drop jar = drop(encounter("Zulrah"), 12936);
		long half = DropOdds.killsFor(List.of(jar), 0.5);
		assertTrue(DropOdds.chanceAny(List.of(jar), half) >= 0.5);
		assertTrue(DropOdds.chanceAny(List.of(jar), half - 1) < 0.5);
		assertEquals(2080, half);
	}

	@Test
	public void luckIsAPoissonMidPercentile()
	{
		assertEquals(0.5 * Math.exp(-1), DropOdds.luck(0, 1), 1e-12);
		assertEquals(Math.exp(-1) * 1.5, DropOdds.luck(1, 1), 1e-12);
		assertEquals(0.5, DropOdds.luck(0, 0), 0);
		assertTrue(DropOdds.luck(10, 1) > 0.999);
		assertTrue(DropOdds.luck(0, 30) < 1e-9);
		assertEquals("On rate", DropOdds.luckLabel(0.5));
		assertEquals("Bone dry", DropOdds.luckLabel(0.01));
	}

	@Test
	public void dryChanceIsTheChanceOfNone() throws Exception
	{
		Drop jar = drop(encounter("Zulrah"), 12936);
		assertEquals(Math.pow(1 - 1 / 3000d, 6000), DropOdds.dryChance(List.of(jar), 6000), 1e-12);
	}
}
