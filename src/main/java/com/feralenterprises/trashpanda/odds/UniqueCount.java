package com.feralenterprises.trashpanda.odds;

import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.UniqueSnapshot;
import lombok.Value;

/** Separates a shared collection-log item from drops we actually saw at this encounter. */
@Value
public class UniqueCount
{
	boolean shared;
	long accountOrBoss;
	long observedHere;
	boolean lootImported;
	String sourceText;

	public static UniqueCount of(DropTable table, Character account, Boss boss, BossOdds.Row row)
	{
		int id = row.getDrop().getId();
		if (!table.shared(id))
		{
			long bossConfirmed = boss.confirmed(id);
			boolean imported = boss.getLootTrackerUniques().containsKey(id);
			long bulk = account.getSharedUniques().containsKey(id) ? verifiedShared(account, id) : 0;
			return new UniqueCount(false, Math.max(bossConfirmed, Math.max(row.getReceived(), bulk)), bossConfirmed, imported,
				bulk > row.getReceived() && bulk >= bossConfirmed ? "collection log sync"
					: imported ? "Loot Tracker and live records" : row.getSource());
		}
		long confirmedAcrossBosses = account.getBosses().values().stream().mapToLong(b -> b.confirmed(id)).sum();
		return new UniqueCount(true, Math.max(knownShared(account, id), confirmedAcrossBosses), boss.confirmed(id),
			boss.getLootTrackerUniques().containsKey(id),
			"Shared drop. The collection log does not say which boss dropped old copies.");
	}

	public static long knownShared(Character account, int id)
	{
		return sharedTotal(account, id, true);
	}

	public static long verifiedShared(Character account, int id)
	{
		return sharedTotal(account, id, false);
	}

	private static long sharedTotal(Character account, int id, boolean allowManual)
	{
		UniqueSnapshot snapshot = account.getSharedUniques().get(id);
		long observed = 0;
		long after = 0;
		long legacy = 0;
		long reported = 0;
		for (Boss boss : account.getBosses().values())
		{
			observed += boss.observed(id, false);
			// Older builds assigned shared totals to a boss. Preserve as account evidence, never sum these copies.
			legacy = Math.max(legacy, boss.getLogged().getOrDefault(id, 0));
			reported = Math.max(reported, boss.manual(id));
			if (snapshot != null)
			{
				after += boss.getDrops().stream()
					.filter(d -> d.getItemId() == id && !d.isManual() && d.getTime() > snapshot.getTime())
					.mapToLong(d -> Math.max(1, d.getQuantity())).sum();
			}
		}
		long imported = snapshot == null ? legacy : Math.max(legacy, snapshot.getQuantity()) + after;
		// Manual entries can duplicate the imported count or an entry on another boss page.
		return Math.max(imported, observed + (allowManual && snapshot == null && legacy == 0 ? reported : 0));
	}

	public String label()
	{
		return String.format("%,d %s", accountOrBoss, shared ? "account-wide" : "received");
	}

	public String bossLabel()
	{
		return String.format("%,d %s here", observedHere, lootImported ? "confirmed" : "seen");
	}
}
