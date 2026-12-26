package com.feralenterprises.trashpanda.log;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/**
 * Reads one page of the player's own collection log, as the game draws it: the page title, its kill-count lines
 * ("Abyssal Sire kills: 12", "Barrows Chests opened: 52") and the items, with how many of each were obtained.
 * Applying a page raises each boss's kill count and received counts to what the log shows; it never lowers them.
 */
public final class CollectionLog
{
	private static final Pattern KC_LINE = Pattern.compile(
		"^(.*?)\\s*(?:kill count|kills|completion count|completions|clears|chests opened|chest count|opened|count)"
			+ "\\s*:\\s*([0-9][0-9,]*)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern OBTAINED = Pattern.compile("^Obtained:\\s*(\\d+)\\s*/\\s*(\\d+)$",
		Pattern.CASE_INSENSITIVE);

	private CollectionLog()
	{
	}

	/** One item slot on a page. */
	@Value
	public static class Slot
	{
		int itemId;
		int quantity;
		boolean obtained;
	}

	/** A parsed page: its title, kill counts by the name each line gives, and obtained items with quantities. */
	@Value
	public static class Page
	{
		String title;
		Map<String, Integer> killCounts;
		Map<Integer, Integer> obtained;
		int obtainedSlots;
		int listedSlots;
	}

	/** What applying a page changed, for a short chat line. */
	@Value
	public static class Result
	{
		List<String> bosses;
		int kc;
		int items;
		boolean changed;
	}

	/**
	 * Parses a page from its header lines (title first) and item slots. Returns empty when the page does not add up,
	 * for example while the game is still drawing it, so a half-drawn page is never imported.
	 */
	public static Optional<Page> parse(List<String> header, List<Slot> slots)
	{
		if (header.isEmpty())
		{
			return Optional.empty();
		}
		String title = clean(header.get(0));
		Map<String, Integer> kcs = new LinkedHashMap<>();
		int obtainedTotal = -1;
		int listed = -1;
		for (String raw : header.subList(1, header.size()))
		{
			String line = clean(raw);
			Matcher o = OBTAINED.matcher(line);
			if (o.matches())
			{
				obtainedTotal = Integer.parseInt(o.group(1));
				listed = Integer.parseInt(o.group(2));
				continue;
			}
			Matcher k = KC_LINE.matcher(line);
			if (k.matches())
			{
				String name = k.group(1).isEmpty() ? title : k.group(1);
				kcs.put(name, Integer.parseInt(k.group(2).replace(",", "")));
			}
		}
		Map<Integer, Integer> obtained = new LinkedHashMap<>();
		Set<Integer> seen = new HashSet<>();
		for (Slot s : slots)
		{
			if (s.getItemId() <= 0)
			{
				continue;
			}
			seen.add(s.getItemId());
			if (s.isObtained())
			{
				obtained.merge(s.getItemId(), Math.max(1, s.getQuantity()), Math::max);
			}
		}
		if (title.isEmpty() || listed < 0 || seen.size() != listed || obtained.size() != obtainedTotal)
		{
			return Optional.empty();
		}
		return Optional.of(new Page(title, kcs, obtained, obtainedTotal, listed));
	}

