package com.feralenterprises.trashpanda;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.google.gson.Gson;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import org.junit.Test;

public class DropTableTest
{
	private final DropTable table;

	public DropTableTest() throws Exception
	{
		table = DropTable.load(new Gson());
	}

	@Test
	public void everyRateIsAValidProbability()
	{
		assertTrue(table.getEncounters().size() >= 60);
		Set<String> names = new HashSet<>();
		for (Encounter e : table.getEncounters())
		{
			assertTrue("duplicate " + e.getEncounter(), names.add(DropTable.key(e.getEncounter())));
			assertFalse(e.getEncounter(), e.getDrops().isEmpty());
			assertNotNull(e.getWiki());
			Map<String, Double> groups = new HashMap<>();
			Map<String, Integer> rolls = new HashMap<>();
			for (Drop d : e.getDrops())
			{
				assertTrue(d.getName(), d.getId() > 0);
				assertTrue(d.getName(), d.perRoll() > 0 && d.perRoll() <= 1);
				groups.merge(d.getGroup(), d.perRoll(), Double::sum);
				Integer before = rolls.put(d.getGroup(), d.getRolls());
				assertTrue("rolls differ in " + d.getGroup(), before == null || before == d.getRolls());
			}
			groups.forEach((g, p) -> assertTrue(e.getEncounter() + " " + g, p <= 1 + 1e-9));
		}
	}

	@Test
	public void everyBossHasAPortrait()
	{
		for (Encounter e : table.getEncounters())
		{
			String path = "/com/feralenterprises/trashpanda/portraits/" + DropTable.slug(e.getBoss()) + ".png";
			assertNotNull(e.getBoss(), DropTable.class.getResource(path));
		}
	}

	@Test
	public void gameNamesFindTheirEncounter()
	{
		assertEquals("Grotesque Guardians", name("Dusk"));
		assertEquals("Hueycoatl", name("The Hueycoatl"));
		assertEquals("Vet'ion", name("Vet'ion"));
		assertEquals("K'ril Tsutsaroth", name("K'ril Tsutsaroth"));
		assertEquals("Tormented Demons", name("Tormented Demon"));
		assertEquals("Demonic Gorillas", name("Demonic gorilla"));
		assertEquals("Barrows", name("Barrows"));
		assertEquals("The Nightmare", name("Nightmare"));
		assertEquals("Phosani's Nightmare", name("Phosani's Nightmare"));
		assertEquals("Royal Titans", name("Branda the Fire Queen"));
		assertFalse(table.find("Goblin").isPresent());
	}

	@Test
	public void lunarChestLootFindsItsMoon()
	{
		assertEquals("Blood Moon", table.encounterForLoot("Lunar Chest", 28997).get().getEncounter());
		assertFalse(table.encounterForLoot("Lunar Chest", 995).isPresent());
	}

	@Test
	public void killCountMessagesAreRead()
	{
		check("Your Vorkath kill count is: 1,234.", "Vorkath", 1234);
		check("Your Barrows chest count is: 52.", "Barrows", 52);
		check("Your K'ril Tsutsaroth kill count is: 7.", "K'ril Tsutsaroth", 7);
		check("Your Grotesque Guardians kill count is: 90.", "Grotesque Guardians", 90);
		assertFalse(ActivityService.COUNT.matcher("You have a funny feeling like you're being followed.").find());
	}

	private void check(String message, String encounter, int kc)
	{
		Matcher m = ActivityService.COUNT.matcher(message);
		assertTrue(message, m.find());
		assertEquals(encounter, name(m.group("name").replaceFirst(" (kill|chest)$", "")));
		assertEquals(kc, Integer.parseInt(m.group("n").replace(",", "")));
	}

	private String name(String game)
	{
		return table.find(game).map(Encounter::getEncounter).orElse(null);
	}
}
