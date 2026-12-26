package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import static com.feralenterprises.trashpanda.ScenarioTest.*;
import static org.junit.Assert.*;

@RunWith(Parameterized.class)
public class EncounterTransferTest
{
	@Parameterized.Parameters(name = "{0}")
	public static List<Object[]> encounters() throws IOException
	{
		List<Object[]> rows = new ArrayList<>();
		for (DropTable.Encounter encounter : DropTable.load(new Gson()).getEncounters())
		{
			rows.add(new Object[]{encounter.getEncounter(), encounter.getKcUnit() != null});
		}
		return rows;
	}

	private final String name;
	private final boolean chest;

	public EncounterTransferTest(String name, boolean chest)
	{
		this.name = name;
		this.chest = chest;
	}

	/** Replay standard accounting for each catalogue entry, independent of its live phase detection. */
	@Test
	public void lootAndCostsStayWithTheEncounter()
	{
		Sim s = new Sim().login(new Character(), Map.of(), Map.of(SHARK, 1L));
		s.service.tracker().confirmedFight(name, s.now);
		s.item(SHARK, -1);
		Map<Integer, Long> loot = Map.of(COINS, 800L, SHARK, 1L);
		if (chest)
		{
			s.chat("Your " + name + " chest count is: 100.");
			s.service.chestLoot(name.endsWith(" Moon") ? "Lunar Chest" : name, loot, s.now);
		}
		else
		{
			s.service.npcLoot(name, loot, s.now);
			s.chat("Your " + name + " kill count is: 100.");
			s.service.chestLoot(name, loot, s.now); // the Loot Tracker copy of an NPC event
		}
		s.service.take(SHARK, s.now);
		s.item(SHARK, 1);
		s.service.take(COINS, s.now);
		s.item(COINS, 800);
		s.service.inventoryOption(1, new Item(COINS, 800), "Drop", s.now);
		s.item(COINS, -800);
		s.service.serviceScreen(InterfaceID.MISC_COLLECTION, true);
		s.item(200, 109);
		s.service.serviceScreen(InterfaceID.MISC_COLLECTION, false);
		s.service.serviceScreen(InterfaceID.DECANT, true);
		s.item(2435, 2);
		s.service.serviceScreen(InterfaceID.DECANT, false);
		assertEquals(Presentation.BOSS, Presentation.of(s.live()));
		assertEquals(name, s.live().getEncounter());
		assertEquals(1, s.live().getKills());
		assertEquals(1, s.data().boss(name).getTrackedKills());
		assertEquals(100, s.data().boss(name).getGameKc());
		assertEquals(loot, s.live().getItems());
		assertEquals(1700, s.live().getValue());
		assertEquals(1700, s.data().boss(name).getLootValue());
		assertEquals(Map.of(SHARK, 1L), s.live().getUsed());
		assertEquals(900, s.live().getCost());
	}
}
