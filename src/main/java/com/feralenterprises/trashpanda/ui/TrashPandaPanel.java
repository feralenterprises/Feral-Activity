package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import com.feralenterprises.trashpanda.ui.Toolbar.Tool;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.IntToLongFunction;
import javax.swing.Timer;
import net.runelite.api.Experience;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;

/**
 * The game's own screen folded into one column, laid out like Feral Gear's: where the player is, one row of buttons,
 * the side panel, and the chatbox. Swing thread only.
 */
public class TrashPandaPanel extends PluginPanel
{
    public interface Actions
    {
        void mark(String encounter, int itemId, boolean add);
        default void syncLog() { }
        default void importLoot() { }
        default void closeChat() { }
    }

    /** The same measures as in Feral Gear, so nothing moves when the player goes from one to the other. */
    private static final int NEED = 748, NAMES = 178;
    private static final String NAME = "Feral Activity";

    private final Kit ui = Kit.KIT;
    private final NowView now;
    private final BossesView bosses;
    private final HistoryView history;
    private final DropTable table;
    private final ItemManager items;
    private final SkillIconManager skillIcons;
    final Lair lair;
    final Toolbar tools;
    final Chat chat;
    /** The player closed the chatbox. */
    private boolean hushed;
    /** Every page keeps its own place. */
    private final Map<Tool, Scroller> pages = new EnumMap<>(Tool.class);
    private final Timer shine = new Timer(100, e -> shine());
    private Tool tab = Tool.NOW;
    private Character data;
    private Session live;
    private ActivityTracker.State state = ActivityTracker.State.PAUSED;
    private Map<String, Long> totalXp = Collections.emptyMap();
    /** What the picture last knew of this trip, to tell what is new. */
    private long trip = -1;
    private int drops;
    private final Map<String, Long> counted = new java.util.HashMap<>();
    private int pictured = -1;
    private BufferedImage picture;

    public TrashPandaPanel(ItemManager items, SkillIconManager skillIcons, DropTable table,
        IntToLongFunction prices, IntPredicate knownPotion, Actions actions)
    {
        super(false);
        this.table = table;
        this.items = items;
        this.skillIcons = skillIcons;
        now = new NowView(items, skillIcons, table, prices, knownPotion);
        bosses = new BossesView(items, table, prices, actions);
        history = new HistoryView(items, skillIcons, prices);
        setLayout(null);
        setBackground(Color.BLACK);
        lair = new Lair(ui, this::shortcut);
        tools = new Toolbar(ui, this::use);
        chat = new Chat(ui, () ->
        {
            chat(false);
            actions.closeChat();
        });
        pages.put(Tool.NOW, new Scroller(ui, framed(now.component())));
        pages.put(Tool.BOSSES, new Scroller(ui, framed(bosses.component())));
        pages.put(Tool.HISTORY, new Scroller(ui, framed(history.component())));
        bosses.scroll(pages.get(Tool.BOSSES));
        bosses.onArea(() -> { if (tab == Tool.BOSSES) scene(); });
        now.onRedraw(this::refresh);
        add(lair);
        add(tools);
        add(chat);
        pages.values().forEach(this::add);
        // The wheel works over the whole panel, not only over the part that moves.
        addMouseWheelListener(e -> pages.get(tab).wheel(e));
        addHierarchyListener(e ->
        {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (isShowing())
            {
                ui.motion.wake();
                refresh();
            }
            else shine.stop();
        });
        select(Tool.NOW);
    }

    private static Stack framed(Component page)
    {
        Stack s = Stack.column(0);
        s.setBorder(new javax.swing.border.EmptyBorder(7, 1, 8, 1));
        s.add((javax.swing.JComponent) page);
        return s;
    }

    @Override public Dimension getPreferredSize()
    {
        return new Dimension(PANEL_WIDTH + SCROLLBAR_WIDTH, 300);
    }

    @Override public Dimension getMinimumSize()
    {
        return new Dimension(PANEL_WIDTH + SCROLLBAR_WIDTH, 200);
    }

    // ---- what the plugin hands over ---------------------------------------------------------------------------------

    /** The game's click, and the way to ask it for the shape of a boss. */
    void connect(Runnable click, Consumer<Place> sculptor)
    {
        ui.click = click;
        ui.sculptor = sculptor;
        scene();
    }

