package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.Presentation;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import javax.swing.*;
import net.runelite.client.game.SkillIconManager;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

public class CompanionTest
{
    private static DropTable drops;

    @BeforeClass public static void load() throws Exception
    {
        Gson gson = new Gson();
        drops = DropTable.load(gson);
        Theme.load(drops);
        Art.load();
    }

    private static Session fight(String name, long start, int kills)
    {
        Session s = new Session();
        s.setKind(Kind.BOSS);
        s.setEncounter(name);
        s.setLabel(name);
        s.setKey("boss:" + name);
        s.setKills(kills);
        s.setStart(start);
        s.setEnd(start + 600_000);
        return s;
    }

    @Test public void compareOnlyMatchingCompletedSessionsAndIgnorePauses()
    {
        Character data = new Character();
        Session old = fight("Vorkath", 100, 4);
        Session current = fight("Vorkath", 3_000_000, 5);
        data.finish(old, 20);
        data.finish(fight("Zulrah", 900_000, 21), 20);
        Pace pace = Pace.of(current, Presentation.BOSS, data);
        assertEquals("30", pace.value);
        assertTrue(pace.note.contains("+25%"));
        current.setPausedMs(300_000);
        assertTrue(Pace.of(current, Presentation.BOSS, data).note.contains("+150%"));
        current.setPausedMs(300_001);
        assertFalse(Pace.of(current, Presentation.BOSS, data).note.contains("%"));
        old.setKills(0);
        current.setPausedMs(0);
        assertFalse(Pace.of(current, Presentation.BOSS, data).note.contains("%"));
        current.setEnd(current.getStart() + 2000);
        assertEquals("-", Pace.of(current, Presentation.BOSS, data).value);
    }

