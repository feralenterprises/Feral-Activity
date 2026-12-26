package com.feralenterprises.trashpanda.tracker;

import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;

/** How a session is best shown: each kind of activity has its own headline figures. */
public enum Presentation
{
	BOSS, SLAYER, COMBAT, GATHERING, PRODUCTION, AGILITY, MINIGAME;

	public static Presentation of(Session s)
	{
		if (s.getKind() == Kind.BOSS)
		{
			return BOSS;
		}
		if (s.getKey() != null && s.getKey().startsWith("activity:") && !s.getCounts().isEmpty())
		{
			return MINIGAME;
		}
		if (s.getKind() == Kind.COMBAT)
		{
			return s.getSlayerLeft() >= 0 && s.getXp().containsKey("Slayer") ? SLAYER : COMBAT;
		}
		String skill = s.primarySkill() != null ? s.primarySkill() : s.getSubject();
		if ("Agility".equals(skill) || s.getLaps() > 0)
		{
			return AGILITY;
		}
		if (!s.getCounts().isEmpty())
		{
			return MINIGAME;
		}
		return ActivityTracker.PRODUCTION.contains(skill) ? PRODUCTION : GATHERING;
	}

	/** Average of a list of numbers, or 0 when empty. */
	public static double average(java.util.List<? extends Number> values)
	{
		return values.stream().mapToDouble(Number::doubleValue).average().orElse(0);
	}
}
