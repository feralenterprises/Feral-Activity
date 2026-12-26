package com.feralenterprises.trashpanda.tracker;

import com.feralenterprises.trashpanda.odds.DropTable;
import java.util.Set;

/** A specific activity owns only the skills it can train. Other gains still use the normal switch rules. */
public enum Activity
{
	HERBIBOAR("Herbiboar", "Hunter", "Herblore"),
	BOLTS("Bolt enchanting", "Magic"),
	GEMS("Gem cutting", "Crafting"),
	WINTERTODT("Wintertodt", "Firemaking", "Woodcutting", "Fletching", "Construction", "Herblore"),
	TEMPOROSS("Tempoross", "Fishing", "Cooking", "Construction", "Strength"),
	RIFT("Guardians of the Rift", "Runecraft", "Mining", "Crafting", "Agility"),
	MOTHERLODE("Motherlode Mine", "Mining", "Smithing"),
	HOMES("Mahogany Homes", "Construction"),
	SEPULCHRE("Hallowed Sepulchre", "Agility", "Thieving", "Construction", "Magic", "Prayer", "Ranged"),
	PYRAMID("Pyramid Plunder", "Thieving"),
	ASSAULT("Barbarian Assault", true),
	NMZ("Nightmare Zone", true),
	PEST("Pest Control", true, "Construction"),
	FOUNDRY("Giants' Foundry", "Smithing"),
	TITHE("Tithe Farm", "Farming"),
	CASTLE("Castle Wars", true),
	SOUL("Soul Wars", true, "Prayer"),
	TOTEMS("Vale Totems", "Fletching", "Woodcutting"),
	BREWING("Trouble Brewing", "Cooking", "Crafting", "Firemaking", "Woodcutting"),
	TRAWLER("Fishing Trawler", "Fishing", "Construction", "Woodcutting"),
	ROGUES("Rogues' Den", "Thieving", "Agility"),
	BLAST("Blast Furnace", "Smithing", "Agility", "Firemaking", "Strength", "Crafting"),
	GARDEN("Sorceress's Garden", "Farming", "Thieving"),
	LMS("Last Man Standing", true),
	MTA("Mage Training Arena", "Magic"),
	CHOMPY("Chompy bird hunting", true, "Cooking"),
	VOLCANIC("Volcanic Mine", "Mining", "Firemaking", "Crafting"),
	SALVAGE("Sailing · Salvaging", "Sailing"),
	COURIER("Sailing · Courier", "Sailing"),
	BOUNTY("Sailing · Bounty", true, "Sailing"),
	TRIALS("Sailing · Trials", "Sailing"),
	CHARTING("Sailing · Charting", "Sailing"),
	TRAWLING("Sailing · Trawling", "Sailing", "Fishing"),
	RAEUN("Prison of Ræun", "Thieving", "Agility"),
	CHAMBERS("Chambers of Xeric", true, "Farming", "Herblore", "Cooking", "Fishing", "Hunter", "Thieving",
		"Woodcutting", "Mining", "Agility", "Construction"),
	THEATRE("Theatre of Blood", true),
	TOMBS("Tombs of Amascut", true, "Mining", "Agility"),
	GAUNTLET("The Gauntlet", true, "Fishing", "Cooking", "Woodcutting", "Mining", "Herblore", "Crafting");

	public final String label;
	public final String key;
	public final boolean combat;
	private final Set<String> skills;

	Activity(String label, String... skills)
	{
		this(label, false, skills);
	}

	Activity(String label, boolean combat, String... skills)
	{
		this.label = label;
		this.key = "activity:" + DropTable.slug(label);
		this.combat = combat;
		this.skills = Set.of(skills);
	}

	public boolean accepts(String skill)
	{
		return skills.contains(skill) || combat && ActivityTracker.COMBAT_SKILLS.contains(skill);
	}
}
