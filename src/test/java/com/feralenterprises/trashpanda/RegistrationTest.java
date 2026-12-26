package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.ui.SessionOutputChecks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;
import net.runelite.api.gameval.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import static org.junit.Assert.*;

/** Independent fixtures. Exercise service entry points without preselecting a tracker session. */
@RunWith(Parameterized.class)
public class RegistrationTest
{
	@Parameterized.Parameters(name = "{0}")
	public static List<Object[]> entries()
	{
		List<Object[]> rows = new ArrayList<>();
		for (Skill skill : Skill.values())
		{
			if (skill != Skill.OVERALL)
			{
				rows.add(new Object[]{skill.getName(), skill.getName(), "skill", -1, ""});
			}
		}
		rows.add(new Object[]{"Vorkath", "Magic", "boss", NpcID.VORKATH, "Vorkath"});
		rows.add(new Object[]{"Zulrah", "Magic", "boss", NpcID.SNAKEBOSS_BOSS_RANGED, "Zulrah"});
		rows.add(new Object[]{"Scurrius", "Magic", "boss", NpcID.RAT_BOSS_NORMAL, "Scurrius"});
		rows.add(new Object[]{"Giant Mole", "Magic", "boss", NpcID.MOLE_GIANT, "Giant Mole"});
		rows.add(new Object[]{"Sarachnis", "Magic", "boss", NpcID.SARACHNIS, "Sarachnis"});
		rows.add(new Object[]{"Phantom Muspah", "Magic", "boss", NpcID.MUSPAH, "Phantom Muspah"});
		rows.add(new Object[]{"Grotesque Guardians", "Magic", "boss", NpcID.GARGBOSS_DAWN_PHASE1, "Dawn"});
		rows.add(new Object[]{"Dagannoth Rex", "Magic", "boss", NpcID.DAGCAVE_MELEE_BOSS, "Dagannoth Rex"});
		rows.add(new Object[]{"Dagannoth Prime", "Magic", "boss", NpcID.DAGCAVE_MAGIC_BOSS, "Dagannoth Prime"});
		rows.add(new Object[]{"Dagannoth Supreme", "Magic", "boss", NpcID.DAGCAVE_RANGED_BOSS, "Dagannoth Supreme"});
		rows.add(new Object[]{"Amoxliatl", "Magic", "boss", NpcID.AMOXLIATL, "Amoxliatl"});
		rows.add(new Object[]{"Hueycoatl", "Magic", "boss", NpcID.HUEY_HEAD, "The Hueycoatl"});
		rows.add(new Object[]{"Brutus", "Magic", "boss", NpcID.COWBOSS, "Brutus"});
		rows.add(new Object[]{"Kalphite Queen", "Magic", "boss", NpcID.KALPHITE_QUEEN, "Kalphite Queen"});
		rows.add(new Object[]{"Corporeal Beast", "Magic", "boss", NpcID.CORP_BEAST, "Corporeal Beast"});
		rows.add(new Object[]{"General Graardor", "Magic", "boss", NpcID.GODWARS_BANDOS_AVATAR, "General Graardor"});
		rows.add(new Object[]{"Kree'arra", "Magic", "boss", NpcID.GODWARS_ARMADYL_AVATAR, "Kree'arra"});
		rows.add(new Object[]{"Commander Zilyana", "Magic", "boss", NpcID.GODWARS_SARADOMIN_AVATAR, "Commander Zilyana"});
		rows.add(new Object[]{"K'ril Tsutsaroth", "Magic", "boss", NpcID.GODWARS_ZAMORAK_AVATAR, "K'ril Tsutsaroth"});
		rows.add(new Object[]{"Cerberus", "Magic", "boss", NpcID.CERBERUS_ATTACKING, "Cerberus"});
		rows.add(new Object[]{"Alchemical Hydra", "Magic", "boss", NpcID.HYDRABOSS, "Alchemical Hydra"});
		rows.add(new Object[]{"Kraken", "Magic", "boss", NpcID.SLAYER_KRAKEN_BOSS, "Kraken"});
		rows.add(new Object[]{"Thermonuclear smoke devil", "Magic", "boss", NpcID.SMOKE_DEVIL_BOSS, "Thermonuclear smoke devil"});
		rows.add(new Object[]{"Abyssal Sire", "Magic", "boss", NpcID.ABYSSALSIRE_SIRE_WANDERING, "Abyssal Sire"});
		rows.add(new Object[]{"Araxxor", "Magic", "boss", NpcID.ARAXXOR, "Araxxor"});
		rows.add(new Object[]{"Duke Sucellus", "Magic", "boss", NpcID.DUKE_SUCELLUS_AWAKE, "Duke Sucellus"});
		rows.add(new Object[]{"Vardorvis", "Magic", "boss", NpcID.VARDORVIS, "Vardorvis"});
		rows.add(new Object[]{"The Leviathan", "Magic", "boss", NpcID.LEVIATHAN, "The Leviathan"});
		rows.add(new Object[]{"The Whisperer", "Magic", "boss", NpcID.WHISPERER, "The Whisperer"});
		rows.add(new Object[]{"Royal Titans", "Magic", "boss", NpcID.RT_FIRE_QUEEN, "Branda the Fire Queen"});
		rows.add(new Object[]{"Yama", "Magic", "boss", NpcID.YAMA, "Yama"});
		rows.add(new Object[]{"Phosani's Nightmare", "Magic", "boss", NpcID.NIGHTMARE_CHALLENGE_PHASE_01, "Phosani's Nightmare"});
		rows.add(new Object[]{"Skotizo", "Magic", "boss", NpcID.CATA_BOSS, "Skotizo"});
		rows.add(new Object[]{"Shellbane gryphon", "Magic", "boss", NpcID.GRYPHON_BOSS, "Shellbane gryphon"});
		rows.add(new Object[]{"Deranged archaeologist", "Magic", "boss", NpcID.FOSSIL_CRAZY_ARCHAEOLOGIST, "Deranged archaeologist"});
		rows.add(new Object[]{"Maggot King", "Magic", "boss", NpcID.MAGGOT_KING, "Maggot King"});
		rows.add(new Object[]{"Mad Angel", "Magic", "boss", NpcID.MAD_ANGEL, "Mad Angel"});
		rows.add(new Object[]{"Hespori", "Magic", "boss", NpcID.HESPORI, "Hespori"});
		rows.add(new Object[]{"Tormented Demons", "Magic", "boss", NpcID.TORMENTED_DEMON_1, "Tormented Demon"});
		rows.add(new Object[]{"Demonic Gorillas", "Magic", "boss", NpcID.MM2_DEMON_GORILLA_1_MELEE, "Demonic gorilla"});
		rows.add(new Object[]{"Lizardman Shamans", "Magic", "boss", NpcID.ZEAH_LIZARDSHAMAN_1, "Lizardman shaman"});
		rows.add(new Object[]{"Callisto", "Magic", "boss", NpcID.CALLISTO, "Callisto"});
		rows.add(new Object[]{"Artio", "Magic", "boss", NpcID.CALLISTO_SINGLES, "Artio"});
		rows.add(new Object[]{"Venenatis", "Magic", "boss", NpcID.VENENATIS, "Venenatis"});
		rows.add(new Object[]{"Spindel", "Magic", "boss", NpcID.VENENATIS_SINGLES, "Spindel"});
		rows.add(new Object[]{"Vet'ion", "Magic", "boss", NpcID.VETION, "Vet'ion"});
		rows.add(new Object[]{"Calvar'ion", "Magic", "boss", NpcID.VETION_SINGLE, "Calvar'ion"});
		rows.add(new Object[]{"King Black Dragon", "Magic", "boss", NpcID.KING_DRAGON, "King Black Dragon"});
		rows.add(new Object[]{"Chaos Elemental", "Magic", "boss", NpcID.CHAOSELEMENTAL, "Chaos Elemental"});
		rows.add(new Object[]{"Chaos Fanatic", "Magic", "boss", NpcID.CHAOS_FANATIC, "Chaos Fanatic"});
		rows.add(new Object[]{"Crazy archaeologist", "Magic", "boss", NpcID.CRAZY_ARCHAEOLOGIST, "Crazy archaeologist"});
		rows.add(new Object[]{"Scorpia", "Magic", "boss", NpcID.SCORPIA, "Scorpia"});
		rows.add(new Object[]{"Obor", "Magic", "boss", NpcID.HILLGIANT_BOSS, "Obor"});
		rows.add(new Object[]{"Bryophyta", "Magic", "boss", NpcID.GB_MOSSGIANT, "Bryophyta"});
		rows.add(new Object[]{"Barrows", "Magic", "boss", NpcID.BARROWS_DHAROK, "Dharok the Wretched"});
		rows.add(new Object[]{"Eclipse Moon", "Magic", "boss", NpcID.PMOON_BOSS_ECLIPSE_MOON_VIS, "Eclipse Moon"});
		rows.add(new Object[]{"Blood Moon", "Magic", "boss", NpcID.PMOON_BOSS_BLOOD_MOON_VIS, "Blood Moon"});
		rows.add(new Object[]{"Blue Moon", "Magic", "boss", NpcID.PMOON_BOSS_BLUE_MOON_VIS, "Blue Moon"});
		rows.add(new Object[]{"Nex", "Magic", "boss", NpcID.NEX, "Nex"});
		rows.add(new Object[]{"The Nightmare", "Magic", "boss", NpcID.NIGHTMARE_PHASE_01, "The Nightmare"});
		rows.add(new Object[]{"Doom of Mokhaiotl", "Magic", "boss", NpcID.DOM_BOSS, "Doom of Mokhaiotl"});
		rows.add(new Object[]{"The Mimic", "Magic", "boss", NpcID.TRAIL_MIMIC_COMBAT, "The Mimic"});
		rows.add(new Object[]{"Herbiboar", "Hunter", "progress", VarbitID.HUNTING_TRAILS_USED_FOSSIL, ""});
		rows.add(new Object[]{"Bolt enchanting", "Magic", "animation", AnimationID.HUMAN_XBOW_ENCHANT_ARROWTIP, ""});
		rows.add(new Object[]{"Gem cutting", "Crafting", "animation", AnimationID.HUMAN_SAPPHIRECUTTING, ""});
		rows.add(new Object[]{"Wintertodt", "Firemaking", "screen", InterfaceID.WINT_STATUS, ""});
		rows.add(new Object[]{"Tempoross", "Fishing", "screen", InterfaceID.TEMPOROSS_HUD, ""});
		rows.add(new Object[]{"Guardians of the Rift", "Runecraft", "screen", InterfaceID.GOTR_HUD, ""});
		rows.add(new Object[]{"Motherlode Mine", "Mining", "screen", InterfaceID.MOTHERLODE_HUD, ""});
		rows.add(new Object[]{"Mahogany Homes", "Construction", "progress", VarbitID.CON_CONTRACT_HOTSPOT_1_DISPLAY, ""});
		rows.add(new Object[]{"Hallowed Sepulchre", "Agility", "screen", InterfaceID.HALLOWED_OVERLAY, ""});
		rows.add(new Object[]{"Pyramid Plunder", "Thieving", "screen", InterfaceID.NTK_OVERLAY, ""});
		rows.add(new Object[]{"Barbarian Assault", "Ranged", "screen", InterfaceID.BARBASSAULT_OVER_ATT, ""});
		rows.add(new Object[]{"Nightmare Zone", "Strength", "screen", InterfaceID.NZONE_GAME, ""});
		rows.add(new Object[]{"Pest Control", "Attack", "screen", InterfaceID.PEST_STATUS_OVERLAY, ""});
		rows.add(new Object[]{"Giants' Foundry", "Smithing", "screen", InterfaceID.GIANTS_FOUNDRY_HUD, ""});
		rows.add(new Object[]{"Tithe Farm", "Farming", "screen", InterfaceID.HOSIDIUS_STRIP_FARMING, ""});
		rows.add(new Object[]{"Castle Wars", "Magic", "screen", InterfaceID.CASTLEWARS_STATUS_OVERLAY_SARADOMIN, ""});
		rows.add(new Object[]{"Soul Wars", "Prayer", "screen", InterfaceID.SOUL_WARS_GAME, ""});
		rows.add(new Object[]{"Vale Totems", "Fletching", "progress", VarbitID.ENT_TOTEMS_SITE_1_POINTS, ""});
		rows.add(new Object[]{"Trouble Brewing", "Cooking", "screen", InterfaceID.BREW_OVERLAY, ""});
		rows.add(new Object[]{"Fishing Trawler", "Fishing", "screen", InterfaceID.TRAWLER_OVERLAY, ""});
		rows.add(new Object[]{"Rogues' Den", "Thieving", "animation", AnimationID.ROGUESDEN_PLAYER_DISARM_FLOOR, ""});
		rows.add(new Object[]{"Blast Furnace", "Smithing", "screen", InterfaceID.BLAST_FURNACE_HUD, ""});
		rows.add(new Object[]{"Sorceress's Garden", "Farming", "item", ItemID.OSMAN_SQUIRK_SUMMER, ""});
		rows.add(new Object[]{"Last Man Standing", "Ranged", "screen", InterfaceID.BR_OVERLAY, ""});
		rows.add(new Object[]{"Mage Training Arena", "Magic", "screen", InterfaceID.MAGICTRAINING_TELE, ""});
		rows.add(new Object[]{"Chompy bird hunting", "Ranged", "target", NpcID.CHOMPYBIRD, "Chompy bird"});
		rows.add(new Object[]{"Volcanic Mine", "Mining", "screen", InterfaceID.FOSSIL_VOLCANIC_MINE, ""});
		rows.add(new Object[]{"Sailing · Salvaging", "Sailing", "animation", AnimationID.SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_1X3_SALVAGING01, ""});
		rows.add(new Object[]{"Sailing · Courier", "Sailing", "progress", VarbitID.PORT_TASK_SLOT_0_CARGO_DELIVERED, ""});
		rows.add(new Object[]{"Sailing · Bounty", "Sailing", "progress", VarbitID.BOUNTY_TASK_ITEM_COUNTER_1, ""});
		rows.add(new Object[]{"Sailing · Trials", "Sailing", "screen", InterfaceID.SAILING_BT_HUD, ""});
		rows.add(new Object[]{"Sailing · Charting", "Sailing", "animation", AnimationID.HUMAN_SAILING_CHARTING_TELESCOPE01, ""});
		rows.add(new Object[]{"Sailing · Trawling", "Fishing", "animation", AnimationID.SAILING_HUMAN_TRAWLING_NET_KANDARIN_2X5_ENGAGE01, ""});
		rows.add(new Object[]{"Prison of Ræun", "Agility", "object", ObjectID.GRAVEYARD_POR_COURSE_START, ""});
		rows.add(new Object[]{"Chambers of Xeric", "Attack", "screen", InterfaceID.RAIDS_OVERLAY, ""});
		rows.add(new Object[]{"Theatre of Blood", "Magic", "screen", InterfaceID.TOB_HUD, ""});
		rows.add(new Object[]{"Tombs of Amascut", "Ranged", "screen", InterfaceID.TOA_HUD, ""});
		rows.add(new Object[]{"The Gauntlet", "Fishing", "screen", InterfaceID.GAUNTLET_OVERLAY, ""});
		return rows;
	}