	/**
	 * Applies a page to a character's boss records. Idempotent: the log is a snapshot of lifetime totals, so each
	 * import replaces the previous snapshot (never lowering a count) and marks the moment it was taken. Drops the
	 * plugin saw before that moment are inside the snapshot; drops seen after it are added on top. Nothing the
	 * plugin recorded is deleted.
	 */
	public static Result apply(Page page, Character data, DropTable table, long now)
	{
		Set<Encounter> encounters = new LinkedHashSet<>();
		int kcChanges = 0;
		boolean changed = false;
		for (Map.Entry<String, Integer> kc : page.getKillCounts().entrySet())
		{
			Optional<Encounter> e = table.find(kc.getKey());
			if (!e.isPresent() && page.getKillCounts().size() == 1)
			{
				e = table.find(page.getTitle());
			}
			if (e.isPresent())
			{
				encounters.add(e.get());
				Boss b = data.boss(e.get().getEncounter());
				// A stale page must not shift the lifetime KC anchor past newer observed kills.
				int observedSince = Math.max(0, b.getTrackedKills() - b.getKillsAtLogRead());
				if (kc.getValue() > b.getLogKc() && (b.getLogKc() < 0 || kc.getValue() >= b.getLogKc() + observedSince))
				{
					b.setLogKc(kc.getValue());
					b.setKillsAtLogRead(b.getTrackedKills());
					kcChanges++;
					changed = true;
				}
			}
		}
		table.find(page.getTitle()).ifPresent(encounters::add);
		// A shared item’s displayed quantity is account-wide, regardless of the page it was read from.
		Map<Encounter, Map<Integer, Integer>> counts = new LinkedHashMap<>();
		encounters.forEach(e -> counts.put(e, new HashMap<>()));
		int items = 0;
		for (Map.Entry<Integer, Integer> item : page.getObtained().entrySet())
		{
			if (table.shared(item.getKey()))
			{
				long known = UniqueCount.verifiedShared(data, item.getKey());
				UniqueSnapshot previous = data.getSharedUniques().get(item.getKey());
				// A stale or out-of-order reading must not absorb newly tracked drops.
				if ((previous == null || now > previous.getTime()) && item.getValue() >= known)
				{
					data.getSharedUniques().put(item.getKey(), new UniqueSnapshot(item.getValue(), now));
				}
				changed |= item.getValue() > known;
				items++;
				continue;
			}
			Optional<Encounter> owner = encounters.stream()
				.filter(e -> e.drop(item.getKey()).isPresent())
				.findFirst();
			if (owner.isPresent())
			{
				counts.get(owner.get()).put(item.getKey(), item.getValue());
				items++;
			}
		}
		for (Map.Entry<Encounter, Map<Integer, Integer>> c : counts.entrySet())
		{
			Boss b = data.boss(c.getKey().getEncounter());
			Map<Integer, Integer> next = new HashMap<>(b.getLogged());
			// Seen drops since the last snapshot are now inside the new one; keep the larger of the two readings.
			for (DropTable.Drop d : c.getKey().getDrops())
			{
				if (table.shared(d.getId()))
				{
					continue;
				}
				int before = b.getLogged().getOrDefault(d.getId(), 0) + (int) b.observed(d.getId(), true);
				int shown = c.getValue().getOrDefault(d.getId(), 0);
				int value = Math.max(shown, b.logImported() ? before : 0);
				if (value > 0)
				{
					next.put(d.getId(), value);
				}
				changed |= value != b.getLogged().getOrDefault(d.getId(), 0) && shown > 0;
			}
			b.setLogged(next);
			b.setLogRead(now);
			if (encounters.size() == 1)
			{
				changed |= b.getLogObtained() != page.getObtainedSlots();
				b.setLogObtained(page.getObtainedSlots());
				b.setLogListed(page.getListedSlots());
			}
		}
		List<String> names = new ArrayList<>();
		encounters.forEach(e -> names.add(e.getEncounter()));
		return new Result(names, kcChanges, items, changed);
	}

	/** Apply a positive-only, account-wide search snapshot. It contains no boss KC or historic source. */
	public static int applyBulk(Map<Integer, Integer> quantities, Character data, DropTable table, long now)
	{
		int accepted = 0;
		for (Map.Entry<Integer, Integer> item : quantities.entrySet())
		{
			int id = item.getKey();
			int count = item.getValue();
			if (!table.notable(id) || count <= 0)
			{
				continue;
			}
			UniqueSnapshot older = data.getSharedUniques().get(id);
			if ((older == null || now > older.getTime()) && count >= UniqueCount.verifiedShared(data, id))
			{
				data.getSharedUniques().put(id, new UniqueSnapshot(count, now));
				accepted++;
			}
		}
		if (accepted > 0)
		{
			data.setBulkLogRead(Math.max(now, data.getBulkLogRead()));
		}
		return accepted;
	}

	private static String clean(String s)
	{
		return s == null ? "" : s.replaceAll("<[^>]*>", "").trim();
	}
}
