package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class ActivityTrackerTest
{
	private static final long MIN = 60_000;
	private final List<Session> done = new ArrayList<>();
	private final ActivityTracker t = new ActivityTracker(
		name -> name.equalsIgnoreCase("Vorkath") ? "Vorkath" : null, done::add, id -> 100, 5 * MIN, 30 * MIN, MIN);

	@Test
	public void inactivityPausesInsteadOfEnding()
	{
		t.xp("Woodcutting", 175, 1000, 0);
		t.xp("Woodcutting", 175, 1175, 2 * MIN);
		t.tick(8 * MIN);
		assertTrue(t.paused());
		assertTrue(done.isEmpty());
		t.xp("Woodcutting", 175, 1350, 10 * MIN);
		Session s = t.current().get();
		assertFalse(t.paused());
		assertEquals("paused time is left out of the elapsed time", 2 * MIN, s.elapsed());
		assertEquals(525, s.getXp().get("Woodcutting").longValue());
	}

	@Test
	public void aLongPauseEndsTheSession()
	{
		t.xp("Woodcutting", 175, 1000, 0);
		t.xp("Woodcutting", 175, 1175, 2 * MIN);
		t.tick(40 * MIN);
		assertFalse(t.current().isPresent());
		assertEquals(1, done.size());
		assertEquals(2 * MIN, done.get(0).elapsed());
	}

	@Test
	public void shortSessionsAreNotSaved()
	{
		t.xp("Fishing", 50, 50, 0);
		t.stop();
		assertTrue(done.isEmpty());
	}

	@Test
	public void anotherActivityNeedsSeveralSignalsWhileTheFirstIsGoing()
	{
		t.xp("Fishing", 50, 50, 0);
		t.xp("Fishing", 50, 100, 2 * MIN);
		t.xp("Cooking", 30, 30, 2 * MIN + 1000);
		assertEquals("Fishing", t.current().get().getLabel());
		t.xp("Cooking", 30, 60, 2 * MIN + 2000);
		t.xp("Cooking", 30, 90, 2 * MIN + 3000);
		Session now = t.current().get();
		assertEquals("Cooking", now.getLabel());
		assertEquals(90, now.getXp().get("Cooking").longValue());
		assertEquals("Fishing", done.get(0).getLabel());
	}

	@Test
	public void combatXpGoesToTheTargetAndBossesAreRecognised()
	{
		t.target("Vorkath", 0);
		t.xp("Ranged", 400, 400, 1000);
		t.xp("Hitpoints", 130, 130, 1000);
		Session s = t.current().get();
		assertEquals(Kind.BOSS, s.getKind());
		t.kill("Vorkath", 90_000);
		t.loot("Vorkath", Map.of(536, 2L), 5000, 90_000);
		s = t.current().get();
		assertEquals(1, s.getKills());
		assertEquals(5000, s.getValue());
	}

	@Test
	public void suppliesAreNetOfGearSwaps()
	{
		t.target("Vorkath", 0);
		t.xp("Ranged", 400, 400, 1000);
		t.inventory(Map.of(385, -1L), 2000);      // ate a shark
		t.inventory(Map.of(9185, -1L), 3000);     // equipped a crossbow
		t.inventory(Map.of(9185, 1L), 4000);      // and took it off again
		Session s = t.current().get();
		assertEquals(Long.valueOf(1), s.getUsed().get(385));
		assertFalse(s.getUsed().containsKey(9185));
		assertEquals(100, s.getCost());
		assertEquals("picked-up loot is not counted twice", 0, s.getValue());
	}

	@Test
	public void gatheringKeepsYieldAndIgnoresDrops()
	{
		t.xp("Fishing", 50, 50, 0);
		t.inventory(Map.of(335, 1L), 0);
		t.inventory(Map.of(335, -1L), 1000);      // dropped it: powerfishing is not a cost
		Session s = t.current().get();
		assertEquals(Long.valueOf(1), s.getItems().get(335));
		assertEquals(0, s.getCost());
	}

	@Test
	public void productionWeighsProductsAgainstMaterials()
	{
		t.xp("Fletching", 100, 100, 0);
		t.inventory(Map.of(1515, -1L, 859, 1L), 0);
		Session s = t.current().get();
		assertEquals(100, s.getCost());
		assertEquals(100, s.getValue());
	}

	@Test
	public void bankingKeepsTheSessionAndCountsTrips()
	{
		t.xp("Mining", 35, 35, 0);
		t.bank(true, MIN);
		assertEquals(State.BANKING, t.state(MIN + 1000));
		t.tick(MIN + 6 * MIN);
		assertFalse("an open bank never pauses the session", t.paused());
		t.bank(false, 8 * MIN);
		t.xp("Mining", 35, 70, 8 * MIN + 5000);
		Session s = t.current().get();
		assertEquals(1, s.getTrips());
		assertEquals(7 * MIN, s.getBankMs());
	}

	@Test
	public void activeTimeLeavesOutLongGaps()
	{
		t.xp("Mining", 35, 35, 0);
		t.xp("Mining", 35, 70, 10_000);
		t.xp("Mining", 35, 105, 20_000);
		t.xp("Mining", 35, 140, 3 * MIN);       // a two-and-a-half-minute gap: AFK, not active
		Session s = t.current().get();
		assertEquals(20_000, s.getActiveMs());
		assertEquals(3 * MIN, s.elapsed());
	}
}
