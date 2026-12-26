package com.feralenterprises.trashpanda.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The one row under the picture: what is happening, every boss, and what happened before. */
final class Toolbar extends Part
{
    enum Tool
    {
        NOW("Now", "This trip: rates, loot, uniques and XP"),
        BOSSES("Bosses", "Kill counts, drops and odds for every boss"),
        HISTORY("History", "Your saved trips and totals");

        final String label, hint;

        Tool(String label, String hint)
        {
            this.label = label;
            this.hint = hint;
        }
    }

    static final int HEIGHT = 34;
    private static final int RAIL = 6;
    private final Kit ui;
    private final Map<Tool, Tap> taps = new EnumMap<>(Tool.class);
    private Tool open = Tool.NOW;

    Toolbar(Kit ui, Consumer<Tool> pick)
    {
        this.ui = ui;
        for (Tool tool : Tool.values())
        {
            Tap tap = new Tap(ui, tool.label, () -> pick.accept(tool))
            {
                @Override void draw(Graphics2D g, int w, int h)
                {
                    ui.lit(g, look -> ui.art.button(g, 0, 0, w, h, open == tool, hot(), look));
                    java.awt.Font font = Type.width(Type.PLAIN, getText()) <= w - 6 ? Type.PLAIN : Type.SMALL;
                    Type.centre(g, font, getText(), w / 2, Type.middle(font, 0, h), hot() ? Kit.WHITE : Kit.ORANGE);
                    if (ringed()) Kit.ring(g, 3, 3, w - 6, h - 6);
                }
            };
            tap.hint(tool.hint);
            taps.put(tool, tap);
            add(tap);
        }
    }

    Tap tap(Tool tool)
    {
        return taps.get(tool);
    }

    void open(Tool tool)
    {
        open = tool;
        taps.forEach((t, tap) -> tap.setSelected(tool == t));
        repaint();
    }

    Tool open()
    {
        return open;
    }

    @Override public void doLayout()
    {
        List<Tap> shown = new ArrayList<>();
        for (Tap t : taps.values()) if (t.isVisible()) shown.add(t);
        int w = getWidth() - 6, n = shown.size();
        for (int i = 0; i < n; i++)
        {
            int left = 3 + (w + 2) * i / n, right = 3 + (w + 2) * (i + 1) / n - 2;
            shown.get(i).setBounds(left, RAIL + 1, right - left, HEIGHT - RAIL - 3);
        }
    }

    @Override protected void paintComponent(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        ui.lit(g, look -> ui.art.shelf(g, getWidth(), HEIGHT, look));
        g.dispose();
    }
}
