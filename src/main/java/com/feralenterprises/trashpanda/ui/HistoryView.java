package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.store.Records.Aggregate;
import com.feralenterprises.trashpanda.store.Records.Character;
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
import javax.swing.border.EmptyBorder;
import net.runelite.api.Skill;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;

/** Saved sessions, totals and personal bests. */
final class HistoryView
{
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM");
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final int PAGE = 40;
	/** Sessions shorter than this cannot set a personal best: early rates are too noisy. */
	private static final long BEST_MINIMUM = 10 * 60_000L;

	private enum Filter
	{
		ALL("All"), SKILLING("Skilling"), COMBAT("Combat"), BOSS("Bosses");

		private final String text;

		Filter(String text)
		{
			this.text = text;
		}

		@Override
		public String toString()
		{
			return text;
		}
	}

	private final ItemManager items;
	private final IntToLongFunction prices;
	private final SkillIconManager skillIcons;
	private final Stack page = Stack.column(Ui.GAP);
	private final JComboBox<Filter> filter = new JComboBox<>(Filter.values());
	private final Set<Long> expanded = new HashSet<>();
	private Character data;
	private int shown = PAGE;

	HistoryView(ItemManager items, SkillIconManager skillIcons, IntToLongFunction prices)
	{
		this.items = items;
		this.prices = prices;
		this.skillIcons = skillIcons;
		filter.setFont(Art.small());
		filter.addActionListener(e ->
		{
			shown = PAGE;
			render();
		});
	}

	JComponent component()
	{
		return page;
	}

	void show(Character data)
	{
		this.data = data;
		render();
	}

