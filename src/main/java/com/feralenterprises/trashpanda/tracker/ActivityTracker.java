package com.feralenterprises.trashpanda.tracker;

import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.IntToLongFunction;
import java.util.function.Supplier;

/**
 * Decides what the player is doing from plain signals and keeps the current session. No RuneLite types, no threads,
 * no files.
 *
 * <p>A session is one stretch of one activity. It survives bank trips and short breaks. After a spell of inactivity
 * it pauses (the paused time is left out of its rates) and carries on if the same activity resumes; it ends when
 * another activity takes over, or after a long pause.
 */
public final class ActivityTracker
{
	/** Skills whose XP means fighting when the player has a target. */
	public static final Set<String> COMBAT_SKILLS = Set.of("Attack", "Strength", "Defence", "Ranged", "Magic",
		"Hitpoints", "Slayer");
	/** Skills that turn materials into products: their inventory losses are materials, gains are products. */
	public static final Set<String> PRODUCTION = Set.of("Cooking", "Smithing", "Crafting", "Fletching", "Herblore",
		"Firemaking", "Runecraft", "Construction", "Prayer", "Magic");
	/** How recently the player must have engaged an NPC for combat XP to count as fighting it. */
	static final long TARGET_MEMORY = 15_000;
	static final long COMBAT_PAUSE = 15_000;
	/** Signals a new activity needs before it takes over from one that is still going. */
	static final int SWITCH_SIGNALS = 3;
	/** After this long without the current activity, the first signal of another one switches straight away. */
	static final long SWITCH_QUIET = 45_000;
	/** Gaps between actions up to this long count as active time. */
	static final long ACTIVE_GAP = 30_000;

	public enum State
	{
		ACTIVE, AFK, BANKING, PAUSED
	}

	/** What the tracker needs to know about NPCs and bosses. */
	public interface Bosses
	{
		/** The boss encounter name for an NPC or kill-count name, or null when it is not a tracked boss. */
		String encounter(String name);
	}

	private final Bosses bosses;
	private final Consumer<Session> finished;
	private final IntToLongFunction price;
	private long pauseAfter;
	private long endAfter;
	private long minimumLength;

	private Session current;
	private boolean paused;
	private long pausedAt;
	private long lastSignal;
	private long lastActive;
	private long bankOpenedAt = -1;
	private boolean signalSinceBank;
	private long lastLapAt = -1;
	private Session candidate;
	private int candidateSignals;
	private String target;
	private long targetSeen;
	private int slayerLeft = -1;
	private String slayerTask;
	private final Map<String, Long> totalXp = new HashMap<>();

	/**
	 * @param pauseAfter inactivity after which the session pauses
	 * @param endAfter   pause after which the session is finished for good
	 */
	public ActivityTracker(Bosses bosses, Consumer<Session> finished, IntToLongFunction price, long pauseAfter,
		long endAfter, long minimumLength)
	{
		this.bosses = bosses;
		this.finished = finished;
		this.price = price;
		this.pauseAfter = pauseAfter;
		this.endAfter = endAfter;
		this.minimumLength = minimumLength;
	}

	public synchronized void configure(long pauseAfter, long endAfter, long minimumLength)
	{
		this.pauseAfter = pauseAfter;
		this.endAfter = endAfter;
		this.minimumLength = minimumLength;
	}

	// ---- signals ------------------------------------------------------------------------------------------------

	/** The player engaged an NPC. */
	public synchronized void target(String npcName, long now)
	{
		if (npcName != null && !npcName.isEmpty())
		{
			target = npcName;
			targetSeen = now;
		}
	}

	/** A sampled, live NPC target keeps its existing fight going even without XP (misses, freezes). */
	public synchronized void engagement(String npcName, long now)
	{
		if (npcName == null || npcName.isEmpty() || current == null || current.getKind() == Kind.SKILLING
			|| bankOpenedAt >= 0 || !current.getKey().equals(combatKey(npcName)))
		{
			return;
		}
		target(npcName, now);
		// Same key: resume the existing session and leave kills, loot and supplies where they are.
		signal(current.getKey(), now, null);
	}