	private final String expected;
	private final String skill;
	private final String type;
	private final int id;
	private final String target;

	public RegistrationTest(String expected, String skill, String type, int id, String target)
	{
		this.expected = expected;
		this.skill = skill;
		this.type = type;
		this.id = id;
		this.target = target;
	}

	private void context(Sim s)
	{
		switch (type)
		{
			case "skill": break;
			case "boss":
			case "target": s.service.npcTarget(id, target, s.now); break;
			case "screen": s.service.activityScreen(id, true, s.now); break;
			case "animation": s.service.animation(id, s.now); break;
			case "progress": s.service.progress(id, 1, s.now); break;
			case "item": s.item(id, 1); break;
			case "object": s.service.courseObject(id, s.now); break;
			default: fail(type);
		}
	}

	void check(Session actual, long amount)
	{
		assertNotNull(expected, actual);
		assertEquals(expected, Long.valueOf(amount), actual.getXp().get(skill));
		if ("skill".equals(type))
		{
			assertEquals(skill, actual.primarySkill());
			String key = List.of("Attack", "Strength", "Defence", "Hitpoints", "Ranged").contains(skill)
				? "combat:" : "skill:" + skill;
			assertEquals(key, actual.getKey());
		}
		else
		{
			assertEquals(expected, actual.getLabel());
			assertEquals("boss".equals(type) ? "boss:" + expected : "activity:" + DropTable.slug(expected), actual.getKey());
		}
		assertEquals(0, actual.getKills());
		assertTrue(actual.getCounts().isEmpty());
	}

