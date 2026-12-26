package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.Tidy;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.IntToLongFunction;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class TidyTest
{
	private static final int STAFF = 29594, BLUDGEON = 13263, WHIP = 4151, CAPE = 6570, PLATE = 1127, KARAMBWAN = 3144, SHARK = 385, DOSE = 143, COINS = 995, HERB = 207, ORE = 451;
	private static final IntPredicate GEAR = Set.of(STAFF, BLUDGEON, WHIP, CAPE, PLATE)::contains;
	private static final Map<Integer, Long> PRICES = Map.of(STAFF, 33_000_000L, BLUDGEON, 9_000_000L, WHIP, 1_500_000L, PLATE, 38_000L, KARAMBWAN, 500L, SHARK, 800L, DOSE, 2_000L, HERB, 7_000L, ORE, 11_000L);
	private static final IntToLongFunction PRICE = id -> PRICES.getOrDefault(id, -1L);

	private static Session fight(long cost, Map<Integer, Long> used)
	{
		Session s = new Session();
		s.setKind(Kind.BOSS);
		s.setLabel("Tormented Demons");
		s.setKey("boss:Tormented Demons");
		s.setStart(1_000_000);
		s.setEnd(4_600_000);
		s.setKills(38);
		s.setValue(33_868_797);
		s.setCost(cost);
		s.getUsed().putAll(used);
		return s;
	}

	private static Session skill(String name, Map<Integer, Long> used, Map<Integer, Long> items, long value, long cost)
	{
		Session s = fight(cost, used);
		s.setKind(Kind.SKILLING);
		s.setLabel(name);
		s.setKey("skill:" + name);
		s.setSubject(name);
		s.setKills(0);
		s.setValue(value);
		s.getItems().putAll(items);
		s.getXp().put(name, 7_500L);
		return s;
	}

	@Test public void aStaffIsNotSomethingYouEat()
	{
		Session s = fight(33_212_000, Map.of(STAFF, 1L, KARAMBWAN, 20L));
		s.getPotionDoses().put("Prayer potion", 66L);
		s.getPotionIcons().put("Prayer potion", DOSE);
		Session fixed = Tidy.trip(s, GEAR, PRICE);
		assertEquals(Map.of(KARAMBWAN, 20L), fixed.getUsed());
		assertEquals("what is left of the cost is what was really used", 212_000, fixed.getCost());
		assertEquals(s.getValue(), fixed.getValue());
		assertEquals(38, fixed.getKills());
		assertTrue("the old trip is shared with the save, so it stays as it was", s.getUsed().containsKey(STAFF));
		assertNull("once is enough", Tidy.trip(fixed, GEAR, PRICE));
	}

	@Test public void aPriceThatMovedDoesNotLeaveAStrangeCost()
	{
		assertEquals("cheaper now", 10_000, Tidy.trip(fight(38_000_000, Map.of(STAFF, 1L, KARAMBWAN, 20L)), GEAR, PRICE).getCost());
		assertEquals("dearer now", 10_000, Tidy.trip(fight(30_000_000, Map.of(STAFF, 1L, KARAMBWAN, 20L)), GEAR, PRICE).getCost());
		assertEquals(0, Tidy.trip(fight(9_200_000, Map.of(BLUDGEON, 1L)), GEAR, PRICE).getCost());
		assertEquals("never more than before", 9_000, Tidy.trip(fight(9_000, Map.of(BLUDGEON, 1L, SHARK, 100L)), GEAR, PRICE).getCost());
	}

	@Test public void whatADeathTookMayReallyBeGone()
	{
		Session s = fight(9_004_000, Map.of(BLUDGEON, 1L, SHARK, 5L));
		s.setDeaths(1);
		assertNull(Tidy.trip(s, GEAR, PRICE));
		assertNull("nothing wrong with food", Tidy.trip(fight(4_000, Map.of(SHARK, 5L)), GEAR, PRICE));
	}

	@Test public void anOutfitIsNotAMaterialButAnAlchedPlatebodyIs()
	{
		Session s = skill("Crafting", Map.of(WHIP, 2L, CAPE, 1L, PLATE, 2L), Map.of(WHIP, 1L, PLATE, 1L, KARAMBWAN, 4L), 1_540_000, 3_076_000);
		Session fixed = Tidy.trip(s, GEAR, PRICE);
		assertTrue(fixed.getUsed().isEmpty());
		assertEquals(Map.of(KARAMBWAN, 4L), fixed.getItems());
		assertEquals(0, fixed.getCost());
		assertEquals(2_000, fixed.getValue());
		assertNull("one or two kinds can be what the skill is done with", Tidy.trip(skill("Magic", Map.of(PLATE, 2L, WHIP, 1L), Map.of(), 0, 1), GEAR, PRICE));
		assertNull("many of one kind as well", Tidy.trip(skill("Magic", Map.of(PLATE, 900L, WHIP, 1L, CAPE, 1L), Map.of(), 0, 1), GEAR, PRICE));
		assertNull("coins came back for them", Tidy.trip(skill("Magic", Map.of(WHIP, 1L, CAPE, 1L, PLATE, 1L), Map.of(COINS, 90_000L), 90_000, 1), GEAR, PRICE));
	}

	@Test public void nobodyMinesHerbs()
	{
		Session s = skill("Mining", Map.of(), Map.of(HERB, 100L, ORE, 10L), 810_000, 0);
		Session fixed = Tidy.trip(s, GEAR, PRICE);
		assertEquals(Map.of(ORE, 10L), fixed.getItems());
		assertEquals(110_000, fixed.getValue());
		assertNull(Tidy.trip(skill("Herblore", Map.of(), Map.of(HERB, 100L), 700_000, 0), GEAR, PRICE));
	}

	@Test public void theTotalsFollow()
	{
		Character c = new Character();
		Session fine = fight(4_000, Map.of(SHARK, 5L)), mining = skill("Mining", Map.of(), Map.of(HERB, 100L, ORE, 10L), 810_000, 0);
		c.finish(fine, 100);
		c.finish(mining, 100);
		assertEquals(1, c.replace(s -> Tidy.trip(s, GEAR, PRICE)));
		assertSame("an ordinary trip is the very same one", fine, c.getSessions().get(0));
		assertNotSame(mining, c.getSessions().get(1));
		assertEquals(110_000, c.getActivities().get("skill:Mining").getValue());
		assertEquals(33_868_797 + 110_000, c.getLifetime().getValue());
		c.setTidied(Tidy.VERSION);
		assertEquals("remembered with the record", Tidy.VERSION, c.snapshot().getTidied());
	}
}