    /** The game's own pieces have arrived. */
    void art(Map<Integer, BufferedImage> found)
    {
        ui.art.put(found);
        repaint();
    }

    /** The shape of a boss, or null when the game has none. */
    void shape(Place place, Figure figure)
    {
        ui.figure(place, figure);
        if (place == ui.look()) lair.arrive();
    }

    /** Moving scenery, bosses and XP drops, or a panel that keeps still. */
    public void effects(boolean on)
    {
        ui.motion.still(!on);
    }

    void dispose()
    {
        shine.stop();
        ui.forget();
        Place.forget();
    }

    /** A complete record change, including logout. */
    public void show(Character data, Session live, ActivityTracker.State state, Map<String, Long> totalXp)
    {
        if (this.data == null && data != null) ui.again();
        this.data = data;
        this.live = data == null ? null : live;
        this.state = state;
        this.totalXp = totalXp;
        if (data == null)
        {
            bosses.clear();
            history.show(null);
            if (tab != Tool.NOW) select(Tool.NOW);
        }
        refresh();
    }

    /** The frequent live snapshot must leave search, scroll and history controls intact. */
    public void live(Session live, ActivityTracker.State state, Map<String, Long> totalXp)
    {
        this.live = data == null ? null : live;
        this.state = state;
        this.totalXp = totalXp;
        scene();
        if (tab == Tool.NOW && isShowing()) now.show(this.live, state, totalXp, data);
        settle();
    }

    // ---- moving around ----------------------------------------------------------------------------------------------

    private void use(Tool pick)
    {
        // Pressing the open one goes back to its beginning.
        if (pick == tab)
        {
            if (pick == Tool.BOSSES && bosses.selected() != null) bosses.select(null);
            else pages.get(pick).glide(0);
            return;
        }
        select(pick);
    }

    private void select(Tool next)
    {
        if (next != tab) Ui.giveBack(pages.get(tab));
        tab = next;
        tools.open(next);
        pages.forEach((tool, page) -> page.setVisible(tool == next));
        refresh();
    }

    private void refresh()
    {
        switch (tab)
        {
            case NOW: now.show(live, state, totalXp, data); break;
            case BOSSES: bosses.show(data); break;
            default: history.show(data); break;
        }
        scene();
        tools.setVisible(data != null);
        settle();
        if (isShowing() && tab == Tool.NOW && live != null) shine.start();
        else shine.stop();
    }

    private void settle()
    {
        pages.get(tab).revalidate();
        revalidate();
        repaint();
    }

    private void shine()
    {
        if (!ui.motion.resting() && !ui.motion.still()) now.animate();
    }

    private String liveBoss()
    {
        return live == null || live.getKind() != Kind.BOSS ? null
            : table.find(live.getEncounter()).map(DropTable.Encounter::getEncounter).orElse(null);
    }

    /** A click on the picture: from a boss to its log, and from a log to all of them. */
    private void shortcut()
    {
        if (data == null) return;
        if (tab == Tool.BOSSES && bosses.selected() != null) bosses.select(null);
        else if (liveBoss() != null)
        {
            String boss = liveBoss();
            if (tab != Tool.BOSSES)
            {
                bosses.prepare(boss);
                select(Tool.BOSSES);
                pages.get(Tool.BOSSES).jump(0);
            }
            else bosses.select(boss);
        }
    }

    // ---- the picture and the chatbox --------------------------------------------------------------------------------

    private void scene()
    {
        String log = looking();
        Place next = log != null ? Place.of(log) : data == null ? ui.look() : Place.of(live);
        String name = data == null || data.getName() == null ? "" : data.getName();
        Lair.Scene scene;
        if (data == null) scene = new Lair.Scene(NAME, "", Kit.WHITE, "", "", "", "");
        else if (log != null)
            scene = new Lair.Scene(log, next.level > 0 ? "Level " + next.level : "", Lair.threat(combat(), next.level),
                next.health > 0 ? Ui.exact(next.health) + " HP" : "", next.place, "See", "all bosses");
        else if (live == null) scene = new Lair.Scene(NAME, "Resting", Kit.SOFT, "", name, "", "");
        else
        {
            boolean boss = liveBoss() != null;
            Color tone = state == ActivityTracker.State.ACTIVE ? Kit.GREEN : state == ActivityTracker.State.PAUSED ? Kit.SOFT : Kit.AMBER;
            scene = new Lair.Scene(live.getLabel() == null || live.getLabel().isBlank() ? "Activity" : live.getLabel().strip(),
                status(data, live, state), tone, Ui.time(live.elapsed()), next.place.isEmpty() ? name : next.place,
                boss ? "Open" : "", boss ? "boss log" : "");
        }
        if (next != ui.look())
        {
            lair.enter();
            ui.wear(next, this::repaint);
        }
        // Asked for now, so it is there when the player looks.
        ui.figure(next);
        lair.show(scene, data == null || log != null ? null : subject());
        news();
        chat.show(topic(), talk());
    }

