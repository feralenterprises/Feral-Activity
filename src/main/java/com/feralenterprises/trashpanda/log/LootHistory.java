package com.feralenterprises.trashpanda.log;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import com.google.gson.Gson;
import java.time.Instant;
import java.util.HashSet;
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
			Entry entry;
			long through;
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
