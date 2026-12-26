package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.tracker.Activity;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;

import static com.feralenterprises.trashpanda.tracker.Activity.*;
import static net.runelite.api.gameval.AnimationID.*;
import static net.runelite.api.gameval.VarbitID.*;

/** Character-local evidence. A shop, waiting room, map region or task assignment alone never starts play. */
final class ActivitySignals
{
	private static final Map<Integer, Activity> HUD = new LinkedHashMap<>();
	private static final Map<Integer, Activity> ACTION = new HashMap<>();
	private static final Map<Integer, Activity> PROGRESS = new HashMap<>();

	static
	{
		register(HUD, WINTERTODT, InterfaceID.WINT_STATUS);
		register(HUD, TEMPOROSS, InterfaceID.TEMPOROSS_HUD);
		register(HUD, RIFT, InterfaceID.GOTR_HUD, InterfaceID.GOTR_OVERLAY);
		register(HUD, MOTHERLODE, InterfaceID.MOTHERLODE_HUD);
		register(HUD, SEPULCHRE, InterfaceID.HALLOWED_OVERLAY);
		register(HUD, PYRAMID, InterfaceID.NTK_OVERLAY);
		register(HUD, ASSAULT, InterfaceID.BARBASSAULT_OVER_ATT, InterfaceID.BARBASSAULT_OVER_COL,
			InterfaceID.BARBASSAULT_OVER_DEF, InterfaceID.BARBASSAULT_OVER_HEAL);
		register(HUD, NMZ, InterfaceID.NZONE_GAME);
		register(HUD, PEST, InterfaceID.PEST_STATUS_OVERLAY);
		register(HUD, FOUNDRY, InterfaceID.GIANTS_FOUNDRY_HUD);
		register(HUD, TITHE, InterfaceID.HOSIDIUS_STRIP_FARMING);
		register(HUD, CASTLE, InterfaceID.CASTLEWARS_STATUS_OVERLAY_SARADOMIN,
			InterfaceID.CASTLEWARS_STATUS_OVERLAY_ZAMORAK);
		register(HUD, SOUL, InterfaceID.SOUL_WARS_GAME);
		register(HUD, BREWING, InterfaceID.BREW_OVERLAY);
		register(HUD, TRAWLER, InterfaceID.TRAWLER_OVERLAY);
		register(HUD, ROGUES, InterfaceID.ROGUESDEN_DIALS, InterfaceID.ROGUESDEN_MOSAIC);
		register(HUD, BLAST, InterfaceID.BLAST_FURNACE_HUD);
		register(HUD, LMS, InterfaceID.BR_OVERLAY);
		register(HUD, MTA, InterfaceID.MAGICTRAINING_ALCHEM, InterfaceID.MAGICTRAINING_ENCHA,
			InterfaceID.MAGICTRAINING_GRAVE, InterfaceID.MAGICTRAINING_TELE);
		register(HUD, VOLCANIC, InterfaceID.FOSSIL_VOLCANIC_MINE);
		register(HUD, TRIALS, InterfaceID.SAILING_BT_HUD);
		register(HUD, CHAMBERS, InterfaceID.RAIDS_OVERLAY);
		register(HUD, THEATRE, InterfaceID.TOB_HUD);
		register(HUD, TOMBS, InterfaceID.TOA_HUD);
		register(HUD, GAUNTLET, InterfaceID.GAUNTLET_OVERLAY);

		register(ACTION, BOLTS, HUMAN_XBOW_ENCHANT_ARROWTIP, HUMAN_XBOW_ENCHANT_ARROWTIP_WALKMERGE);
		register(ACTION, GEMS, HUMAN_DRAGONSTONECUTTING, HUMAN_DIAMONDCUTTING, HUMAN_RUBYCUTTING,
			HUMAN_SAPPHIRECUTTING, HUMAN_EMERALDCUTTING, HUMAN_OPALCUTTING, HUMAN_JADECUTTING,
			HUMAN_REDTOPAZCUTTING, HUMAN_ONYXCUTTING, HUMAN_ZENYTECUTTING);
		register(ACTION, ROGUES, ROGUESDEN_PLAYER_DISARM_FLOOR, ROGUESDEN_PLAYER_DISARM_WALL_RIGHT,
			ROGUESDEN_PLAYER_DISARM_WALL_INFRONT, ROGUE_PLAYER_CRACK_SAFE_START);
		register(ACTION, SALVAGE, SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_1X3_DROP01,
			SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_2X5_DROP01, SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_3X8_DROP01,
			SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_1X3_SALVAGING01, SAILING_HUMAN_SALVAGE_HOOK_KANDARIN_1X3_PULL01,
			HUMAN_SAILING_SALVAGE01_LARGE01_INTERACT01);
		register(ACTION, CHARTING, HUMAN_SAILING_CHARTING_TELESCOPE01, HUMAN_SAILING_CHARTING_WRITING01,
			HUMAN_SAILING_CHARTING_TROLL01, HUMAN_SAILING_CHARTING_DUCK_PICKUP01, HUMAN_SAILING_CHARTING_DUCK_PLACE01);
		register(ACTION, TRAWLING, SAILING_HUMAN_TRAWLING_NET_KANDARIN_2X5_ENGAGE01,
			SAILING_HUMAN_TRAWLING_NET_KANDARIN_3X8_ENGAGE01, SAILING_HUMAN_TRAWLING_NET_KANDARIN_2X5_RAISE_LEVEL01,
			SAILING_HUMAN_TRAWLING_NET_KANDARIN_3X8_RAISE_LEVEL01, SAILING_TRAWLING_SPREAD_BAIT);

		register(PROGRESS, HERBIBOAR, HUNTING_TRAILS_USED_FOSSIL);
		register(PROGRESS, HOMES, CON_CONTRACT_HOTSPOT_1_DISPLAY, CON_CONTRACT_HOTSPOT_2_DISPLAY,
			CON_CONTRACT_HOTSPOT_3_DISPLAY, CON_CONTRACT_HOTSPOT_4_DISPLAY, CON_CONTRACT_HOTSPOT_5_DISPLAY,
			CON_CONTRACT_HOTSPOT_6_DISPLAY, CON_CONTRACT_HOTSPOT_7_DISPLAY);
		register(PROGRESS, TOTEMS, ENT_TOTEMS_SITE_1_POINTS, ENT_TOTEMS_SITE_2_POINTS, ENT_TOTEMS_SITE_3_POINTS,
			ENT_TOTEMS_SITE_4_POINTS, ENT_TOTEMS_SITE_5_POINTS, ENT_TOTEMS_SITE_6_POINTS,
			ENT_TOTEMS_SITE_7_POINTS, ENT_TOTEMS_SITE_8_POINTS);
		register(PROGRESS, COURIER, PORT_TASK_SLOT_0_CARGO_TAKEN, PORT_TASK_SLOT_1_CARGO_TAKEN,
			PORT_TASK_SLOT_2_CARGO_TAKEN, PORT_TASK_SLOT_3_CARGO_TAKEN, PORT_TASK_SLOT_4_CARGO_TAKEN,
			PORT_TASK_SLOT_0_CARGO_DELIVERED, PORT_TASK_SLOT_1_CARGO_DELIVERED, PORT_TASK_SLOT_2_CARGO_DELIVERED,
			PORT_TASK_SLOT_3_CARGO_DELIVERED, PORT_TASK_SLOT_4_CARGO_DELIVERED);
		register(PROGRESS, BOUNTY, BOUNTY_TASK_ITEM_COUNTER_1, BOUNTY_TASK_ITEM_COUNTER_2,
			BOUNTY_TASK_ITEM_COUNTER_3, BOUNTY_TASK_ITEM_COUNTER_4, BOUNTY_TASK_ITEM_COUNTER_5);
	}

