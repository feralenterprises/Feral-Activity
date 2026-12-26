package com.feralenterprises.trashpanda;

import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.gameval.NpcID.*;

/** A nearby boss, totem or entry husk is a room marker, never proof of a fight by itself. */
final class NightmareRoom
{
	static final String NAME = "The Nightmare";
	static final String SOLO = "Phosani's Nightmare";
	private WorldPoint lastInside;
	private int missing;

	static boolean totem(int id)
	{
		return id >= NIGHTMARE_TOTEM_1_DORMANT && id <= NIGHTMARE_TOTEM_4_CHARGED;
	}

	static boolean boss(int id)
	{
		return id >= NIGHTMARE_PHASE_01 && id <= NIGHTMARE_DYING;
	}

	static boolean marker(int id, int distance)
	{
		if (boss(id) || totem(id) || id == NIGHTMARE_DEAD) return distance <= 28;
		return (id >= NIGHTMARE_ENTRY_READY && id <= NIGHTMARE_ENTRY_CLOSED_03
			|| id == NIGHTMARE_OUTER_GHOST || id == SHURA) && distance <= 16;
	}

	void clear()
	{
		lastInside = null;
		missing = 0;
	}

	// Instances move. Compare actors in the same world view without guessing the base region.
	boolean inside(Player player)
	{
		WorldView view = player.getWorldView();
		WorldPoint here = player.getWorldLocation();
		if (view == null || here == null) return lastInside != null;
		for (NPC npc : view.npcs())
		{
			if (npc == null || !marker(npc.getId(), 0)) continue;
			WorldPoint there = npc.getWorldLocation();
			if (there != null && marker(npc.getId(), here.distanceTo(there)))
			{
				lastInside = here;
				missing = 0;
				return true;
			}
		}
		// Do not cut a trip at a morph or an instance rebuild. A teleport away ends it promptly.
		return lastInside != null && (lastInside.distanceTo(here) <= 4 || ++missing <= 2);
	}
}