	private void render()
	{
		page.reset();
		if (data == null)
		{
			page.add(NowView.message("Log in to see your history.", "Each character keeps its own sessions."));
		}
		else if (data.getSessions().isEmpty())
		{
			page.add(NowView.message("No sessions yet.",
				"Finished sessions are saved here with their rates, loot and drops."));
		}
		else
		{
			page.add(calendar());
			page.add(totals());
			page.add(activities());
			JPanel tools = new JPanel(new BorderLayout(6, 0));
			tools.setOpaque(false);
			tools.add(filter, BorderLayout.CENTER);
			tools.add(Ui.button("Copy CSV", this::export), BorderLayout.EAST);
			page.add(tools);
			sessions();
		}
		page.end();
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
		Map<LocalDate, Long> minutes = new HashMap<>();
		for (Session s : data.getSessions())
		{
			minutes.merge(day(s.getStart()), s.duration() / 60_000, Long::sum);
		}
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
		card.add(Ui.heading("Twelve weeks in the burrow"));
		card.add(new Widgets.Heatmap(minutes));
		Map.Entry<LocalDate, Long> best = minutes.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
		card.add(Ui.tiles(
			Ui.tile("Streak", streak + (streak == 1 ? " day" : " days"), streak > 0 ? "keep it going" : "play today",
				streak >= 7 ? Art.GOLD : Art.TEXT),
			Ui.tile("Best day", best == null ? "–" : Ui.time(best.getValue() * 60_000),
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
		all.add(Ui.row(Ui.label("Lifetime", Art.small(), Art.TEXT), Ui.label(Ui.time(life.getElapsedMs()), Art.small(),
			Art.TEXT)));
		all.add(Ui.label(Ui.num(life.getXp()) + " xp · " + Ui.gp(life.getValue()), Art.small(), Art.MUTED));
		all.add(Ui.label(Ui.exact(life.getKills()) + " kills · " + Ui.exact(life.getSessions()) + " sessions", Art.small(),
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
				row.add(Ui.row(Ui.label(a.getLabel(), Art.small(), Art.TEXT), Ui.label(Ui.time(a.getElapsedMs()),
					Art.small(), Art.TEXT)));
				row.add(Ui.label(a.getSessions() + (a.getSessions() == 1 ? " session · " : " sessions · ") + figure,
					Art.small(), Art.MUTED));
				card.add(row);
			});
		return card;
	}

	/** Copies the saved sessions as CSV, for a spreadsheet. */
	private void export()
	{
		StringBuilder csv = new StringBuilder("start,end,activity,kind,elapsed_min,active_min,xp,kills,value_gp,"
			+ "cost_gp,trips,notable_drops\n");
		for (Session s : data.getSessions())
		{
			csv.append(java.time.Instant.ofEpochMilli(s.getStart())).append(',')
				.append(java.time.Instant.ofEpochMilli(s.getEnd())).append(',')
				.append('"').append(s.getLabel().replace("\"", "'")).append('"').append(',')
				.append(s.getKind()).append(',')
				.append(s.elapsed() / 60_000).append(',').append(s.getActiveMs() / 60_000).append(',')
				.append(s.totalXp()).append(',').append(s.getKills()).append(',').append(s.getValue()).append(',')
				.append(s.getCost()).append(',').append(s.getTrips()).append(',').append(s.getDrops().size())
				.append('\n');
		}
		java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new java.awt.datatransfer.StringSelection(csv.toString()), null);
	}

	private JComponent totalRow(String name, Predicate<Session> when)
	{
		List<Session> list = data.getSessions().stream().filter(when).collect(Collectors.toList());
		long time = list.stream().mapToLong(Session::duration).sum();
		long xp = list.stream().mapToLong(Session::totalXp).sum();
		long gp = list.stream().mapToLong(Session::getValue).sum();
		long kills = list.stream().mapToLong(Session::getKills).sum();
		Stack s = Stack.column(1);
		s.add(Ui.row(Ui.label(name, Art.small(), Art.TEXT), Ui.label(Ui.time(time), Art.small(), Art.TEXT)));
		s.add(Ui.label(Ui.num(xp) + " xp · " + Ui.gp(gp) + " · " + Ui.exact(kills) + " kills", Art.small(),
			Art.MUTED));
		return s;
	}

	private boolean matches(Session s)
	{
		Filter f = (Filter) filter.getSelectedItem();
		return f == null || f == Filter.ALL || s.getKind() != null && s.getKind().name().equals(f.name());
	}

	/** The rate a session is judged on: XP for skilling, kills for fights. */
	private static double score(Session s)
	{
		double hours = Math.max(s.duration(), 1) / 3_600_000d;
		return (s.getKind() == Kind.SKILLING ? s.totalXp() : s.getKills()) / hours;
	}

	/** Sessions of the same activity, oldest first. */
	private List<Session> same(Session s)
	{
		return data.getSessions().stream().filter(x -> s.getKey().equals(x.getKey())).collect(Collectors.toList());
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
		List<Session> list = new ArrayList<>(data.getSessions());
		Collections.reverse(list);
		list = list.stream().filter(this::matches).collect(Collectors.toList());
		LocalDate lastDay = null;
		LocalDate today = LocalDate.now();
		for (Session s : list.subList(0, Math.min(shown, list.size())))
		{
			LocalDate d = day(s.getStart());
			if (!d.equals(lastDay))
			{
				lastDay = d;
				String name = d.equals(today) ? "Today" : d.equals(today.minusDays(1)) ? "Yesterday" : DAY.format(d);
				page.add(Ui.heading(name));
			}
			page.add(sessionRow(s, best.get(s.getKey()) == s));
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

	private JComponent sessionRow(Session s, boolean personalBest)
	{
		Theme theme = Theme.of(s);
		JPanel row = new Ui.Plaque("wood", "dim", new BorderLayout(6, 0));
		row.setBorder(new EmptyBorder(6, 6, 6, 8));
		JPanel thumbBox = new JPanel(new BorderLayout());
		thumbBox.setOpaque(false);
		thumbBox.add(new Widgets.Thumb(theme, icon(s), 34), BorderLayout.NORTH);
		row.add(thumbBox, BorderLayout.WEST);
		Stack text = Stack.column(2);
		JLabel title = Ui.fit(Ui.label(NowView.title(s, data), Art.small(), Art.TEXT));
		JLabel right = Ui.label((personalBest ? "★ " : "") + CLOCK.format(Instant.ofEpochMilli(s.getStart())
			.atZone(ZoneId.systemDefault())), Art.small(), personalBest ? Art.GOLD : Art.FAINT);
		if (personalBest)
		{
			right.setToolTipText("Personal best rate for this activity");
		}
		text.add(Ui.row(title, right));
		long len = Math.max(1, s.duration());
		String main = s.getKind() == Kind.SKILLING
			? Ui.num(s.totalXp()) + " xp · " + Ui.rate(s.totalXp(), len)
			: Ui.exact(s.getKills()) + " kills · " + Ui.rate(s.getKills(), len);
		text.add(Ui.fit(Ui.label(Ui.time(s.duration()) + " · " + main, Art.small(), Art.MUTED)));
		List<Session> history = same(s);
		int at = history.indexOf(s);
		if (at > 0 && score(history.get(at - 1)) > 0 && s.duration() >= 5 * 60_000L)
		{
			double change = score(s) / score(history.get(at - 1)) - 1;
			text.add(Ui.label(String.format("%+.0f%% vs previous", change * 100), Art.small(),
				change >= 0 ? Art.GREEN : Art.RED));
		}
		if (s.getValue() > 0)
		{
			text.add(Ui.label(Ui.gp(s.getValue()), Art.small(), Art.GOLD));
		}
		if (!s.getDrops().isEmpty())
		{
			text.add(Ui.label("◆ " + s.getDrops().stream().map(Drop::getName).collect(Collectors.joining(", ")),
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
		if (s.getKind() == Kind.BOSS && s.getEncounter() != null)
		{
			java.util.Optional<java.awt.image.BufferedImage> p = Art.portrait(s.getEncounter());
			if (p.isPresent())
			{
				return p.get();
			}
		}
		String skill = s.primarySkill();
		for (Skill k : Skill.values())
		{
			if (k.getName().equals(skill))
			{
				return skillIcons.getSkillImage(k, false);
			}
		}
		return null;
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
			row.add(Ui.label("Rate over the last " + trend.size() + " sessions", Art.small(), Art.FAINT));
			row.add(Ui.sparkline(trend, Art.GREEN));
		}
		s.getXp().entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.forEach(e -> row.add(Ui.row(e.getKey(), Ui.num(e.getValue()) + " · " + Ui.rate(e.getValue(), len),
				Art.GREEN)));
		if (s.getTrips() > 0)
		{
			row.add(Ui.row("Trips", s.getTrips() + " · ~" + Ui.time(len / s.getTrips()) + " each", Art.BLUE));
		}
		if (s.getCost() > 0)
		{
			row.add(Ui.row("Used up", Ui.gp(s.getCost()), Art.RED));
			row.add(Ui.row("Profit", Ui.gp(s.getValue() - s.getCost()) + " · " + Ui.rate(s.getValue() - s.getCost(),
				len), s.getValue() >= s.getCost() ? Art.GREEN : Art.RED));
		}
		if (!s.getItems().isEmpty())
		{
			row.add(ItemGrid.of(items, prices, s.getItems(), data.getItemNames(), 10));
		}
	}
}