	private Sim setup()
	{
		Sim s = new Sim().login(new Character(), Map.of(skill, 1000), Map.of());
		s.service.seedSignals(i -> 0);
		assertNull(s.live());
		return s;
	}

	@Test
	public void firstGainAndSavedSession() throws Exception
	{
		Sim s = setup();
		context(s);
		s.gain(skill, 35);
		check(s.live(), 35);
		s.service.xp(skill, 1035, s.now);
		check(s.live(), 35);
		// Stay active past the configured one-minute history threshold. A single idle minute pauses combat.
		for (int i = 0; i < 6; i++)
		{
			s.pass(10_200);
			if (type.equals("progress"))
			{
				s.service.progress(id, 2 + i, s.now);
			}
			else
			{
				context(s);
			}
			s.gain(skill, 5);
		}
		check(s.live(), 65);
		Character open = s.roundTrip();
		check(open.getOpen(), 65);
		Sim restart = new Sim();
		restart.now = s.now;
		restart.login(s.roundTrip(), s.xp, s.inv);
		check(restart.live(), 65);
		restart.service.tick(s.now + 1_900_000);
		Character saved = restart.roundTrip();
		assertEquals(1, saved.getSessions().size());
		check(saved.getSessions().get(0), 65);
		SessionOutputChecks.verify(open, saved);
		if (!List.of("Prison of Ræun", "Chambers of Xeric", "Theatre of Blood", "Tombs of Amascut", "The Gauntlet").contains(expected))
		{
			assertTrue(SessionOutputChecks.hasItsOwnPlace(open.getOpen()));
		}
	}

