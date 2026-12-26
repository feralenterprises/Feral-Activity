package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import javax.imageio.ImageIO;

/** Where something is done, a boss's lair or the place for a skill: its picture, scenery, air, and the light it throws on the stone around it. */
final class Place
{
    enum Air { SNOW, EMBERS, BUBBLES, WISPS, SPORES, MOTES }

    private static final String ROOT = "/com/feralenterprises/trashpanda/";
    private static final Map<String, Place> ALL = new HashMap<>();
    /** Originals are only needed while a picture is prepared. The large pictures are for the last few bosses. */
    private static final Map<String, BufferedImage> FILES = kept(6), SCENES = kept(20), BADGES = kept(150);

    private static Map<String, BufferedImage> kept(int most)
    {
        return new LinkedHashMap<>(16, .75f, true)
        {
            @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) { return size() > most; }
        };
    }

    static final Place CAMP = new Place(new String[]{"", "", "PR-026_adventurer_camp.png", "#17130f", "#3a2f22", "#8a6a3d", "#ffd08a",
        "#ffe9c4", "embers", "", "0", "0", "0", "0", "-1", "0", "0", "0"});

    static
    {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
            Place.class.getResourceAsStream(ROOT + "places.tsv"), StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = in.readLine()) != null)
            {
                Place look = new Place(line.split("\t", -1));
                ALL.put(DropTable.slug(look.name), look);
            }
        }
        catch (IOException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    final String name, portrait, scene, place;
    final Air air;
    /** The light on the stone, and the colour of whatever drifts through the air. */
    final Color tone, spark;
    /** The game's own icons for this boss, 25 and 50 pixels wide, or 0 where it has none. */
    final int icon, picture;
    /** Its hitpoints and combat level, or 0 where there are none to show. */
    final int health, level;
    /** Its number in the game, how it stands, and the light the game gives it. No number means only the painted portrait. */
    final int npc, stand, ambient, contrast;

    private Place(String[] row)
    {
        name = row[0];
        portrait = row[1];
        scene = row[2];
        tone = mix(Color.decode(row[4]), Color.decode(row[5]), .55);
        spark = Color.decode(row[6]);
        air = Air.valueOf(row[8].toUpperCase(Locale.ROOT));
        place = row[9];
        icon = Integer.parseInt(row[10]);
        picture = Integer.parseInt(row[11]);
        health = Integer.parseInt(row[12]);
        npc = Integer.parseInt(row[13]);
        stand = Integer.parseInt(row[14]);
        ambient = Integer.parseInt(row[15]);
        contrast = Integer.parseInt(row[16]);
        level = Integer.parseInt(row[17]);
    }

    /** A boss, a skill or an activity by its name. The camp stands in for anything else. */
    static Place of(String name)
    {
        return name == null ? CAMP : ALL.getOrDefault(DropTable.slug(name), CAMP);
    }

    /** Where a session takes place: at its boss, at its activity, or where its main skill is trained. */
    static Place of(Session s)
    {
        if (s == null) return CAMP;
        if (s.getKind() == Kind.BOSS && s.getEncounter() != null)
        {
            Place boss = of(s.getEncounter());
            return boss != CAMP ? boss : of(Theme.encounter(s.getEncounter()));
        }
        if (s.getKey() != null && s.getKey().startsWith("activity:") && of(s.getLabel()) != CAMP) return of(s.getLabel());
        String skill = s.primarySkill();
        if (s.getKind() == Kind.COMBAT) return of(skill != null && !"Hitpoints".equals(skill) ? skill : "Attack");
        return of(skill != null ? skill : s.getSubject());
    }

    static Set<Integer> icons()
    {
        Set<Integer> ids = new TreeSet<>();
        for (Place look : ALL.values())
            if (look.icon > 0)
            {
                ids.add(look.icon);
                ids.add(look.picture);
            }
        return ids;
    }

    private static BufferedImage file(String path)
    {
        return prepared(FILES, path, () ->
        {
            try (InputStream in = Place.class.getResourceAsStream(ROOT + path))
            {
                return ImageIO.read(in);
            }
            catch (IOException ex)
            {
                throw new IllegalStateException(path, ex);
            }
        });
    }

    private static BufferedImage prepared(Map<String, BufferedImage> cache, String key, Supplier<BufferedImage> make)
    {
        return prepared(cache, key, 0, 0, make);
    }

    /**
     * Pictures are made outside the lock, so the event thread never waits for one that is being prepared ahead. One with a
     * size is kept in that size only, so dragging the window edge does not leave one behind for every height it passed.
     */
    private static BufferedImage prepared(Map<String, BufferedImage> cache, String key, int w, int h, Supplier<BufferedImage> make)
    {
        synchronized (Place.class)
        {
            BufferedImage image = cache.get(key);
            if (image != null && (w == 0 || image.getWidth() == w && image.getHeight() == h)) return image;
        }
        BufferedImage made = make.get();
        synchronized (Place.class)
        {
            cache.put(key, made);
        }
        return made;
    }

    /** Let go of every picture. They are made again when needed. */
    static synchronized void forget()
    {
        FILES.clear();
        SCENES.clear();
        BADGES.clear();
    }

    /** Draw once into nothing, away from the event thread, so the first look at this boss is instant. */
    void warm(double zoom, int w, int h)
    {
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        g.scale(zoom, zoom);
        scenery(g, w, h);
        if (npc == 0 && !portrait.isEmpty()) figure(g, 0, 0, Lair.figure(w), h - 23);
        g.dispose();
    }

    /** Device pixels for one panel pixel. Whole steps, so a 125% display still gets a sharp picture. */
    static int scale(Graphics2D g)
    {
        return (int) Math.max(1, Math.min(4, Math.ceil(Math.abs(g.getTransform().getScaleX()) - .01)));
    }

    /** The scenery, cut to size in the light of this lair and darker towards the frame. */
    void scenery(Graphics2D g, int w, int h)
    {
        int s = scale(g);
        BufferedImage image = prepared(SCENES, "scene " + name, w * s, h * s, () ->
        {
            BufferedImage art = Stone.grade(file("scenes/" + scene), tone, .38), out = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
            Graphics2D p = out.createGraphics();
            p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            double fit = Math.max((double) w * s / art.getWidth(), (double) h * s / art.getHeight());
            int iw = (int) Math.ceil(art.getWidth() * fit), ih = (int) Math.ceil(art.getHeight() * fit);
            p.drawImage(art, (w * s - iw) / 2, (h * s - ih) / 2, iw, ih, null);
            for (int i = 0; i < 14 * s; i++)
            {
                double near = 1 - i / (14.0 * s);
                p.setColor(new Color(0, 0, 0, (int) (120 * near * near)));
                p.drawRect(i, i, w * s - 1 - 2 * i, h * s - 1 - 2 * i);
            }
            p.dispose();
            return out;
        });
        g.drawImage(image, 0, 0, w, h, null);
    }

    /** The boss, as large as fits, standing on the bottom edge of the box. Returns where it ended up. */
    java.awt.Rectangle figure(Graphics2D g, int x, int y, int w, int h)
    {
        int s = scale(g);
        BufferedImage image = prepared(SCENES, "figure " + portrait + " " + w + "x" + h + "@" + s, () ->
        {
            BufferedImage art = trimmed(file("portraits/" + portrait + ".png"));
            // Small originals stay near their own size, so they never turn soft.
            double fit = Math.min(Math.min((double) w / art.getWidth(), (double) h / art.getHeight()), 1.4);
            return shrink(art, (int) Math.max(1, Math.round(art.getWidth() * fit * s)), (int) Math.max(1, Math.round(art.getHeight() * fit * s)));
        });
        int iw = image.getWidth() / s, ih = image.getHeight() / s, left = x + (w - iw) / 2, top = y + h - ih;
        g.drawImage(image, left, top, iw, ih, null);
        return new java.awt.Rectangle(left, top, iw, ih);
    }

    /** A small picture in the style of the game's boss icons, for bosses that have none. */
    void badge(Graphics2D g, int x, int y, int size)
    {
        BufferedImage image = prepared(BADGES, "badge " + portrait + size, () ->
        {
            BufferedImage art = trimmed(file("portraits/" + portrait + ".png"));
            // Tall figures show head and shoulders.
            if (art.getHeight() > art.getWidth() * 1.35) art = art.getSubimage(0, 0, art.getWidth(), (int) (art.getWidth() * 1.2));
            double fit = Math.min((size - 2.0) / art.getWidth(), (size - 2.0) / art.getHeight());
            BufferedImage small = shrink(art, (int) Math.max(1, Math.round(art.getWidth() * fit)), (int) Math.max(1, Math.round(art.getHeight() * fit)));
            for (int py = 0; py < small.getHeight(); py++)
                for (int px = 0; px < small.getWidth(); px++)
                {
                    int c = small.getRGB(px, py);
                    small.setRGB(px, py, c >>> 24 > 110 ? c | 0xff000000 : 0);
                }
            BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D p = out.createGraphics();
            int left = (size - small.getWidth()) / 2, top = (size - small.getHeight()) / 2;
            p.drawImage(Stone.outline(small, Color.BLACK), left - 1, top - 1, null);
            p.drawImage(small, left, top, null);
            p.dispose();
            return out;
        });
        g.drawImage(image, x, y, null);
    }

    /** Without the empty rows and columns around the figure. */
    private static BufferedImage trimmed(BufferedImage art)
    {
        int w = art.getWidth(), h = art.getHeight(), left = w, top = h, right = -1, bottom = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (art.getRGB(x, y) >>> 24 > 24)
                {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = y;
                }
        return right < 0 ? art : art.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    /** Halve until close, then one smooth step. A single large step would drop detail. */
    static BufferedImage shrink(BufferedImage art, int w, int h)
    {
        BufferedImage from = art;
        while (from.getWidth() >= 2 * w && from.getHeight() >= 2 * h) from = resize(from, from.getWidth() / 2, from.getHeight() / 2, false);
        return resize(from, w, h, true);
    }

    private static BufferedImage resize(BufferedImage art, int w, int h, boolean last)
    {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = out.createGraphics();
        g.setComposite(AlphaComposite.Src);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, last ? RenderingHints.VALUE_INTERPOLATION_BICUBIC :
            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(art, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    static Color mix(Color a, Color b, double share)
    {
        double t = Math.max(0, Math.min(1, share));
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
            (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
            (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
            (int) Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    static Color alpha(Color c, double opacity)
    {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * Math.max(0, Math.min(1, opacity))));
    }
}
