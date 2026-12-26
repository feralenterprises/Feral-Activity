package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.CharacterStore;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.Activity;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import com.feralenterprises.trashpanda.tracker.Tidy;
import com.feralenterprises.trashpanda.tracker.Superiors;
import java.util.*;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Item;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;

/**
 * Everything the plugin knows about a character, fed with plain observations. The RuneLite plugin only translates
 * game events into these calls, so whole play sessions can be replayed in tests. Not thread-safe: call it from one
 * thread (the client thread).
 */
public final class ActivityService
{
	/** "Your Vorkath kill count is: 412.", "Your Barrows chest count is: 52.", "Your subdued Wintertodt count is: 3." */
	static final Pattern COUNT = Pattern.compile(
		"^Your (?<name>.+?) count is:?\\s*(?<n>[0-9][0-9,]*)(?:[.!]|$)", Pattern.CASE_INSENSITIVE);
	private static final Pattern HOMES = Pattern.compile(
		"^You have completed ([0-9,]+) contracts? with a total of [0-9,]+ points?\\.");
	private static final Pattern FLOOR = Pattern.compile("^You have completed Floor ([0-9]+) of the Hallowed Sepulchre!.*");
	private static final Pattern DURATION = Pattern.compile(
		"(?i)(?:Fight duration|Duration|Challenge duration)[^:]*:\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{2})");
	private static final Pattern MODE = Pattern.compile(
		"(?i):? (?:entry|story|hard|expert|challenge) mode$|^corrupted (?=gauntlet$)");
	private static final Pattern NEW_TASK = Pattern.compile(
		"(?:new task is to kill|assigned to kill)\\s*(?:\\d+\\s+)?(?<name>[^;.]+?)(?:;|\\.|$)");
	/** A kill-count message and a loot event for the same kill arrive within this window of each other. */
	private static final long SAME_KILL = 3_000;

	/** Where the service reports to. */
	public interface Output
	{
		/** A short chat line for the player, coloured as an RGB value. */
		void say(String text, int rgb);

		/** The saved record changed: save it and redraw. */
		void changed();

		/** Something that cannot be read back from the game later, such as a rare drop: save it soon. */
		default void important()
		{
		}
	}

	/** The player's settings that change behaviour. */
	public interface Settings
	{
		long pauseAfterMs();

		long endAfterMs();

		long minimumMs();

		boolean dropMessages();

		boolean logMessages();
	}

	private final DropTable table;
	private final IntToLongFunction price;
	private final IntFunction<String> itemName;
	/** Things that are worn and never used up: taking them out of the bag costs nothing. */
	private IntPredicate gear = id -> false;
	private final Output out;
	private final Settings settings;
	private final ActivityTracker tracker;

