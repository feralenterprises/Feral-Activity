package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.CharacterStore;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.tracker.PotionDoses;
import java.util.*;
import java.util.function.IntFunction;
import java.util.function.IntToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything the plugin knows about a character, fed with plain observations. The RuneLite plugin only translates
 * game events into these calls, so whole play sessions can be replayed in tests. Not thread-safe: call it from one
 * thread (the client thread).
 */
public final class ActivityService
{
	/** "Your Vorkath kill count is: 412.", "Your Barrows chest count is: 52.", "Your subdued Wintertodt count is: 3." */
	static final Pattern COUNT = Pattern.compile("Your (?<name>.+?) count is:? ?(?<n>[\\d,]+)");
	private static final Pattern DURATION = Pattern.compile(
		"(?:Fight duration|Duration|Challenge duration)[^:]*:\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{2})");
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
	private final Output out;
	private final Settings settings;
	private final ActivityTracker tracker;

	private Character data;
	private final Map<String, Integer> xpSeen = new HashMap<>();
	private Map<Integer, Long> inventory;
	private boolean bankOpen;
	private boolean shopOpen;
	private final Map<String, Long> lootKillAt = new HashMap<>();
	private String slayerTask;
	private final IntFunction<PotionDoses.Vial> identifyPotion;
	private int lastDoseClicked = -1;
	private long lastDoseClickAt;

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
		inventory = null;
		lastDoseClicked = -1;
		out.changed();
	}

	/** Logout or plugin stop: the session pauses and is kept with the record, so a quick return carries on. */
	public Character suspend()
	{
		tracker.suspend();
		prepareSave();
		Character d = data;
		xpSeen.clear();
		inventory = null;
		lastDoseClicked = -1;
		bankOpen = false;
		shopOpen = false;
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

	public void xp(String skill, int total, long now)
	{
		Integer before = xpSeen.put(skill, total);
		tracker.xp(skill, before == null || data == null ? 0 : total - before, total, now);
	}

	public void target(String npc, long now)
	{
		tracker.target(npc, now);
	}

	public void engagement(String npc, long now)
	{
		if (data != null && !bankOpen && !shopOpen)
		{
			tracker.engagement(npc, now);
		}
	}

	/** The bank (or a deposit box) opened or closed. */
	public void bank(boolean open, long now)
	{
		bankOpen = open;
		lastDoseClicked = -1;
		tracker.bank(open, now);
	}

	/** A shop, the Grand Exchange or a trade opened or closed: inventory changes meanwhile are not activity. */
	public void shop(boolean open)
	{
		shopOpen = open;
		lastDoseClicked = -1;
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

	/** The inventory as it is now, item id to quantity. */
	public void inventory(Map<Integer, Long> now, long time)
	{
		Map<Integer, Long> before = inventory;
		inventory = now;
		if (before == null || bankOpen || shopOpen || data == null)
		{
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
		if (tracker.recordsCombatSupplies(time) && !delta.isEmpty())
		{
			int confirm = time >= lastDoseClickAt && time - lastDoseClickAt <= 1800 ? lastDoseClicked : -1;
			if (delta.getOrDefault(lastDoseClicked, 0L) < 0)
			{
				lastDoseClicked = -1;
			}
			tracker.potionDoses(PotionDoses.take(delta, identifyPotion, price, confirm));
		}
		tracker.inventory(delta, time);
		remember(delta.keySet());
	}

	public void slayer(int left)
	{
		tracker.slayer(left, slayerTask);
	}

	public void chat(String raw, long now)
	{
		if (data == null)
		{
			return;
		}
		String msg = raw.replaceAll("<[^>]*>", "");
		Matcher task = NEW_TASK.matcher(msg);
		if (task.find())
		{
			slayerTask = task.group("name").trim();
		}
		Matcher d = DURATION.matcher(msg);
		if (d.find())
		{
			int h = d.group(1) == null ? 0 : Integer.parseInt(d.group(1));
			tracker.killTime(h * 3600 + Integer.parseInt(d.group(2)) * 60 + Integer.parseInt(d.group(3)));
		}
		Matcher m = COUNT.matcher(msg);
		if (!m.find())
		{
			return;
		}
		String name = m.group("name").replaceFirst("^(completed|subdued) ", "");
		int n = Integer.parseInt(m.group("n").replace(",", ""));
		if (name.endsWith(" lap"))
		{
			tracker.lap(now);
			return;
		}
		String base = name.replaceFirst(" (kill|chest|harvest|success)$", "");
		Optional<Encounter> enc = table.find(base);
		if (!enc.isPresent())
		{
			tracker.completion(base, now);
			return;
		}
		Boss boss = data.boss(enc.get().getEncounter());
		if (n <= boss.getGameKc())
		{
			return; // the same message again
		}
		boss.setGameKc(n);
		boss.setChatKc(true);
		Long loot = lootKillAt.remove(enc.get().getEncounter());
		if (loot == null || now - loot > SAME_KILL)
		{
			killed(enc.get(), boss, now);
		}
		// Even when loot already counted the kill, publish the confirmed game KC now.
		out.changed();
	}

	public void npcLoot(String name, Map<Integer, Long> items, long now)
	{
		if (data == null || name == null)
		{
			return;
		}
		Optional<Encounter> enc = table.find(name);
		if (enc.isPresent())
		{
			Boss boss = data.boss(enc.get().getEncounter());
			if (!boss.isChatKc())
			{
				killed(enc.get(), boss, now);
				lootKillAt.put(enc.get().getEncounter(), now);
			}
		}
		else
		{
			tracker.kill(name, now);
		}
		loot(name, items, now);
	}

	/** Reward chests, from the Loot Tracker's event: Barrows, the Lunar Chest and others with a chest count. */
	public void chestLoot(String name, Map<Integer, Long> items, long now)
	{
		if (data == null || name == null)
		{
			return;
		}
		boolean lunar = DropTable.key(name).equals("lunarchest");
		Optional<Encounter> enc = table.find(name);
		if (lunar || enc.isPresent() && enc.get().getKcUnit() != null)
		{
			loot(name, items, now);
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
		tracker.tick(now);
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

	/** Starts or stops watching a drop as a target. */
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
		tracker.kill(enc.getEncounter(), now);

	}

	private void loot(String source, Map<Integer, Long> items, long now)
	{
		long value = 0;
		for (Map.Entry<Integer, Long> i : items.entrySet())
		{
			value += price.applyAsLong(i.getKey()) * i.getValue();
		}
		remember(items.keySet());
		// Lunar Chest loot belongs to the moon being fought, which the session already knows.
		Session current = tracker.current().orElse(null);
		Optional<Encounter> owner = table.find(source);
		if (!owner.isPresent() && current != null && current.getEncounter() != null)
		{
			owner = table.find(current.getEncounter());
		}
		Session session = tracker.loot(owner.map(Encounter::getEncounter).orElse(source), items, value, now);
		if (owner.isPresent())
		{
			Boss b = data.boss(owner.get().getEncounter());
			b.setLootValue(b.getLootValue() + value);
		}
		boolean notable = false;
		for (Map.Entry<Integer, Long> i : items.entrySet())
		{
			Optional<Encounter> enc = table.encounterForLoot(source, i.getKey());
			if (enc.isPresent())
			{
				notable(enc.get(), i.getKey(), i.getValue(), session, now);
				notable = true;
			}
		}
		if (notable || owner.isPresent())
		{
			out.changed();
		}
	}

	private void notable(Encounter enc, int itemId, long quantity, Session session, long now)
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
		if (settings.dropMessages())
		{
			out.say(String.format("%s ×%,d from %s%s.", drop.getName(), drop.getQuantity(), enc.getEncounter(),
				boss.kc() > 0 ? String.format(" at %,d KC", boss.kc()) : ""), 0x7FBF5A);
		}
	}
}
