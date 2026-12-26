package com.feralenterprises.trashpanda.store;

import com.feralenterprises.trashpanda.odds.TeamOdds;
import java.util.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Everything saved for one character. Plain fields so the client's Gson can read and write them; fields added later
 * keep their defaults when an older file is read.
 */
public final class Records
{
	private Records()
	{
	}

	public enum Kind
	{
		SKILLING, COMBAT, BOSS
	}

	@Data
	@NoArgsConstructor
	public static final class Session
	{
		private String key;
		private String label;
		private Kind kind;
		/** Boss encounter name when {@link #kind} is BOSS. */
		private String encounter;
		/** Skill name or NPC name the session is about, before any item detail is added to the label. */
		private String subject;
		private long start;
		/** Time of the last activity: the session's end once it is over. */
		private long end;
		/** Time spent paused after going idle or logging out, left out of the elapsed time. */
		private long pausedMs;
		/** Time spent doing the activity itself: gaps between actions of half a minute or less. */
		private long activeMs;
		/** Time with the bank open. */
		private long bankMs;
		private Map<String, Long> xp = new LinkedHashMap<>();
		/** Item id to quantity: gathered or made, or loot from kills and reward chests. */
		private Map<Integer, Long> items = new LinkedHashMap<>();
		/** Item id to quantity used up: materials in production, supplies in combat. */
		private Map<Integer, Long> used = new LinkedHashMap<>();
		/** Bones buried and ashes scattered during a fight, by item id. */
		private Map<Integer, Long> buried = new LinkedHashMap<>();
		private Map<String, Long> potionDoses = new LinkedHashMap<>();
		private Map<String, Integer> potionIcons = new LinkedHashMap<>();
		private long value;
		private long cost;
		private int kills;
		/** Number of Huey kills with observed loot. Null for older sessions with unknown coverage. */
		private Integer rewardsSeen;
		/** Includes common loot inferred from a ground pile matching a server-reported unique. */
		private boolean estimatedLoot;
		/** Only new trips distinguish inferred loot from personal reports. */
		private boolean lootClassified;
		private int trips;
		private List<Drop> drops = new ArrayList<>();
		/** Fight durations reported by the game, in seconds. */
		private List<Integer> killTimes = new ArrayList<>();
		/** Agility laps completed and their times, in milliseconds. */
		private int laps;
		/** Times the player died during the session. */
		private int deaths;
		private List<Long> lapTimes = new ArrayList<>();
		/** Completions of activities with their own counts (Wintertodt, Tempoross, raids), by name. */
		private Map<String, Integer> counts = new LinkedHashMap<>();
		/** Slayer monsters left when the session first saw the task, and now; -1 when unknown. */
		private int slayerStart = -1;
		private int slayerLeft = -1;
		/** The Slayer monster, when the game named it; null otherwise. */
		private String slayerTask;

		/** Session time without pauses, including banking and travel. */
		public long elapsed()
		{
			return Math.max(0, end - start - pausedMs);
		}

		/** Kept for callers that think of a session's length as its elapsed time. */
		public long duration()
		{
			return elapsed();
		}

		/** Nothing was gained, killed, used or completed, and no time was spent doing it. */
		public boolean empty()
		{
			return activeMs == 0 && kills == 0 && deaths == 0 && laps == 0 && xp.isEmpty() && items.isEmpty() && used.isEmpty()
				&& buried.isEmpty() && potionDoses.isEmpty() && drops.isEmpty() && counts.isEmpty();
		}

		public long totalXp()
		{
			long t = 0;
			for (long v : xp.values())
			{
				t += v;
			}
			return t;
		}

		/** Skill with the most XP this session, or null. Burying the loot does not make a fight about Prayer. */
		public String primarySkill()
		{
			boolean side = kind != Kind.SKILLING && !buried.isEmpty() && xp.size() > 1;
			return xp.entrySet().stream().filter(e -> !side || !"Prayer".equals(e.getKey()))
				.max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
		}

		public Session copy()
		{
			Session s = new Session();
			s.key = key;
			s.label = label;
			s.kind = kind;
			s.encounter = encounter;
			s.subject = subject;
			s.start = start;
			s.end = end;
			s.pausedMs = pausedMs;
			s.activeMs = activeMs;
			s.bankMs = bankMs;
			s.xp = new LinkedHashMap<>(xp);
			s.items = new LinkedHashMap<>(items);
			s.used = new LinkedHashMap<>(used);
			s.buried = new LinkedHashMap<>(buried);
			s.potionDoses = new LinkedHashMap<>(potionDoses);
			s.potionIcons = new LinkedHashMap<>(potionIcons);
			s.value = value;
			s.cost = cost;
			s.kills = kills;
			s.rewardsSeen = rewardsSeen;
			s.estimatedLoot = estimatedLoot;
			s.lootClassified = lootClassified;
			s.trips = trips;
			s.drops = new ArrayList<>(drops);
			s.killTimes = new ArrayList<>(killTimes);
			s.laps = laps;
			s.deaths = deaths;
			s.lapTimes = new ArrayList<>(lapTimes);
			s.counts = new LinkedHashMap<>(counts);
			s.slayerStart = slayerStart;
			s.slayerLeft = slayerLeft;
			s.slayerTask = slayerTask;
			return s;
		}
	}

