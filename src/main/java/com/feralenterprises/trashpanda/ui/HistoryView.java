package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.store.Records.Aggregate;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.awt.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.swing.*;
import java.util.function.IntToLongFunction;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;

/** Saved sessions, totals and personal bests. */
final class HistoryView
{
	static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM");
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final int PAGE = 15;
	/** Sessions shorter than this cannot set a personal best: early rates are too noisy. */
	private static final long BEST_MINIMUM = 10 * 60_000L;
	/** Rates are compared only between sessions at least this long, as on the Now page. */
	private static final long COMPARE_MINIMUM = 5 * 60_000L;

	private final ItemManager items;
	private final IntToLongFunction prices;
	private final SkillIconManager skillIcons;
	private final Stack page = Stack.column(Ui.GAP);
	/** Everything, or one kind. */
	private static final Kind[] KINDS = {null, Kind.SKILLING, Kind.COMBAT, Kind.BOSS};
	private final Controls.Segments filter;
	private final Set<Long> expanded = new HashSet<>();
	private final Set<Long> expandedGroups = new HashSet<>();
	private Character data;
	private int shown = PAGE;
	/** The calendar, the totals and what is played most, folded away under the trips. */
	private boolean overview;

	HistoryView(ItemManager items, SkillIconManager skillIcons, IntToLongFunction prices)
	{
		this.items = items;
		this.prices = prices;
		this.skillIcons = skillIcons;
		filter = new Controls.Segments(Kit.KIT, "Filter trips", 26, 0, i ->
		{
			shown = PAGE;
			render();
		}, "All", "Skills", "Mobs", "Boss");
	}

	JComponent component()
	{
		return page;
	}

	void show(Character data)
	{
		this.data = data;
		if (data == null)
		{
			expanded.clear();
			expandedGroups.clear();
			overview = false;
			shown = PAGE;
			filter.choose(0);
		}
		render();
	}

	private void render()
	{
		page.reset();
		if (data != null && data.getLoadProblem() != null)
		{
			page.add(NowView.message("Saved history unavailable", data.getLoadProblem()));
		}
		if (data == null)
		{
			page.add(NowView.message("Log in to see your history.", "Each character keeps its own trips."));
		}
		else if (data.getSessions().isEmpty())
		{
			page.add(NowView.message("No trips yet.",
				"Finished trips are kept here with their rates, loot and drops."));
		}
		else
		{
			Stack trips = Stack.card();
			trips.add(Ui.heading("Trips"));
			trips.add(filter);
			page.add(trips);
			sessions();
			boolean expanded = overview;
			Stack all = Stack.column(Ui.GAP);
			if (expanded)
			{
				all.add(calendar());
				all.add(totals());
				all.add(activities());
			}
			Stack summary = Stack.card();
			summary.add(Ui.collapsible("Overview", expanded, () ->
			{
				overview = !overview;
				render();
			}, all));
			page.add(summary);
			Stack copy = Stack.card();
			JButton csv = Ui.button("Copy for a spreadsheet", () -> export());
			csv.setToolTipText("Copies every saved trip as CSV, ready to paste");
			copy.add(csv);
			page.add(copy);
		}
		page.revalidate();
		page.repaint();
	}

	private static LocalDate day(long ms)
	{
		return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
	}

	/** Twelve weeks of play time, the current streak of days played and the best day. */
	private JComponent calendar()
	{
		Map<LocalDate, Long> durations = new HashMap<>();
		for (Session s : data.getSessions())
		{
			durations.merge(day(s.getStart()), s.duration(), Long::sum);
		}
		Map<LocalDate, Long> minutes = new HashMap<>();
		durations.forEach((date, ms) -> minutes.put(date, ms > 0 ? Math.max(1, ms / 60_000) : 0L));
		LocalDate d = LocalDate.now();
		if (!minutes.containsKey(d))
		{
			d = d.minusDays(1);
		}
		int streak = 0;
		while (minutes.getOrDefault(d, 0L) > 0)
		{
			streak++;
			d = d.minusDays(1);
		}
		Stack card = Stack.card();
		card.add(Ui.heading("Last 12 weeks"));
		card.add(new Widgets.Heatmap(minutes));
		Map.Entry<LocalDate, Long> best = durations.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
		card.add(Ui.tiles(
			Ui.tile("Streak", streak + (streak == 1 ? " day" : " days"), "in a row", streak >= 7 ? Art.GOLD : Art.TEXT),
			Ui.tile("Best day", best == null ? "–" : Ui.time(best.getValue()),
				best == null ? null : DAY.format(best.getKey()), Art.GREEN)));
		return card;
	}