    /** What is made or gathered most, or the skill it is done with. */
    private BufferedImage subject()
    {
        if (live == null || live.getKind() == Kind.BOSS) return null;
        int item = NowView.topItem(live).orElse(-1);
        if (item > 0 && items != null)
        {
            if (item != pictured)
            {
                pictured = item;
                net.runelite.client.util.AsyncBufferedImage image = items.getImage(item);
                picture = image;
                if (image != null) image.onLoaded(lair::repaint);
            }
            if (picture != null) return picture;
        }
        String skill = live.primarySkill();
        return NowView.skill(skill == null ? "Attack" : skill).map(k -> skillIcons.getSkillImage(k, false)).orElse(null);
    }

    /** XP floats up and a drop gets its fireworks, but only for what came in since the last look at the same trip. */
    private void news()
    {
        if (live == null)
        {
            trip = -1;
            return;
        }
        boolean same = live.getStart() == trip;
        if (!same) counted.clear();
        for (Map.Entry<String, Long> e : live.getXp().entrySet())
        {
            Long before = counted.put(e.getKey(), e.getValue());
            long more = e.getValue() - (before == null ? 0 : before);
            if (same && more > 0 && isShowing())
                lair.gain(NowView.skill(e.getKey()).map(k -> skillIcons.getSkillImage(k, true)).orElse(null), Ui.exact(more));
        }
        int count = live.getDrops().size();
        if (same && count > drops)
        {
            lair.cheer();
            lair.say(live.getDrops().get(count - 1).getName());
        }
        trip = live.getStart();
        drops = count;
    }

    /** The boss whose page is open, or null. */
    private String looking()
    {
        return tab == Tool.BOSSES && data != null ? bosses.selected() : null;
    }

    private String topic()
    {
        if (data == null) return "Get started";
        if (looking() != null) return looking();
        return live != null ? "This trip" : last() != null ? "Last trip" : "Get started";
    }

    /** The newest trip that was more than a moment, or null. */
    private Session last()
    {
        List<Session> all = data.getSessions();
        for (int i = all.size() - 1; i >= 0; i--)
            if (NowView.worthNaming(all.get(i))) return all.get(i);
        return null;
    }

    /** One thing at a time, most welcome first. */
    private List<String> talk()
    {
        List<String> lines = new ArrayList<>();
        if (data == null)
        {
            lines.add("Log in and play. Kills, loot and XP are counted for you.");
            lines.add("Every boss has a page with your kill count and the odds of each drop.");
            lines.add("Nothing here clicks or sends anything for you.");
            return lines;
        }
        if (looking() != null)
        {
            lines.add("Point at a drop to see its rate and your chance of having it by now.");
            lines.add("The number on a drop is how many you have. Without one it is still to come.");
            return lines;
        }
        if (live == null)
        {
            Session last = last();
            if (last != null) lines.add(last.getLabel() + ", " + (last.getKind() == Kind.SKILLING ? Ui.num(last.totalXp()) + " xp" :
                Ui.exact(last.getKills()) + (last.getKills() == 1 ? " kill" : " kills")) + (last.getValue() > 0 ? " and " + Ui.gp(last.getValue()) : "") + " in " + Ui.time(last.duration()) + ".");
            lines.add("Kill something or train a skill, and a new trip starts by itself.");
            if (data.getBulkLogRead() <= 0) lines.add("To count older drops, open your collection log in game and press Sync log under Bosses.");
            return lines;
        }
        List<Drop> got = live.getDrops();
        for (int i = got.size() - 1; i >= Math.max(0, got.size() - 3); i--)
            lines.add(got.get(i).getName() + (got.get(i).getKc() > 0 ? " at KC " + Ui.exact(got.get(i).getKc()) + "." : "."));
        String level = level();
        if (level != null) lines.add(level);
        if (liveBoss() != null) lines.add("Click the picture for the odds of every drop here.");
        if (lines.isEmpty()) lines.add("Rates settle after a few minutes.");
        return lines;
    }