	/** Verified XP gain in one skill; {@code total} is the skill's XP after the gain. */
	public synchronized void xp(String skill, long delta, long total, long now)
	{
		totalXp.put(skill, total);
		if (delta <= 0)
		{
			return;
		}
		Session s;
		if (COMBAT_SKILLS.contains(skill) && target != null && now - targetSeen <= TARGET_MEMORY)
		{
			s = signal(combatKey(target), now, () -> combat(target));
		}
		else if (COMBAT_SKILLS.contains(skill) && current != null && !paused && current.getKind() != Kind.SKILLING
			&& now - lastSignal <= TARGET_MEMORY)
		{
			s = signal(current.getKey(), now, null);
		}
		else if (COMBAT_SKILLS.contains(skill) && !"Magic".equals(skill) && !"Slayer".equals(skill))
		{
			s = signal("combat:", now, () -> named("combat:", "Combat", Kind.COMBAT, "Combat"));
		}
		else
		{
			s = signal("skill:" + skill, now, () -> named("skill:" + skill, skill, Kind.SKILLING, skill));
		}
		s.getXp().merge(skill, delta, Long::sum);
	}

	/**
	 * Inventory changes outside the bank and shops, by item: positive when gained, negative when lost. How they count
	 * depends on the activity: gathering keeps what it gets, production weighs products against materials, a fight
	 * counts supplies used up (net of gear swaps; its loot comes from loot events).
	 */
	public synchronized void inventory(Map<Integer, Long> delta, long now)
	{
		if (current == null || paused || delta.isEmpty() || now - lastSignal > TARGET_MEMORY)
		{
			return;
		}
		boolean fight = current.getKind() != Kind.SKILLING;
		boolean production = !fight && PRODUCTION.contains(primary(current));
		for (Map.Entry<Integer, Long> d : delta.entrySet())
		{
			int id = d.getKey();
			long q = d.getValue();
			long each = price.applyAsLong(id);
			if (q > 0 && fight)
			{
				// An item coming back (unequipped, picked up again) is no longer used up.
				long back = Math.min(q, current.getUsed().getOrDefault(id, 0L));
				if (back > 0)
				{
					current.getUsed().merge(id, -back, Long::sum);
					current.setCost(current.getCost() - back * each);
				}
			}
			else if (q > 0)
			{
				current.getItems().merge(id, q, Long::sum);
				current.setValue(current.getValue() + q * each);
			}
			else if (q < 0 && (fight || production))
			{
				current.getUsed().merge(id, -q, Long::sum);
				current.setCost(current.getCost() - q * each);
			}
		}
		current.getUsed().values().removeIf(v -> v <= 0);
	}

	public synchronized boolean recordsCombatSupplies(long now)
	{
		return current != null && !paused && current.getKind() != Kind.SKILLING
			&& now - lastSignal <= TARGET_MEMORY;
	}

	public synchronized void potionDoses(Map<String, PotionDoses.Usage> doses)
	{
		if (current == null || paused || current.getKind() == Kind.SKILLING)
		{
			return;
		}
		doses.forEach((family, usage) ->
		{
			current.getPotionDoses().merge(family, usage.getDoses(), Long::sum);
			if (usage.getIconId() > 0)
			{
				current.getPotionIcons().put(family, usage.getIconId());
			}
			current.setCost(current.getCost() + usage.getCost());
		});
	}

	/** A kill, from a kill-count message or an NPC's loot. */
	public synchronized Session kill(String name, long now)
	{
		Session s = signal(combatKey(name), now, () -> combat(name));
		s.setKills(s.getKills() + 1);
		return s;
	}

	/** A fight duration the game reported, in seconds, for the current fight. */
	public synchronized void killTime(int seconds)
	{
		if (current != null && current.getKind() != Kind.SKILLING && seconds > 0)
		{
			current.getKillTimes().add(seconds);
		}
	}

	/** Loot from a kill or a reward chest, with its total value. */
	public synchronized Session loot(String source, Map<Integer, Long> items, long value, long now)
	{
		Session s = current != null && !paused && current.getKind() != Kind.SKILLING && sameFight(source)
			? touch(now) : signal(combatKey(source), now, () -> combat(source));
		items.forEach((id, q) -> s.getItems().merge(id, q, Long::sum));
		s.setValue(s.getValue() + value);
		return s;
	}

