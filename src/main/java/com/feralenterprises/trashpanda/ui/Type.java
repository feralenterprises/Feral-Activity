package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import net.runelite.client.ui.FontManager;

/** The game's own lettering, which comes with RuneLite: whole pixels, no smoothing, and a black shadow one pixel down and right. */
final class Type
{
    static final Font BOLD = FontManager.getRunescapeBoldFont(), PLAIN = FontManager.getRunescapeFont(),
        SMALL = FontManager.getRunescapeSmallFont();
    private static final FontMetrics[] SIZES = new FontMetrics[3];

    private Type() {}

    private static synchronized FontMetrics size(Font font)
    {
        int i = font == BOLD ? 0 : font == PLAIN ? 1 : 2;
        if (SIZES[i] == null)
        {
            Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
            plain(g);
            SIZES[i] = g.getFontMetrics(font);
        }
        return SIZES[i];
    }

    private static void plain(Graphics2D g)
    {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
    }

    /** The game's fonts have no curly quotes, long dashes or bullets. */
    static String clean(String text)
    {
        int i = 0;
        while (i < text.length() && text.charAt(i) < 0x2010) i++;
        return i == text.length() ? text : text.replace('–', '-').replace('−', '-').replace('•', '·').replace('’', '\'')
            .replace('‘', '\'').replace('“', '"').replace('”', '"').replace("→", ">");
    }

    static int width(Font font, String text)
    {
        return size(font).stringWidth(clean(text));
    }

    /** The height of a capital letter. */
    static int cap(Font font)
    {
        return font == SMALL ? 8 : 10;
    }

    static int leading(Font font)
    {
        return font == SMALL ? 13 : 15;
    }

    /** The line that centres capitals between two edges. These fonts stand two pixels above their own baseline. */
    static int middle(Font font, int top, int height)
    {
        return top + (height - cap(font)) / 2 + cap(font) + 2;
    }

    /** Letters with the game's shadow, for stone and scenery. */
    static void draw(Graphics2D g, Font font, String text, int x, int y, Color color)
    {
        ink(g, font, text, x + 1, y + 1, new Color(0, 0, 0, color.getAlpha()));
        ink(g, font, text, x, y, color);
    }

    /** Letters without a shadow, for parchment and tooltips. */
    static void ink(Graphics2D g, Font font, String text, int x, int y, Color color)
    {
        if (text.isEmpty()) return;
        plain(g);
        double zoom = Math.abs(g.getTransform().getScaleX());
        // Between whole scales the square letters need smoothing to stay even.
        if (zoom != Math.rint(zoom)) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(font);
        g.setColor(color);
        g.drawString(clean(text), x, y);
    }

    static void centre(Graphics2D g, Font font, String text, int x, int y, Color color)
    {
        draw(g, font, text, x - width(font, text) / 2, y, color);
    }

    static void right(Graphics2D g, Font font, String text, int x, int y, Color color)
    {
        draw(g, font, text, x - width(font, text), y, color);
    }

    /** Shortens with an ellipsis only when the line does not fit. */
    static String fit(Font font, String text, int pixels)
    {
        if (width(font, text) <= pixels) return text;
        int end = text.length();
        while (end > 1 && width(font, text.substring(0, end).stripTrailing() + "…") > pixels) end--;
        return text.substring(0, end).stripTrailing() + "…";
    }

    static List<String> wrap(Font font, String text, int pixels)
    {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.strip().split("\\s+"))
        {
            String joined = line.length() == 0 ? word : line + " " + word;
            if (width(font, joined) <= pixels)
            {
                line.setLength(0);
                line.append(joined);
                continue;
            }
            if (line.length() > 0) lines.add(line.toString());
            line.setLength(0);
            // A single word wider than the column breaks where it must.
            while (word.length() > 1 && width(font, word) > pixels)
            {
                int end = word.length();
                while (end > 1 && width(font, word.substring(0, end)) > pixels) end--;
                lines.add(word.substring(0, end));
                word = word.substring(end);
            }
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