	private JComponent totals()
	{
		LocalDate today = LocalDate.now();
		Stack card = Stack.card();
		card.add(Ui.heading("Totals"));
		card.add(totalRow("Today", s -> day(s.getStart()).equals(today)));
		card.add(totalRow("7 days", s -> !day(s.getStart()).isBefore(today.minusDays(6))));
		Aggregate life = data.getLifetime();
		Stack all = Stack.column(1);
		all.add(Ui.row(Ui.label("Lifetime", Art.small(), Art.LABEL), Ui.label(Ui.time(life.getElapsedMs()), Art.small(),
			Art.TEXT)));
		all.add(Ui.label(Ui.num(life.getXp()) + " xp · " + Ui.gp(life.getValue()), Art.small(), Art.MUTED));
		all.add(Ui.label(Ui.exact(life.getKills()) + " kills · " + Ui.exact(life.getSessions()) + (life.getSessions() == 1 ? " trip" : " trips"), Art.small(),
			Art.MUTED));
		card.add(all);
		return card;
	}

	/** The activities played most, from running totals that outlive trimmed sessions. */
	private JComponent activities()
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Most played"));
		data.getActivities().values().stream()
			.sorted(Comparator.comparingLong(Aggregate::getElapsedMs).reversed())
			.limit(5)
			.forEach(a ->
			{
				String figure = a.getKind() == Kind.SKILLING ? Ui.num(a.getXp()) + " xp · " + Ui.rate(a.getXp(),
					a.getElapsedMs()) : Ui.exact(a.getKills()) + " kills · " + Ui.rate(a.getKills(), a.getElapsedMs());
				Stack row = Stack.column(1);
				row.add(Ui.row(Ui.label(a.getLabel(), Art.small(), Art.LABEL), Ui.label(Ui.time(a.getElapsedMs()),
					Art.small(), Art.TEXT)));
				row.add(Ui.label(a.getSessions() + (a.getSessions() == 1 ? " trip · " : " trips · ") + figure,
					Art.small(), Art.MUTED));
				card.add(row);
			});
		return card;
	}

	/** Copies the saved sessions as CSV, for a spreadsheet. */
	private void export()
	{
		java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new java.awt.datatransfer.StringSelection(csv(data, true)), null);
	}

	static String csv(Character data)
	{
		return csv(data, false);
	}

	static String csv(Character data, boolean coverage)
	{
		StringBuilder csv = new StringBuilder("start,end,activity,kind,elapsed_min,active_min,xp,kills,value_gp,"
			+ "cost_gp,trips,notable_drops");
		if (coverage) csv.append(",rewards_seen,estimated_loot");
		csv.append('\n');
		for (Session s : data.getSessions())
		{
			csv.append(java.time.Instant.ofEpochMilli(s.getStart())).append(',')
				.append(java.time.Instant.ofEpochMilli(s.getEnd())).append(',')
				.append('"').append(s.getLabel().replace("\"", "'")).append('"').append(',')
				.append(s.getKind()).append(',')
				.append(s.elapsed() / 60_000).append(',').append(s.getActiveMs() / 60_000).append(',')
				.append(s.totalXp()).append(',').append(s.getKills()).append(',').append(s.getValue()).append(',')
				.append(s.getCost()).append(',').append(s.getTrips()).append(',').append(s.getDrops().size());
			if (coverage)
			{
				csv.append(',');
				if (s.getRewardsSeen() != null) csv.append(s.getRewardsSeen());
				csv.append(',');
				if (s.isEstimatedLoot()) csv.append("true");
				else if (s.getRewardsSeen() != null && s.getRewardsSeen() > 0 && s.isLootClassified()) csv.append("false");
			}
			csv.append('\n');
		}
		return csv.toString();
	}

	private JComponent totalRow(String name, Predicate<Session> when)
	{
		List<Session> list = data.getSessions().stream().filter(when).collect(Collectors.toList());
		long time = list.stream().mapToLong(Session::duration).sum();
		long xp = list.stream().mapToLong(Session::totalXp).sum();
		long gp = list.stream().mapToLong(Session::getValue).sum();
		long kills = list.stream().mapToLong(Session::getKills).sum();
		Stack s = Stack.column(1);
		s.add(Ui.row(Ui.label(name, Art.small(), Art.LABEL), Ui.label(Ui.time(time), Art.small(), Art.TEXT)));
		s.add(Ui.label(Ui.num(xp) + " xp · " + Ui.gp(gp) + " · " + Ui.exact(kills) + " kills", Art.small(),
			Art.MUTED));
		return s;
	}

	private boolean matches(Session s)
	{
		Kind kind = KINDS[filter.chosen()];
		return kind == null || s.getKind() == kind;
	}

	/** The rate a session is judged on: XP for skilling, kills for fights. */
	private static double score(Session s)
	{
		double hours = Math.max(s.duration(), 1) / 3_600_000d;
		return (s.getKind() == Kind.SKILLING ? s.totalXp() : s.getKills()) / hours;
	}

	/** Sessions of the same activity that are long enough to compare, oldest first. */
	private List<Session> same(Session s)
	{
		return data.getSessions().stream().filter(x -> s.getKey().equals(x.getKey())
			&& x.duration() >= COMPARE_MINIMUM).collect(Collectors.toList());
	}

	private void sessions()
	{
		Map<String, Session> best = new HashMap<>();
		for (Session s : data.getSessions())
		{
			if (s.duration() >= BEST_MINIMUM && score(s) > 0)
			{
				best.merge(s.getKey(), s, (a, b) -> score(b) > score(a) ? b : a);
			}
		}
		List<Session> records = data.getSessions().stream().filter(s -> !s.empty())
			.collect(Collectors.toCollection(ArrayList::new));
		Collections.reverse(records);
		List<List<Session>> list = groups(records).stream().filter(g -> matches(g.get(0))).collect(Collectors.toList());
		LocalDate lastDay = null;
		LocalDate today = LocalDate.now();
		for (List<Session> group : list.subList(0, Math.min(shown, list.size())))
		{
			Session s = group.get(0);
			LocalDate d = day(s.getStart());
			if (!d.equals(lastDay))
			{
				lastDay = d;
				String name = d.equals(today) ? "Today" : d.equals(today.minusDays(1)) ? "Yesterday" : DAY.format(d);
				page.add(Ui.heading(name));
			}
			if (group.size() > 1)
			{
				page.add(groupRow(group));
				if (!expandedGroups.contains(s.getStart()))
				{
					continue;
				}
			}
			for (Session entry : group)
			{
				page.add(sessionRow(entry, best.get(entry.getKey()) == entry));
			}
		}
		if (list.size() > shown)
		{
			JPanel more = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
			more.setOpaque(false);
			more.add(Ui.button("Show " + Math.min(PAGE, list.size() - shown) + " more", () ->
			{
				shown += PAGE;
				render();
			}));
			page.add(more);
		}
	}

	/** Presentation only. Group before filtering so intervening activities always break a run. */
	static List<List<Session>> groups(List<Session> newestFirst)
	{
		List<List<Session>> result = new ArrayList<>();
		Session newer = null;
		for (Session s : newestFirst)
		{
			if (newer == null || !shortKill(s) || !shortKill(newer) || !s.getKey().equals(newer.getKey())
				|| newer.getStart() < s.getEnd() || newer.getStart() - s.getStart() > 180_000
				|| !day(s.getStart()).equals(day(newer.getStart())))
			{
				result.add(new ArrayList<>());
			}
			result.get(result.size() - 1).add(s);
			newer = s;
		}
		return result;
	}

	private static boolean shortKill(Session s)
	{
		return s.getKind() == Kind.BOSS && s.getKey() != null && s.getKills() == 1 && s.duration() < 60_000;
	}

	private JComponent groupRow(List<Session> group)
	{
		Session latest = group.get(0);
		long key = latest.getStart();
		long first = group.get(group.size() - 1).getStart();
		String span = CLOCK.format(Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault())) + "–"
			+ CLOCK.format(Instant.ofEpochMilli(key).atZone(ZoneId.systemDefault()));
		Stack card = Stack.card();
		card.add(Ui.row(Ui.label(NowView.title(latest, data), Art.small(), Art.LABEL),
			Ui.label(span, Art.small(), Art.MUTED)));
		card.add(Ui.row(group.size() + " kills", Ui.gp(group.stream().mapToLong(Session::getValue).sum()), Art.GOLD));
		card.add(Ui.label(Ui.time(group.stream().mapToLong(Session::duration).sum()) + " recorded", Art.small(), Art.MUTED));
		card.add(Ui.button((expandedGroups.contains(key) ? "Hide " : "Show ") + group.size() + " records", () ->
		{
			if (!expandedGroups.remove(key))
			{
				expandedGroups.add(key);
			}
			render();
		}));
		return card;
	}

	private JComponent sessionRow(Session s, boolean personalBest)
	{
		JPanel row = new Ui.Entry(new BorderLayout(6, 0));
		JPanel thumbBox = new JPanel(new BorderLayout());
		thumbBox.setOpaque(false);
		thumbBox.add(new Widgets.Badge(Place.of(s), icon(s)), BorderLayout.NORTH);
		row.add(thumbBox, BorderLayout.WEST);
		Stack text = Stack.column(2);
		JLabel title = Ui.label(NowView.title(s, data), Art.small(), Art.LABEL);
		JLabel right = Ui.label(CLOCK.format(Instant.ofEpochMilli(s.getStart())
			.atZone(ZoneId.systemDefault())), Art.small(), Art.FAINT);
		text.add(Ui.row(title, right));
		long len = Math.max(1, s.duration());
		String main = s.getKind() == Kind.SKILLING
			? Ui.num(s.totalXp()) + " xp · " + Ui.rate(s.totalXp(), len)
			: Ui.exact(s.getKills()) + (s.getKills() == 1 ? " kill" : " kills")
				+ (len < 30_000 ? "" : " · " + Ui.rate(s.getKills(), len));
		text.add(Ui.label(Ui.time(s.duration()) + " · " + main, Art.small(), Art.MUTED));
		if (s.getDeaths() > 0)
		{
			text.add(Ui.label(s.getDeaths() + (s.getDeaths() == 1 ? " death" : " deaths"), Art.small(), Art.RED));
		}
		List<Session> history = same(s);
		int at = history.indexOf(s);
		if (at > 0 && score(history.get(at - 1)) > 0)
		{
			double change = score(s) / score(history.get(at - 1)) - 1;
			text.add(Ui.label(String.format("%+.0f%% vs previous", change * 100), Art.small(),
				change >= 0 ? Art.GREEN : Art.RED));
		}
		if (s.getValue() > 0 || personalBest)
		{
			text.add(Ui.row(Ui.label(s.getValue() > 0 ? Ui.gp(s.getValue()) + (s.isEstimatedLoot() ? " (est.)" : "") : "", Art.small(), Art.GOLD),
				Ui.label(personalBest ? "Best rate" : "", Art.small(), Art.GREEN)));
		}
		List<Drop> small = new ArrayList<>();
		for (Drop d : s.getDrops())
		{
			long price = prices.applyAsLong(d.getItemId());
			if (Theme.big(d.getEncounter(), d.getItemId(), price)) text.add(new Widgets.DropBanner(items, d, price));
			else small.add(d);
		}
		if (!small.isEmpty())
		{
			text.add(Ui.label(small.stream().map(Drop::getName).collect(Collectors.joining(", ")),
				Art.small(), Art.GREEN));
		}
		if (expanded.contains(s.getStart()))
		{
			details(text, s, len);
		}
		row.add(text, BorderLayout.CENTER);
		Ui.clickable(row, () ->
		{
			if (!expanded.remove(s.getStart()))
			{
				expanded.add(s.getStart());
			}
			render();
		});
		return row;
	}

	private java.awt.image.BufferedImage icon(Session s)
	{
		return NowView.skill(s.primarySkill()).map(k -> skillIcons.getSkillImage(k, false)).orElse(null);
	}

	private void details(Stack row, Session s, long len)
	{
		row.add(Ui.row("Active", Ui.time(s.getActiveMs()) + " of " + Ui.time(len), Art.TEXT));
		List<Session> history = same(s);
		int at = history.indexOf(s);
		List<Double> trend = history.subList(Math.max(0, at - 11), at + 1).stream().map(HistoryView::score)
			.collect(Collectors.toList());
		if (trend.size() >= 3)
		{
			row.add(Ui.label("Rate over the last " + trend.size() + " trips", Art.small(), Art.FAINT));
			row.add(Ui.sparkline(trend, Art.GREEN));
		}
		s.getXp().entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.forEach(e -> row.add(Ui.row(e.getKey(), Ui.num(e.getValue()) + " · " + Ui.rate(e.getValue(), len),
				Art.GREEN)));
		if (s.getKind() == Kind.BOSS)
		{
			row.add(Ui.row("Kills this trip", Ui.exact(s.getKills()), Art.TEXT));
			Boss boss = data.getBosses().get(Theme.encounter(s.getEncounter()));
			String lifetime = NowView.lifetime(boss);
			row.add(lifetime.startsWith("Lifetime KC") ? Ui.row("Lifetime KC now", lifetime.substring(12), Art.TEXT)
				: Ui.row("Tracked kills", Ui.exact(boss.kc()), Art.TEXT));
		}
		if (s.getTrips() > 0)
		{
			row.add(Ui.row("Bank trips", s.getTrips() + " · ~" + Ui.time(len / s.getTrips()) + " each", Art.BLUE));
		}
		if (s.getCost() > 0)
		{
			row.add(Ui.row("Used up", Ui.gp(s.getCost()), Art.RED));
			if (s.getRewardsSeen() != null && s.getRewardsSeen() < s.getKills())
			{
				row.add(Ui.row("Profit", "Loot missing", Art.MUTED));
			}
			else
			{
				row.add(Ui.row(s.isEstimatedLoot() ? "Est. profit" : "Profit",
					Ui.gp(s.getValue() - s.getCost()) + " · " + Ui.rate(s.getValue() - s.getCost(), len),
					s.getValue() >= s.getCost() ? Art.GREEN : Art.RED));
			}
		}
		if (!s.getItems().isEmpty())
		{
			row.add(ItemGrid.of(items, prices, s.getItems(), data.getItemNames(), 10));
		}
		NowView.buried(row, s, data.getItemNames());
	}
}