    /** The next level that will be reached at this pace. */
    private String level()
    {
        String first = null;
        long soonest = Long.MAX_VALUE;
        int reached = 0;
        for (Map.Entry<String, Long> e : live.getXp().entrySet())
        {
            Long total = totalXp.get(e.getKey()), pace = Ui.perHour(e.getValue(), live.elapsed());
            if (total == null || pace == null || pace <= 0) continue;
            int level = Experience.getLevelForXp((int) Math.min(total, Experience.MAX_SKILL_XP));
            if (level >= Experience.MAX_REAL_LEVEL) continue;
            long left = (Experience.getXpForLevel(level + 1) - total) * 3_600_000L / pace;
            if (left >= soonest) continue;
            soonest = left;
            first = e.getKey();
            reached = level + 1;
        }
        return first == null || soonest > NowView.FAR_MS ? null : "Level " + reached + " " + first + " in about " + Ui.time(soonest) + " at this pace.";
    }

    private int combat()
    {
        int[] l = new int[7];
        String[] names = {"Attack", "Strength", "Defence", "Hitpoints", "Magic", "Ranged", "Prayer"};
        for (int i = 0; i < 7; i++)
            l[i] = Experience.getLevelForXp((int) Math.min(totalXp.getOrDefault(names[i], 0L), Experience.MAX_SKILL_XP));
        return Experience.getCombatLevel(l[0], l[1], l[2], l[3], l[4], l[5], l[6]);
    }

    static String status(Character data, Session live, ActivityTracker.State state)
    {
        if (data == null) return "Logged out";
        if (live == null) return "Resting";
        switch (state)
        {
            case ACTIVE: return "Live";
            case BANKING: return "Banking";
            case AFK: return NowView.stateWords(state, System.currentTimeMillis() - live.getEnd());
            default: return "Paused";
        }
    }

    /** Shows the chatbox, or keeps it closed. */
    public void chat(boolean on)
    {
        if (hushed != on) return;
        hushed = !on;
        revalidate();
        repaint();
    }

    // ---- layout -----------------------------------------------------------------------------------------------------

    @Override public void doLayout()
    {
        int w = getWidth(), h = getHeight(), scene = Lair.BEST, talk = 0;
        Scroller page = pages.get(tab);
        // Only the window decides the size of the picture, so nothing the player does moves it.
        int spare = h - Toolbar.HEIGHT - NEED - scene;
        if (spare < 0) scene = Math.max(Lair.LEAST, scene + spare);
        else
        {
            if (spare >= Chat.LEAST) spare -= talk = Chat.LEAST;
            if (spare >= NAMES) spare -= NAMES;
            int more = Math.min(spare, Lair.MOST - scene);
            scene += more;
            if (talk > 0) talk += Math.min(spare - more, Chat.MOST - Chat.LEAST);
        }
        // Closed, it leaves its room to the page. The picture stays as it was.
        if (hushed) talk = 0;
        lair.setBounds(0, 0, w, scene);
        tools.setBounds(0, scene, w, Toolbar.HEIGHT);
        int top = scene + (data == null ? 0 : Toolbar.HEIGHT);
        chat.setVisible(talk > 0);
        chat.setBounds(0, h - talk, w, talk);
        page.setBounds(0, top, w, Math.max(0, h - talk - top));
        page.invalidate();
        // A tall window has room for more of the last trips.
        if (now.fit(page.getHeight()) && data != null && live == null && tab == Tool.NOW) javax.swing.SwingUtilities.invokeLater(this::refresh);
    }

    @Override protected void paintComponent(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        Scroller page = pages.get(tab);
        g.translate(0, page.getY());
        ui.lit(g, look -> ui.art.hall(g, getWidth(), page.getHeight(), look));
        g.dispose();
    }
}
