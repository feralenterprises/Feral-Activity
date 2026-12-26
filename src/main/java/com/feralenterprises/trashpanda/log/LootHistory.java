package com.feralenterprises.trashpanda.log;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Past;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import com.google.gson.Gson;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Read-only importer for RuneLite's locally retained, RS-profile-scoped Loot Tracker aggregates. */
public final class LootHistory
{
	public static final String GROUP = "loottracker";
	public static final String PREFIX = "drops_";

	private LootHistory() { }

	/** Shape of RuneLite's saved aggregate; unrelated fields are ignored. */
	private static final class Entry
	{
		String type;
		String name;
		int kills;
		com.google.gson.JsonElement last;
		int[] drops;
	}

	/** Returns the number of bosses with new source evidence, not the number of newly obtained drops. */
	public static int apply(Character data, DropTable table, Gson gson, Iterable<String> keys,
		Function<String, String> read, long now)
	{
		Set<String> changed = new HashSet<>();
		for (String key : keys)
		{
			if (!key.startsWith("drops_NPC_") && !key.startsWith("drops_EVENT_"))
			{
				continue; // no other plugins' data, PK loot, or ordinary clues
			}
			String source = key.substring(key.indexOf('_', PREFIX.length()) + 1);
			if (!table.find(source).isPresent() && !DropTable.key(source).equals("lunarchest"))
			{
				continue;
			}
			final Entry entry;
			final long through;
			try
			{
				String raw = read.apply(key);
				if (raw == null || raw.length() > 2_000_000)
				{
					continue;
				}
				entry = gson.fromJson(raw, Entry.class);
				if (entry == null || entry.name == null || entry.type == null || entry.drops == null
					|| entry.drops.length % 2 != 0 || !key.equals(PREFIX + entry.type + "_" + entry.name))
				{
					continue;
				}
				through = stamp(entry.last);
				if (through <= 0 || through > now)
				{
					continue; // no trustworthy overlap boundary
				}
			}
			catch (RuntimeException badRow)
			{
				continue;
			}
			table.find(source).ifPresent(e -> whole(data, e.getEncounter(), key, entry, through, changed));
			for (int i = 0; i < entry.drops.length; i += 2)
			{
				int id = entry.drops[i];
				int count = entry.drops[i + 1];
				if (id <= 0 || count <= 0 || !table.notable(id))
				{
					continue;
				}
				Optional<DropTable.Encounter> match = table.encounterForLoot(entry.name, id);
				if (!match.isPresent())
				{
					continue;
				}
				Boss boss = data.boss(match.get().getEncounter());
				UniqueSnapshot existing = boss.getLootTrackerUniques().get(id);
				if (existing != null && (through <= existing.getTime() || count < existing.getQuantity()))
				{
					continue;
				}
				long floor = boss.confirmed(id);
				long newestFloor = Math.max(count, boss.observedThrough(id, through)) + boss.observedAfter(id, through);
				if (newestFloor >= floor)
				{
					boss.getLootTrackerUniques().put(id, new UniqueSnapshot(count, through));
					if (existing == null || newestFloor > floor)
					{
						changed.add(match.get().getEncounter());
					}
				}
			}
		}
		return changed.size();
	}

	/** Kills and every item. RuneLite keeps running totals, so the newest reading replaces the one before. */
	private static void whole(Character data, String encounter, String key, Entry entry, long through, Set<String> changed)
	{
		if (entry.kills <= 0)
		{
			return;
		}
		Boss boss = data.boss(encounter);
		if (boss.getPast() == null)
		{
			boss.setPast(new HashMap<>());
		}
		Past before = boss.getPast().get(key);
		// A cleared Loot Tracker starts again from nothing. Keep what was already read.
		if (before != null && (through <= before.getTime() || entry.kills < before.getKills()))
		{
			return;
		}
		Map<Integer, Long> items = new HashMap<>();
		for (int i = 0; i < entry.drops.length; i += 2)
		{
			if (entry.drops[i] > 0 && entry.drops[i + 1] > 0)
			{
				items.merge(entry.drops[i], (long) entry.drops[i + 1], Long::sum);
			}
		}
		boss.getPast().put(key, new Past(entry.kills, through, items, boss.getTrackedKills()));
		if (before == null || entry.kills > before.getKills())
		{
			changed.add(encounter);
		}
		renumber(data, boss);
	}

	/** Drops seen while the plugin only had its own count to go by get the lifetime number they really came at. */
	private static void renumber(Character data, Boss boss)
	{
		int earlier = boss.kc() - boss.getTrackedKills();
		if (!boss.kcFromPast() || earlier <= 0)
		{
			return;
		}
		boss.getDrops().forEach(d -> renumber(d, boss, earlier));
		if (data.getOpen() != null)
		{
			data.getOpen().getDrops().forEach(d -> renumber(d, boss, earlier));
		}
		data.getSessions().forEach(s -> s.getDrops().forEach(d -> renumber(d, boss, earlier)));
	}

	/** The same drop is listed by its boss and its trip. Once it has its real number, a second look changes nothing. */
	private static void renumber(Drop d, Boss boss, int earlier)
	{
		if (!d.isManual() && d.getObservedKill() > 0 && d.getKc() == d.getObservedKill()
			&& boss.getEncounter().equals(d.getEncounter()))
		{
			d.setKc(d.getObservedKill() + earlier);
		}
	}

	private static long stamp(com.google.gson.JsonElement last)
	{
		if (last != null && last.isJsonPrimitive())
		{
			return last.getAsJsonPrimitive().isNumber() ? last.getAsLong() : Instant.parse(last.getAsString()).toEpochMilli();
		}
		if (last != null && last.isJsonObject())
		{
			com.google.gson.JsonObject time = last.getAsJsonObject();
			return Instant.ofEpochSecond(time.get("seconds").getAsLong(),
				time.has("nanos") ? time.get("nanos").getAsInt() : 0).toEpochMilli();
		}
		return 0;
	}
}
