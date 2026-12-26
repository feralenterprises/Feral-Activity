package com.feralenterprises.trashpanda;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.HitsplatApplied;
import org.junit.Test;
import static com.feralenterprises.trashpanda.CallbackReplay.*;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class RoomEventTest
{
	@Test public void roomSurvivesDespawnThenEndsWhenPlayerLeaves()
	{
		NightmareRoom room = new NightmareRoom();
		List<NPC> npcs = new ArrayList<>();
		WorldPoint[] here = {new WorldPoint(100, 100, 0)};
		IndexedObjectSet<?> pool = fake(IndexedObjectSet.class, (m,a) -> npcs.iterator());
		WorldView view = fake(WorldView.class, (m,a) -> pool);
		Player me = fake(Player.class, (m,a) -> m.equals("getWorldView") ? view : here[0]);
		assertFalse(room.inside(me));
		npcs.add(fake(NPC.class, (m,a) -> m.equals("getId") ? NIGHTMARE_PHASE_01 : new WorldPoint(108, 104, 0)));
		assertTrue(room.inside(me));
		npcs.clear();
		for (int i=0; i<100; i++) assertTrue(room.inside(me));
		here[0] = new WorldPoint(400, 400, 0);
		npcs.add(fake(NPC.class, (m,a) -> m.equals("getId") ? NIGHTMARE_ENTRY_READY : new WorldPoint(402, 403, 0)));
		assertTrue(room.inside(me));
		here[0] = new WorldPoint(3200, 3200, 0);
		for (int i=0; i<3; i++) room.inside(me);
		assertFalse(room.inside(me));
		room.clear();
		assertFalse(room.inside(me));
	}

	private static void splat(int id, int amount, boolean mine)
	{
		npcID = id;
		HitsplatApplied e = new HitsplatApplied();
		e.setActor(target);
		e.setHitsplat(fake(Hitsplat.class, (m,a) -> {
			if (m.equals("isMine")) return mine;
			if (m.equals("isOthers")) return !mine;
			if (m.equals("getAmount")) return amount;
			throw new AssertionError(m);
		}));
		plugin.onHitsplatApplied(e);
	}

	@Test public void realCallbackPathPreservesPeerDamageWithoutStartingAFight() throws Exception
	{
		start();
		splat(NEX, 3000, false);
		assertNull(s.live());
		splat(NEX_DEFLECT, 800, true);
		splat(NEX_BLOODMAGE, 100, true);
		splat(NEX_PRISON_BLOOD_REAVER_BOSS, 100, true);
		chat("Your Nex kill count is: 20.");
		assertEquals(.25, s.data().boss("Nex").getTeamOdds().averageShare("Nex"), 1e-10);
		assertEquals(1, s.live().getKills());
	}
}