	/** An Agility lap: the game's lap-count message. */
	public synchronized void lap(long now)
	{
		Session s = signal("skill:Agility", now, () -> named("skill:Agility", "Agility", Kind.SKILLING, "Agility"));
		s.setLaps(s.getLaps() + 1);
		if (lastLapAt > 0 && now - lastLapAt < 15 * 60_000L)
		{
			s.getLapTimes().add(now - lastLapAt);
			if (s.getLapTimes().size() > 500)
			{
				s.getLapTimes().remove(0);
			}
		}
		lastLapAt = now;
	}

	/** Another completion of something with its own count (Wintertodt, Tempoross, a raid), credited to this session. */
	public synchronized void completion(String name, long now)
	{
		if (current != null && !paused)
		{
			current.getCounts().merge(name, 1, Integer::sum);
			touch(now);
		}
	}

	/** Slayer monsters left on the task, from the game's task counter, and the monster when known. */
	public synchronized void slayer(int left, String task)
	{
		slayerLeft = left;
		slayerTask = task;
		if (current != null && current.getKind() != Kind.SKILLING && left >= 0)
		{
			if (task != null)
			{
				current.setSlayerTask(task);
			}
			if (current.getSlayerStart() < 0 || left > current.getSlayerStart())
			{
				current.setSlayerStart(left);
			}
			current.setSlayerLeft(left);
		}
	}

	/** The bank opened or closed: banking keeps a session going, and opening one closes a trip. */
	public synchronized void bank(boolean open, long now)
	{
		if (current == null || (paused && (!open || current.getKind() == Kind.SKILLING)))
		{
			bankOpenedAt = -1;
			return;
		}
		if (open)
		{
			boolean closeTrip = signalSinceBank;
			if (paused)
			{
				// Restocking resumes the same combat trip even after the short pause threshold.
				touch(now);
			}
			if (closeTrip)
			{
				current.setTrips(current.getTrips() + 1);
			}
			signalSinceBank = false;
			bankOpenedAt = now;
			lastSignal = now;
		}
		else if (bankOpenedAt >= 0)
		{
			current.setBankMs(current.getBankMs() + now - bankOpenedAt);
			bankOpenedAt = -1;
			lastSignal = now;
		}
	}

	/** Called every game tick: pauses an inactive session and finishes one paused for too long. */
	public synchronized void tick(long now)
	{
		if (current != null && !paused && bankOpenedAt < 0)
		{
			boolean combat = current.getKind() != Kind.SKILLING;
			if (now - lastSignal >= (combat ? COMBAT_PAUSE : pauseAfter))
			{
				pause();
				if (combat)
				{
					pausedAt = lastSignal + COMBAT_PAUSE;
				}
			}
		}
		if (current != null && paused && now - lastSignal >= endAfter)
		{
			finish();
		}
		if (candidate != null && now - candidate.getEnd() > SWITCH_QUIET)
		{
			candidate = null;
		}
	}

	/** Logout or shutdown: the session pauses, so a quick return carries on with it. */
	public synchronized void suspend()
	{
		if (current != null && !paused)
		{
			pause();
		}
		candidate = null;
		target = null;
		totalXp.clear();
	}

	/** Character change: everything ends. */
	public synchronized void stop()
	{
		finish();
		candidate = null;
		target = null;
		totalXp.clear();
	}

	/** Picks up a session saved before a restart or crash; it resumes if its activity continues. */
	public synchronized void restore(Session s, long now)
	{
		finish();
		current = s;
		paused = true;
		lastSignal = s.getEnd();
		pausedAt = lastSignal;
		tick(now);
	}

	// ---- reading ------------------------------------------------------------------------------------------------

	/** The current session, with its end set to the latest activity. */
	public synchronized Optional<Session> current()
	{
		if (current == null)
		{
			return Optional.empty();
		}
		Session s = current.copy();
		s.setEnd(lastSignal);
		return Optional.of(s);
	}

	public synchronized boolean paused()
	{
		return current != null && paused;
	}

	public synchronized State state(long now)
	{
		if (current == null || paused)
		{
			return State.PAUSED;
		}
		if (bankOpenedAt >= 0)
		{
			return State.BANKING;
		}
		return now - lastSignal > 20_000 ? State.AFK : State.ACTIVE;
	}

	public synchronized OptionalLong totalXp(String skill)
	{
		Long v = totalXp.get(skill);
		return v == null ? OptionalLong.empty() : OptionalLong.of(v);
	}

	// ---- internals ----------------------------------------------------------------------------------------------

