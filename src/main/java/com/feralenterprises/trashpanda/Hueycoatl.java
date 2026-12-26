package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.odds.DropTable;
import net.runelite.api.gameval.NpcID;

/** Active phase IDs are local combat evidence. Encounter scenery and defeated forms are not. */
final class Hueycoatl
{
	static final String NAME = "Hueycoatl";
	static final long REWARD_WINDOW = 12_000;
	// Bounded fallback for a missing area signal. It never keeps the live timer running.
	static final long CONFIRMATION = 150_000;
	private static final long TRANSITION = 45_000;

	private boolean inside;
	private long lastContact = -1;

	void area(boolean present)
	{
		inside = present;
		if (!present)
		{
			leaveFight();
		}
	}

	void leaveFight()
	{
		lastContact = -1;
	}

	void contact(long now)
	{
		lastContact = now;
	}

	boolean betweenPhases(long now)
	{
		return inside && lastContact >= 0 && now >= lastContact && now - lastContact <= TRANSITION;
	}

	static boolean head(int id)
	{
		return id == NpcID.HUEY_HEAD || id == NpcID.HUEY_HEAD_ENRAGED || id == NpcID.HUEY_HEAD_INVULNERABLE;
	}

	static boolean active(int id)
	{
		return head(id) || id == NpcID.HUEY_TAIL || id == NpcID.HUEY_BODY_PART;
	}

	static boolean part(int id)
	{
		return id == NpcID.HUEY_TAIL || id == NpcID.HUEY_TAIL_BROKEN
			|| id == NpcID.HUEY_BODY_PART || id == NpcID.HUEY_BODY_PART_BROKEN;
	}

	static boolean namedPart(String name)
	{
		switch (DropTable.key(name))
		{
			case "hueycoatlbody":
			case "hueycoatlbodypart":
			case "hueycoatlbodybroken":
			case "hueycoatltail":
			case "hueycoatltailbroken":
				return true;
			default:
				return false;
		}
	}

	static boolean inert(int id)
	{
		return id == NpcID.HUEY_HEAD_DEFEATED || id == NpcID.HUEY_HEAD_RESPAWN_PLACEHOLDER
			|| id == NpcID.HUEY_TAIL_PROJECTILE || id == NpcID.HUEY_P2_PILLAR_HEADBAR_INVIS
			|| id == NpcID.HUEY_PET || id == NpcID.POH_HUEY_PET;
	}
}
