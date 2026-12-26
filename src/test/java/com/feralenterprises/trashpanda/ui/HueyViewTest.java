package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.game.SkillIconManager;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

public class HueyViewTest
{
	private static DropTable table;
	private static final long DAY = LocalDate.of(2026, 12, 23).atStartOfDay(ZoneId.systemDefault())
		.toInstant().toEpochMilli();

	@BeforeClass
	public static void setup() throws Exception
	{
		Gson gson = new Gson();
		table = DropTable.load(gson);
		Art.load();
		Theme.load(table);
	}

	private static Session row(int minute, int seconds)
	{
		Session s = new Session();
		s.setKey("boss:Hueycoatl");
		s.setLabel("Hueycoatl");
		s.setEncounter("Hueycoatl");
		s.setKind(Kind.BOSS);
		s.setStart(DAY + (120 + minute) * 60_000L);
		s.setEnd(s.getStart() + seconds * 1000L);
		s.setKills(1);
		s.setValue(784);
		s.setCost(1928);
		return s;
	}

	private static String text(Component c)
	{
		StringBuilder out = new StringBuilder();
		if (c instanceof JLabel) out.append(((JLabel) c).getText()).append('\n');
		if (c instanceof JButton) out.append(((JButton) c).getText()).append('\n');
		if (c instanceof JComponent) out.append(((JComponent) c).getToolTipText()).append('\n');
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents()) out.append(text(child));
		}
		return out.toString();
	}

	private static JButton findButton(Container c, String label)
	{
		for (Component child : c.getComponents())
		{
			if (child instanceof JButton && label.equals(((JButton) child).getText())) return (JButton) child;
			if (child instanceof Container)
			{
				JButton found = findButton((Container) child, label);
				if (found != null) return found;
			}
		}
		return null;
	}

	@Test
	public void anUnreadPriceDoesNotMakeADropBig() throws Exception
	{
		assertFalse(Theme.big("Barrows", 4708, -1));
		assertFalse(Theme.big("Kalphite Queen", 11920, -1));
		assertTrue(Theme.big("Skotizo", 21273, -1));
		assertTrue(Theme.big("Vorkath", 21992, 0));
		assertTrue(Theme.big("Hueycoatl", 30070, 1_000_000));
		assertFalse(Theme.big("Hueycoatl", 30070, 999_999));
	}

	@Test
	public void historyFoldsTwelveShortRowsAndLeavesEveryRecordAndCsvUntouched() throws Exception
	{
		Character data = new Character();
		int[] minutes = {27, 29, 31, 33, 35, 37, 39, 41, 42, 44, 46, 48};
		int[] lengths = {27, 26, 20, 13, 14, 14, 12, 9, 15, 12, 16, 6};
		for (int i = 0; i < minutes.length; i++) data.finish(row(minutes[i], lengths[i]), 100);
		String original = HistoryView.csv(data);
		List<Session> rows = new ArrayList<>(data.getSessions());
		Collections.reverse(rows);
		assertEquals(1, HistoryView.groups(rows).size());
		SwingUtilities.invokeAndWait(() ->
		{
			HistoryView history = new HistoryView(null, new SkillIconManager(), id -> 1);
			history.show(data);
			String view = text(history.component());
			assertTrue(view, view.contains("02:27–02:48"));
			assertTrue(view, view.contains(Ui.time(data.getLifetime().getElapsedMs()) + " recorded"));
			JButton show = findButton(history.component(), "Show 12 records");
			assertNotNull(show);
			show.doClick(0);
			assertNotNull(findButton(history.component(), "Hide 12 records"));
			assertTrue(text(history.component()).contains("6s · 1 kill"));
		});
		assertEquals(13, original.split("\n").length);
		assertEquals(original, HistoryView.csv(data));
		assertEquals(12, data.getLifetime().getKills());
	}

	@Test
	public void gapsInterveningRecordsDayBoundariesAndFullSessionsArePreserved()
	{
		assertEquals(2, HistoryView.groups(List.of(row(45, 6), row(41, 12))).size());
		assertEquals(2, HistoryView.groups(List.of(row(-120, 6), row(-121, 12))).size());
		assertEquals(2, HistoryView.groups(List.of(row(30, 61), row(28, 20))).size());
		Session other = row(29, 2);
		other.setKey("boss:Kraken");
		assertEquals(3, HistoryView.groups(List.of(row(30, 6), other, row(28, 20))).size());
		other.setKind(Kind.SKILLING);
		assertEquals(3, HistoryView.groups(List.of(row(30, 6), other, row(28, 20))).size());
	}

	@Test
	public void aBigDropGetsABannerAndASmallOneStaysALine() throws Exception
	{
		Character data = new Character();
		Session s = trip(10, 50, 9);
		int[][] drops = {{30070, 414}, {30152, 410}, {30085, 400}};
		String[] names = {"Dragon hunter wand", "Huberte", "Hueycoatl hide"};
		for (int i = 0; i < drops.length; i++)
		{
			com.feralenterprises.trashpanda.store.Records.Drop d = new com.feralenterprises.trashpanda.store.Records.Drop();
			d.setItemId(drops[i][0]);
			d.setName(names[i]);
			d.setEncounter("Hueycoatl");
			d.setKc(drops[i][1]);
			d.setTime(s.getEnd());
			s.getDrops().add(d);
		}
		data.finish(s, 100);
		SwingUtilities.invokeAndWait(() ->
		{
			HistoryView history = new HistoryView(null, new SkillIconManager(), id -> id == 30070 ? 11_656_001 : id == 30085 ? 20_000 : 0);
			history.show(data);
			String view = text(history.component());
			assertTrue(view, view.contains("Big drop · Dragon hunter wand · 11.6M gp  ·  KC 414"));
			assertTrue("a pet is always big", view.contains("Big drop · Huberte · KC 410"));
			assertFalse(view, view.contains("Big drop · Hueycoatl hide"));
			assertTrue(view, view.contains("Hueycoatl hide"));
		});
	}

	@Test
	public void buriedBonesAreNamedUnderTheLoot() throws Exception
	{
		Character data = new Character();
		data.getItemNames().put(11943, "Lava dragon bones");
		data.getItemNames().put(20264, "Ensouled ashes");
		Session s = trip(10, 50, 9);
		s.getBuried().put(11943, 11L);
		s.getBuried().put(20264, 2L);
		SwingUtilities.invokeAndWait(() ->
		{
			Stack card = Stack.card();
			NowView.buried(card, s, data.getItemNames());
			String view = text(card);
			assertTrue(view, view.contains("Lava dragon bones") && view.contains("11 buried"));
			assertTrue(view, view.contains("2 scattered"));
		});
	}

	private static Session trip(int minute, int minutes, int kills)
	{
		Session s = row(minute, minutes * 60);
		s.setKills(kills);
		s.setActiveMs(minutes * 60_000L);
		return s;
	}

	@Test
	public void aLongTripIsNotComparedWithAFragmentAndEmptySessionsAreHidden() throws Exception
	{
		Character data = new Character();
		data.finish(row(0, 63), 100);
		data.finish(trip(10, 50, 9), 100);
		Session nothing = new Session();
		nothing.setKey("activity:sailing-bounty");
		nothing.setLabel("Sailing · Bounty");
		nothing.setKind(Kind.COMBAT);
		nothing.setStart(DAY + 200 * 60_000L);
		nothing.setEnd(nothing.getStart() + 198_000);
		data.finish(nothing, 100);
		SwingUtilities.invokeAndWait(() ->
		{
			HistoryView history = new HistoryView(null, new SkillIconManager(), id -> 1);
			history.show(data);
			assertFalse(text(history.component()).contains("vs previous"));
			// Only the all-time list of activities may still name it.
			assertFalse(text(history.component()).contains("0 kills · 0/h\nnull\n0"));
			data.finish(trip(70, 50, 18), 100);
			history.show(data);
			assertTrue(text(history.component()).contains("+100% vs previous"));
		});
	}

	@Test
	public void teamBasedTablesKeepObservedCountsAndSuppressPersonalPredictions()
	{
		Set<String> team = Set.of("Hueycoatl", "Nex", "Yama", "The Nightmare", "Scurrius",
			"Callisto", "Vet'ion", "Venenatis", "Doom of Mokhaiotl", "The Mimic");
		Boss b = new Boss();
		b.setTrackedKills(12);
		b.setGameKc(393);
		for (DropTable.Encounter e : table.getEncounters())
		{
			assertEquals(e.getEncounter(), team.contains(e.getEncounter()), e.variableOdds());
			BossOdds o = BossOdds.of(e, b);
			assertEquals(e.getEncounter(), !e.variableOdds(), o.luckKnown());
			if (e.variableOdds())
			{
				assertTrue(o.getRows().stream().allMatch(r -> r.getByKc() < 0));
				assertTrue(o.getNextKill() < 0);
				assertEquals(BossOdds.DryKind.UNKNOWN, o.getDryKind());
				assertEquals(12, o.getWindow());
			}
		}
	}

	@Test
	public void bothViewsShowBaseRateAndOnlyMeasuredKillTimes() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Character data = new Character();
			Boss boss = data.boss("Hueycoatl");
			boss.setTrackedKills(12);
			boss.setGameKc(393);
			NowView now = new NowView(null, new SkillIconManager(), table, id -> 10, id -> false);
			Session s = row(48, 6);
			s.setRewardsSeen(0);
			now.show(s, State.ACTIVE, Map.of(), data);
			String current = text(now.component());
			assertTrue(current, current.contains("loot missing"));
			assertFalse(current.contains("6s avg"));
			BossesView bosses = new BossesView(null, table, (e, id, add) -> {});
			bosses.show(data);
			bosses.select("Hueycoatl");
			for (String view : List.of(current, text(bosses.component())))
			{
				assertTrue(view, view.contains("1/105 at full contribution"));
				assertFalse(view, view.contains("Chance by KC") || view.contains("Next kill")
					|| view.contains("Dry streak") || view.contains("Have one by KC"));
			}
			s.getKillTimes().add(81);
			s.setRewardsSeen(1);
			now.show(s.copy(), State.ACTIVE, Map.of(), data);
			assertTrue(text(now.component()).contains("1m 21s avg"));
			assertFalse(text(now.component()).contains("loot missing"));
			bosses.select("Kraken");
			assertTrue(text(bosses.component()).contains("Chance by KC"));
		});
	}

	@Test public void bothPanelsSeparateTheLastKillAndAssumedHistory() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Character data = new Character();
			Boss b = data.boss("Hueycoatl");
			b.setGameKc(391);
			b.setTrackedKills(1);
			b.setTeamOdds(new TeamOdds());
			b.getTeamOdds().append(table.find("Hueycoatl").orElseThrow(),
				new TeamOdds.Kill(105, 300, 405, 10, false, false));
			NowView now = new NowView(null, new SkillIconManager(), table, id -> 0, id -> false);
			now.show(row(5, 30), State.ACTIVE, Map.of(), data);
			BossesView view = new BossesView(null, table, (e, id, add) -> {});
			view.show(data);
			view.select("Hueycoatl");
			for (String v : List.of(text(now.component()), text(view.component())))
			{
				assertTrue(v, v.contains("390 at assumed minimum"));
				assertTrue(v, v.contains("Last kill · 1 in " + Ui.exact(1050)));
				assertTrue(v, v.contains("At least one over 391 kills"));
				assertFalse(v.contains("Next kill"));
			}
		});
	}
}
