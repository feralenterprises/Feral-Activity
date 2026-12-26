package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.game.SkillIconManager;
import static org.junit.Assert.*;

public final class SessionOutputChecks
{
	private static DropTable drops;

	/** Shown where it happens, not at the camp that stands in for the unknown. */
	public static boolean hasItsOwnPlace(Session s)
	{
		return Place.of(s) != Place.CAMP;
	}

	public static void verify(Character live, Character saved) throws Exception
	{
		if (drops == null)
		{
			Gson gson = new Gson();
			drops = DropTable.load(gson);
			Art.load();
			Theme.load(drops);
		}
		Session s = live.getOpen();
		String[] csv = HistoryView.csv(saved).split("\n");
		assertEquals(2, csv.length);
		String[] fields = csv[1].split(",");
		assertEquals(12, fields.length);
		assertEquals(s.totalXp(), Long.parseLong(fields[6]));
		assertEquals(s.getKills(), Integer.parseInt(fields[7]));
		assertEquals(s.getValue(), Long.parseLong(fields[8]));
		assertEquals(s.getCost(), Long.parseLong(fields[9]));
		SwingUtilities.invokeAndWait(() ->
		{
			SkillIconManager icons = new SkillIconManager();
			Set<Integer> ids = new HashSet<>();
			NowView view = new NowView(null, icons, drops, id -> { ids.add(id); return 10; }, id -> false);
			view.show(s, State.PAUSED, Map.of(), live);
			assertNotNull(view.hero());
			Set<Integer> shown = new HashSet<>(s.getItems().keySet());
			if (Presentation.of(s) == Presentation.PRODUCTION)
			{
				// The production view draws separate Materials used and Made grids.
				shown.addAll(s.getUsed().keySet());
			}
			assertEquals(shown, ids);
			HistoryView history = new HistoryView(null, icons, id -> 10);
			history.show(saved);
			assertTrue(contains(history.component(), "▸ Overview"));
			press(history.component(), "▸ Overview");
			assertTrue(contains(history.component(), Ui.gp(s.getValue())));
		});
	}

	/** A left click on whatever shows this text, or on what holds it. */
	static boolean press(Component c, String text)
	{
		if (c instanceof JLabel && text.equalsIgnoreCase(((JLabel) c).getText()))
		{
			Component on = c;
			while (on != null && on.getMouseListeners().length == 0) on = on.getParent();
			if (on == null) return false;
			for (java.awt.event.MouseListener l : on.getMouseListeners())
				l.mouseClicked(new java.awt.event.MouseEvent(on, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			return true;
		}
		if (c instanceof Container)
			for (Component child : ((Container) c).getComponents()) if (press(child, text)) return true;
		return false;
	}

	/** Every word on the Now page, with the supplies opened by one click. */
	public static String now(Character data, Session s) throws Exception
	{
		StringBuilder all = new StringBuilder();
		DropTable table = DropTable.load(new Gson());
		SwingUtilities.invokeAndWait(() ->
		{
			Art.load();
			Theme.load(table);
			NowView view = new NowView(null, new SkillIconManager(), table, id -> 900, id -> false);
			Runnable render = () -> view.show(s, State.ACTIVE, Map.of(), data);
			view.onRedraw(render);
			render.run();
			assertTrue(press(view.component(), "Supplies used (est.)"));
			words(view.component(), all);
		});
		return all.toString();
	}

	private static void words(Component c, StringBuilder to)
	{
		if (c instanceof JLabel) to.append(((JLabel) c).getText()).append('\n').append(((JLabel) c).getToolTipText()).append('\n');
		if (c instanceof Container) for (Component child : ((Container) c).getComponents()) words(child, to);
	}

	private static boolean contains(Component c, String text)
	{
		if (c instanceof JLabel && ((JLabel) c).getText() != null && ((JLabel) c).getText().contains(text))
		{
			return true;
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				if (contains(child, text)) return true;
			}
		}
		return false;
	}
}
