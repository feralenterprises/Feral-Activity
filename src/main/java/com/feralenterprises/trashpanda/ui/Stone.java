package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.SpriteID.*;

/**
 * The game's own interface pieces. The plugin asks the running game for them and ships none, so until they arrive
 * plain drawn stone stands in. Event thread only.
 */
final class Stone
{
    static final int TILE = Miscgraphics.EQUIPMENT_SLOT_TILE, RED = Miscgraphics.EQUIPMENT_SLOT_SELECTED,
        DOWN = Miscgraphics.IRON_RIVETS_VERTICAL, ACROSS = Miscgraphics.IRON_RIVETS_HORIZONTAL,
        TOP = Steelborder2.EDGE_TOP, RIGHT = Steelborder2.EDGE_RIGHT, DIVIDER = SteelborderDivider._0,
        TITLE = SpriteID.TRADEBACKING, WALL = SpriteID.SIDE_BACKGROUND, PAPER = SpriteID.CHAT_BACKGROUND,
        LEFT_COLUMN = OsrsStretchSideColumns.EDGE_LEFT, RIGHT_COLUMN = OsrsStretchSideColumns.EDGE_RIGHT,
        DONE = CaProgressBar._0, TODO = CaProgressBar._1,
        UP = ScrollbarV2.ARROW_UP, BELOW = ScrollbarV2.ARROW_DOWN, THUMB = ScrollbarDraggerV2.TOP,
        THUMB_MIDDLE = ScrollbarDraggerV2.MIDDLE, THUMB_END = ScrollbarDraggerV2.BOTTOM, TRACK = ScrollbarDraggerV2.TRACK,
        GLASS = GeSmallicons.SEARCH, CROSS = Clickcross.RED_CLICK_ANIMATION_1;
    /** Four corners of a window, clockwise from the top left with the bottom two last. */
    static final int[] CORNERS = {Steelborder.TOP_LEFT, Steelborder.TOP_RIGHT, Steelborder.BOTTOM_LEFT, Steelborder.BOTTOM_RIGHT};
    /** How much of a boss's own light falls on the stone. */
    static final double LIGHT = .28;
    static final int COLUMN = 26, INSIDE = 190;

