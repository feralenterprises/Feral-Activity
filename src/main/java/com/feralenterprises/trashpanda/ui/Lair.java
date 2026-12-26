package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Where the player is, in a window like the game's own: a boss in its lair, or what is being made or gathered. */
final class Lair extends Part
{
    static final int LEAST = 104, BEST = 178, MOST = 292, EDGE = 6, BAND = 22, TOP = EDGE + BAND + EDGE;
    private static final BufferedImage SHADOW = shadow();
    private final Kit ui;
    final Tap view;
    private Scene scene = new Scene("", "", Kit.WHITE, "", "", "", "");
    /** What is being made or gathered, or the skill itself. */
    private BufferedImage subject;
    private final List<Gain> gains = new ArrayList<>();
    private double latest = -10;

    /** The words in the picture, and what a click on it does. Without a verb it does nothing. */
    @lombok.Value
    static class Scene
    {
        String title, state;
        Color tone;
        String second, place, verb, object;
    }

    /** One XP drop on its way up. */
    private static final class Gain
    {
        final BufferedImage icon;
        final String text;
        final double begun;

        Gain(BufferedImage icon, String text, double begun)
        {
            this.icon = icon;
            this.text = text;
            this.begun = begun;
        }
    }

    /** Which way a boss faces at rest, a little past the words. */
    private static final double FACING = .52;
    /** How much an item is enlarged, and the seconds an XP drop takes to float away. */
    private static final int SIZE = 3;
    private static final double RISE = 2.6;
    private final Figure.Easel easel = new Figure.Easel();
    private double spin, came = -10, arrived = -10;
    private int pressed, dragged = -1;
    private double party = -10;
    private int crossX, crossY;
    private double cross = 4;
    private String notice = "";
    private double noticed;

    Lair(Kit ui, Runnable open)
    {
        this.ui = ui;
        view = new Tap(ui, "", open)
        {
            @Override void draw(Graphics2D g, int w, int h)
            {
                if (ringed()) Kit.ring(g, EDGE + 2, TOP + 2, w - 2 * EDGE - 4, h - TOP - EDGE - 4);
            }
        };
        view.getModel().addChangeListener(e -> repaint());
        view.addMouseListener(new MouseAdapter()
        {
            @Override public void mousePressed(MouseEvent e)
            {
                pressed = e.getX();
                dragged = -1;
            }

            @Override public void mouseReleased(MouseEvent e)
            {
                if (!view.isEnabled() || dragged >= 0 || !view.contains(e.getPoint())) return;
                crossX = e.getX();
                crossY = e.getY();
                // The four pictures of the game's own red click.
                ui.motion.beat("cross", 0, 4, 400, t -> { cross = t; repaint(); });
            }
        });
        view.addMouseMotionListener(new java.awt.event.MouseMotionAdapter()
        {
            @Override public void mouseDragged(MouseEvent e)
            {
                if (dragged < 0 && Math.abs(e.getX() - pressed) < 4) return;
                if (dragged < 0) dragged = pressed;
                // Turning the boss is not a click.
                view.getModel().setArmed(false);
                view.getModel().setPressed(false);
                spin += (dragged - e.getX()) * .014;
                dragged = e.getX();
                repaint();
            }
        });
        add(view);
    }

    /** How wide a boss may be. It stands to the right, clear of the words. */
    static int figure(int scene)
    {
        return Math.min(204, scene - 22);
    }

    /** The game's own shape came after the lights went on, so it fades in. */
    void arrive()
    {
        arrived = ui.motion.seconds();
        repaint();
    }

    /** Another lair is about to be shown. */
    void enter()
    {
        came = ui.motion.seconds();
    }