	private static void register(Map<Integer, Activity> map, Activity activity, int... ids)
	{
		for (int id : ids)
		{
			map.put(id, activity);
		}
	}

	private final Map<Integer, Activity> screens = new LinkedHashMap<>();
	private final Map<Integer, Integer> values = new HashMap<>();
	private Activity action;
	private long expires;
	private int courseObject = -1;
	private long courseUntil;

	void clear()
	{
		screens.clear();
		values.clear();
		interrupt();
	}

	void interrupt()
	{
		action = null;
		courseObject = -1;
	}

	void seed(IntUnaryOperator readVarbit)
	{
		for (int id : PROGRESS.keySet())
		{
			values.put(id, readVarbit.applyAsInt(id));
		}
	}

	static java.util.Set<Integer> screenIds()
	{
		return java.util.Collections.unmodifiableSet(HUD.keySet());
	}

	Activity screen(int id, boolean open)
	{
		Activity a = HUD.get(id);
		if (a == null)
		{
			return null;
		}
		screens.remove(id);
		if (open)
		{
			interrupt();
			screens.put(id, a);
			// A role or match interface is sufficient even when the round awards no XP.
			return a.combat || a == TRAWLER || a == BREWING || a == TRIALS || a == ROGUES ? a : null;
		}
		if (action == a)
		{
			action = null;
		}
		return null;
	}