    private final Map<Integer, BufferedImage> pieces = new HashMap<>();
    private final Map<String, BufferedImage> made = new LinkedHashMap<>(16, .75f, true)
    {
        @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) { return size() > 220; }
    };

    /** Everything the panel can show, so it can all be asked for at once. */
    static Set<Integer> wanted()
    {
        Set<Integer> ids = new TreeSet<>();
        for (int id : new int[]{TILE, RED, DOWN, ACROSS, TOP, RIGHT, DIVIDER, TITLE, WALL, PAPER, LEFT_COLUMN, RIGHT_COLUMN,
            DONE, TODO, UP, BELOW, THUMB, THUMB_MIDDLE, THUMB_END, TRACK, GLASS, CROSS, CROSS + 1, CROSS + 2, CROSS + 3}) ids.add(id);
        for (int id : CORNERS) ids.add(id);
        ids.addAll(Place.icons());
        return ids;
    }

    /** New pieces from the game. Whatever was built from stand-ins is built again. */
    void put(Map<Integer, BufferedImage> found)
    {
        pieces.putAll(found);
        made.clear();
    }

    /** A small picture as the game draws it, or null while it is unknown. */
    BufferedImage icon(int id)
    {
        return pieces.get(id);
    }

    /** A structural piece, real or drawn. */
    private BufferedImage piece(int id)
    {
        BufferedImage real = pieces.get(id);
        return real != null ? real : made("plain " + id, () -> Plain.piece(id));
    }

    private BufferedImage made(String key, Supplier<BufferedImage> make)
    {
        return made(key, 0, 0, make);
    }

    /** One with a size is kept in that size only. While the window is being dragged, every height would leave one behind. */
    private BufferedImage made(String key, int w, int h, Supplier<BufferedImage> make)
    {
        BufferedImage image = made.get(key);
        if (image == null || w > 0 && (image.getWidth() != w || image.getHeight() != h)) made.put(key, image = make.get());
        return image;
    }

    void forget()
    {
        pieces.clear();
        made.clear();
        rims.clear();
    }

    /** A stone piece in the light of one boss's lair. */
    BufferedImage stone(int id, Place look)
    {
        return made(id + " " + look.name, () -> grade(piece(id), look.tone, LIGHT));
    }

    /** Colour laid over grey stone, keeping its grain and shadows. */
    static BufferedImage grade(BufferedImage art, Color tone, double share)
    {
        int w = art.getWidth(), h = art.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        double own = Math.max(1, .299 * tone.getRed() + .587 * tone.getGreen() + .114 * tone.getBlue());
        double[] pull = {Math.min(3.2, tone.getRed() / own), Math.min(3.2, tone.getGreen() / own), Math.min(3.2, tone.getBlue() / own)};
        int[] row = new int[w];
        for (int y = 0; y < h; y++)
        {
            art.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++)
            {
                int argb = row[x], r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
                double lum = .299 * r + .587 * g + .114 * b;
                row[x] = argb & 0xff000000 | blend(r, lum * pull[0], share) << 16 | blend(g, lum * pull[1], share) << 8 |
                    blend(b, lum * pull[2], share);
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    private static int blend(int from, double to, double share)
    {
        return (int) Math.max(0, Math.min(255, Math.round(from + (to - from) * share)));
    }

    private static BufferedImage times(BufferedImage art, double r, double g, double b)
    {
        BufferedImage out = new BufferedImage(art.getWidth(), art.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < art.getHeight(); y++)
            for (int x = 0; x < art.getWidth(); x++)
            {
                int c = art.getRGB(x, y);
                out.setRGB(x, y, c & 0xff000000 | blend(0, (c >> 16 & 255) * r, 1) << 16 | blend(0, (c >> 8 & 255) * g, 1) << 8 |
                    blend(0, (c & 255) * b, 1));
            }
        return out;
    }

    /** Fill an area with copies of part of a picture. */
    private static void tile(Graphics2D g, BufferedImage art, int sx, int sy, int sw, int sh, int x, int y, int w, int h)
    {
        for (int ty = 0; ty < h; ty += sh)
            for (int tx = 0; tx < w; tx += sw)
            {
                int cw = Math.min(sw, w - tx), ch = Math.min(sh, h - ty);
                g.drawImage(art, x + tx, y + ty, x + tx + cw, y + ty + ch, sx, sy, sx + cw, sy + ch, null);
            }
    }

    /** Stretch a framed piece by repeating its middle. The corners stay as they are. */
    static void nine(Graphics2D g, BufferedImage art, int corner, int x, int y, int w, int h)
    {
        int c = Math.min(corner, Math.min(w, h) / 2), aw = art.getWidth(), ah = art.getHeight(), mw = aw - 2 * corner, mh = ah - 2 * corner;
        tile(g, art, corner, corner, mw, mh, x + c, y + c, w - 2 * c, h - 2 * c);
        tile(g, art, corner, 0, mw, c, x + c, y, w - 2 * c, c);
        tile(g, art, corner, ah - c, mw, c, x + c, y + h - c, w - 2 * c, c);
        tile(g, art, 0, corner, c, mh, x, y + c, c, h - 2 * c);
        tile(g, art, aw - c, corner, c, mh, x + w - c, y + c, c, h - 2 * c);
        for (int i = 0; i < 4; i++)
        {
            int left = i % 2 == 0 ? 0 : w - c, top = i < 2 ? 0 : h - c, sx = i % 2 == 0 ? 0 : aw - c, sy = i < 2 ? 0 : ah - c;
            g.drawImage(art, x + left, y + top, x + left + c, y + top + c, sx, sy, sx + c, sy + c, null);
        }
    }

    /** A stone button. Red means chosen, as everywhere in the game. */
    void button(Graphics2D g, int x, int y, int w, int h, boolean on, boolean hot, Place look)
    {
        BufferedImage art = on ? piece(RED) : stone(TILE, look);
        if (hot) art = made((on ? "red" : "tile " + look.name) + " hot", () -> times(on ? piece(RED) : stone(TILE, look), 1.16, 1.16, 1.16));
        nine(g, art, 7, x, y, w, h);
    }

    /** A window: a riveted frame, a title band, and a hole where the picture goes. */
    void window(Graphics2D g, int w, int h, int band, Place look)
    {
        g.drawImage(made("window " + look.name, w, h, () ->
        {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D p = out.createGraphics();
            BufferedImage back = stone(TITLE, look);
            tile(p, back, 0, 0, back.getWidth(), back.getHeight(), 6, 6, w - 12, band);
            tile(p, stone(DIVIDER, look), 0, 15, 36, 6, 6, 6 + band, w - 12, 6);
            tile(p, stone(TOP, look), 0, 15, 36, 6, 0, 0, w, 6);
            tile(p, stone(ACROSS, look), 0, 15, 36, 6, 0, h - 6, w, 6);
            tile(p, stone(DOWN, look), 15, 0, 6, 36, 0, 0, 6, h);
            tile(p, stone(RIGHT, look), 15, 0, 6, 36, w - 6, 0, 6, h);
            for (int i = 0; i < 4; i++)
            {
                BufferedImage corner = stone(CORNERS[i], look);
                p.drawImage(corner, i % 2 == 0 ? 0 : w - corner.getWidth(), i < 2 ? 0 : h - corner.getHeight(), null);
            }
            p.dispose();
            return out;
        }), 0, 0, null);
    }

    /** A strip of the same brown under a riveted rail, for a row of buttons. */
    void shelf(Graphics2D g, int w, int h, Place look)
    {
        BufferedImage back = stone(TITLE, look);
        tile(g, back, 0, 0, back.getWidth(), back.getHeight(), 0, 6, w, h - 6);
        tile(g, stone(DIVIDER, look), 0, 15, 36, 6, 0, 0, w, 6);
    }

    /** The side panel: brown wall between two stone columns, as tall as it has to be. */
    void hall(Graphics2D g, int w, int h, Place look)
    {
        if (w <= 0 || h <= 0) return;
        // Made in steps, so dragging the window edge does not build a new one for every pixel.
        int tall = (h + 63) / 64 * 64;
        BufferedImage wall = made("wall " + look.name, INSIDE, tall, () ->
        {
            BufferedImage out = new BufferedImage(INSIDE, tall, BufferedImage.TYPE_INT_RGB), art = stone(WALL, look);
            Graphics2D p = out.createGraphics();
            int aw = art.getWidth(), step = art.getHeight() - 16;
            for (int y = 0, i = 0; y < tall; y += step, i++)
            {
                // Every other copy is upside down, so the grain runs on without a seam.
                int from = i % 2 == 0 ? 8 : 8 + step, to = i % 2 == 0 ? 8 + step : 8;
                p.drawImage(art, 0, y, INSIDE, y + step, 0, from, aw, to, null);
            }
            p.dispose();
            return out;
        });
        g.drawImage(wall, COLUMN, 0, COLUMN + INSIDE, h, 0, 0, INSIDE, h, null);
        for (int side = 0; side < 2; side++)
        {
            // A capital, eight drums that repeat for as long as it takes, and a foot.
            BufferedImage art = stone(side == 0 ? LEFT_COLUMN : RIGHT_COLUMN, look);
            int x = side == 0 ? 0 : COLUMN + INSIDE, end = art.getHeight(), top = 21, drums = 205, foot = 11;
            for (int y = top; y < h - foot; y += drums)
            {
                int part = Math.min(drums, h - foot - y);
                g.drawImage(art, x, y, x + COLUMN, y + part, 0, top, COLUMN, top + part, null);
            }
            g.drawImage(art, x, 0, x + COLUMN, top, 0, 0, COLUMN, top, null);
            g.drawImage(art, x, h - foot, x + COLUMN, h, 0, end - foot, COLUMN, end, null);
        }
    }

    /** The chatbox, cut down to a narrow width. A longer sheet runs on upside down, so the grain has no seam. */
    void paper(Graphics2D g, int x, int y, int w, int h)
    {
        BufferedImage art = piece(PAPER);
        int aw = art.getWidth(), ah = art.getHeight(), e = 10, wide = w - 2 * e, tall = ah - 2 * e;
        for (int oy = 0, i = 0; oy < h - 2 * e; oy += tall, i++)
        {
            int part = Math.min(tall, h - 2 * e - oy), top = i % 2 == 0 ? e : e + tall, foot = i % 2 == 0 ? e + part : e + tall - part;
            int py = y + e + oy;
            g.drawImage(art, x + e, py, x + e + wide, py + part, e, top, e + wide, foot, null);
            g.drawImage(art, x, py, x + e, py + part, 0, top, e, foot, null);
            g.drawImage(art, x + w - e, py, x + w, py + part, aw - e, top, aw, foot, null);
        }
        for (int i = 0; i < 2; i++)
        {
            int py = i == 0 ? y : y + h - e, sy = i == 0 ? 0 : ah - e;
            g.drawImage(art, x + e, py, x + e + wide, py + e, e, sy, e + wide, sy + e, null);
            g.drawImage(art, x, py, x + e, py + e, 0, sy, e, sy + e, null);
            g.drawImage(art, x + w - e, py, x + w, py + e, aw - e, sy, aw, sy + e, null);
        }
    }

    /** The game's scrollbar, sixteen pixels wide. */
    void scrollbar(Graphics2D g, int x, int y, int h, int at, int size)
    {
        tile(g, piece(TRACK), 0, 0, 16, 5, x, y + 16, 16, h - 32);
        g.drawImage(piece(UP), x, y, null);
        g.drawImage(piece(BELOW), x, y + h - 16, null);
        tile(g, piece(THUMB_MIDDLE), 0, 0, 16, 5, x, y + 16 + at, 16, size);
        g.drawImage(piece(THUMB), x, y + 16 + at, null);
        g.drawImage(piece(THUMB_END), x, y + 16 + at + size - 5, null);
    }

    /** Progress in the game's green and grey. */
    void progress(Graphics2D g, int x, int y, int w, int h, double share)
    {
        int full = (int) Math.round(w * Math.max(0, Math.min(1, share)));
        for (int i = 0; i < 2; i++)
        {
            BufferedImage art = piece(i == 0 ? DONE : TODO);
            int from = i == 0 ? 0 : full, wide = i == 0 ? full : w - full;
            if (wide > 0) g.drawImage(art, x + from, y, x + from + wide, y + h, 0, 1, 1, art.getHeight() - 1, null);
        }
    }

    private final Map<BufferedImage, Map<Color, BufferedImage>> rims = new java.util.IdentityHashMap<>();

    /** The outline of an item that has already been loaded, or null while its picture is still empty. */
    BufferedImage rim(BufferedImage item, Color color)
    {
        if (rims.size() > 300) rims.clear();
        BufferedImage known = rims.getOrDefault(item, Map.of()).get(color);
        if (known != null) return known;
        boolean loaded = false;
        for (int y = 0; y < item.getHeight() && !loaded; y++)
            for (int x = 0; x < item.getWidth() && !loaded; x++) loaded = solid(item, x, y);
        if (!loaded) return null;
        BufferedImage made = outline(item, color);
        // Colours in between two states are gone a moment later.
        if (color == Kit.GREEN || color == Kit.RED || color == Kit.AMBER || color == Color.WHITE)
            rims.computeIfAbsent(item, k -> new HashMap<>()).put(color, made);
        return made;
    }

    /** One pixel around the outline of an item, the way the game marks the one being used. */
    static BufferedImage outline(BufferedImage art, Color color)
    {
        int w = art.getWidth(), h = art.getHeight();
        BufferedImage out = new BufferedImage(w + 2, h + 2, BufferedImage.TYPE_INT_ARGB);
        for (int y = -1; y <= h; y++)
            for (int x = -1; x <= w; x++)
                if (!solid(art, x, y) && (solid(art, x - 1, y) || solid(art, x + 1, y) || solid(art, x, y - 1) || solid(art, x, y + 1)))
                    out.setRGB(x + 1, y + 1, color.getRGB());
        return out;
    }

    private static boolean solid(BufferedImage art, int x, int y)
    {
        return x >= 0 && y >= 0 && x < art.getWidth() && y < art.getHeight() && art.getRGB(x, y) >>> 24 > 40;
    }

    /** Stand-ins until the game answers, in the same sizes. */
    private static final class Plain
    {
        private static final Color EDGE = new Color(0x1c1a16), LIT = new Color(0x6f6656), FACE = new Color(0x4a4338), DEEP = new Color(0x352f27);

        static BufferedImage piece(int id)
        {
            switch (id)
            {
                case TILE: return slab(36, 36, new Color(0x55534e), LIT);
                case RED: return slab(36, 36, new Color(0x7c1d1b), new Color(0x9a2a26));
                case TITLE: return flat(88, 60, new Color(0x483f33));
                case WALL: return flat(INSIDE, 261, new Color(0x473e35));
                case LEFT_COLUMN: case RIGHT_COLUMN: return column();
                case PAPER: return paper();
                case DONE: return flat(1, 27, new Color(0x28b04e));
                case TODO: return flat(1, 27, new Color(0x5c5c5c));
                case UP: case BELOW: return arrow(id == UP);
                case THUMB: case THUMB_MIDDLE: case THUMB_END: return flat(16, 5, new Color(0x63573f));
                case TRACK: return flat(16, 5, new Color(0x25201a));
                default: break;
            }
            for (int corner : CORNERS) if (corner == id) return new BufferedImage(25, 30, BufferedImage.TYPE_INT_ARGB);
            return rail(id == DOWN || id == RIGHT);
        }

        private static BufferedImage flat(int w, int h, Color color)
        {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setColor(color);
            g.fillRect(0, 0, w, h);
            g.dispose();
            return out;
        }

        private static BufferedImage slab(int w, int h, Color face, Color rim)
        {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setColor(EDGE);
            g.fillRoundRect(0, 0, w, h, 8, 8);
            g.setColor(rim);
            g.fillRoundRect(1, 1, w - 2, h - 2, 7, 7);
            g.setColor(face);
            g.fillRoundRect(2, 2, w - 4, h - 4, 6, 6);
            g.dispose();
            return out;
        }

        /** A rail in the middle of its tile, like the game's own. */
        private static BufferedImage rail(boolean down)
        {
            BufferedImage out = new BufferedImage(36, 36, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            Color[] steps = {EDGE, LIT, FACE, FACE, DEEP, EDGE};
            for (int i = 0; i < 6; i++)
            {
                g.setColor(steps[i]);
                if (down) g.fillRect(15 + i, 0, 1, 36);
                else g.fillRect(0, 15 + i, 36, 1);
            }
            g.dispose();
            return out;
        }

        private static BufferedImage column()
        {
            BufferedImage out = flat(COLUMN, 261, DEEP);
            Graphics2D g = out.createGraphics();
            for (int y = 0; y < 261; y += 36)
            {
                g.setColor(EDGE);
                g.fillRect(2, y, 20, 36);
                g.setColor(LIT);
                g.fillRect(4, y + 1, 8, 34);
                g.setColor(FACE);
                g.fillRect(12, y + 1, 8, 34);
            }
            g.dispose();
            return out;
        }

        private static BufferedImage paper()
        {
            BufferedImage out = flat(519, 142, new Color(0x5c5442));
            Graphics2D g = out.createGraphics();
            g.setColor(new Color(0xc6b68e));
            g.fillRect(6, 6, 507, 130);
            g.dispose();
            return out;
        }

        private static BufferedImage arrow(boolean up)
        {
            BufferedImage out = slab(16, 16, FACE, LIT);
            Graphics2D g = out.createGraphics();
            g.setColor(EDGE);
            for (int i = 0; i < 4; i++) g.fillRect(7 - i, up ? 6 + i : 9 - i, 2 + 2 * i, 1);
            g.dispose();
            return out;
        }
    }
}