    void show(Scene next, BufferedImage picture)
    {
        if (picture != subject) repaint();
        subject = picture;
        if (next.equals(scene)) return;
        if (!next.title.equals(scene.title))
        {
            // What was said and won there stays there.
            spin = 0;
            party = -10;
            gains.clear();
            ui.motion.stop("notice");
            noticed = 1;
        }
        scene = next;
        view.setEnabled(!next.verb.isEmpty());
        view.getAccessibleContext().setAccessibleName(next.title + (next.verb.isEmpty() ? "" : ". " + next.verb + " " + next.object));
        view.getAccessibleContext().setAccessibleDescription((next.state + ". " + next.second + ". " + next.place).strip());
        repaint();
    }

    Scene scene()
    {
        return scene;
    }

    /** The skill's icon and the XP, floating up like the game's own. Those that come together follow each other. */
    void gain(BufferedImage icon, String text)
    {
        if (ui.motion.still() || ui.motion.resting() || gains.size() > 5) return;
        latest = Math.max(ui.motion.seconds(), latest + .22);
        gains.add(new Gain(icon, text, latest));
    }

    int gains()
    {
        return gains.size();
    }

    /** The colour the game gives a level, from green for the weak to red for the strong. */
    static Color threat(int own, int theirs)
    {
        int more = theirs - own;
        return new Color(more > 9 ? 0xFF0000 : more > 6 ? 0xFF3000 : more > 3 ? 0xFF7000 : more > 0 ? 0xFFB000 :
            more < -9 ? 0x00FF00 : more < -6 ? 0x40FF00 : more < -3 ? 0x80FF00 : more < 0 ? 0xC0FF00 : 0xFFFF00);
    }

    /** Fireworks for a drop. */
    void cheer()
    {
        party = ui.motion.seconds();
    }

    /** A short message in the game's black box. */
    void say(String words)
    {
        notice = words;
        ui.motion.beat("notice", 0, 1, 2600, t -> { noticed = t; repaint(); });
    }

    String notice()
    {
        return noticed > 0 && noticed < 1 ? notice : "";
    }

    @Override public void doLayout()
    {
        view.setBounds(0, 0, getWidth(), getHeight());
        // Everything in the picture that moves by itself.
        ui.motion.scenery(this, new Rectangle(EDGE, TOP, getWidth() - 2 * EDGE, getHeight() - TOP - EDGE));
    }

    @Override protected void paintComponent(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        int w = getWidth(), h = getHeight(), sw = w - 2 * EDGE, sh = h - TOP - EDGE;
        double turn = ui.turn();
        boolean same = ui.before().portrait.equals(ui.look().portrait);
        Graphics2D s = (Graphics2D) g.create(EDGE, TOP, sw, sh);
        if (turn >= 1) scene(s, ui.look(), sw, sh, 0, true);
        else
        {
            // The same boss in another light only changes colour. Another one walks on and pushes it out.
            scene(s, ui.before(), sw, sh, same ? 0 : 1, false);
            if (same) Kit.shade(s, turn, () -> scene(s, ui.look(), sw, sh, 0, false));
            else
            {
                Kit.shade(s, turn, () -> ui.look().scenery(s, sw, sh));
                cast(s, ui.before(), sw, sh, -turn);
                cast(s, ui.look(), sw, sh, 1 - turn);
            }
        }
        s.dispose();

        ui.lit(g, look -> ui.art.window(g, w, h, BAND, look));
        Type.centre(g, Type.BOLD, Type.fit(Type.BOLD, scene.title, w - (scene.verb.isEmpty() ? 24 : 64)), w / 2, Type.middle(Type.BOLD, EDGE, BAND), Kit.ORANGE);
        if (!scene.verb.isEmpty()) Kit.centre(g, ui.art.icon(Stone.GLASS), w - EDGE - 22, EDGE, 20, BAND);
        words(g, h, ui.look());
        Kit.centre(g, cross < 4 ? ui.art.icon(Stone.CROSS + (int) cross) : null, crossX - 8, crossY - 8, 16, 16);
        g.dispose();
    }

    /** "Boss log" or "All bosses", or nothing where a click does nothing. */
    String act()
    {
        return scene.verb.isEmpty() ? "" : java.lang.Character.toUpperCase(scene.object.charAt(0)) + scene.object.substring(1);
    }

