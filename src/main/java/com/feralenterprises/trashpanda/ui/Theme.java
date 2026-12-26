package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import java.util.Set;

/** Which drops are worth making a fuss about, and which boss an encounter belongs to. */
public final class Theme
{
	private static DropTable table;
	/** Pets commoner than 1/1,000: Huberte, Nexling, Little nightmare, Pet chaos elemental, Skotos. */
	private static final Set<Integer> COMMON_PETS = Set.of(30152, 26348, 24491, 11995, 21273);

	private Theme()
	{
	}

	public static void load(DropTable drops)
	{
		table = drops;
	}

	/** Worth a million or more, a pet, or 1/1,000 or rarer. An unread price is -1 and never makes a drop big. */
	static boolean big(String encounter, int item, long price)
	{
		return price >= 1_000_000 || COMMON_PETS.contains(item) || table != null && table.find(encounter).flatMap(e -> e.drop(item))
			.map(d -> d.perKill() <= 0.001).orElse(false);
	}

	/** The name in the drop table for whatever the game called it. */
	static String encounter(String name)
	{
		return table == null ? name : table.find(name).map(DropTable.Encounter::getEncounter).orElse(name);
	}
}