	@Test
	public void previousActivitiesCannotRecaptureTheNextSignal()
	{
		Sim reference = setup();
		context(reference);
		reference.gain(skill, 10);
		String desired = reference.live().getKey();
		for (Object[] row : entries())
		{
			if (expected.equals(row[0]))
			{
				continue;
			}
			RegistrationTest prior = new RegistrationTest((String) row[0], (String) row[1], (String) row[2],
				(int) row[3], (String) row[4]);
			Sim s = prior.setup();
			if (!prior.skill.equals(skill))
			{
				s.xp.put(skill, 1000);
				s.service.baseline(skill, 1000, s.now);
			}
			prior.context(s);
			s.gain(prior.skill, 10);
			if ("screen".equals(prior.type))
			{
				s.service.activityScreen(prior.id, false, s.now);
			}
			// Plain XP waits out the combat target window. Strong evidence must work immediately.
			s.now += type.equals("skill") ? 20_000 : 2_000;
			s.service.tick(s.now);
			context(s);
			int repeats = type.equals("skill") ? 3 : 1;
			for (int i = 0; i < repeats; i++)
			{
				s.gain(skill, 10);
			}
			assertEquals(prior.expected + " to " + expected, desired, s.live().getKey());
			assertEquals(0, s.live().getKills());
		}
	}

	@Test
	public void switchesFromAnotherSkillWithoutLosingTheFirstGain()
	{
		Sim s = setup();
		String prior = "Woodcutting".equals(skill) ? "Fishing" : "Woodcutting";
		s.service.baseline(prior, 0, s.now);
		s.gain(prior, 50);
		s.pass(3_000);
		context(s);
		int gains = type.equals("skill") ? 3 : 1;
		for (int n = 0; n < gains; n++)
		{
			s.gain(skill, 10);
		}
		check(s.live(), 10L * gains);
		assertFalse(s.live().getXp().containsKey(prior));
	}
}