    private void words(Graphics2D g, int h, Place look)
    {
        int x = EDGE + 5, y = Type.middle(Type.PLAIN, TOP + 3, 14);
        String said = notice();
        if (!said.isEmpty())
        {
            int wide = Type.width(Type.PLAIN, said) + 11;
            g.setColor(Color.BLACK);
            g.fillRect(x - 1, TOP + 4, wide, 19);
            g.setColor(Color.WHITE);
            g.drawRect(x - 1, TOP + 4, wide - 1, 18);
            Type.draw(g, Type.PLAIN, said, x + 4, Type.middle(Type.PLAIN, TOP + 4, 19), Color.WHITE);
        }
        else if (view.hot())
        {
            // The way the game says what a click will do.
            Type.draw(g, Type.PLAIN, scene.verb, x, y, Color.WHITE);
            Type.draw(g, Type.PLAIN, scene.object, x + Type.width(Type.PLAIN, scene.verb + " "), y, Kit.YELLOW);
            if (ui.figure(look) != null) Type.draw(g, Type.SMALL, "Drag to turn it", x, y + 13, Kit.SOFT);
        }
        else
        {
            if (!scene.state.isEmpty())
            {
                // Red on a red cave is hard to read, so it gets a dark ground.
                g.setColor(new Color(0, 0, 0, 150));
                g.fillRect(x - 3, TOP + 2, Type.width(Type.PLAIN, scene.state) + 6, 16);
            }
            Type.draw(g, Type.PLAIN, scene.state, x, y, scene.tone);
            Type.draw(g, Type.SMALL, scene.second, x, y + 13, Kit.SOFT);
        }
        int end = getWidth() - EDGE;
        String act = act();
        if (!act.isEmpty())
        {
            // What a click does is written on the picture, not only under the pointer.
            boolean hot = view.hot();
            int wide = Type.width(Type.PLAIN, act) + 10, top = h - EDGE - 20;
            end -= wide + 2;
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(end, top, wide, 17);
            g.setColor(hot ? Kit.YELLOW : new Color(150, 130, 90));
            g.drawRect(end, top, wide - 1, 16);
            Type.draw(g, Type.PLAIN, act, end + 5, Type.middle(Type.PLAIN, top, 17), hot ? Color.WHITE : Kit.YELLOW);
        }
        java.awt.Font font = Type.width(Type.PLAIN, scene.place) <= end - x - 4 ? Type.PLAIN : Type.SMALL;
        Type.draw(g, font, Type.fit(font, scene.place, end - x - 4), x, h - EDGE - 5, Color.WHITE);
    }

    private void scene(Graphics2D g, Place look, int w, int h, double away, boolean settled)
    {
        double time = ui.motion.seconds();
        look.scenery(g, w, h);
        if (away != 0) return;
        Air.paint(g, look, w, h, time, true);
        stand(g, look, w, h, time);
        Air.paint(g, look, w, h, time, false);
        if (settled) rise(g, w, h, time);
        double cheer = time - party;
        if (cheer >= 0 && cheer < 2.4) Air.cheer(g, w, h, cheer);
    }

    /** One boss on its way in or out. */
    private void cast(Graphics2D g, Place look, int w, int h, double away)
    {
        Graphics2D c = (Graphics2D) g.create();
        c.translate((int) Math.round(away * w), 0);
        stand(c, look, w, h, ui.motion.seconds());
        c.dispose();
    }