	/** One notable drop from the drop table. */
	@Data
	@NoArgsConstructor
	public static final class Drop
	{
		private int itemId;
		private String name;
		private String encounter;
		/** Lifetime kill count when received, as best known then; 0 when unknown. */
		private int kc;
		/** The plugin's own kill count for the boss when received (1 = first kill it saw); 0 for manual entries. */
		private int observedKill;
		private int quantity = 1;
		private long time;
		/** True when the player added it by hand for a drop received before tracking. */
		private boolean manual;
	}

	@Data
	@NoArgsConstructor
	public static final class Boss
	{
		private String encounter;
		/** Lifetime kill count reported by the game in chat; -1 until seen. */
		private int gameKc = -1;
		/** Anchor for subsequent loot-only kills. Older records have no anchor. */
		private int killsAtGameKc = -1;
		/** Kills the plugin observed. */
		private int trackedKills;
		private TeamOdds teamOdds;
		/** True once the game has announced a kill count for this boss, so kills are counted from chat. */
		private boolean chatKc;
		private long lootValue;
		private long firstSeen;
		private long lastKill;
		/** Lifetime kill count shown in the collection log; -1 until a page is read. */
		private int logKc = -1;
		/** Item id to the quantity the collection log showed as obtained at the last import. */
		private Map<Integer, Integer> logged = new HashMap<>();
		/** When the collection log was last imported, and the plugin's kill count at that moment. */
		private long logRead;
		private int killsAtLogRead;
		/** Slots on the boss's collection log page: obtained and listed; -1 until read. */
		private int logObtained = -1;
		private int logListed = -1;
		/** Highest dry-streak milestone (1x, 2x, 3x the expected kills) already announced since the last unique. */
		private int dryNotified;
		private Map<Integer, UniqueSnapshot> lootTrackerUniques = new HashMap<>();
		/** What RuneLite's Loot Tracker has saved for this boss, one entry per source it lists. */
		private Map<String, Past> past = new HashMap<>();
		private List<Drop> drops = new ArrayList<>();

		Boss copy()
		{
			Boss b = new Boss();
			b.encounter = encounter;
			b.gameKc = gameKc;
			b.killsAtGameKc = killsAtGameKc;
			b.trackedKills = trackedKills;
			b.teamOdds = teamOdds == null ? null : teamOdds.copy();
			b.chatKc = chatKc;
			b.lootValue = lootValue;
			b.firstSeen = firstSeen;
			b.lastKill = lastKill;
			b.logKc = logKc;
			b.logged = new HashMap<>(logged);
			b.logRead = logRead;
			b.killsAtLogRead = killsAtLogRead;
			b.logObtained = logObtained;
			b.logListed = logListed;
			b.dryNotified = dryNotified;
			b.lootTrackerUniques = new HashMap<>(lootTrackerUniques);
			b.past = past == null ? new HashMap<>() : new HashMap<>(past);
			b.drops = new ArrayList<>(drops);
			return b;
		}

		/** Lifetime kill count as best known: the game's own count, the collection log's, or the plugin's. */
		public int kc()
		{
			int sinceLog = logKc >= 0 ? logKc + Math.max(0, trackedKills - killsAtLogRead) : -1;
			int sinceChat = gameKc >= 0 && killsAtGameKc >= 0
				? gameKc + Math.max(0, trackedKills - killsAtGameKc) : gameKc;
			int own = Math.max(sinceChat, sinceLog);
			// The Loot Tracker only speaks for bosses the game has never given a count for.
			return Math.max(own >= 0 ? own : pastKills(), trackedKills);
		}

		/** Kills in RuneLite's Loot Tracker plus those tracked since it was read; 0 when it has none. */
		public int pastKills()
		{
			if (past == null || past.isEmpty())
			{
				return 0;
			}
			int newest = past.values().stream().mapToInt(Past::getTrackedAt).max().orElse(0);
			return past.values().stream().mapToInt(Past::getKills).sum() + Math.max(0, trackedKills - newest);
		}