	private Character data;
	private final Map<String, Integer> xpSeen = new HashMap<>();
	private Map<Integer, Long> inventory;
	private Item[] lastSlots;
	private final InventoryMoves moves = new InventoryMoves();
	/** Items moved with the last click before closing a bank or shop can arrive just after it closes. */
	private static final long CLOSING = 1_200;
	private long transferClosedAt = -1;
	private boolean bankOpen;
	private boolean shopOpen;
	private static final Set<Integer> BANKS = Set.of(InterfaceID.BANKMAIN, InterfaceID.BANK_DEPOSITBOX,
		InterfaceID.SHARED_BANK, InterfaceID.BANK_DEPOSIT_IMP);
	private static final Set<Integer> TRANSFERS = Set.of(InterfaceID.SHOPMAIN, InterfaceID.GE_OFFERS,
		InterfaceID.GE_COLLECT, InterfaceID.TRADEMAIN, InterfaceID.TRADECONFIRM, InterfaceID.SEED_VAULT,
		InterfaceID.SEED_VAULT_DEPOSIT, InterfaceID.FARMING_TOOLS, InterfaceID.TACKLE_BOX_MAIN,
		InterfaceID.RAIDS_STORAGE_PRIVATE, InterfaceID.RAIDS_STORAGE_SHARED, InterfaceID.RAIDS_STORAGE_SIDE,
		InterfaceID.WILDERNESS_LOOTINGBAG, InterfaceID.POH_COSTUMES, InterfaceID.PREPOT_DEVICE);
	private final Set<Integer> bankScreens = new HashSet<>();
	private final Set<Integer> transferScreens = new HashSet<>();
	private final Set<Integer> serviceScreens = new HashSet<>();
	private final ActivitySignals signals = new ActivitySignals();
	private final Map<String, Integer> counts = new HashMap<>();
	private final Map<Activity, Long> messages = new EnumMap<>(Activity.class);
	private final Map<String, Pile> piles = new HashMap<>();
	private final Map<String, Long> lootKillAt = new HashMap<>();
	private String slayerTask;
	private final IntFunction<PotionDoses.Vial> identifyPotion;
	private int lastDoseClicked = -1;
	private long lastDoseClickAt;
	/** The bone or ashes last clicked to bury or scatter. One click uses one item. */
	private int offering;
	private long offeredAt = -1;
	/** From a death until fighting or skilling resumes, items lost and reclaimed are not supplies. */
	private long diedAt = -1;
	private boolean recovering;
	private static final long SAME_DEATH = 10_000;
	private static final long DEATH_XP = 6_000;
	/** Runes, scales or darts last used on a weapon that stores charges, waiting for the amount to be entered. */
	private int charging;
	private int chargingItem;
	private long chargingAt = -1;
	private static final long CHARGE_MS = 10_000;
	private static final Pattern UNCHARGED = Pattern.compile("uncharged|\\((empty|inactive)\\)"
		+ "|(craw's|viggora's|thammaron's|webweaver|ursine|accursed).*\\(u\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern CHARGED = Pattern.compile("^(trident of the|toxic blowpipe|toxic staff of the dead"
		+ "|uncharged (toxic )?trident|sanguinesti staff|holy sanguinesti|tumeken's shadow|(holy |sanguine )?scythe of vitur"
		+ "|serpentine helm|magma helm|tanzanite helm|venator bow|craw's bow|webweaver bow|viggora's chainmace"
		+ "|ursine chainmace|thammaron's sceptre|accursed sceptre|warped sceptre|bone staff|arclight|emberlight"
		+ "|iban's staff|bracelet of ethereum|crystal (bow|shield|helm|body|legs)|bow of faerdhinen|blade of saeldor)",
		Pattern.CASE_INSENSITIVE);
	private static final long OFFER_MS = 5_000;
	private long explosiveClickedAt = -1;
	private long krakenLootAt = -1;
	private final TeamFight teamFight = new TeamFight();
	private boolean inNightmare;
	private final Hueycoatl huey = new Hueycoatl();
	private boolean leftHuey;
	private final NpcReports reports = new NpcReports();
	// Only live references within the short pairing window. Never persist these across a hop or login.
	private final Map<String, Session> recentKills = new HashMap<>();
	private long hueyLootAt = -1;
	private long durationAt = -1;
	private String lastDuration;
	private static final Set<String> HIT_XP = Set.of("Attack", "Strength", "Defence", "Ranged", "Hitpoints", "Magic");

	private static long rewardWindow(String encounter)
	{
		return TeamOdds.supported(encounter) ? Hueycoatl.REWARD_WINDOW : SAME_KILL;
	}

	public ActivityService(DropTable table, IntToLongFunction price, IntFunction<String> itemName, Output out,
		Settings settings)
	{
		this(table, price, itemName, out, settings, id -> null);
	}

	public ActivityService(DropTable table, IntToLongFunction price, IntFunction<String> itemName, Output out,
		Settings settings, IntFunction<PotionDoses.Vial> identifyPotion)
	{
		this.identifyPotion = identifyPotion;
		this.table = table;
		this.price = price;
		this.itemName = itemName;
		this.out = out;
		this.settings = settings;
		this.tracker = new ActivityTracker(this::encounterName, this::finished, price, settings.pauseAfterMs(),
			settings.endAfterMs(), settings.minimumMs());
	}

	void gear(IntPredicate worn)
	{
		gear = worn;
	}

	/** Puts right what older versions counted wrong, once for each record. Says how many trips changed. The first step only runs when something will. */
	int tidy(Runnable first)
	{
		if (data == null || data.getTidied() >= Tidy.VERSION) return 0;
		java.util.function.UnaryOperator<Session> better = s -> Tidy.trip(s, gear, price);
		if (data.getSessions().stream().anyMatch(s -> better.apply(s) != null) || tracker.current().filter(s -> better.apply(s) != null).isPresent())
			first.run();
		int changed = data.replace(better) + (tracker.replace(better) ? 1 : 0);
		data.setTidied(Tidy.VERSION);
		if (changed > 0) out.changed();
		return changed;
	}

	/** Names and prices for items that were read, not received. */
	void learn(Collection<Integer> ids)
	{
		remember(ids);
		ids.forEach(price::applyAsLong);
	}

	private String encounterName(String name)
	{
		return table.find(name).map(Encounter::getEncounter).orElse(null);
	}

	public ActivityTracker tracker()
	{
		return tracker;
	}

	public Character data()
	{
		return data;
	}

	public void configure()
	{
		tracker.configure(settings.pauseAfterMs(), settings.endAfterMs(), settings.minimumMs());
	}

	// ---- character lifecycle -------------------------------------------------------------------------------------

	/** A character's record has been loaded: upgrade it and pick up any session left open by a restart or crash. */
	public void bind(Character loaded, String name, long now)
	{
		tracker.stop();
		leftHuey = false;
		recovering = false;
		diedAt = chargingAt = -1;
		data = loaded;
		data.upgrade();
		if (name != null)
		{
			data.setName(name);
		}
		Session open = data.getOpen();
		data.setOpen(null);
		if (open != null)
		{
			tracker.restore(open, now);
		}
		xpSeen.clear();
		slayerTask = null;
		counts.clear();
		messages.clear();
		worldChanged();
		out.changed();
	}

	/** Logout or plugin stop: the session pauses and is kept with the record, so a quick return carries on. */
	public Character suspend()
	{
		tracker.suspend();
		prepareSave();
		Character d = data;
		xpSeen.clear();
		worldChanged();
		return d;
	}

	/** Another character: the current one's session ends and its record is handed back for saving. */
	public Character unbind()
	{
		Character d = suspend();
		data = null;
		return d;
	}

	/** Puts the session in progress into the record, so a save keeps it through a crash. */
	public void prepareSave()
	{
		if (data != null)
		{
			data.setOpen(tracker.current().orElse(null));
			data.setOpenPaused(tracker.paused());
		}
	}

	private void finished(Session s)
	{
		if (data != null)
		{
			data.finish(s, CharacterStore.MAX_SESSIONS);
			out.changed();
		}
	}

	// ---- observations -------------------------------------------------------------------------------------------

	void baseline(String skill, int total, long now)
	{
		if (total >= xpSeen.getOrDefault(skill, 0))
		{
			xpSeen.put(skill, total);
			tracker.xp(skill, 0, total, now);
		}
	}

	public void xp(String skill, int total, long now)
	{
		xp(skill, total, now, null);
	}

	void xp(String skill, int total, long now, WorldPoint tile)
	{
		if (skill == null || "Overall".equalsIgnoreCase(skill) || total < 0 || data == null)
		{
			return;
		}
		Integer before = xpSeen.get(skill);
		// A delayed stat packet must never lower the baseline for the next gain.
		if (before != null && total < before) return;
		xpSeen.put(skill, total);
		int delta = before == null ? 0 : total - before;
		if (delta <= 0 || !serviceScreens.isEmpty())
		{
			tracker.xp(skill, 0, total, now);
			return;
		}
		Activity activity = signals.forSkill(skill, now);
		if (activity == null && playing() && huey.betweenPhases(now) && HIT_XP.contains(skill)
			&& tracker.fighting(Hueycoatl.NAME))
		{
			tracker.engagement(Hueycoatl.NAME, now);
		}
		if (now - diedAt > DEATH_XP)
		{
			recovering = false;
		}
		if (activity == null && playing() && "Prayer".equals(skill) && offering(now)
			&& tracker.offeringXp(offering, delta, total, now))
		{
			return;
		}
		tracker.xp(skill, delta, total, now, activity);
		if (activity == null && playing() && "Agility".equals(skill) && CourseEnds.matches(tile))
		{
			tracker.lap(now);
		}
	}

	void nightmareRoom(boolean inside, long now)
	{
		if (!inside && inNightmare)
		{
			tracker.leaveRoom(NightmareRoom.NAME);
			teamFight.reset();
		}
		inNightmare = inside && tracker.fighting(NightmareRoom.NAME);
		if (inNightmare && playing() && tracker.paused()) tracker.waitInRoom(NightmareRoom.NAME, now);
	}

	void damage(int id, int amount, boolean mine, long now)
	{
		if (!playing() || amount <= 0) return;
		String owner = TeamFight.owner(id);
		if (owner == null || NightmareRoom.totem(id) && !tracker.fighting(NightmareRoom.NAME)) return;
		if (mine) fight(owner, now);
		else if (Hueycoatl.NAME.equals(owner)) return;
		teamFight.hit(owner, id, amount, mine, now);
	}

	void newAttempt(int id)
	{
		if (id == NpcID.NEX_SPAWNING || id == NpcID.NIGHTMARE_INITIAL || id == NpcID.HUEY_HEAD_RESPAWN_PLACEHOLDER)
			teamFight.spawn();
	}

	private TeamOdds.Kill recentTeamKill(String name, long now)
	{
		if (data == null || !recentKills.containsKey(name)) return null;
		Boss b = data.boss(name);
		return b.getTeamOdds() != null && now >= b.getLastKill() && now - b.getLastKill() <= rewardWindow(name)
			? b.getTeamOdds().getLast() : null;
	}

	void personalReward(String name, Map<Integer, Long> items, long now)
	{
		if (!TeamOdds.NEX.equals(name) && !NightmareRoom.NAME.equals(name)) return;
		TeamOdds.Kill kill = recentTeamKill(name, now);
		if (kill == null) return;
		TeamFight.personal(kill, items);
		out.changed();
	}

	void seedSignals(java.util.function.IntUnaryOperator readVarbit)
	{
		signals.seed(readVarbit);
		huey.area(readVarbit.applyAsInt(VarbitID.HUEY_IN_AREA) != 0);
	}

	private boolean playing()
	{
		return data != null && !bankOpen && !shopOpen && serviceScreens.isEmpty();
	}

	private void observe(Activity activity, long now)
	{
		if (activity != null && playing())
		{
			tracker.activity(activity, now);
		}
	}

	void activityScreen(int id, boolean open, long now)
	{
		if (id == InterfaceID.CONFIRMDESTROY) moves.warning(open, now);
		observe(signals.screen(id, open), now);
	}

	void animation(int id, long now)
	{
		if (playing())
		{
			observe(signals.animation(id, now), now);
		}
	}

	void sampleAnimation(int id, long now)
	{
		if (playing())
		{
			signals.renew(id, now);
		}
	}

	void progress(int id, int value, long now)
	{
		progress(id, value, now, true);
	}

	/** Before the client has settled, a counter is only a starting point. */
	void progress(int id, int value, long now, boolean settled)
	{
		if (id == VarbitID.NIGHTMARE_TOTEM_1_BASEHP || id == VarbitID.NIGHTMARE_TOTEM_2_BASEHP
			|| id == VarbitID.NIGHTMARE_TOTEM_3_BASEHP || id == VarbitID.NIGHTMARE_TOTEM_4_BASEHP)
		{
			teamFight.totemCapacity(value);
			return;
		}
		if (id == VarbitID.HUEY_IN_AREA)
		{
			if (value == 0)
			{
				tracker.endPhases();
				if (tracker.fighting(Hueycoatl.NAME))
				{
					teamFight.reset();
					leftHuey = true;
					tracker.interruptForService();
				}
			}
			huey.area(value != 0);
			return;
		}
		if (settled && playing() && value == 6 && (id == VarbitID.VARLAMORE_WYRM_AGILITY_BASIC_PROGRESS
			|| id == VarbitID.VARLAMORE_WYRM_AGILITY_ADVANCED_PROGRESS))
		{
			tracker.lap(now);
			return;
		}
		if (!settled)
		{
			signals.start(id, value);
			return;
		}
		Activity a = signals.progress(id, value, now);
		if (playing())
		{
			observe(a, now);
		}
		else
		{
			signals.interrupt();
		}
	}

	void courseObject(int id, long now)
	{
		if (playing())
		{
			signals.object(id, now);
		}
	}

	// Several unrelated NPCs are named Whirlpool or Enormous Tentacle. Only these IDs are boss phases.
	private static boolean bossPool(int id)
	{
		return id == NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL || id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE_WHIRLPOOL;
	}

	private static boolean liveKraken(int id)
	{
		return id == NpcID.SLAYER_KRAKEN_BOSS || id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE;
	}

	private static boolean krakenPet(int id)
	{
		return id == NpcID.KRAKEN_PET || id == NpcID.POH_KRAKEN_PET;
	}

	/** A real fight supersedes every short-lived animation, object and task hint, including a previous spell. */
	private void fight(String name, long now)
	{
		signals.interrupt();
		teamFight.enter(name);
		if (!NightmareRoom.NAME.equals(name)) inNightmare = false;
		if (Hueycoatl.NAME.equals(name))
		{
			if (leftHuey) tracker.leaveRoom(name);
			leftHuey = false;
			huey.contact(now);
			tracker.confirmedPhase(name, now, Hueycoatl.CONFIRMATION);
			return;
		}
		huey.leaveFight();
		tracker.endPhases();
		tracker.confirmedFight(name, now);
	}

	/** Only the local player's actual interaction starts a pool phase. A nearby spawn is never evidence. */
	void npcTarget(int id, String name, long now)
	{
		npcTarget(id, name, true, now);
	}

	void npcTarget(int id, String name, boolean hostile, long now)
	{
		if (!playing() || krakenPet(id) || Hueycoatl.inert(id))
		{
			return;
		}
		if (serviceNpc(id))
		{
			interruptForService();
		}
		else if (id >= NpcID.NIGHTMARE_PHASE_01 && id <= NpcID.NIGHTMARE_WEAK_PHASE_03)
		{
			fight(NightmareRoom.NAME, now);
		}
		else if (Hueycoatl.active(id) || Hueycoatl.part(id) || Hueycoatl.namedPart(name))
		{
			fight(Hueycoatl.NAME, now);
		}
		else if (NightmareRoom.totem(id))
		{
			if (tracker.fighting(NightmareRoom.SOLO)) tracker.engagement(NightmareRoom.SOLO, now);
			else if (tracker.fighting(NightmareRoom.NAME)) tracker.engagement(NightmareRoom.NAME, now);
		}
		else if (bossPool(id) || liveKraken(id))
		{
			fight("Kraken", now);
		}
		else if (id == NpcID.SLAYER_KRAKEN_SUB || id == NpcID.SLAYER_KRAKEN)
		{
			fight("Cave kraken", now);
		}
		else if (signals.arena() != null && hostile)
		{
			tracker.activity(signals.arena(), now);
		}
		else if (EncounterParts.owner(id) != null)
		{
			fight(EncounterParts.owner(id), now);
		}
		else if (id == NpcID.CHOMPYBIRD)
		{
			signals.hint(Activity.CHOMPY, now, 15_000);
			tracker.activity(Activity.CHOMPY, now);
		}
		else if (hostile && name != null && !name.isBlank())
		{
			if (table.find(name).isPresent())
			{
				fight(name, now);
			}
			else
			{
				signals.interrupt();
				target(name, now);
			}
		}
	}

	/** A morph can change the target's ID without a second InteractingChanged event. */
	void npcEngagement(int id, String name, long now)
	{
		if (NightmareRoom.totem(id))
		{
			npcTarget(id, name, now);
			return;
		}
		if (serviceNpc(id) || Hueycoatl.inert(id) || Hueycoatl.part(id) && !Hueycoatl.active(id))
		{
			// A lingering non-combat target must not repeatedly interrupt fresh XP.
			return;
		}
		if (Hueycoatl.active(id) || liveKraken(id) || id == NpcID.SLAYER_KRAKEN)
		{
			npcTarget(id, name, now);
		}
		else if (!bossPool(id) && id != NpcID.SLAYER_KRAKEN_SUB && !krakenPet(id))
		{
			// A submerged target lingering after death must not keep the timer alive indefinitely.
			String part = EncounterParts.owner(id);
			engagement(part != null ? part : name, now);
		}
	}

	/** An item click is only intent. Wait for the inventory to confirm the throw. */
	void explosiveTarget(int npcId, long now)
	{
		explosiveClickedAt = npcId == NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL && data != null
			&& !bankOpen && !shopOpen ? now : -1;
	}

	public void target(String npc, long now)
	{
		tracker.endPhases();
		huey.leaveFight();
		tracker.target(normal(npc), now);
	}

	public void engagement(String npc, long now)
	{
		if (data != null && !bankOpen && !shopOpen)
		{
			tracker.engagement(normal(npc), now);
		}
	}

	private String normal(String npc)
	{
		return Superiors.normal(npc, tracker.fightLabel());
	}

	static boolean serviceNpc(int id)
	{
		return id == NpcID.GE_EXPERT_HERBS || id == NpcID.MISC_ADVISOR_GHRIM
			|| id == NpcID.MISC_ADVISOR_GHRIM_1OP || id == NpcID.MISC_ADVISOR_GHRIM_2OPS;
	}

	/** Keep collection and decanting separate, including overlapping management and reward screens. */
	boolean serviceScreen(int group, boolean open)
	{
		if (group != InterfaceID.MISC_BOTH_MANAGE && group != InterfaceID.MISC_COLLECTION
			&& group != InterfaceID.DECANT)
		{
			return false;
		}
		if (open)
		{
			serviceScreens.add(group);
		}
		else
		{
			serviceScreens.remove(group);
		}
		interruptForService();
		return true;
	}

	void interruptForService()
	{
		signals.interrupt();
		cancelCharge();
		tracker.endPhases();
		huey.leaveFight();
		tracker.interruptForService();
		moves.clear();
		explosiveClickedAt = -1;
		lastDoseClicked = -1;
	}

	/** Opening a second tab or a confirmation screen must not end the first transfer. */
	boolean transferScreen(int group, boolean open, long now)
	{
		boolean banking = BANKS.contains(group);
		if (!banking && !TRANSFERS.contains(group))
		{
			return false;
		}
		Set<Integer> visible = banking ? bankScreens : transferScreens;
		boolean wasOpen = !visible.isEmpty();
		if (open)
		{
			visible.add(group);
		}
		else
		{
			visible.remove(group);
		}
		boolean isOpen = !visible.isEmpty();
		if (wasOpen && !isOpen)
		{
			transferClosedAt = now;
		}
		if (wasOpen != isOpen)
		{
			if (banking)
			{
				bank(isOpen, now);
			}
			else
			{
				shop(isOpen);
			}
		}
		return true;
	}

	/** The bank (or a deposit box) opened or closed. */
	public void bank(boolean open, long now)
	{
		cancelCharge();
		tracker.endPhases();
		huey.leaveFight();
		if (open)
		{
			nightmareRoom(false, now);
			teamFight.reset();
		}
		bankOpen = open;
		signals.interrupt();
		moves.clear();
		explosiveClickedAt = -1;
		lastDoseClicked = -1;
		tracker.bank(open, now);
	}

	/** A shop, the Grand Exchange or a trade opened or closed: inventory changes meanwhile are not activity. */
	public void shop(boolean open)
	{
		cancelCharge();
		tracker.endPhases();
		huey.leaveFight();
		shopOpen = open;
		signals.interrupt();
		tracker.inventoryBoundary();
		moves.clear();
		explosiveClickedAt = -1;
		lastDoseClicked = -1;
	}

	void worldChanged()
	{
		signals.clear();
		teamFight.reset();
		inNightmare = false;
		tracker.endPhases();
		huey.area(false);
		hueyLootAt = -1;
		durationAt = -1;
		lastDuration = null;
		reports.clear();
		recentKills.clear();
		lootKillAt.clear();
		krakenLootAt = -1;
		piles.clear();
		serviceScreens.clear();
		transferScreens.clear();
		bankScreens.clear();
		bankOpen = false;
		shopOpen = false;
		transferClosedAt = -1;
		tracker.leaveInterfaces();
		resetInventory();
	}

	/** The next snapshot after a login or world change establishes a fresh baseline. */
	void resetInventory()
	{
		cancelCharge();
		inventory = null;
		lastSlots = null;
		tracker.inventoryBoundary();
		moves.clear();
		lastDoseClicked = -1;
		explosiveClickedAt = -1;
	}

	/** Use a missing live slot only if the last inventory and the event agree on its identity. */
	Item lastSlot(int slot, int expected)
	{
		if (expected <= 0 || lastSlots == null || slot < 0 || slot >= lastSlots.length) return null;
		Item item = lastSlots[slot];
		return item != null && item.getId() == expected ? item : null;
	}

	void declineDiscard()
	{
		moves.decline();
	}

	void inventoryOption(int slot, Item item, String option, long now)
	{
		if (data != null && !bankOpen && !shopOpen)
		{
			moves.option(slot, item, option, now);
			if (item != null && ("Bury".equalsIgnoreCase(option) || "Scatter".equalsIgnoreCase(option)))
			{
				offering = item.getId();
				offeredAt = now;
			}
		}
	}

	private boolean offering(long now)
	{
		return offeredAt >= 0 && now >= offeredAt && now - offeredAt <= OFFER_MS;
	}

	private boolean named(Pattern pattern, int id)
	{
		String name = id <= 0 ? null : itemName.apply(id);
		return name != null && pattern.matcher(name).find();
	}

	void cancelCharge()
	{
		chargingAt = -1;
		charging = chargingItem = 0;
	}

	/** Match a form change to the same equipment family, never to an unrelated item. */
	private String chargeFamily(int id)
	{
		String name = itemName.apply(id);
		if (name == null) return "";
		String n = name.toLowerCase(Locale.ROOT);
		if (n.startsWith("uncharged toxic trident") || n.startsWith("trident of the swamp")) return "swamp";
		if (n.startsWith("uncharged trident") || n.startsWith("trident of the seas")) return "seas";
		return n.replaceFirst(" *[(](uncharged|inactive|empty|u)[)]$", "");
	}

	private static void transfer(Map<Integer, Long> delta, int id, long direction, long amount)
	{
		long q = delta.getOrDefault(id, 0L) * direction;
		if (q <= 0) return;
		if (q <= amount) delta.remove(id);
		else delta.put(id, direction * (q - amount));
	}

	private void filterChargeTransfers(Map<Integer, Long> delta, long now)
	{
		boolean pending = chargingAt >= 0 && now >= chargingAt && now - chargingAt <= CHARGE_MS;
		int empty = -1, full = -1;
		for (int id : delta.keySet())
		{
			if (Math.abs(delta.get(id)) != 1 || !named(UNCHARGED, id)) continue;
			String family = chargeFamily(id);
			for (int other : delta.keySet())
			{
				if (delta.get(id) + delta.get(other) == 0 && named(CHARGED, other)
					&& !named(UNCHARGED, other) && family.equals(chargeFamily(other)))
				{
					empty = id;
					full = other;
					break;
				}
			}
			if (full > 0) break;
		}
		boolean changed = full > 0;
		if (!changed && (!pending || delta.getOrDefault(charging, 0L) >= 0)) return;
		long sign = changed ? delta.remove(empty) : -1;
		if (changed) delta.remove(full);
		int device = changed ? full : chargingItem;
		int input = charging;
		cancelCharge();
		String family = chargeFamily(device);
		if (family.equals("swamp") || family.equals("seas"))
		{
			// A single lost rune following an abandoned use-on is not evidence of a refill.
			if (!changed && input != 560 && input != 562 && input != 554 && input != 12934 && input != 995) return;
			long units = Math.min(delta.getOrDefault(560, 0L) * sign, delta.getOrDefault(562, 0L) * sign);
			if (family.equals("swamp")) units = Math.min(units, delta.getOrDefault(12934, 0L) * sign);
			if (units <= 0) return;
			transfer(delta, 560, sign, units);
			transfer(delta, 562, sign, units);
			transfer(delta, 554, sign, units * 5);
			if (family.equals("swamp")) transfer(delta, 12934, sign, units);
			else transfer(delta, 995, sign, units * 10);
		}
		else if (changed)
		{
			// Only a paired equipment change establishes a transfer for a single component.
			if (family.contains("blowpipe") || family.contains("helm") || family.contains("toxic staff"))
				transfer(delta, 12934, sign, Long.MAX_VALUE);
			if (family.contains("blowpipe"))
				delta.entrySet().removeIf(e -> e.getValue() * sign > 0
					&& Objects.toString(itemName.apply(e.getKey()), "").toLowerCase(Locale.ROOT).endsWith(" dart"));
			if (family.contains("sanguinesti")) transfer(delta, 565, sign, Long.MAX_VALUE);
		}
	}

	/** The death event and its chat message both arrive. They are one death. */
	void died(long now)
	{
		if (data == null || diedAt >= 0 && now - diedAt < SAME_DEATH)
		{
			return;
		}
		tracker.endPhases();
		huey.leaveFight();
		cancelCharge();
		diedAt = now;
		recovering = true;
		if (tracker.died(now))
		{
			out.changed();
		}
	}

	/** An alchemy spell cast on an inventory item. */
	void alch(int id, long now)
	{
		if (data != null && !bankOpen && !shopOpen)
		{
			moves.alch(id, now);
		}
	}

	/** An item used on a herb sack, rune pouch or another container, in either order. */
	void useOn(int first, int second, long now)
	{
		if (data == null || bankOpen || shopOpen)
		{
			return;
		}
		cancelCharge();
		if (named(CHARGED, first) || named(CHARGED, second))
		{
			charging = named(CHARGED, first) ? second : first;
			chargingItem = charging == first ? second : first;
			chargingAt = now;
		}
		if (InventoryMoves.container(second))
		{
			moves.store(first, now);
		}
		else if (InventoryMoves.container(first))
		{
			moves.store(second, now);
		}
	}

	void take(int id, long now)
	{
		if (data != null && !bankOpen && !shopOpen)
		{
			moves.take(id, now);
		}
	}

	/** Only used to confirm a disappearing final dose when the client destroys the empty vial. */
	public void drink(int id, long now)
	{
		lastDoseClicked = -1;
		PotionDoses.Vial vial = identifyPotion.apply(id);
		if (vial != null && vial.getDoses() == 1)
		{
			lastDoseClicked = id;
			lastDoseClickAt = now;
		}
	}

	/** Keep slot identity until pending drops have been matched to the new counts. */
	void inventory(Item[] slots, long time)
	{
		Map<Integer, Long> counts = new HashMap<>();
		for (Item item : slots)
		{
			if (item != null && item.getId() > 0 && item.getQuantity() > 0)
			{
				counts.merge(item.getId(), (long) item.getQuantity(), Long::sum);
			}
		}
		inventory(counts, time, slots);
	}

	/** Count-only observations for replays without slot actions. */
	public void inventory(Map<Integer, Long> now, long time)
	{
		inventory(now, time, null);
	}

	private void inventory(Map<Integer, Long> now, long time, Item[] slots)
	{
		lastSlots = slots == null ? null : slots.clone();
		Map<Integer, Long> before = inventory;
		inventory = now;
		boolean closing = transferClosedAt >= 0 && time >= transferClosedAt && time - transferClosedAt <= CLOSING;
		if (before == null || closing || bankOpen || shopOpen || !serviceScreens.isEmpty() || data == null)
		{
			moves.clear();
			return;
		}
		Map<Integer, Long> delta = new HashMap<>();
		Set<Integer> ids = new HashSet<>(before.keySet());
		ids.addAll(now.keySet());
		for (int id : ids)
		{
			long d = now.getOrDefault(id, 0L) - before.getOrDefault(id, 0L);
			if (d != 0)
			{
				delta.put(id, d);
			}
		}
		if (recovering)
		{
			moves.clear();
			return;
		}
		// A dropped item resolves an old click but never proves a throw or a final sip.
		boolean lostExplosive = delta.getOrDefault(ItemID.FISHING_EXPLOSIVE, 0L) < 0;
		boolean lostVial = delta.getOrDefault(lastDoseClicked, 0L) < 0;
		moves.filter(delta, slots, tracker::keepPickup, time);
		filterChargeTransfers(delta, time);
		if (tracker.recordsCombatSupplies(time))
		{
			moves.keepOwned(delta);
			// A swap can reach the bag without a click this plugin saw, so the click alone cannot be relied on.
			delta.entrySet().removeIf(e -> e.getValue() < 0 && gear.test(e.getKey()));
		}
		else if (tracker.producing() && (delta.values().stream().noneMatch(n -> n > 0) || delta.values().stream().noneMatch(n -> n < 0)))
		{
			// Making something takes materials and gives a product at once. Gear that only comes or only goes is put on or away.
			delta.keySet().removeIf(gear::test);
		}
		if (offering(time) && delta.getOrDefault(offering, 0L) < 0 && playing() && tracker.offered(offering, time))
		{
			remember(Set.of(offering));
			if (delta.merge(offering, 1L, Long::sum) == 0)
			{
				delta.remove(offering);
			}
		}
		PotionDoses.removeDecants(delta, identifyPotion);
		observe(signals.harvest(delta, time), time);
		if (explosiveClickedAt >= 0 && lostExplosive)
		{
			if (delta.getOrDefault(ItemID.FISHING_EXPLOSIVE, 0L) < 0
				&& time >= explosiveClickedAt && time - explosiveClickedAt <= 6_000)
			{
				fight("Kraken", time);
			}
			explosiveClickedAt = -1;
		}
		int confirm = lostVial && time >= lastDoseClickAt && time - lastDoseClickAt <= 1800 ? lastDoseClicked : -1;
		if (lostVial)
		{
			lastDoseClicked = -1;
		}
		if (!delta.isEmpty() && huey.betweenPhases(time) && tracker.fighting(Hueycoatl.NAME)
			&& delta.values().stream().anyMatch(q -> q < 0))
		{
			tracker.engagement(Hueycoatl.NAME, time);
		}
		if (inNightmare && !delta.isEmpty()) tracker.waitInRoom(NightmareRoom.NAME, time);
		if (tracker.recordsCombatSupplies(time) && !delta.isEmpty())
		{
			tracker.potionDoses(PotionDoses.take(delta, identifyPotion, price, confirm));
		}
		tracker.inventory(delta, time);
		remember(delta.keySet());
	}

	public void slayer(int left)
	{
		tracker.slayer(left, slayerTask);
		if (left <= 0)
		{
			slayerTask = null;
		}
	}

	private boolean increased(String key, int total)
	{
		if (total <= counts.getOrDefault(key, 0))
		{
			return false;
		}
		counts.put(key, total);
		return true;
	}

	private static int number(String text)
	{
		try
		{
			return Integer.parseInt(text.replace(",", ""));
		}
		catch (NumberFormatException ignored)
		{
			return -1;
		}
	}

	private void completed(Activity activity, long now)
	{
		if (!playing())
		{
			return;
		}
		Long previous = messages.get(activity);
		if (previous != null && now - previous < SAME_KILL)
		{
			return;
		}
		messages.put(activity, now);
		tracker.activity(activity, now);
		tracker.completion(activity.label, now);
		// A new round can begin without a widget reload.
		signals.hint(activity, now, activity == Activity.WINTERTODT || activity == Activity.TEMPOROSS ? 90_000 : 3_000);
	}

	private boolean completionMessage(String msg, long now)
	{
		Matcher homes = HOMES.matcher(msg);
		if (homes.find())
		{
			if (increased("contracts", number(homes.group(1))))
			{
				completed(Activity.HOMES, now);
			}
			return true;
		}
		if (msg.endsWith("and complete your courier task!"))
		{
			completed(Activity.COURIER, now);
			return true;
		}
		if (msg.equals("You harvest herbs from the herbiboar, whereupon it escapes."))
		{
			completed(Activity.HERBIBOAR, now);
			return true;
		}
		if (FLOOR.matcher(msg).matches())
		{
			completed(Activity.SEPULCHRE, now);
			return true;
		}
		if (msg.contains("Total elemental energy:") && msg.contains("Total catalytic energy:"))
		{
			completed(Activity.RIFT, now);
			return true;
		}
		return false;
	}

	public void chat(String raw, long now)
	{
		if (data == null || raw == null)
		{
			return;
		}
		String msg = raw.replaceAll("<[^>]*>", "").replace('\u00a0', ' ').trim();
		if (teamFight.message(msg, recentTeamKill(NightmareRoom.NAME, now), recentTeamKill(Hueycoatl.NAME, now)))
			out.changed();
		if (msg.equals("Oh dear, you are dead!"))
		{
			died(now);
			return;
		}
		if (completionMessage(msg, now))
		{
			return;
		}
		Matcher task = NEW_TASK.matcher(msg);
		if (task.find())
		{
			slayerTask = task.group("name").trim();
		}
		Matcher d = DURATION.matcher(msg);
		if (d.find() && (!msg.equals(lastDuration) || now - durationAt > SAME_KILL))
		{
			durationAt = now;
			lastDuration = msg;
			int h = d.group(1) == null ? 0 : Integer.parseInt(d.group(1));
			tracker.killTime(h * 3600 + Integer.parseInt(d.group(2)) * 60 + Integer.parseInt(d.group(3)));
		}
		Matcher m = COUNT.matcher(msg);
		if (!m.find())
		{
			return;
		}
		String name = m.group("name").replaceFirst("(?i)^(completed|subdued) ", "");
		int n = number(m.group("n"));
		if (n <= 0)
		{
			return;
		}
		if (name.toLowerCase(Locale.ROOT).endsWith(" lap"))
		{
			if (playing() && increased(DropTable.key(name), n))
			{
				tracker.lap(now);
			}
			return;
		}
		String base = name.replaceFirst("(?i) (kill|chest|harvest|success|completion)$", "");
		Optional<Encounter> enc = table.find(base);
		if (!enc.isPresent())
		{
			// Each difficulty has its own count, but they are all the same raid.
			String key = DropTable.key(base);
			String ordinary = DropTable.key(MODE.matcher(base).replaceAll(""));
			for (Activity activity : Activity.values())
			{
				if (DropTable.key(activity.label).equals(ordinary) && increased(key, n))
				{
					completed(activity, now);
					break;
				}
			}
			return;
		}
		Boss boss = data.boss(enc.get().getEncounter());
		if (n <= boss.getGameKc())
		{
			return; // the same message again
		}
		String encounter = enc.get().getEncounter();
		Long loot = lootKillAt.remove(encounter);
		if (loot == null || now < loot || now - loot > rewardWindow(encounter))
		{
			reports.finish(this, encounter, now);
			if ("Kraken".equals(encounter))
			{
				krakenLootAt = -1;
			}
			if (Hueycoatl.NAME.equals(enc.get().getEncounter()))
			{
				hueyLootAt = -1;
			}
			killed(enc.get(), boss, now);
		}
		else
		{
			tracker.confirmTime(recentKills.get(encounter), now);
			// An earlier loot event used the previous KC. Correct just this kill's observed drops.
			for (Drop drop : boss.getDrops())
			{
				if (drop.getTime() == loot && !drop.isManual() && drop.getObservedKill() == boss.getTrackedKills())
				{
					drop.setKc(n);
				}
			}
		}
		boss.setGameKc(n);
		boss.setChatKc(true);
		boss.setKillsAtGameKc(boss.getTrackedKills());
		// Even when loot already counted the kill, publish the confirmed game KC now.
		out.changed();
	}

	/** Match the two RuneLite sources only on identified bosses. Keep ordinary NPC and arena handling separate. */
	void reportLoot(int id, String name, Map<Integer, Long> items, long now, boolean server)
	{
		if (data == null || NightmareRoom.totem(id))
		{
			return;
		}
		if (Hueycoatl.head(id) || id == NpcID.HUEY_HEAD_DEFEATED)
		{
			name = Hueycoatl.NAME;
		}
		else if (Hueycoatl.inert(id) || id == NpcID.GARGBOSS_DAWN_DEATH || krakenPet(id)
			|| id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE || id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE_WHIRLPOOL)
		{
			return;
		}
		else if (bossPool(id) || liveKraken(id))
		{
			name = "Kraken";
		}
		Optional<Encounter> enc = table.find(name);
		if (enc.isPresent() && EncounterParts.owner(id) == null && signals.arena() == null
			&& id != NpcID.SLAYER_KRAKEN && id != NpcID.SLAYER_KRAKEN_SUB)
		{
			reports.accept(this, enc.get().getEncounter(), items, now, server);
		}
		else if (EncounterParts.owner(id) == null && signals.arena() == null)
		{
			reports.ordinary(this, id, name, items, now, server);
		}
		else if (!server)
		{
			npcLoot(id, name, items, now);
		}
	}

	/** Only a kill or loot event for the central NPC can confirm a boss kill. */
	Session npcLoot(int id, String name, Map<Integer, Long> items, long now)
	{
		if (data == null || NightmareRoom.totem(id) || id == NpcID.GARGBOSS_DAWN_DEATH
			|| krakenPet(id) || id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE
			|| id == NpcID.SLAYER_KRAKEN_BOSS_TENTACLE_WHIRLPOOL)
		{
			return null;
		}
		if (Hueycoatl.head(id) || id == NpcID.HUEY_HEAD_DEFEATED)
		{
			name = Hueycoatl.NAME;
		}
		else if (Hueycoatl.inert(id))
		{
			return null;
		}
		Activity arena = signals.arena();
		if (arena != null)
		{
			tracker.activity(arena, now);
			reward(items, now);
			return null;
		}
		String part = EncounterParts.owner(id);
		if (part != null)
		{
			if (tracker.fighting(part) && !items.isEmpty())
			{
				reward(items, now);
			}
			return null;
		}
		if (id == NpcID.SLAYER_KRAKEN_BOSS || id == NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL)
		{
			name = "Kraken";
		}
		else if (id == NpcID.SLAYER_KRAKEN || id == NpcID.SLAYER_KRAKEN_SUB)
		{
			name = "Cave kraken";
			if (data != null)
			{
				fight(name, now);
			}
		}
		if (id == NpcID.CHOMPYBIRD || id == NpcID.CHOMPYBIRD_DEAD)
		{
			tracker.activityKill(Activity.CHOMPY, now);
			reward(items, now);
			return null;
		}
		return credit(name, items, now, null);
	}

	public void npcLoot(String name, Map<Integer, Long> items, long now)
	{
		credit(name, items, now, null);
	}

	Session credit(String name, Map<Integer, Long> items, long now, NpcReports.Report provisional)
	{
		if (Hueycoatl.namedPart(name))
		{
			if (tracker.fighting(Hueycoatl.NAME) && !items.isEmpty())
			{
				reward(items, now);
			}
			return null;
		}
		if (data == null || name == null || name.isBlank())
		{
			return null;
		}
		name = normal(name);
		Optional<Encounter> enc = table.find(name);
		if (enc.isPresent())
		{
			Boss boss = data.boss(enc.get().getEncounter());
			boolean alreadyValued = mirror(enc.get(), items, now, false);
			boolean kraken = "Kraken".equals(enc.get().getEncounter());
			if (kraken)
			{
				// The central NPC can already be a pool again. A second report from the same
				// death must not add a second pile. A later kill may lack a chat message.
				if (krakenLootAt >= 0 && now - krakenLootAt >= 0 && now - krakenLootAt <= SAME_KILL)
				{
					return null;
				}
				krakenLootAt = now;
			}
			// Pair the chat with this kill only. One past chat KC cannot disable future loot-only kills.
			boolean isHuey = Hueycoatl.NAME.equals(enc.get().getEncounter());
			if (isHuey && !items.isEmpty())
			{
				if (hueyLootAt >= 0 && now >= hueyLootAt && now - hueyLootAt <= Hueycoatl.REWARD_WINDOW)
				{
					return null;
				}
				hueyLootAt = now;
			}
			boolean paired = TeamOdds.supported(enc.get().getEncounter()) || "Royal Titans".equals(enc.get().getEncounter())
				|| "Grotesque Guardians".equals(enc.get().getEncounter());
			if (!recentKills.containsKey(enc.get().getEncounter()) || now < boss.getLastKill()
				|| now - boss.getLastKill() > rewardWindow(enc.get().getEncounter())
				|| !alreadyValued && !paired && (!boss.isChatKc() || lootKillAt.containsKey(enc.get().getEncounter())))
			{
				killed(enc.get(), boss, now);
				lootKillAt.put(enc.get().getEncounter(), now);
			}
			if (alreadyValued)
			{
				return null;
			}
		}
		else
		{
			if (!tracker.stray(name, now))
			{
				fight(name, now);
			}
			tracker.kill(name, now);
		}
		return loot(name, items, now, provisional);
	}

	private static final class Pile
	{
		final long time;
		final boolean chest;
		final Map<Integer, Long> items;

		Pile(long time, boolean chest, Map<Integer, Long> items)
		{
			this.time = time;
			this.chest = chest;
			this.items = Map.copyOf(items);
		}
	}

	/** Pair identical reports across two different sources. Consecutive ordinary kills may drop identical items. */
	private boolean mirror(Encounter enc, Map<Integer, Long> items, long now, boolean chest)
	{
		String name = enc.getEncounter();
		if (enc.getKcUnit() == null && !"Doom of Mokhaiotl".equals(name) && !"Maggot King".equals(name))
		{
			return false;
		}
		Pile last = piles.get(name);
		if (last != null && last.chest != chest && now >= last.time && now - last.time <= SAME_KILL
			&& last.items.equals(items))
		{
			piles.remove(name);
			return true;
		}
		piles.put(name, new Pile(now, chest, items));
		return false;
	}

	/** Reward chests, from the Loot Tracker's event: Barrows, the Lunar Chest and others with a chest count. */
	public void chestLoot(String name, Map<Integer, Long> items, long now)
	{
		if (data == null || name == null)
		{
			return;
		}
		for (Activity raid : List.of(Activity.CHAMBERS, Activity.THEATRE, Activity.TOMBS))
		{
			if (raid.label.equalsIgnoreCase(name))
			{
				tracker.activity(raid, now);
				reward(items, now);
				return;
			}
		}
		if ("Kingdom of Miscellania".equalsIgnoreCase(name))
		{
			interruptForService();
			return;
		}
		boolean lunar = DropTable.key(name).equals("lunarchest");
		Optional<Encounter> enc = table.find(name);
		if (enc.isPresent() && mirror(enc.get(), items, now, true))
		{
			return;
		}
		if (lunar)
		{
			loot(name, items, now);
		}
		else if (enc.isPresent() && ("Doom of Mokhaiotl".equals(name) || "Maggot King".equals(name)))
		{
			// One cash-out can cover several delve levels or egg rolls. It is loot evidence only.
			fight(name, now);
			loot(name, items, now);
		}
		else if (enc.isPresent() && enc.get().getKcUnit() != null)
		{
			String encounter = enc.get().getEncounter();
			Boss boss = data.boss(encounter);
			if (!recentKills.containsKey(encounter) || now < boss.getLastKill() || now - boss.getLastKill() > SAME_KILL)
			{
				killed(enc.get(), boss, now);
				lootKillAt.put(encounter, now);
			}
			loot(encounter, items, now);
		}
	}

	public void collectionLog(CollectionLog.Page page, long now)
	{
		if (data == null)
		{
			return;
		}
		CollectionLog.Result r = CollectionLog.apply(page, data, table, now);
		if (r.isChanged())
		{
			if (settings.logMessages())
			{
				out.say(String.format("Imported %s from your collection log: %s%d notable %s.",
					r.getBosses().isEmpty() ? "account totals" : String.join(", ", r.getBosses()), r.getKc() > 0 ? "kill count, " : "", r.getItems(),
					r.getItems() == 1 ? "drop" : "drops"), 0xC8B48A);
			}
		}
		out.changed();
	}

	public void tick(long now)
	{
		reports.flush(this, now);
		if (data != null && !recentKills.isEmpty())
		{
			recentKills.keySet().removeIf(name -> now - data.boss(name).getLastKill() > rewardWindow(name));
		}
		moves.expire(now);
		if (inNightmare && playing()) tracker.waitInRoom(NightmareRoom.NAME, now);
		tracker.tick(now, huey.betweenPhases(now) && tracker.fighting(Hueycoatl.NAME));
	}

	// ---- player actions -----------------------------------------------------------------------------------------

	/** Adds or removes a hand-entered drop from before tracking. */
	public void markDrop(String encounter, int itemId, boolean add, long now)
	{
		if (data == null)
		{
			return;
		}
		Boss boss = data.boss(encounter);
		if (add)
		{
			Drop d = new Drop();
			d.setItemId(itemId);
			d.setEncounter(encounter);
			d.setManual(true);
			d.setTime(now);
			table.find(encounter).flatMap(e -> e.drop(itemId)).ifPresent(x -> d.setName(x.getName()));
			boss.getDrops().add(0, d);
		}
		else
		{
			boss.getDrops().stream().filter(d -> d.getItemId() == itemId && d.isManual()).findFirst()
				.ifPresent(boss.getDrops()::remove);
		}
		out.changed();
	}

	// ---- internals ----------------------------------------------------------------------------------------------

	private void remember(Collection<Integer> ids)
	{
		for (int id : ids)
		{
			data.getItemNames().computeIfAbsent(id, itemName::apply);
		}
	}

	private void killed(Encounter enc, Boss boss, long now)
	{
		boss.setTrackedKills(boss.getTrackedKills() + 1);
		boss.setLastKill(now);
		teamFight.finish(enc, boss, now);
		// A verified kill can be the first observation, even immediately after a different activity.
		fight(enc.getEncounter(), now);
		Session session = tracker.kill(enc.getEncounter(), now);
		recentKills.put(enc.getEncounter(), session);
		if (Hueycoatl.NAME.equals(enc.getEncounter()))
		{
			huey.leaveFight();
			if (session.getKills() == 1)
			{
				session.setRewardsSeen(0);
				session.setLootClassified(true);
			}
		}
	}

	private void reward(Map<Integer, Long> items, long now)
	{
		tracker.reward(items, value(items), now);
		out.changed();
	}

	long value(Map<Integer, Long> items)
	{
		long value = 0;
		for (Map.Entry<Integer, Long> i : items.entrySet())
		{
			value += price.applyAsLong(i.getKey()) * i.getValue();
		}
		remember(items.keySet());
		return value;
	}

	private void loot(String source, Map<Integer, Long> items, long now)
	{
		loot(source, items, now, null);
	}

	private Session loot(String source, Map<Integer, Long> items, long now, NpcReports.Report provisional)
	{
		long value = value(items);
		if (provisional != null)
		{
			provisional.value = value;
		}
		// Lunar Chest loot belongs to the moon being fought, which the session already knows.
		Session current = tracker.current().orElse(null);
		Optional<Encounter> owner = table.find(source);
		if ("lunarchest".equals(DropTable.key(source)))
		{
			if (current != null && DropTable.isMoon(current.getEncounter()))
			{
				owner = table.find(current.getEncounter());
			}
			else
			{
				// A generic Lunar Chest cannot tell us which moons died. Never award a guessed kill.
				fight("Lunar Chest", now);
			}
		}
		String name = owner.map(Encounter::getEncounter).orElse(source);
		Session previous = recentKills.get(name);
		Session session;
		if (previous != null && !tracker.isCurrent(previous) && owner.isPresent()
			&& now >= data.boss(name).getLastKill() && now - data.boss(name).getLastKill() <= rewardWindow(name)
			&& data.containsFinished(previous))
		{
			// A delayed award belongs to the already completed trip. Leave the current activity untouched.
			session = previous;
			items.forEach((id, q) -> previous.getItems().merge(id, q, Long::sum));
			data.adjustFinishedValue(previous, value);
		}
		else
		{
			session = tracker.loot(name, items, value, now);
		}
		if (!items.isEmpty() && Hueycoatl.NAME.equals(session.getEncounter()) && session.getRewardsSeen() != null)
		{
			session.setRewardsSeen(session.getRewardsSeen() + 1);
		}
		if (owner.isPresent())
		{
			Boss b = data.boss(owner.get().getEncounter());
			if (provisional == null) personalReward(name, items, now);
			b.setLootValue(b.getLootValue() + value);
		}
		boolean notable = false;
		for (Map.Entry<Integer, Long> i : items.entrySet())
		{
			Optional<Encounter> enc = table.encounterForLoot(source, i.getKey());
			if (enc.isPresent())
			{
				notable(enc.get(), i.getKey(), i.getValue(), session, now, provisional);
				notable = true;
			}
		}
		if (notable || owner.isPresent())
		{
			out.changed();
		}
		return session;
	}

	void estimateChanged()
	{
		out.changed();
	}

	boolean rare(String encounter, int id)
	{
		return table.encounterForLoot(encounter, id).isPresent();
	}

	/** Another part of a reward that has already been counted as a kill. */
	void addReward(NpcReports.Report report, Map<Integer, Long> extra, boolean provisional)
	{
		Session session = report.session;
		boolean live = tracker.isCurrent(session);
		if (extra.isEmpty() || !live && !data.containsFinished(session))
		{
			return;
		}
		long value = value(extra);
		extra.forEach((id, q) -> session.getItems().merge(id, q, Long::sum));
		if (live)
		{
			session.setValue(session.getValue() + value);
		}
		else
		{
			data.adjustFinishedValue(session, value);
		}
		Boss boss = data.boss(report.encounter);
		boss.setLootValue(boss.getLootValue() + value);
		report.value += value;
		Map<Integer, Long> all = new HashMap<>(report.items);
		extra.forEach((id, q) -> all.merge(id, q, Long::sum));
		report.items = all;
		extra.forEach((id, q) -> table.encounterForLoot(report.encounter, id).ifPresent(e ->
		{
			// A larger stack on the same kill updates the original drop in both views.
			for (Drop drop : session.getDrops())
			{
				if (!drop.isManual() && drop.getTime() == report.time && drop.getItemId() == id
					&& drop.getObservedKill() == report.tracked && report.encounter.equals(drop.getEncounter()))
				{
					drop.setQuantity((int) Math.min(Integer.MAX_VALUE, drop.getQuantity() + q));
					out.important();
					return;
				}
			}
			notable(e, id, q, session, report.time, provisional ? report : null);
		}));
		out.changed();
	}

	/** Replace a guessed ground pile with the server's list. The kill has already been counted. */
	void correctOrdinary(NpcReports.Report report, Map<Integer, Long> items)
	{
		Session session = report.session;
		boolean live = tracker.isCurrent(session) || tracker.isCandidate(session);
		if (session == null || !live && !data.containsFinished(session) || report.items.entrySet().stream()
			.anyMatch(e -> session.getItems().getOrDefault(e.getKey(), 0L) < e.getValue()))
		{
			return;
		}
		long difference = value(items) - value(report.items);
		report.items.forEach((id, q) -> session.getItems().compute(id, (key, n) -> n.equals(q) ? null : n - q));
		items.forEach((id, q) -> session.getItems().merge(id, q, Long::sum));
		if (live)
		{
			session.setValue(session.getValue() + difference);
		}
		else
		{
			data.adjustFinishedValue(session, difference);
		}
		out.changed();
	}

	/** Correct only the exact observation credited by the paired ground report. Never count another kill. */
	void correctReward(NpcReports.Report report, Map<Integer, Long> items)
	{
		Session session = report.session;
		Boss boss = data.boss(report.encounter);
		boolean live = tracker.isCurrent(session);
		if ((!live && !data.containsFinished(session)) || session.getKills() != report.kills
			|| !report.encounter.equals(session.getEncounter())
			|| boss.getTrackedKills() != report.tracked || report.items.entrySet().stream()
				.anyMatch(e -> session.getItems().getOrDefault(e.getKey(), 0L) < e.getValue()))
		{
			// Too late to correct safely. The drops already credited still deserve their message.
			report.pending.forEach(this::announce);
			return;
		}
		long difference = value(items) - report.value;
		report.items.forEach((id, q) -> session.getItems().compute(id, (key, n) -> n.equals(q) ? null : n - q));
		items.forEach((id, q) -> session.getItems().merge(id, q, Long::sum));
		if (live)
		{
			session.setValue(session.getValue() + difference);
		}
		else
		{
			data.adjustFinishedValue(session, difference);
		}
		boss.setLootValue(boss.getLootValue() + difference);
		for (Drop drop : report.pending)
		{
			session.getDrops().removeIf(d -> d == drop);
			data.boss(drop.getEncounter()).getDrops().removeIf(d -> d == drop);
		}
		items.forEach((id, q) -> table.encounterForLoot(report.encounter, id)
			.ifPresent(e -> notable(e, id, q, session, report.time, null)));
		report.value += difference;
		report.items = Map.copyOf(items);
		out.changed();
	}

	private void notable(Encounter enc, int itemId, long quantity, Session session, long now, NpcReports.Report provisional)
	{
		Boss boss = data.boss(enc.getEncounter());
		Drop drop = new Drop();
		drop.setItemId(itemId);
		drop.setName(enc.drop(itemId).map(DropTable.Drop::getName).orElse("Item " + itemId));
		drop.setEncounter(enc.getEncounter());
		drop.setKc(boss.kc());
		drop.setObservedKill(boss.getTrackedKills());
		drop.setQuantity((int) Math.max(1, Math.min(Integer.MAX_VALUE, quantity)));
		drop.setTime(now);
		boss.getDrops().add(drop);
		session.getDrops().add(drop);
		out.important();
		if (provisional != null)
		{
			provisional.pending.add(drop);
		}
		else
		{
			announce(drop);
		}
	}

	void announce(Drop drop)
	{
		if (settings.dropMessages())
		{
			boolean pending = Objects.equals(lootKillAt.get(drop.getEncounter()), drop.getTime());
			out.say(String.format("%s ×%,d from %s%s.", drop.getName(), drop.getQuantity(), drop.getEncounter(),
				!pending && drop.getKc() > 0 ? String.format(" at %,d KC", drop.getKc()) : ""), 0x7FBF5A);
		}
	}
}