	private static String primary(Session s)
	{
		String p = s.primarySkill();
		return p != null ? p : s.getSubject();
	}

	private boolean sameFight(String source)
	{
		String enc = bosses.encounter(source);
		return current.getKey().equals(combatKey(source))
			|| enc != null && enc.equals(current.getEncounter())
			|| current.getKey().equals("combat:");
	}

	private String combatKey(String name)
	{
		String enc = bosses.encounter(name);
		return enc != null ? "boss:" + enc : "combat:" + name.toLowerCase(Locale.ROOT);
	}

	private Session combat(String name)
	{
		String enc = bosses.encounter(name);
		return enc != null
			? named("boss:" + enc, enc, Kind.BOSS, enc)
			: named(combatKey(name), name, Kind.COMBAT, name);
	}

	private static Session named(String key, String label, Kind kind, String subject)
	{
		Session s = new Session();
		s.setKey(key);
		s.setLabel(label);
		s.setKind(kind);
		s.setSubject(subject);
		if (kind == Kind.BOSS)
		{
			s.setEncounter(label);
		}
		return s;
	}

	private Session touch(long now)
	{
		if (paused)
		{
			current.setPausedMs(current.getPausedMs() + Math.max(0, now - pausedAt));
			paused = false;
			lastActive = now;
		}
		else if (now - lastActive <= ACTIVE_GAP)
		{
			current.setActiveMs(current.getActiveMs() + now - lastActive);
			lastActive = now;
		}
		else
		{
			lastActive = now;
		}
		lastSignal = now;
		signalSinceBank = true;
		return current;
	}

	/** Routes a signal to the current session, or starts or switches to the activity it belongs to. */
	private Session signal(String key, long now, Supplier<Session> create)
	{
		if (current != null && current.getKey().equals(key))
		{
			candidate = null;
			return touch(now);
		}
		// A fight whose target was unknown at first takes the target's name once it is seen.
		if (current != null && !paused && current.getKey().equals("combat:") && create != null
			&& !key.startsWith("skill:"))
		{
			Session named = create.get();
			current.setKey(named.getKey());
			current.setLabel(named.getLabel());
			current.setKind(named.getKind());
			current.setSubject(named.getSubject());
			current.setEncounter(named.getEncounter());
			return touch(now);
		}
		// One weak XP signal (teleport, bone bury, or unnamed combat) is not proof a paused trip is over.
		boolean protectPausedFight = current != null && paused && current.getKind() != Kind.SKILLING
			&& (key.startsWith("skill:") || key.equals("combat:"));
		if (current == null || (!protectPausedFight && (paused || now - lastSignal >= SWITCH_QUIET)) || create == null)
		{
			finish();
			start(create == null ? named(key, key, Kind.COMBAT, key) : create.get(), now);
			return current;
		}
		if (candidate == null || !candidate.getKey().equals(key))
		{
			candidate = create.get();
			candidate.setStart(now);
			candidateSignals = 0;
		}
		candidate.setEnd(now);
		if (++candidateSignals >= SWITCH_SIGNALS)
		{
			Session next = candidate;
			candidate = null;
			finish();
			current = next;
			lastSignal = now;
			lastActive = now;
			signalSinceBank = true;
			return current;
		}
		return candidate;
	}

	private void start(Session s, long now)
	{
		if (s.getKind() != Kind.SKILLING && slayerLeft >= 0)
		{
			// The task count the game announced before this fight began.
			s.setSlayerStart(slayerLeft);
			s.setSlayerLeft(slayerLeft);
			s.setSlayerTask(slayerTask);
		}
		s.setStart(now);
		current = s;
		paused = false;
		lastSignal = now;
		lastActive = now;
		signalSinceBank = true;
		bankOpenedAt = -1;
		lastLapAt = -1;
	}

	private void pause()
	{
		paused = true;
		pausedAt = lastSignal;
		bankOpenedAt = -1;
	}

	private void finish()
	{
		if (current == null)
		{
			return;
		}
		Session done = current;
		done.setEnd(lastSignal);
		current = null;
		paused = false;
		boolean worthKeeping = done.elapsed() >= minimumLength || done.getKills() > 0 || !done.getDrops().isEmpty()
			|| done.getLaps() > 0;
		if (worthKeeping)
		{
			finished.accept(done);
		}
	}
}