		/** Every item the Loot Tracker saved here. */
		public Map<Integer, Long> pastItems()
		{
			Map<Integer, Long> all = new HashMap<>();
			if (past != null)
			{
				past.values().forEach(p -> p.getItems().forEach((id, q) -> all.merge(id, q, Long::sum)));
			}
			return all;
		}

		/** True when the only word on lifetime kills is the Loot Tracker's. */
		public boolean kcFromPast()
		{
			return Math.max(logKc, gameKc) < 0 && pastKills() > trackedKills;
		}

		public boolean logImported()
		{
			return logRead > 0;
		}

		/** Drops the plugin saw (not hand-entered), optionally only those after the last collection log import. */
		public long observed(int itemId, boolean afterLog)
		{
			return drops.stream()
				.filter(d -> d.itemId == itemId && !d.manual && (!afterLog || d.time > logRead))
				.mapToLong(d -> Math.max(1, d.quantity))
				.sum();
		}

		public long observedThrough(int itemId, long through)
		{
			return drops.stream().filter(d -> d.itemId == itemId && !d.manual && d.time <= through)
				.mapToLong(d -> Math.max(1, d.quantity)).sum();
		}

		public long observedAfter(int itemId, long through)
		{
			return drops.stream().filter(d -> d.itemId == itemId && !d.manual && d.time > through)
				.mapToLong(d -> Math.max(1, d.quantity)).sum();
		}

		/** A lower bound: aggregate import and observations can overlap before its cutoff. */
		public long confirmed(int itemId)
		{
			UniqueSnapshot loot = lootTrackerUniques.get(itemId);
			return loot == null ? observed(itemId, false)
				: Math.max(loot.quantity, observedThrough(itemId, loot.time)) + observedAfter(itemId, loot.time);
		}

		public long manual(int itemId)
		{
			return drops.stream().filter(d -> d.itemId == itemId && d.manual).mapToLong(d -> Math.max(1, d.quantity))
				.sum();
		}

		/**
		 * Times received, without counting anything twice: with a collection log import, the log's count plus drops
		 * seen since; otherwise drops seen plus any entered by hand.
		 */
		public long received(int itemId)
		{
			if (logImported())
			{
				return logged.getOrDefault(itemId, 0) + observed(itemId, true);
			}
			return observed(itemId, false) + manual(itemId);
		}

		/** The plugin's kill number of the latest observed drop of an item, or empty. */
		public OptionalInt lastObserved(int itemId)
		{
			return drops.stream().filter(d -> d.itemId == itemId && !d.manual && d.observedKill > 0)
				.mapToInt(Drop::getObservedKill).max();
		}

		public Optional<Drop> last(int itemId)
		{
			return drops.stream().filter(d -> d.itemId == itemId).reduce((a, b) -> b);
		}
	}

	/** Running totals for one activity, or for the whole character; kept when old sessions are trimmed. */
	@Data
	@NoArgsConstructor
	public static final class Aggregate
	{
		private String label;
		private Kind kind;
		private int sessions;
		private long elapsedMs;
		private long activeMs;
		private long xp;
		private long value;
		private long kills;
		private long first;
		private long last;

		Aggregate copy()
		{
			Aggregate a = new Aggregate();
			a.label = label;
			a.kind = kind;
			a.sessions = sessions;
			a.elapsedMs = elapsedMs;
			a.activeMs = activeMs;
			a.xp = xp;
			a.value = value;
			a.kills = kills;
			a.first = first;
			a.last = last;
			return a;
		}

		public void add(Session s)
		{
			if (label == null)
			{
				label = s.getLabel();
				kind = s.getKind();
				first = s.getStart();
			}
			sessions++;
			elapsedMs += s.elapsed();
			activeMs += s.getActiveMs();
			xp += s.totalXp();
			value += s.getValue();
			kills += s.getKills();
			last = Math.max(last, s.getEnd());
		}
	}

	/** A drop the player wants to watch: a specific item, pet or missing collection log slot. */
	@Data
	@NoArgsConstructor
	public static final class Target
	{
		private String encounter;
		private int itemId;
		private String name;
	}

	@lombok.Value
	public static class UniqueSnapshot
	{
		long quantity;
		long time;
	}

	/** One saved Loot Tracker entry, and how many kills the plugin had tracked when it was read. */
	@lombok.Value
	public static class Past
	{
		int kills;
		long time;
		Map<Integer, Long> items;
		int trackedAt;
	}