    private void stand(Graphics2D g, Place look, int w, int h, double time)
    {
        Figure figure = ui.figure(look);
        if (figure == null && ui.sculpting(look) && time - came < 1.2) return;
        if (figure == null)
        {
            if (look.portrait.isEmpty()) hold(g, w, h, time);
            else paint(g, look, w, h, time);
            return;
        }
        Rectangle box = new Rectangle(w - 8 - figure(w), 12, figure(w), h - 19);
        // Swaying a little shows that it is really there, even when it stands still.
        double sway = ui.motion.still() ? 0 : .09 * Math.sin(time * .42);
        int s = Place.scale(g);
        Rectangle fine = new Rectangle(box.x * s, box.y * s, box.width * s, box.height * s);
        BufferedImage picture;
        try
        {
            picture = figure.draw(easel, w * s, h * s, fine, time, FACING, FACING + spin + sway);
        }
        catch (RuntimeException odd)
        {
            // A game update can bring a shape that this does not know how to draw.
            ui.drop(look);
            org.slf4j.LoggerFactory.getLogger(Lair.class).debug("Feral Gear could not draw {}", look.name, odd);
            paint(g, look, w, h, time);
            return;
        }
        box.setBounds(fine.x / s, fine.y / s, fine.width / s, fine.height / s);
        g.drawImage(SHADOW, box.x - 4, h - 17, box.width + 8, 16, null);
        double here = ui.motion.still() ? 1 : Math.min(1, .2 + (time - arrived) / .3);
        Kit.shade(g, here, () -> g.drawImage(picture, 0, 0, w, h, null));
    }

    /** The painted portrait, for a boss the game has not shown yet. */
    private void paint(Graphics2D g, Place look, int w, int h, double time)
    {
        // A slow breath, one and a half percent taller.
        double breath = ui.motion.still() ? 0 : .015 * Motion.wave(time, 4.6);
        int wide = Math.min(180, w - 50), x = w - 8 - wide, foot = h - 7;
        Graphics2D p = (Graphics2D) g.create();
        p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        Rectangle at = look.figure(nothing(p), x, 16, wide, h - 23);
        p.drawImage(SHADOW, at.x - 6, foot - 8, at.width + 12, 15, null);
        p.translate(0, foot);
        p.scale(1, 1 + breath);
        p.translate(0, -foot);
        look.figure(p, x, 16, wide, h - 23);
        p.dispose();
    }

    /** The same scale with nothing to draw on, to measure a figure before its shadow is laid. */
    private static Graphics2D nothing(Graphics2D like)
    {
        Graphics2D g = (Graphics2D) like.create();
        g.setClip(0, 0, 0, 0);
        return g;
    }

    /** The item or skill the player is busy with, three times its size in whole pixels, floating a little. */
    private void hold(Graphics2D g, int w, int h, double time)
    {
        if (subject == null) return;
        int wide = subject.getWidth() * SIZE, tall = subject.getHeight() * SIZE;
        int x = (w - wide) / 2, y = (h - tall) / 2 + 4;
        double lift = ui.motion.still() ? 0 : Motion.wave(time, 3.8);
        g.drawImage(SHADOW, x + 6, y + tall - 1, wide - 12, 14, null);
        g.drawImage(subject, x, y - (int) Math.round(4 * lift), wide, tall, null);
    }

    private void rise(Graphics2D g, int w, int h, double time)
    {
        gains.removeIf(gain -> time - gain.begun > RISE);
        for (Gain gain : gains)
        {
            double t = (time - gain.begun) / RISE;
            if (t < 0) continue;
            int x = w - 9 - Type.width(Type.PLAIN, gain.text), y = (int) Math.round(h * .62 - t * h * .5);
            Kit.shade(g, Math.min(1, (1 - t) * 4), () ->
            {
                Type.draw(g, Type.PLAIN, gain.text, x, y, Color.WHITE);
                if (gain.icon != null) g.drawImage(gain.icon, x - gain.icon.getWidth() - 3, y - 5 - gain.icon.getHeight() / 2, null);
            });
        }
    }

    private static BufferedImage shadow()
    {
        BufferedImage out = new BufferedImage(120, 30, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.scale(1, .25);
        g.setPaint(new RadialGradientPaint(60, 60, 60, new float[]{0, .55f, 1},
            new Color[]{new Color(0, 0, 0, 150), new Color(0, 0, 0, 90), new Color(0, 0, 0, 0)}));
        g.fillRect(0, 0, 120, 120);
        g.dispose();
        return out;
    }
}