	void start(int id, int value)
	{
		if (PROGRESS.containsKey(id))
		{
			values.put(id, value);
		}
	}

	Activity progress(int id, int value, long now)
	{
		Activity a = PROGRESS.get(id);
		if (a == null)
		{
			return null;
		}
		Integer before = values.put(id, value);
		if (before == null || value <= before)
		{
			return null;
		}
		hint(a, now, a == HERBIBOAR ? 12_000 : 6_000);
		return a == HOMES ? null : a;
	}

	void hint(Activity a, long now, long duration)
	{
		action = a;
		expires = now + duration;
	}

	Activity animation(int id, long now)
	{
		Activity a = ACTION.get(id);
		if (a != null)
		{
			hint(a, now, a == SALVAGE || a == TRAWLING ? 12_000 : 4_800);
		}
		return a;
	}

	/** A continuing animation can support its own XP. Polling must never start or revive a session. */
	void renew(int id, long now)
	{
		if (action != null && now <= expires && ACTION.get(id) == action)
		{
			expires = now + 4_800;
		}
	}

	Activity harvest(Map<Integer, Long> delta, long now)
	{
		for (int id : delta.keySet())
		{
			if (delta.get(id) <= 0)
			{
				continue;
			}
			if (id >= ItemID.OSMAN_SQUIRK_SPRING && id <= ItemID.OSMAN_SQUIRK_WINTER)
			{
				hint(GARDEN, now, 3_000);
				return GARDEN;
			}
			if (id >= ItemID.HOSIDIUS_TITHE_FRUIT_A && id <= ItemID.HOSIDIUS_TITHE_FRUIT_C)
			{
				hint(TITHE, now, 3_000);
				return TITHE;
			}
		}
		return null;
	}

	void object(int id, long now)
	{
		courseObject = id == ObjectID.GRAVEYARD_POR_CHEST_PARENT || id >= ObjectID.GRAVEYARD_POR_COURSE_START
			&& id <= ObjectID.GRAVEYARD_POR_STEPPINGSTONE_CLICK_LARGE ? id : -1;
		courseUntil = now + (id == ObjectID.GRAVEYARD_POR_CHEST_PARENT ? 12_000 : 45_000);
	}

	Activity arena()
	{
		Activity match = null;
		for (Activity a : screens.values())
		{
			if (a.combat)
			{
				match = a;
			}
		}
		return match;
	}

	Activity forSkill(String skill, long now)
	{
		if (courseObject >= 0 && now <= courseUntil
			&& (courseObject == ObjectID.GRAVEYARD_POR_CHEST_PARENT ? "Thieving" : "Agility").equals(skill))
		{
			courseObject = -1;
			return RAEUN;
		}
		if (action != null && now <= expires && action.accepts(skill))
		{
			if (action == WINTERTODT || action == TEMPOROSS)
			{
				expires = now + 90_000;
			}
			return action;
		}
		Activity match = null;
		for (Activity a : screens.values())
		{
			if (a.accepts(skill))
			{
				match = a;
			}
		}
		return match;
	}
}
