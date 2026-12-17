package com.feralenterprises.trashpanda.store;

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
		private Map<String, Long> potionDoses = new LinkedHashMap<>();
		private Map<String, Integer> potionIcons = new LinkedHashMap<>();
		private long value;
		private long cost;
		private int kills;
		private int trips;
		private List<Drop> drops = new ArrayList<>();
		/** Fight durations reported by the game, in seconds. */
		private List<Integer> killTimes = new ArrayList<>();
		/** Agility laps completed and their times, in milliseconds. */
		private int laps;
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

		public long totalXp()
		{
			long t = 0;
			for (long v : xp.values())
			{
				t += v;
			}
			return t;
		}

		/** Skill with the most XP this session, or null. */
		public String primarySkill()
		{
			return xp.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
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
			s.potionDoses = new LinkedHashMap<>(potionDoses);
			s.potionIcons = new LinkedHashMap<>(potionIcons);
			s.value = value;
			s.cost = cost;
			s.kills = kills;
			s.trips = trips;
			s.drops = new ArrayList<>(drops);
			s.killTimes = new ArrayList<>(killTimes);
			s.laps = laps;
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
		/** Kills the plugin observed. */
		private int trackedKills;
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
		private List<Drop> drops = new ArrayList<>();

		/** Lifetime kill count as best known: the game's own count, the collection log's, or the plugin's. */
		public int kc()
		{
			int sinceLog = logKc >= 0 ? logKc + Math.max(0, trackedKills - killsAtLogRead) : -1;
			return Math.max(Math.max(gameKc, sinceLog), trackedKills);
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
