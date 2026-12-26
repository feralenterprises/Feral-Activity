package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/** The chatbox under the tabs. It says one thing at a time, and a click moves on, as with anyone in the game. */
final class Chat extends Tap
{
    static final int LEAST = 112, MOST = 142;
    private static final Color TITLE = new Color(0x800000), BLUE = new Color(0x0000FF);

    private String speaker = "";
    private List<String> lines = List.of();
    private int at;

    final Tap cross;

    Chat(Kit ui, Runnable close)
    {
        super(ui, "Your trip", null);
        addActionListener(e -> next());
        setToolTipText(null);
        cross = new Cross(ui, "Close this box. The plugin's settings bring it back", close);
        setLayout(null);
        add(cross);
    }

    @Override public void doLayout()
    {
        cross.setBounds(getWidth() - 27, 6, 20, 20);
    }

    /** The cross in the corner, where every window in the game has one. */
    private static final class Cross extends Tap
    {
        Cross(Kit ui, String hint, Runnable close)
        {
            super(ui, "Close", close);
            hint(hint);
        }

        @Override void draw(Graphics2D g, int w, int h)
        {
            g.setColor(hot() || ringed() ? TITLE : new Color(0x6B5A38));
            for (int i = 0; i < 8; i++)
            {
                g.fillRect(w / 2 - 4 + i, h / 2 - 4 + i, 2, 1);
                g.fillRect(w / 2 + 3 - i, h / 2 - 4 + i, 2, 1);
            }
            if (ringed()) Kit.ring(g, 1, 1, w - 2, h - 2);
        }
    }

    /** The place is kept while there is as much to say about the same thing, so a changing number never turns the page. */
    void show(String title, List<String> words)
    {
        if (title.equals(speaker) && words.equals(lines)) return;
        if (!title.equals(speaker) || words.size() != lines.size()) at = 0;
        speaker = title;
        lines = List.copyOf(words);
        describe();
    }

    /** On to the next line. */
    void next()
    {
        if (lines.isEmpty()) return;
        at = (at + 1) % lines.size();
        describe();
    }

    private void describe()
    {
        getAccessibleContext().setAccessibleName(lines.isEmpty() ? "Nothing to say" : speaker + ". " + text());
        getAccessibleContext().setAccessibleDescription(lines.size() > 1 ? "Click for the next one" : "");
        repaint();
    }

    String text()
    {
        return lines.isEmpty() ? "" : lines.get(at);
    }

    @Override void draw(Graphics2D g, int w, int h)
    {
        ui.art.paper(g, 0, 0, w, h);
        if (lines.isEmpty()) return;
        centre(g, speaker, w, Type.middle(Type.BOLD, 11, 10), TITLE, Type.BOLD);
        java.awt.Font font = Type.PLAIN;
        int foot = h - 27, room = foot - 26;
        List<String> text = Type.wrap(font, text(), w - 34);
        if (text.size() * 15 > room)
        {
            font = Type.SMALL;
            text = Type.wrap(font, text(), w - 34);
        }
        int lead = Type.leading(font), most = Math.max(1, room / lead);
        if (text.size() > most)
        {
            String rest = String.join(" ", text.subList(most - 1, text.size()));
            text = new ArrayList<>(text.subList(0, most - 1));
            text.add(Type.fit(font, rest, w - 34));
        }
        int y = 26 + (room - text.size() * lead) / 2;
        for (String line : text)
        {
            centre(g, line, w, Type.middle(font, y, lead), Color.BLACK, font);
            y += lead;
        }
        if (lines.size() > 1)
        {
            centre(g, "Click here to continue", w, Type.middle(Type.PLAIN, foot, 14), hot() ? Color.WHITE : BLUE, Type.PLAIN);
            String count = at + 1 + "/" + lines.size();
            Type.ink(g, Type.SMALL, count, 14, Type.middle(Type.SMALL, 9, 10), new Color(0x6B5A38));
        }
        if (ringed()) Kit.ring(g, 8, 8, w - 16, h - 16);
    }

    private static void centre(Graphics2D g, String text, int w, int y, Color color, java.awt.Font font)
    {
        Type.ink(g, font, text, (w - Type.width(font, text)) / 2, y, color);
    }
}