    @Test public void aClickOnAnItemOpensItsWikiPage() throws Exception
    {
        java.util.function.Consumer<String> browser = Wiki.browser;
        java.util.List<String> opened = new java.util.ArrayList<>();
        Wiki.browser = opened::add;
        try
        {
            SwingUtilities.invokeAndWait(() ->
            {
                JPanel loot = ItemGrid.of(null, id -> 5L, Map.of(4151, 1L), Map.of(4151, "Abyssal whip"), 10);
                JComponent drop = UniqueGrid.slot(null, 24420, "Inquisitor's plateskirt", 0, "<html></html>");
                for (Component c : new Component[]{loot.getComponent(0), loot.getComponent(1), drop})
                    for (int button : new int[]{java.awt.event.MouseEvent.BUTTON1, java.awt.event.MouseEvent.BUTTON3})
                        c.dispatchEvent(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_CLICKED, 0,
                            0, 3, 3, 1, false, button));
            });
            String page = "https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=";
            assertEquals(java.util.List.of(page + "4151&name=Abyssal+whip", page + "24420&name=Inquisitor%27s+plateskirt"), opened);
        }
        finally
        {
            Wiki.browser = browser;
        }
    }

    @Test public void trackerStateWinsOverRecentTimestamps()
    {
        Session s = fight("Zulrah", System.currentTimeMillis() - 600_000, 3);
        Character data = new Character();
        assertEquals("Paused", TrashPandaPanel.status(data, s, State.PAUSED));
        assertEquals("Banking", TrashPandaPanel.status(data, s, State.BANKING));
        assertEquals("AFK", TrashPandaPanel.status(data, s, State.AFK));
        assertEquals("Live", TrashPandaPanel.status(data, s, State.ACTIVE));
        assertEquals("Logged out", TrashPandaPanel.status(null, s, State.ACTIVE));
        assertEquals("Resting", TrashPandaPanel.status(data, null, State.ACTIVE));
    }

    private static <T extends JComponent> T find(Container parent, Class<T> type, String hint)
    {
        for (Component child : parent.getComponents())
        {
            if (type.isInstance(child))
            {
                T c = type.cast(child);
                if (hint == null || c.getToolTipText() != null && c.getToolTipText().contains(hint)) return c;
            }
            if (child instanceof Container)
            {
                T c = find((Container) child, type, hint);
                if (c != null) return c;
            }
        }
        return null;
    }

    @Test public void keyboardSearchKeepsFocusTargetAndMatchesGearAliases() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            BossesView view = new BossesView(null, drops, (a,b,c) -> fail());
            Character data = new Character();
            view.show(data);
            for (String[] pair : new String[][]{{"bandos","General Graardor"}, {"GGs","Grotesque Guardians"},
                {"kbd","King Black Dragon"}, {"thermy","Thermonuclear smoke devil"}, {"k ril","K'ril Tsutsaroth"}})
            {
                JTextField input = find(view.component(), JTextField.class, null);
                Container parent = input.getParent();
                input.setText(pair[0]);
                assertSame(parent, input.getParent());
                view.show(data);
                assertSame(input, find(view.component(), JTextField.class, null));
                input.postActionEvent();
                assertEquals(pair[1], view.selected());
                view.select(null);
            }
            JTextField input = find(view.component(), JTextField.class, null);
            input.setText("zzzqq");
            input.postActionEvent();
            assertNull(view.selected());
            input.setText("dks");
            input.getActionMap().get("DOWN").actionPerformed(null);
            input.postActionEvent();
            assertEquals("Dagannoth Rex", view.selected());
            view.select(null);
            input.getActionMap().get("ESCAPE").actionPerformed(null);
            assertEquals("", input.getText());
        });
    }

    private static void layout(Container c)
    {
        c.doLayout();
        for (Component child : c.getComponents()) if (child instanceof Container) layout((Container) child);
    }

    private static TrashPandaPanel panel(int height)
    {
        TrashPandaPanel p = new TrashPandaPanel(null, new SkillIconManager(), drops, id -> -1, id -> false, (a,b,c) -> fail());
        Kit.KIT.motion.staged = true;
        p.setSize(242, height);
        return p;
    }

    private static void draw(TrashPandaPanel p)
    {
        layout(p);
        layout(p);
        BufferedImage image = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        p.printAll(g);
        g.dispose();
    }

    private static Character scout()
    {
        Character data = new Character();
        data.setName("Sample Scout");
        return data;
    }

    @Test public void everyBossHasItsOwnPictureAndAClickGoesToItsLogAndBack() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            TrashPandaPanel p = panel(1365);
            Character data = scout();
            for (DropTable.Encounter e : drops.getEncounters())
            {
                p.show(data, fight(e.getEncounter(), 1_000, 6), State.ACTIVE, Map.of());
                draw(p);
                assertEquals(e.getEncounter(), p.lair.scene().getTitle());
                assertEquals("boss log", p.lair.scene().getObject());
                assertNotSame(e.getEncounter(), Place.CAMP, Kit.KIT.look());
                assertFalse(e.getEncounter(), Kit.KIT.look().portrait.isEmpty());
                assertNotNull(find(p, Widgets.Rate.class, null));
            }
            p.show(data, fight("Vorkath", 2_000, 6), State.PAUSED, Map.of());
            assertEquals("Paused", p.lair.scene().getState());
            assertEquals("10m 00s", p.lair.scene().getSecond());
            p.lair.view.doClick(0);
            assertTrue(p.tools.tap(Toolbar.Tool.BOSSES).isSelected());
            assertEquals("all bosses", p.lair.scene().getObject());
            assertEquals("Level 732", p.lair.scene().getState());
            p.lair.view.doClick(0);
            assertNotNull(find(p, JTextField.class, null));
            p.tools.tap(Toolbar.Tool.NOW).doClick(0);
            assertEquals("Paused", p.lair.scene().getState());
            p.tools.tap(Toolbar.Tool.HISTORY).doClick(0);
            p.show(null, null, State.PAUSED, Map.of());
            draw(p);
            assertNull(find(p, Widgets.Rate.class, null));
            assertFalse(p.tools.isVisible());
            assertFalse(p.lair.view.isEnabled());
            assertEquals("", p.lair.scene().getPlace());
            p.dispose();
        });
    }

    @Test public void nothingMovesWhenThePlayerMovesAround() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            for (int height : new int[]{560, 700, 900, 1040, 1365})
            {
                TrashPandaPanel p = panel(height);
                p.show(null, null, State.PAUSED, Map.of());
                draw(p);
                int scene = p.lair.getHeight(), talk = p.chat.getY();
                Character data = scout();
                p.show(data, null, State.PAUSED, Map.of());
                for (Toolbar.Tool tool : Toolbar.Tool.values())
                {
                    p.tools.tap(tool).doClick(0);
                    draw(p);
                    assertEquals(scene, p.lair.getHeight());
                    assertEquals(talk, p.chat.getY());
                }
                p.show(data, fight("Zulrah", 1_000, 6), State.ACTIVE, Map.of());
                draw(p);
                assertEquals(scene, p.lair.getHeight());
                p.dispose();
            }
        });
    }

    @Test public void skillingShowsItsPlaceAndNamesTheNextLevel() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            TrashPandaPanel p = panel(1365);
            Session s = new Session();
            s.setKind(Kind.SKILLING);
            s.setLabel("Mining");
            s.setSubject("Mining");
            s.setStart(1_000);
            s.setEnd(3_601_000);
            s.getXp().put("Mining", 50_000L);
            p.show(scout(), s, State.ACTIVE, Map.of("Mining", 83L + 0));
            draw(p);
            assertSame(Place.of("Mining"), Kit.KIT.look());
            assertEquals("Sample Scout", p.lair.scene().getPlace());
            assertEquals("", p.lair.scene().getVerb());
            assertTrue(p.chat.text(), p.chat.text().startsWith("Level 3 Mining in about"));
            p.dispose();
        });
    }

    @Test public void theChatboxKeepsItsPlaceWhileNumbersChange() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Chat chat = new Chat(Kit.KIT, () -> { });
            chat.show("This trip", java.util.List.of("one", "in 5m"));
            chat.doClick(0);
            chat.show("This trip", java.util.List.of("one", "in 4m"));
            assertEquals("in 4m", chat.text());
            chat.show("This trip", java.util.List.of("drop", "one", "in 4m"));
            assertEquals("drop", chat.text());
        });
    }

    @Test public void theChatboxClosesAndStaysClosed() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            boolean[] told = {false};
            TrashPandaPanel p = new TrashPandaPanel(null, new SkillIconManager(), drops, id -> -1, id -> false, new TrashPandaPanel.Actions()
            {
                @Override public void mark(String encounter, int itemId, boolean add) { fail(); }
                @Override public void closeChat() { told[0] = true; }
            });
            p.setSize(p.getPreferredSize().width, 1365);
            p.show(scout(), null, State.PAUSED, Map.of());
            draw(p);
            int lair = p.lair.getHeight(), chat = p.chat.getHeight();
            assertTrue(p.chat.isVisible() && chat > 0);
            p.chat.cross.doClick(0);
            draw(p);
            assertTrue("the plugin remembers it", told[0]);
            assertFalse(p.chat.isVisible());
            assertEquals("the picture does not move", lair, p.lair.getHeight());
            p.show(scout(), null, State.PAUSED, Map.of());
            draw(p);
            assertFalse(p.chat.isVisible());
            p.chat(true);
            draw(p);
            assertTrue(p.chat.isVisible());
            assertEquals(chat, p.chat.getHeight());
            p.dispose();
        });
    }

    private static String said(TrashPandaPanel p)
    {
        return p.chat.getAccessibleContext().getAccessibleName();
    }

    @Test public void aPlayerWithTripsIsNotToldHowToStart() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character data = scout();
            TrashPandaPanel p = new TrashPandaPanel(null, new SkillIconManager(), drops, id -> -1, id -> false, (a, b, c) -> { });
            p.setSize(p.getPreferredSize().width, 1365);
            p.show(new Character(), null, State.PAUSED, Map.of());
            draw(p);
            assertTrue(said(p), said(p).contains("Get started"));
            Session trip = fight("Vorkath", 1_000_000, 12);
            trip.setValue(1_200_000);
            data.finish(trip, 20);
            Session looked = fight("Zulrah", 5_000_000, 0);
            looked.getUsed().put(385, 2L);
            data.finish(looked, 20);
            p.show(data, null, State.PAUSED, Map.of());
            draw(p);
            assertTrue(said(p), said(p).contains("Last trip"));
            assertTrue("what came of it, and not the one without a kill: " + said(p), said(p).contains("Vorkath, 12 kills and 1.2M gp in 10m 00s."));
            p.dispose();
        });
    }

    @Test public void tallWindowsShowMoreOfTheLastTrips() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character data = scout();
            for (int i = 0; i < 40; i++) data.finish(fight("Vorkath", 1_000_000 + i * 900_000L, 3 + i), 60);
            NowView view = new NowView(null, new SkillIconManager(), drops, id -> -1, id -> false);
            int[] shown = new int[3];
            for (int i = 0; i < 3; i++)
            {
                view.fit(new int[]{180, 560, 900}[i]);
                view.show(null, State.PAUSED, Map.of(), data);
                shown[i] = count(view.component(), "Vorkath");
            }
            assertArrayEquals(new int[]{6, 14, 24}, shown);
            assertFalse("the same room asks for nothing", view.fit(900));
        });
    }

    @Test public void nobodyIsToldThatALevelTakesMonths() throws Exception
    {
        Session s = fight("Vorkath", 1_000_000, 12);
        s.getXp().put("Magic", 320L);
        s.getXp().put("Ranged", 81_000L);
        SwingUtilities.invokeAndWait(() ->
        {
            NowView view = new NowView(null, new SkillIconManager(), drops, id -> -1, id -> false);
            view.show(s, State.ACTIVE, Map.of("Magic", 9_000_000L, "Ranged", 11_200_000L), scout());
            String all = bars(view.component());
            assertTrue(all, all.contains("Level 96 · 25%\n"));
            assertTrue(all, all.matches("(?s).*Level 98 · [0-9]+% · [0-9].*"));
        });
    }

    private static String bars(Container c)
    {
        StringBuilder all = new StringBuilder();
        for (Component x : c.getComponents())
        {
            if (x instanceof Ui.Bar) all.append(((Ui.Bar) x).text).append('\n');
            if (x instanceof Container) all.append(bars((Container) x));
        }
        return all.toString();
    }

    @Test public void everyPlaceHasItsPictures()
    {
        for (DropTable.Encounter e : drops.getEncounters())
            assertNotNull(e.getEncounter(), Place.class.getResource("/com/feralenterprises/trashpanda/portraits/" + Place.of(e.getEncounter()).portrait + ".png"));
        for (net.runelite.api.Skill s : net.runelite.api.Skill.values())
        {
            Place place = Place.of(s.getName());
            assertNotSame(s.getName(), Place.CAMP, place);
            assertNotNull(s.getName(), Place.class.getResource("/com/feralenterprises/trashpanda/scenes/" + place.scene));
        }
    }

    /** What a player sees without scrolling, as long as all of it is in sight. */
    private static boolean inSight(TrashPandaPanel p, Component part)
    {
        Component page = part;
        while (!(page instanceof Scroller)) page = page.getParent();
        int top = SwingUtilities.convertPoint(part, 0, 0, page).y;
        return top >= 0 && top + part.getHeight() <= page.getHeight();
    }

    @Test public void suppliesAreInSightAboveALongLootList() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            for (int height : new int[]{560, 700, 1365})
            {
                TrashPandaPanel p = panel(height);
                Session s = fight("Vorkath", 1_000, 6);
                for (int i = 0; i < 15; i++) s.getItems().put(1000 + i, 5L);
                s.getXp().put("Ranged", 20_000L);
                s.getXp().put("Hitpoints", 7_000L);
                s.getUsed().put(385, 9L);
                s.getPotionDoses().put("Prayer potion", 5L);
                s.setCost(12_345);
                p.show(scout(), s, State.ACTIVE, Map.of("Ranged", 5_000_000L, "Hitpoints", 5_000_000L));
                draw(p);
                JLabel row = label(p, "Supplies used (est.)");
                assertNotNull(row);
                assertTrue("at " + height, inSight(p, row));
                assertNotNull(label(p, Ui.gp(12_345)));
                assertNull("closed to begin with", label(p, "Potion doses"));
                assertTrue(SessionOutputChecks.press(p, "Supplies used (est.)"));
                draw(p);
                assertNotNull(label(p, "Potion doses"));
                assertNotNull(label(p, "Food and other items"));
                assertTrue(SessionOutputChecks.press(p, "▸ More"));
                draw(p);
                assertEquals("only one list of supplies", 1, count(p, "Supplies used (est.)"));
                assertNotNull(label(p, "Trip kills"));
                p.dispose();
            }
        });
    }

    @Test public void whatIsNotKnownIsNotShownAsNothing() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            TrashPandaPanel p = panel(1365);
            Character data = scout();
            Session s = fight("Vorkath", 1_000, 6);
            p.show(data, s, State.ACTIVE, Map.of());
            assertNotNull(label(p, "None seen"));
            assertNotNull(label(p, "cost unknown"));
            assertEquals("Lifetime KC unknown", NowView.lifetime(null));
            s = s.copy();
            s.getUsed().put(385, 2L);
            data.boss("Vorkath").setTrackedKills(6);
            p.show(data, s, State.ACTIVE, Map.of());
            assertNotNull(label(p, "Not priced"));
            assertNotNull(label(p, "not priced"));
            assertNull(label(p, "0 gp"));
            assertEquals("6 tracked kills", NowView.lifetime(data.boss("Vorkath")));
            data.boss("Vorkath").setGameKc(414);
            assertEquals("Lifetime KC 414", NowView.lifetime(data.boss("Vorkath")));
            p.dispose();
        });
    }

    @Test public void theLatestTripsComeFirstAndTheOverviewWaits() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            TrashPandaPanel p = panel(700);
            Character data = scout();
            String[] bosses = {"Vorkath", "Zulrah", "Cerberus", "Kraken", "Scurrius"};
            long now = System.currentTimeMillis();
            for (int i = 10; i > 0; i--)
            {
                Session s = fight(bosses[i % 5], now - i * 7_200_000L, 5 + i);
                s.setValue(100_000L * i);
                data.finish(s, 100);
            }
            data.boss("Zulrah").setGameKc(321);
            p.show(data, null, State.PAUSED, Map.of());
            p.tools.tap(Toolbar.Tool.HISTORY).doClick(0);
            draw(p);
            assertTrue(inSight(p, find(p, Controls.Segments.class, null)));
            Ui.Entry first = find(p, Ui.Entry.class, null);
            assertTrue("a whole trip", inSight(p, first));
            assertNotNull("the latest one", label(first, "Zulrah"));
            assertNull(label(p, "Last 12 weeks"));
            // Opened, the trip has its own kills next to the lifetime count.
            assertTrue(SessionOutputChecks.press(first, "Zulrah"));
            draw(p);
            assertNotNull(label(p, "Kills this trip"));
            assertNotNull(label(p, "321"));
            assertTrue(SessionOutputChecks.press(p, "▸ Overview"));
            draw(p);
            for (String part : new String[]{"Last 12 weeks", "Totals", "Most played"}) assertNotNull(part, label(p, part));
            p.show(null, null, State.PAUSED, Map.of());
            assertNull("nothing stays after logging out", label(p, "Kills this trip"));
            p.dispose();
        });
    }

    @Test public void thePictureSaysWhereAClickGoes() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            TrashPandaPanel p = panel(700);
            p.show(scout(), null, State.PAUSED, Map.of());
            assertEquals("nowhere while resting", "", p.lair.act());
            p.show(scout(), fight("Cerberus", 1_000, 6), State.ACTIVE, Map.of());
            assertEquals("Boss log", p.lair.act());
            p.lair.view.doClick(0);
            assertEquals("All bosses", p.lair.act());
            p.dispose();
        });
    }

    private static JLabel label(Container in, String text)
    {
        for (Component c : in.getComponents())
        {
            if (!c.isVisible()) continue;
            if (c instanceof JLabel && text.equals(((JLabel) c).getText())) return (JLabel) c;
            JLabel found = c instanceof Container ? label((Container) c, text) : null;
            if (found != null) return found;
        }
        return null;
    }

    private static int count(Container in, String text)
    {
        int n = 0;
        for (Component c : in.getComponents())
        {
            if (c instanceof JLabel && text.equals(((JLabel) c).getText())) n++;
            if (c instanceof Container) n += count((Container) c, text);
        }
        return n;
    }
}
