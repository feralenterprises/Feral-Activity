package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Item;
import org.junit.Test;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class NightmareRoomTest
{
	private static Sim inside()
	{
		Sim s = new Sim(id -> id == 2434 ? new PotionDoses.Vial("Prayer potion", 4)
			: id == 139 ? new PotionDoses.Vial("Prayer potion", 3) : null);
		s.login(new Character(), Map.of("Magic", 10), Map.of(2434, 1L, 385, 5L));
		s.service.npcTarget(NIGHTMARE_PHASE_01, "The Nightmare", s.now);
		s.service.nightmareRoom(true, s.now);
		s.chat("Your The Nightmare kill count is: 311.");
		return s;
	}

	@Test public void doseAndFoodDuringWaitStayOnOneTrip()
	{
		Sim s = inside();
		long start = s.now;
		s.pass(90_000);
		assertEquals(State.ACTIVE, s.service.tracker().state(s.now));
		assertEquals(90_000, s.live().elapsed());
		assertEquals(0, s.live().getActiveMs());
		s.inv.remove(2434);
		s.inv.put(139, 1L);
		s.service.inventory(new HashMap<>(s.inv), s.now);
		s.pass(48_000);
		s.item(385, -1);
		s.service.npcTarget(NIGHTMARE_TOTEM_2_READY, "Totem", s.now);
		s.gain("Magic", 50);
		s.service.npcTarget(NIGHTMARE_PHASE_01, "The Nightmare", s.now);
		s.chat("Your The Nightmare kill count is: 312.");
		assertEquals(start, s.live().getStart());
		assertEquals(2, s.live().getKills());
		assertEquals(1L, (long) s.live().getPotionDoses().get("Prayer potion"));
		assertEquals(2900, s.live().getCost());
		assertEquals(50, s.live().totalXp());
		assertTrue(s.data().getSessions().isEmpty());
		s.service.nightmareRoom(false, s.now);
		s.item(385, -1);
		assertNull(s.live());
		Character saved = s.roundTrip();
		assertEquals(1, saved.getSessions().size());
		assertEquals(2900, saved.getSessions().get(0).getCost());
		assertEquals(2, saved.getLifetime().getKills());
	}

	@Test public void areaAndTotemCannotCreateKills()
	{
		Sim s = new Sim().login(new Character(), Map.of(), Map.of());
		s.service.nightmareRoom(true, s.now);
		s.service.npcTarget(NIGHTMARE_TOTEM_1_READY, "Totem", s.now);
		s.service.reportLoot(NIGHTMARE_TOTEM_1_READY, "The Nightmare", Map.of(995, 1L), s.now, true);
		assertNull(s.live());
		assertTrue(NightmareRoom.marker(NIGHTMARE_ENTRY_CLOSED_03, 9));
		assertTrue(NightmareRoom.marker(NIGHTMARE_TOTEM_4_DORMANT, 15));
		assertFalse(NightmareRoom.marker(NIGHTMARE_ENTRY_READY, 55));
		assertFalse(NightmareRoom.marker(NIGHTMARE_PET, 1));
	}

	@Test public void droppedFoodAndBankTransfersAreFree()
	{
		Sim s = inside();
		s.pass(59_000);
		s.service.inventoryOption(0, new Item(385, 1), "Drop", s.now);
		s.item(385, -1);
		assertEquals(0, s.live().getCost());
		s.service.bank(true, s.now);
		s.item(385, -1);
		assertEquals(0, s.data().getSessions().get(0).getCost());
	}

	@Test public void changingBossOrWorldReleasesWait()
	{
		Sim s = inside();
		s.service.npcTarget(NIGHTMARE_CHALLENGE_PHASE_01, "Phosani's Nightmare", s.now);
		s.service.npcTarget(NIGHTMARE_TOTEM_1_READY, "Totem", s.now);
		s.pass(25_000);
		assertEquals("Phosani's Nightmare", s.live().getEncounter());
		assertTrue(s.service.tracker().paused());
		s = inside();
		s.service.worldChanged();
		s.pass(25_000);
		assertTrue(s.service.tracker().paused());
	}
}
