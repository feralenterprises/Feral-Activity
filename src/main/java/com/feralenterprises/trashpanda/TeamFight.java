package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.store.Records.Boss;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.gameval.ItemID;
import static net.runelite.api.gameval.NpcID.*;
import static com.feralenterprises.trashpanda.odds.TeamOdds.HUEY;
import static com.feralenterprises.trashpanda.odds.TeamOdds.NIGHTMARE;
import static com.feralenterprises.trashpanda.odds.TeamOdds.supported;

/** Single in-progress fight. A hit alone cannot commit an attempt or increment KC. */
final class TeamFight
{
	private static final Pattern SIZE = Pattern.compile("(?i)\\bteam size:\\s*(solo|[0-9]{1,2})\\b");
	private String name;
	private int direct, secondary, room, team, adds;
	private long lastHit;
	private boolean penalty;
	private boolean denied;
	private boolean fresh;

	static String owner(int id)
	{
		if (Hueycoatl.active(id)) return HUEY;
		if (id == NEX_SOULSPLIT || id == NEX_DEFLECT || id == NEX
			|| TeamOdds.NEX.equals(EncounterParts.owner(id))) return TeamOdds.NEX;
		if ((id >= NIGHTMARE_PHASE_01 && id <= NIGHTMARE_PHASE_03) || NightmareRoom.totem(id))
			return NIGHTMARE;
		return null;
	}

	void reset()
	{
		name = null;
		direct = secondary = room = team = adds = 0;
		fresh = penalty = denied = false;
		lastHit = 0;
	}

	void spawn()
	{
		// The inactive form can appear before chat and loot on the final tick.
		// Keep the finished fight available until a new one actually deals damage.
		fresh = true;
	}


	void enter(String boss)
	{
		if (!boss.equals(name))
		{
			reset();
			if (supported(boss)) name = boss;
		}
	}

	void hit(String boss, int id, int amount, boolean mine, long now)
	{
		if (amount <= 0 || amount > 10_000) return;
		if (fresh || denied || (lastHit != 0 && (now < lastHit || now - lastHit > 120_000))) reset();
		enter(boss);
		lastHit = now;
		room += amount;
		if (TeamOdds.NEX.equals(name) && EncounterParts.owner(id) != null) adds += amount;
		if (!mine) return;
		if (HUEY.equals(name) && id != HUEY_BODY_PART || NIGHTMARE.equals(name) && NightmareRoom.totem(id)
			|| TeamOdds.NEX.equals(name) && EncounterParts.owner(id) != null) secondary += amount;
		else direct += amount;
	}

	void totemCapacity(int hp)
	{
		// Below six players the base is identical for solo through five. Only chat distinguishes them.
		if (NIGHTMARE.equals(name) && team == 0 && hp >= 300 && hp <= 2550 && hp % 30 == 0)
			team = hp == 300 ? -1 : 5 + (hp - 300) / 30;
	}

	/** Chat may arrive on either side of the KC. Apply it to one fight only. */
	boolean message(String msg, TeamOdds.Kill recentNightmare, TeamOdds.Kill recentHuey)
	{
		Matcher size = SIZE.matcher(msg);
		if (size.find())
		{
			int n = size.group(1).equalsIgnoreCase("solo") ? 1 : Integer.parseInt(size.group(1));
			if (n > 0 && n <= 80)
			{
				if (recentNightmare != null && lastHit == 0)
				{
					recentNightmare.size(n);
					return true;
				}
				if (NIGHTMARE.equals(name)) team = n;
			}
		}
		boolean no = msg.contains("not eligible to receive");
		if (no || msg.contains("fewer rewards"))
		{
			if (recentHuey != null && lastHit == 0)
			{
				recentHuey.notice(no);
				return true;
			}
			if (HUEY.equals(name))
			{
				denied |= no;
				penalty |= !no;
			}
		}
		return false;
	}

	void finish(Encounter e, Boss boss, long now)
	{
		if (!supported(e.getEncounter())) return;
		if (boss.getTeamOdds() == null) boss.setTeamOdds(new TeamOdds());
		boolean matches = e.getEncounter().equals(name)
			&& (lastHit == 0 || now >= lastHit && now - lastHit <= 120_000);
		int pool = TeamOdds.NEX.equals(name) ? Math.max(3400 + adds, room) : room;
		boss.getTeamOdds().append(e, matches ? new TeamOdds.Kill(direct, secondary, pool, team, penalty, denied)
			: new TeamOdds.Kill(0, 0, 0, 0, false, false));
		if (e.getEncounter().equals(name)) reset();
	}

	static void personal(TeamOdds.Kill kill, Map<Integer, Long> items)
	{
		if (kill != null) kill.award(items.containsKey(ItemID.BIG_BONES), items.containsKey(ItemID.BONES));
	}
}
