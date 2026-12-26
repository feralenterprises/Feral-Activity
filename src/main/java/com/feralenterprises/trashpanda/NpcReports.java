package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * RuneLite can report a server award and an inferred ground pile for the same NPC.
 * Credit a pile in event order so a switch or world hop cannot move or discard it.
 * Delay only its chat notification until we have the personal award or the window closes.
 * Each server event pairs with at most one floor report. The server can also send one kill's reward in several
 * parts, or leave the unique out: a part that has not been credited yet is added, never thrown away.
 */
final class NpcReports
{
	static final class Report
	{
		final String encounter;
		/** What the trip has been credited with so far. */
		Map<Integer, Long> items;
		private final Map<Integer, Long> award = new HashMap<>();
		private final Map<Integer, Long> ground = new HashMap<>();
		private Map<Integer, Long> firstPile;
		private boolean conflictingPiles;
		private boolean awarded;
		private boolean dropped;
		final long time;
		final boolean server;
		final List<Drop> pending = new ArrayList<>();
		Session session;
		int kills;
		int tracked;
		long value;

		Report(String encounter, Map<Integer, Long> items, long time, boolean server)
		{
			this.encounter = encounter;
			this.items = Map.copyOf(items);
			this.time = time;
			this.server = server;
			hear(items, server);
		}

		private void hear(Map<Integer, Long> heard, boolean fromServer)
		{
			if (fromServer)
			{
				// The adapter already sums stacks within one event. A later event may
				// repeat a subset or describe the same kill in full, in any order.
				heard.forEach((id, q) -> award.merge(id, q, Math::max));
				awarded = true;
			}
			else
			{
				if (!dropped) firstPile = Map.copyOf(heard);
				else if (!firstPile.equals(heard)) conflictingPiles = true;
				heard.forEach((id, q) -> ground.merge(id, q, Math::max));
				dropped = true;
			}
		}

		/**
		 * A Huey server message can contain just the unique. After the pairing window,
		 * use common items only from a single consistent pile containing that same unique.
		 * Any server-reported common reward takes priority, even if it arrived much later.
		 */
		void settle(ActivityService service)
		{
			pending.forEach(service::announce);
			if (Hueycoatl.NAME.equals(encounter) && !awarded)
			{
				session.setEstimatedLoot(true);
				service.estimateChanged();
			}
			if (!Hueycoatl.NAME.equals(encounter) || !awarded || !dropped || conflictingPiles
				|| !firstPile.entrySet().containsAll(award.entrySet())
				|| !award.keySet().stream().allMatch(id -> service.rare(encounter, id)))
			{
				return;
			}
			Map<Integer, Long> inferred = new HashMap<>(firstPile);
			inferred.keySet().removeAll(items.keySet());
			if (!inferred.isEmpty())
			{
				session.setEstimatedLoot(true);
				service.addReward(this, inferred, false);
			}
		}

		/** The server's list, plus any rare drop it left out that is lying on the ground. */
		private Map<Integer, Long> best(IntPredicate rare)
		{
			Map<Integer, Long> all = new HashMap<>(awarded ? award : ground);
			ground.forEach((id, q) ->
			{
				if (rare.test(id)) all.putIfAbsent(id, q);
			});
			return all;
		}
	}

	/** Several of these can die together, so two server reports mean two kills. */
	private static final Set<String> GROUPS = Set.of("Lizardman Shamans", "Demonic Gorillas", "Tormented Demons");

	private final Deque<Report> reports = new ArrayDeque<>();

	void accept(ActivityService service, String encounter, Map<Integer, Long> items, long now, boolean server)
	{
		if (items.isEmpty())
		{
			return;
		}
		flush(service, now);
		IntPredicate rare = id -> service.rare(encounter, id);
		for (Report previous : reports)
		{
			boolean repeat = server ? previous.awarded : previous.dropped;
			if (!previous.encounter.equals(encounter) || repeat && GROUPS.contains(encounter))
			{
				continue;
			}
			if (server && previous.awarded && items.entrySet().stream()
				.allMatch(e -> previous.award.getOrDefault(e.getKey(), 0L) >= e.getValue()))
			{
				return;
			}
			previous.hear(items, server);
			Map<Integer, Long> best = previous.best(rare);
			if (server)
			{
				service.personalReward(encounter, previous.award, now);
			}
			if (server && !repeat && !best.equals(previous.items))
			{
				service.correctReward(previous, best);
			}
			else
			{
				if (server) previous.pending.forEach(service::announce);
				Map<Integer, Long> extra = new HashMap<>();
				best.forEach((id, q) ->
				{
					long more = q - previous.items.getOrDefault(id, 0L);
					if (more > 0 && (server || rare.test(id))) extra.put(id, more);
				});
				service.addReward(previous, extra, !previous.awarded);
			}
			if (server) previous.pending.clear();
			return;
		}
		Report incoming = new Report(encounter, items, now, server);
		Session session = service.credit(encounter, incoming.items, now, server ? null : incoming);
		if (session != null)
		{
			incoming.session = session;
			incoming.kills = session.getKills();
			incoming.tracked = service.data().boss(encounter).getTrackedKills();
			reports.addLast(incoming);
		}
	}

	/**
	 * Ordinary monsters. The server's report is the reliable one and arrives even when nothing lands on the ground;
	 * the ground pile is a guess at the same kill. Count whichever comes first and let the server settle the items.
	 */
	void ordinary(ActivityService service, int id, String name, Map<Integer, Long> items, long now, boolean server)
	{
		if (items.isEmpty())
		{
			return;
		}
		flush(service, now);
		String key = "npc:" + name;
		for (Iterator<Report> it = reports.iterator(); it.hasNext();)
		{
			Report previous = it.next();
			if (previous.server == server || !previous.encounter.equals(key))
			{
				continue;
			}
			it.remove();
			if (server && !items.equals(previous.items))
			{
				service.correctOrdinary(previous, items);
			}
			return;
		}
		Report incoming = new Report(key, items, now, server);
		incoming.session = service.npcLoot(id, name, incoming.items, now);
		reports.addLast(incoming);
	}

	void flush(ActivityService service, long now)
	{
		finish(service, null, now);
	}

	/** A new confirmed count ends the previous pair, even when both kills were close together. */
	void finish(ActivityService service, String encounter, long now)
	{
		for (Iterator<Report> it = reports.iterator(); it.hasNext();)
		{
			Report report = it.next();
			long limit = TeamOdds.supported(report.encounter) ? Hueycoatl.REWARD_WINDOW : 1_800;
			if (report.encounter.equals(encounter) || now < report.time || now - report.time > limit)
			{
				it.remove();
				report.settle(service);
			}
		}
	}

	void clear()
	{
		reports.clear();
	}
}
