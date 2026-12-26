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

	// A bank or a live timer can keep a session going without producing anything.
	private static final long SKILL_WINDOW = 1_200;
	private Session skillOwner;
	private long skillAt;
	private long skillWindow;
	private final Map<Integer, Long> beforeXp = new HashMap<>();
	private long beforeXpAt;
	private boolean servicePause;
	private boolean paused;
	private long pausedAt;
	private long lastSignal;
	private long lastActive;
	private long bankOpenedAt = -1;
	private boolean signalSinceBank;
	private long lastLapAt = -1;
	private Session candidate;
	private int candidateSignals;
	// While waiting for personal evidence of another phase, keep unnamed XP off the boss ledger.
	private long phaseUntil = -1;
	private boolean anonymousStart;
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
			anonymousStart = false;
			target = npcName;
			targetSeen = now;
		}
	}

	/** The name of the fight in progress, or null. */
	public synchronized String fightLabel()
	{
		return current == null || current.getKind() == Kind.SKILLING ? null : current.getLabel();
	}

	/**
	 * An ordinary monster fought during a boss trip. It does not end the trip unless the boss stays out of the
	 * picture for {@link #SWITCH_QUIET}.
	 */
	public synchronized boolean stray(String name, long now)
	{
		return bosses.encounter(name) == null && strayKey(combatKey(name), now);
	}

	private boolean strayKey(String key, long now)
	{
		return current != null && current.getKind() == Kind.BOSS && bankOpenedAt < 0
			&& key.startsWith("combat:") && !key.equals("combat:") && now - lastSignal < SWITCH_QUIET;
	}

	public synchronized boolean isCandidate(Session session)
	{
		return candidate != null && candidate == session;
	}

	/** A stray kill during a boss trip is filed on its own, so its loot never leaks into the boss session. */
	private void dropCandidate()
	{
		Session s = candidate;
		candidate = null;
		if (s == null || current == null || current.getKind() != Kind.BOSS || s.getKind() != Kind.COMBAT
			|| s.getKills() == 0)
		{
			return;
		}
		finished.accept(s);
	}

	private boolean phasePending()
	{
		return phaseUntil >= 0 && current != null && current.getKills() > 0
			&& candidate != null && "combat:".equals(candidate.getKey());
	}

	public synchronized void endPhases()
	{
		if (phasePending())
		{
			// With no confirmation the XP still belongs to ordinary combat.
			promote(candidate.getEnd());
			if (!paused) pause();
		}
		phaseUntil = -1;
		anonymousStart = false;
	}

	/** A personally observed phase or KC is the only way to claim provisional combat XP. */
	public synchronized void confirmedPhase(String name, long now, long window)
	{
		if (bankOpenedAt >= 0) return;
		if (phasePending() && now > phaseUntil) endPhases();
		if (fighting(name) && phasePending() && now >= candidate.getEnd())
		{
			Session hits = candidate;
			candidate = null;
			touch(hits.getStart());
			hits.getXp().forEach((skill, gain) -> current.getXp().merge(skill, gain, Long::sum));
			touch(hits.getEnd());
		}
		// The very first target may only be visible at the head. Require a recent
		// series of local, still unnamed combat gains with no intervening boundary.
		if (anonymousStart && current != null && "combat:".equals(current.getKey()) && paused
			&& current.getStart() < lastSignal && now >= lastSignal && now - lastSignal <= SWITCH_QUIET
			&& now - current.getStart() <= window && target == null && candidate == null)
		{
			touch(now);
		}
		if (current != null && "combat:".equals(current.getKey()) && (paused || !anonymousStart))
		{
			finish();
		}
		confirmedFight(name, now);
		if (fighting(name)) phaseUntil = now + window;
	}

	/** An unambiguous encounter interaction can precede the first XP drop and supplies used. */
	public synchronized void confirmedFight(String name, long now)
	{
		if (bankOpenedAt >= 0)
		{
			return;
		}
		target(name, now);
		String key = combatKey(name);
		if (candidate != null && key.equals(candidate.getKey()))
		{
			promote(now);
			return;
		}
		dropCandidate();
		if (current != null && !current.getKey().equals(key) && !current.getKey().equals("combat:"))
		{
			finish();
		}
		signal(key, now, () -> combat(name));
	}

	/** Explicit game evidence beats a pending switch. Preserve same-tick XP that arrived before its context. */
	public synchronized void activity(Activity activity, long now)
	{
		endPhases();
		target = null;
		if (current != null && activity.key.equals(current.getKey()))
		{
			candidate = null;
			touch(now);
			return;
		}
		if (candidate != null && plainGain(candidate, activity, now - candidate.getEnd()))
		{
			promote(now);
		}
		else if (current == null || paused || !plainGain(current, activity, now - lastSignal))
		{
			finish();
			candidate = null;
			start(named(activity.key, activity.label, activity.combat ? Kind.COMBAT : Kind.SKILLING, activity.label), now);
			skillOwner = null;
			if (activity.combat)
			{
				inventoryBoundary();
			}
			return;
		}
		current.setKey(activity.key);
		current.setLabel(activity.label);
		current.setSubject(activity.label);
		current.setKind(activity.combat ? Kind.COMBAT : Kind.SKILLING);
		touch(now);
	}

	private static boolean plainGain(Session s, Activity a, long age)
	{
		return age >= 0 && age <= SKILL_WINDOW && (s.getKey().startsWith("skill:") || s.getKey().equals("combat:"))
			&& s.primarySkill() != null && a.accepts(s.primarySkill()) && s.elapsed() <= SKILL_WINDOW;
	}

	public synchronized boolean hasSession()
	{
		return current != null;
	}

	public synchronized boolean isCurrent(Session session)
	{
		return current != null && current == session;
	}

	/** A late count advances the same running trip only, without resuming or switching activities. */
	public synchronized void confirmTime(Session session, long now)
	{
		if (isCurrent(session) && !paused && bankOpenedAt < 0 && now > lastSignal)
		{
			touch(now);
		}
	}

	public synchronized boolean fighting(String encounter)
	{
		return current != null && encounter.equals(current.getEncounter());
	}

	/** Rewards from an arena or a helper belong to the session, without any boss KC or rare-drop claims. */
	public synchronized void reward(Map<Integer, Long> items, long value, long now)
	{
		if (current != null)
		{
			touch(now);
			items.forEach((id, q) -> current.getItems().merge(id, q, Long::sum));
			current.setValue(current.getValue() + value);
		}
	}

	public synchronized void activityKill(Activity a, long now)
	{
		activity(a, now);
		current.setKills(current.getKills() + 1);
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
		xp(skill, delta, total, now, null);
	}

	public synchronized void xp(String skill, long delta, long total, long now, Activity activity)
	{
		totalXp.put(skill, total);
		if (delta <= 0)
		{
			return;
		}
		Session s;
		if (activity != null)
		{
			activity(activity, now);
			s = current;
		}
		else if (COMBAT_SKILLS.contains(skill) && target != null && now - targetSeen <= TARGET_MEMORY)
		{
			s = signal(combatKey(target), now, () -> combat(target));
		}
		else if (COMBAT_SKILLS.contains(skill) && current != null && !paused && current.getKind() != Kind.SKILLING
			&& !current.getKey().startsWith("activity:") && now - lastSignal <= TARGET_MEMORY)
		{
			s = signal(current.getKey(), now, null);
		}
		else if (COMBAT_SKILLS.contains(skill) && !"Magic".equals(skill) && !"Slayer".equals(skill))
		{
			s = signal("combat:", now, () -> named("combat:", "Combat", Kind.COMBAT, "Combat"));
		}
		else if ("Prayer".equals(skill) && fighting() && now - lastSignal <= TARGET_MEMORY)
		{
			// A bonecrusher or an offering spell. It belongs to the fight but does not keep it going.
			current.getXp().merge(skill, delta, Long::sum);
			return;
		}
		else
		{
			s = signal("skill:" + skill, now, () -> named("skill:" + skill, skill, Kind.SKILLING, skill));
		}
		s.getXp().merge(skill, delta, Long::sum);
		if (s.getKind() == Kind.SKILLING && bankOpenedAt < 0)
		{
			skillSignal(s, now, SKILL_WINDOW);
		}
		else
		{
			inventoryBoundary();
		}
	}

	/** The player died. A trip that has been quiet for a minute is not blamed for it. */
	public synchronized boolean died(long now)
	{
		if (current == null || paused && now - lastSignal > 60_000)
		{
			return false;
		}
		current.setDeaths(current.getDeaths() + 1);
		inventoryBoundary();
		return true;
	}

	private boolean fighting()
	{
		return current != null && !paused && bankOpenedAt < 0 && current.getKind() != Kind.SKILLING;
	}

	/** Burying or scattering during a fight, or later while some of that fight's own bones are left. */
	private boolean ownsOffering(int id)
	{
		return fighting() || current != null && !servicePause && bankOpenedAt < 0 && current.getKind() != Kind.SKILLING
			&& current.getItems().getOrDefault(id, 0L) > current.getBuried().getOrDefault(id, 0L);
	}

	/** Prayer XP from a bone or ashes the player clicked. False when it is Prayer training instead. */
	public synchronized boolean offeringXp(int id, long delta, long total, long now)
	{
		if (delta <= 0 || !ownsOffering(id))
		{
			return false;
		}
		totalXp.put("Prayer", total);
		touch(now).getXp().merge("Prayer", delta, Long::sum);
		return true;
	}

	/** One clicked bone or pile of ashes left the inventory. Its price is a cost: it was not kept to sell. */
	public synchronized boolean offered(int id, long now)
	{
		if (!ownsOffering(id))
		{
			return false;
		}
		touch(now).getBuried().merge(id, 1L, Long::sum);
		current.setCost(current.getCost() + Math.max(0, price.applyAsLong(id)));
		return true;
	}

	/** A transfer, logout or bank visit breaks any link between XP and inventory on either side. */
	public synchronized void inventoryBoundary()
	{
		skillOwner = null;
		beforeXp.clear();
	}

	/** The client can hop worlds without sending a close for a previously open interface. */
	public synchronized void leaveInterfaces()
	{
		target = null;
		dropCandidate();
		bankOpenedAt = -1;
		inventoryBoundary();
	}

	/** A confirmed collection or decant ends the current stretch of play without erasing the trip. */
	public synchronized void interruptForService()
	{
		inventoryBoundary();
		target = null;
		dropCandidate();
		if (current != null)
		{
			if (!paused)
			{
				pause();
			}
			servicePause = true;
		}
	}

	private void skillSignal(Session owner, long now, long window)
	{
		skillOwner = owner;
		skillAt = now;
		skillWindow = window;
		if (!beforeXp.isEmpty() && now >= beforeXpAt && now - beforeXpAt <= SKILL_WINDOW)
		{
			record(owner, beforeXp);
		}
		beforeXp.clear();
	}

	private boolean recentSkill(long now)
	{
		return skillOwner != null && (skillOwner == current || skillOwner == candidate)
			&& now >= skillAt && now - skillAt <= skillWindow;
	}

	/** Ground pickups are transfers except for the marks collected along an Agility course. */
	public synchronized boolean keepPickup(int id)
	{
		return current != null && !paused && Presentation.of(current) == Presentation.AGILITY
			&& SkillItems.agilityMark(id);
	}

	/** Attribute only to the skill that earned XP, including a new skill awaiting the switch threshold. */
	public synchronized void inventory(Map<Integer, Long> delta, long now)
	{
		if (delta.isEmpty() || bankOpenedAt >= 0)
		{
			return;
		}
		if (recentSkill(now))
		{
			record(skillOwner, delta);
		}
		else if (recordsCombatSupplies(now))
		{
			record(current, delta);
		}
		else
		{
			// The client can deliver an inventory update before StatChanged in the same tick.
			// A rooftop mark may also be picked up between obstacles without another XP drop.
			for (Map.Entry<Integer, Long> entry : delta.entrySet())
			{
				if (entry.getValue() > 0 && keepPickup(entry.getKey()))
				{
					record(current, Map.of(entry.getKey(), entry.getValue()));
				}
				else if (!servicePause && (current == null || current.getKind() == Kind.SKILLING || paused))
				{
					if (now < beforeXpAt || now - beforeXpAt > SKILL_WINDOW)
					{
						beforeXp.clear();
					}
					beforeXpAt = now;
					beforeXp.merge(entry.getKey(), entry.getValue(), Long::sum);
				}
			}
		}
	}

	private void record(Session owner, Map<Integer, Long> delta)
	{
		boolean fight = owner.getKind() != Kind.SKILLING;
		Presentation display = Presentation.of(owner);
		boolean production = display == Presentation.PRODUCTION;
		for (Map.Entry<Integer, Long> d : delta.entrySet())
		{
			int id = d.getKey();
			long q = d.getValue();
			if (q == 0 || (q < 0 && !fight && !production)
				|| (!fight && display != Presentation.MINIGAME && !SkillItems.accepts(primary(owner), id)))
			{
				continue;
			}
			long each = price.applyAsLong(id);
			if (q > 0 && fight)
			{
				// Gear returning to inventory cancels its earlier loss. Ground pickups are filtered upstream.
				long back = Math.min(q, owner.getUsed().getOrDefault(id, 0L));
				if (back > 0)
				{
					owner.getUsed().merge(id, -back, Long::sum);
					owner.setCost(owner.getCost() - back * each);
				}
			}
			else if (q > 0)
			{
				owner.getItems().merge(id, q, Long::sum);
				owner.setValue(owner.getValue() + q * each);
			}
			else if (q < 0 && (fight || production))
			{
				owner.getUsed().merge(id, -q, Long::sum);
				owner.setCost(owner.getCost() - q * each);
			}
		}
		owner.getUsed().values().removeIf(v -> v <= 0);
	}

	/** Turning materials into something else, such as crafting or cooking. */
	public synchronized boolean producing()
	{
		return current != null && !paused && Presentation.of(current) == Presentation.PRODUCTION;
	}

	public synchronized boolean recordsCombatSupplies(long now)
	{
		return current != null && !paused && bankOpenedAt < 0 && current.getKind() != Kind.SKILLING
			&& !recentSkill(now) && now - lastSignal <= TARGET_MEMORY;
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
		if (current != null && current.getKey().equals("skill:Agility")
			&& lastLapAt >= 0 && now - lastLapAt < 3_000)
		{
			return;
		}
		if (candidate != null && candidate.getKey().equals("skill:Agility"))
		{
			promote(now);
		}
		if (current != null && !current.getKey().equals("skill:Agility"))
		{
			finish();
		}
		Session s = signal("skill:Agility", now, () -> named("skill:Agility", "Agility", Kind.SKILLING, "Agility"));
		s.setLaps(s.getLaps() + 1);
		skillSignal(s, now, SKILL_WINDOW);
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
			if (current.getKind() == Kind.SKILLING)
			{
				// Rewards can follow the completion message by several ticks.
				skillSignal(current, now, TARGET_MEMORY);
			}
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
		inventoryBoundary();
		if (current == null || (paused && (!open || servicePause || current.getKind() == Kind.SKILLING)))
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

	/** Respawn time belongs to the trip. Keep its clock current without inventing attacks or hands-on time. */
	public synchronized void waitInRoom(String name, long now)
	{
		if (!fighting(name) || bankOpenedAt >= 0 || servicePause) return;
		if (paused) touch(now);
		lastSignal = Math.max(now, lastSignal);
	}

	public synchronized void leaveRoom(String name)
	{
		if (!fighting(name)) return;
		target = null;
		dropCandidate();
		inventoryBoundary();
		finish();
	}

	/** Called every game tick: pauses an inactive session and finishes one paused for too long. */
	public synchronized void tick(long now)
	{
		tick(now, false);
	}

	public synchronized void tick(long now, boolean betweenPhases)
	{
		beforeXp.clear();
		if (current != null && !paused && bankOpenedAt < 0)
		{
			boolean combat = current.getKind() != Kind.SKILLING;
			if (!betweenPhases && now - lastSignal >= (combat ? COMBAT_PAUSE : pauseAfter))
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
		if (phaseUntil >= 0 && now > phaseUntil) endPhases();
		if (!phasePending() && candidate != null && now - candidate.getEnd() > SWITCH_QUIET)
		{
			dropCandidate();
		}
	}

	/** Logout or shutdown: the session pauses, so a quick return carries on with it. */
	public synchronized void suspend()
	{
		endPhases();
		inventoryBoundary();
		if (current != null && !paused)
		{
			pause();
		}
		dropCandidate();
		target = null;
		totalXp.clear();
	}

	/** Character change: everything ends. */
	public synchronized void stop()
	{
		slayerLeft = -1;
		slayerTask = null;
		bankOpenedAt = -1;
		inventoryBoundary();
		finish();
		candidate = null;
		target = null;
		totalXp.clear();
	}

	/** Picks up a session saved before a restart or crash; it resumes if its activity continues. */
	public synchronized void restore(Session s, long now)
	{
		inventoryBoundary();
		finish();
		current = s;
		paused = true;
		lastSignal = s.getEnd();
		pausedAt = lastSignal;
		tick(now);
	}

	/** Swaps the running trip for a better version of itself. False when there is none. */
	public synchronized boolean replace(java.util.function.UnaryOperator<Session> better)
	{
		Session fixed = current == null ? null : better.apply(current);
		if (fixed == null) return false;
		current = fixed;
		return true;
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
		now = Math.max(lastSignal, now);
		servicePause = false;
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
		if (!key.startsWith("skill:"))
		{
			inventoryBoundary();
		}
		if (phaseUntil >= 0 && (now > phaseUntil || current == null
			|| !key.equals("combat:") && !key.equals(current.getKey()))) endPhases();
		if (phaseUntil >= 0 && key.equals("combat:") && current != null && current.getKills() > 0)
		{
			if (!phasePending())
			{
				dropCandidate();
				candidate = named(key, "Combat", Kind.COMBAT, "Combat");
				candidate.setStart(now);
				candidateSignals = 0;
			}
			candidate.setEnd(now);
			return candidate;
		}
		if (current != null && current.getKey().equals(key))
		{
			dropCandidate();
			return touch(now);
		}
		// A fight whose target was unknown at first takes the target's name once it is seen.
		if (current != null && !paused && current.getKey().equals("combat:") && create != null
			&& !key.startsWith("skill:"))
		{
			Session named = create.get();
			anonymousStart = false;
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
		boolean stray = strayKey(key, now);
		if (!stray && candidate != null && candidate.getKey().equals(key) && candidate.getKind() == Kind.COMBAT
			&& current != null && current.getKind() == Kind.BOSS && (paused || now - lastSignal >= SWITCH_QUIET))
		{
			// The boss is over after all. Keep what the new fight has recorded so far.
			promote(now);
			return current;
		}
		if (current == null || create == null
			|| !stray && !protectPausedFight && (paused || now - lastSignal >= SWITCH_QUIET))
		{
			finish();
			start(create == null ? named(key, key, Kind.COMBAT, key) : create.get(), now);
			return current;
		}
		if (candidate == null || !candidate.getKey().equals(key))
		{
			dropCandidate();
			candidate = create.get();
			candidate.setStart(now);
			candidateSignals = 0;
		}
		candidate.setEnd(now);
		if (++candidateSignals >= SWITCH_SIGNALS && !stray)
		{
			promote(now);
			return current;
		}
		return candidate;
	}

	private void promote(long now)
	{
		Session next = candidate;
		candidate = null;
		finish();
		start(next, next.getStart());
		touch(now);
	}

	private void start(Session s, long now)
	{
		servicePause = false;
		if (s.getKind() == Kind.SKILLING)
		{
			target = null;
		}
		if (s.getKind() != Kind.SKILLING && slayerLeft > 0)
		{
			// The task count the game announced before this fight began.
			s.setSlayerStart(slayerLeft);
			s.setSlayerLeft(slayerLeft);
			s.setSlayerTask(slayerTask);
		}
		s.setStart(now);
		current = s;
		anonymousStart = "combat:".equals(s.getKey());
		paused = false;
		lastSignal = now;
		lastActive = now;
		signalSinceBank = true;
		bankOpenedAt = -1;
		lastLapAt = -1;
	}

	private void pause()
	{
		inventoryBoundary();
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
		servicePause = false;
		phaseUntil = -1;
		anonymousStart = false;
		Session done = current;
		done.setEnd(lastSignal);
		current = null;
		paused = false;
		boolean worthKeeping = done.elapsed() >= minimumLength || done.getKills() > 0 || !done.getDrops().isEmpty()
			|| done.getLaps() > 0 || !done.getCounts().isEmpty();
		if (worthKeeping && !done.empty())
		{
			finished.accept(done);
		}
	}
}