	@Data
	@NoArgsConstructor
	public static final class Character
	{
		private int version = 2;
		private String name;
		private List<Session> sessions = new ArrayList<>();
		private Map<String, Boss> bosses = new TreeMap<>();
		/** Account-wide collection-log readings; shared items never gain historical boss attribution. */
		private Map<Integer, UniqueSnapshot> sharedUniques = new HashMap<>();
		private long bulkLogRead;
		private Map<Integer, String> itemNames = new HashMap<>();
		/** Totals per activity key, and for everything. */
		private Map<String, Aggregate> activities = new HashMap<>();
		private Aggregate lifetime = new Aggregate();
		/** Retained for older saves; uniques no longer require watch targets. */
		private List<Target> targets = new ArrayList<>();
		/** The session that was going when the data was last saved, so a crash or relog can pick it up again. */
		private Session open;
		private boolean openPaused;
		/** Which mistakes of older versions have been put right in this record. */
		private int tidied;
		/** Shown in History when the saved file could not be used. Never written. */
		private transient String loadProblem;
		/** A late reward can still correct a session that ended moments ago; older ones never change again. */
		private static final int CHANGEABLE = 8;

		/**
		 * A stable copy for another thread. Settled sessions are shared, so the cost does not grow with the history.
		 */
		public Character snapshot()
		{
			Character c = new Character();
			c.version = version;
			c.name = name;
			c.sessions = new ArrayList<>(sessions);
			for (int i = Math.max(0, sessions.size() - CHANGEABLE); i < sessions.size(); i++)
			{
				c.sessions.set(i, sessions.get(i).copy());
			}
			c.bosses = new TreeMap<>();
			bosses.forEach((k, b) -> c.bosses.put(k, b.copy()));
			c.sharedUniques = new HashMap<>(sharedUniques);
			c.bulkLogRead = bulkLogRead;
			c.itemNames = new HashMap<>(itemNames);
			c.activities = new HashMap<>();
			activities.forEach((k, a) -> c.activities.put(k, a.copy()));
			c.lifetime = lifetime == null ? null : lifetime.copy();
			c.targets = targets == null ? null : new ArrayList<>(targets);
			c.open = open == null ? null : open.copy();
			c.openPaused = openPaused;
			c.tidied = tidied;
			c.loadProblem = loadProblem;
			return c;
		}

		public Boss boss(String encounter)
		{
			return bosses.computeIfAbsent(encounter, e ->
			{
				Boss b = new Boss();
				b.setEncounter(e);
				b.setFirstSeen(System.currentTimeMillis());
				return b;
			});
		}

		/** Records a finished session in the history and the running totals. */
		public void finish(Session s, int maxSessions)
		{
			sessions.add(s);
			activities.computeIfAbsent(s.getKey(), k -> new Aggregate()).add(s);
			lifetime.add(s);
			int excess = sessions.size() - maxSessions;
			if (excess > 0)
			{
				sessions.subList(0, excess).clear();
			}
		}

		public boolean containsFinished(Session session)
		{
			for (int i = sessions.size() - 1; i >= 0; i--)
			{
				if (sessions.get(i) == session) return true;
			}
			return false;
		}

		/** The caller has matched an existing finished session by identity. Keep every total in sync. */
		public void adjustFinishedValue(Session session, long delta)
		{
			Aggregate activity = activities.get(session.getKey());
			session.setValue(session.getValue() + delta);
			activity.setValue(activity.getValue() + delta);
			lifetime.setValue(lifetime.getValue() + delta);
		}

		/** Replaces every trip the function has a better one for, and says how many. Settled trips are shared, so they never change in place. */
		public int replace(java.util.function.UnaryOperator<Session> better)
		{
			int changed = 0;
			for (int i = 0; i < sessions.size(); i++)
			{
				Session old = sessions.get(i), fixed = better.apply(old);
				if (fixed == null) continue;
				sessions.set(i, fixed);
				long more = fixed.getValue() - old.getValue();
				Aggregate activity = activities.get(old.getKey());
				if (activity != null) activity.setValue(activity.getValue() + more);
				lifetime.setValue(lifetime.getValue() + more);
				changed++;
			}
			return changed;
		}

		/** Older files had no running totals: build them once from the sessions they kept. */
		public void upgrade()
		{
			if (lifetime == null)
			{
				lifetime = new Aggregate();
			}
			if (activities == null)
			{
				activities = new HashMap<>();
			}
			if (targets == null)
			{
				targets = new ArrayList<>();
			}
			if (lifetime.getSessions() == 0 && !sessions.isEmpty())
			{
				for (Session s : sessions)
				{
					activities.computeIfAbsent(s.getKey(), k -> new Aggregate()).add(s);
					lifetime.add(s);
				}
			}
			version = 2;
		}
	}
}
