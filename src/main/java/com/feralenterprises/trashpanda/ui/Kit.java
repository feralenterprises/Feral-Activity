package com.feralenterprises.trashpanda.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** What every part of the panel shares: the game's art and colours, the lair being shown, and motion. */
final class Kit
{
    /** Everything in the panel is drawn with this one. Event thread only. */
    static final Kit KIT = new Kit();

    /** The text colours of the game's own interfaces. */
    static final Color ORANGE = new Color(0xFF981F), NAME = new Color(0xFF9040), YELLOW = new Color(0xFFFF00), WHITE = Color.WHITE,
        SOFT = new Color(0xDCD2BC), FAINT = new Color(0xB3A88F), GREEN = new Color(0x22E022), RED = new Color(0xFF5040), AMBER = new Color(0xFFC83D);
    static final int GAP = 6;

    /** How long the lights take to change from one lair to the next. */
    static final int TURN = 380;

    final Motion motion = new Motion();
    final Stone art = new Stone();
    /** The game's click, when the plugin provides it. */
    Runnable click = () -> {};
    /** Asks the running game for the shape of a boss. Without it the painted portraits are used. */
    Consumer<Place> sculptor;
    private final Map<Place, Figure> figures = new LinkedHashMap<>(16, .75f, true)
    {
        @Override protected boolean removeEldestEntry(Map.Entry<Place, Figure> eldest) { return size() > 12; }
    };
    private final Set<Place> asked = new HashSet<>(), settled = new HashSet<>();
    private Place look = Place.CAMP, before = look;
    private double turn = 1;

    /** This boss in the round, or null. The first call asks the game for it. */
    Figure figure(Place look)
    {
        Figure figure = figures.get(look);
        if (figure == null && sculptor != null && look.npc > 0 && asked.add(look))
        {
            settled.remove(look);
            sculptor.accept(look);
        }
        return figure;
    }

    /** Whether the game may still answer with a shape. */
    boolean sculpting(Place look)
    {
        return asked.contains(look) && !settled.contains(look);
    }

    /** The game's answer. Null when it has no such shape. */
    void figure(Place look, Figure figure)
    {
        settled.add(look);
        if (figure == null) return;
        figures.put(look, figure);
        // Asked again if twelve others ever push it out.
        asked.remove(look);
    }

    /** The game may not have had its shapes ready before logging in, so what it did not give then is asked for again. */
    void again()
    {
        asked.removeAll(settled);
        settled.clear();
    }

    /** This shape is no use. The painted portrait stays, and the game is not asked again. */
    void drop(Place look)
    {
        figures.remove(look);
        asked.add(look);
        settled.add(look);
    }

    /** Let go of everything that came from the game. */
    void forget()
    {
        motion.dispose();
        click = () -> {};
        sculptor = null;
        figures.clear();
        asked.clear();
        settled.clear();
        art.forget();
    }

    Place look()
    {
        return look;
    }

    Place before()
    {
        return before;
    }

    /** 0 while the old boss is showing, 1 once the new one is there. */
    double turn()
    {
        return turn;
    }

    /** Move to another lair. */
    void wear(Place next, Runnable repaint)
    {
        if (next == look) return;
        before = look;
        look = next;
        motion.run("look", 0, 1, TURN, t ->
        {
            turn = t;
            repaint.run();
        });
    }

    /** Draw stone in the light of the lair. While the boss changes, the new light falls over the old. */
    void lit(Graphics2D g, Consumer<Place> draw)
    {
        if (turn >= 1)
        {
            draw.accept(look);
            return;
        }
        draw.accept(before);
        shade(g, turn, () -> draw.accept(look));
    }

    static void shade(Graphics2D g, double opacity, Runnable draw)
    {
        if (opacity <= 0) return;
        Composite kept = g.getComposite();
        float own = kept instanceof AlphaComposite ? ((AlphaComposite) kept).getAlpha() : 1;
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, opacity) * own));
        draw.run();
        g.setComposite(kept);
    }

    static Graphics2D brush(Graphics graphics)
    {
        Graphics2D g = (Graphics2D) graphics.create();
        double zoom = Math.abs(g.getTransform().getScaleX());
        // Pixels stay square at whole scales and are smoothed only in between.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, zoom == Math.rint(zoom) ?
            RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        return g;
    }

    /** A line cut into the stone: dark above, light below. */
    static void groove(Graphics2D g, int x, int y, int w)
    {
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(x, y, w, 1);
        g.setColor(new Color(255, 255, 255, 26));
        g.fillRect(x, y + 1, w, 1);
    }

    /** Dashes around whatever the Tab key is on. */
    static void ring(Graphics2D g, int x, int y, int w, int h)
    {
        g.setColor(YELLOW);
        g.setStroke(new java.awt.BasicStroke(1, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER, 1, new float[]{2, 2}, 0));
        g.drawRect(x, y, w - 1, h - 1);
    }

    /** A picture in the middle of a box. */
    static void centre(Graphics2D g, BufferedImage art, int x, int y, int w, int h)
    {
        if (art != null) g.drawImage(art, x + (w - art.getWidth()) / 2, y + (h - art.getHeight()) / 2, null);
    }
}
