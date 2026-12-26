package com.feralenterprises.trashpanda.tracker;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Superior Slayer monsters count towards the same task, so they stay in the trip for the monster they replace. */
public final class Superiors
{
	private static final Map<String, List<String>> NORMAL = new HashMap<>();

	static
	{
		add("Crushing hand", "Crawling hand");
		add("Chasm crawler", "Cave crawler");
		add("Screaming banshee", "Banshee");
		add("Screaming twisted banshee", "Twisted banshee");
		add("Giant rockslug", "Rockslug");
		add("Cockathrice", "Cockatrice", "Moonlight cockatrice");
		add("Flaming pyrelord", "Pyrefiend");
		add("Infernal pyrelord", "Pyrelord");
		add("Monstrous basilisk", "Basilisk");
		add("Malevolent mage", "Infernal mage");
		add("Insatiable bloodveld", "Bloodveld");
		add("Insatiable mutated bloodveld", "Mutated bloodveld");
		add("Dire gryphon", "Gryphon");
		add("Vitreous jelly", "Jelly");
		add("Vitreous warped jelly", "Warped jelly");
		add("Vitreous chilled jelly", "Chilled jelly");
		add("Spiked turoth", "Turoth");
		add("Mutated terrorbird", "Warped terrorbird");
		add("Mutated tortoise", "Warped tortoise");
		add("Cave abomination", "Cave horror");
		add("Abhorrent spectre", "Aberrant spectre");
		add("Repugnant spectre", "Deviant spectre");
		add("Basilisk sentinel", "Basilisk knight");
		add("Shadow wyrm", "Wyrm");
		add("Magma strykewyrm", "Lava strykewyrm");
		add("Choke devil", "Dust devil");
		add("King kurask", "Kurask");
		add("Blood-starved venator", "Venator");
		add("Marble gargoyle", "Gargoyle");
		add("Ancient custodian", "Elder custodian stalker");
		add("Elder aquanite", "Aquanite");
		add("Nechryarch", "Nechryael", "Greater nechryael");
		add("Guardian drake", "Drake");
		add("Greater abyssal demon", "Abyssal demon");
		add("Night beast", "Dark beast");
		add("Dreadborn araxyte", "Araxyte");
		add("Nuclear smoke devil", "Smoke devil");
		add("Colossal hydra", "Hydra");
	}

	private Superiors()
	{
	}

	private static void add(String superior, String... normal)
	{
		NORMAL.put(superior.toLowerCase(Locale.ROOT), List.of(normal));
	}

	/** The normal monster's name, preferring the one already being fought. Other names are returned unchanged. */
	public static String normal(String name, String fighting)
	{
		List<String> choices = name == null ? null : NORMAL.get(name.trim().toLowerCase(Locale.ROOT));
		if (choices == null)
		{
			return name;
		}
		for (String choice : choices)
		{
			if (choice.equalsIgnoreCase(fighting))
			{
				return fighting;
			}
		}
		return choices.get(0);
	}
}
