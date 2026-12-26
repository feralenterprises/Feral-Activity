package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JToolTip;

/** The cream box the game shows next to the pointer. */
final class Tip extends JToolTip
{
    private static final int ROOM = 206;

    Tip(JComponent owner)
    {
        setComponent(owner);
    }

    private List<String> lines()
    {
        List<String> lines = new ArrayList<>();
        String text = getTipText();
        // The longer ones are written with a few tags for screen readers and tests.
        if (text != null) text = text.replace("<br>", "\n").replaceAll("<[^>]*>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        if (text != null) for (String part : text.split("\n")) lines.addAll(Type.wrap(Type.PLAIN, part, ROOM));
        return lines;
    }

    @Override public Dimension getPreferredSize()
    {
        List<String> lines = lines();
        int wide = lines.stream().mapToInt(line -> Type.width(Type.PLAIN, line)).max().orElse(0);
        return new Dimension(wide + 9, lines.size() * Type.leading(Type.PLAIN) + 5);
    }

    @Override public void paint(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        g.setColor(new Color(0xFFFFA0));
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(Color.BLACK);
        g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
        int y = Type.middle(Type.PLAIN, 2, Type.leading(Type.PLAIN));
        for (String line : lines())
        {
            Type.ink(g, Type.PLAIN, line, 4, y, Color.BLACK);
            y += Type.leading(Type.PLAIN);
        }
        g.dispose();
    }
}
