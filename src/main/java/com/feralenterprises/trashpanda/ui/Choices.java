package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.border.EmptyBorder;

/** The game's right-click menu. */
final class Choices extends JPopupMenu
{
    private static final Color BROWN = new Color(0x5D5447);
    private static final int HEAD = 19, ROW = 15;

    Choices()
    {
        setBorder(new EmptyBorder(HEAD, 2, 2, 2));
        setOpaque(true);
    }

    Choices with(String option, String target, Runnable click)
    {
        JMenuItem item = new JMenuItem(target.isEmpty() ? option : option + " " + target)
        {
            @Override public Dimension getPreferredSize()
            {
                return new Dimension(Math.max(Type.width(Type.BOLD, "Choose Option"), Type.width(Type.BOLD, getText())) + 8, ROW);
            }

            @Override protected void paintComponent(Graphics graphics)
            {
                Graphics2D g = Kit.brush(graphics);
                g.setColor(BROWN);
                g.fillRect(0, 0, getWidth(), getHeight());
                int y = Type.middle(Type.BOLD, 0, getHeight());
                Type.draw(g, Type.BOLD, option, 2, y, isArmed() ? Kit.YELLOW : Kit.WHITE);
                if (!target.isEmpty()) Type.draw(g, Type.BOLD, target, 2 + Type.width(Type.BOLD, option + " "), y, Kit.NAME);
                g.dispose();
            }
        };
        item.setBorder(null);
        item.setBorderPainted(false);
        item.addActionListener(e -> click.run());
        add(item);
        return this;
    }

    @Override protected void paintComponent(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        int w = getWidth(), h = getHeight();
        g.setColor(BROWN);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.BLACK);
        g.fillRect(1, 1, w - 2, 16);
        g.drawRect(1, 18, w - 3, h - 20);
        Type.ink(g, Type.BOLD, "Choose Option", 4, Type.middle(Type.BOLD, 1, 16), BROWN);
        g.dispose();
    }
}
