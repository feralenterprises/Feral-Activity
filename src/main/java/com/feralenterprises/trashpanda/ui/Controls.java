package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** The few controls that are more than a button: a row of choices and a line to type in. */
final class Controls
{
    private Controls() {}

    /** Pick one of a few stone buttons. The chosen one is red. */
    static final class Segments extends Part implements Stack.Tall
    {
        private final Kit ui;
        private final int height, columns;
        final List<Tap> parts = new ArrayList<>();
        private int chosen;
        private final int[] icons;
        /** A second, smaller line under each label. */
        private List<String> notes = List.of();

        Segments(Kit ui, String group, int height, int chosen, IntConsumer pick, String... labels)
        {
            this(ui, group, height, chosen, pick, null, labels.length, labels);
        }

        Segments(Kit ui, String group, int height, int chosen, IntConsumer pick, int[] icons, int columns, String... labels)
        {
            this.ui = ui;
            this.height = height;
            this.chosen = chosen;
            this.icons = icons;
            this.columns = columns;
            getAccessibleContext().setAccessibleName(group);
            for (int i = 0; i < labels.length; i++)
            {
                int index = i;
                Tap part = new Tap(ui, labels[i], () ->
                {
                    if (this.chosen == index) return;
                    choose(index);
                    pick.accept(index);
                })
                {
                    @Override void draw(Graphics2D g, int w, int h) { slab(g, this, index, w, h); }
                };
                parts.add(part);
                add(part);
            }
            mark();
        }

        private void slab(Graphics2D g, Tap part, int i, int w, int h)
        {
            boolean on = i == chosen;
            ui.lit(g, look -> ui.art.button(g, 0, 0, w, h, on, part.hot(), look));
            BufferedImage icon = icons == null ? null : ui.art.icon(icons[i]);
            int left = icons == null ? 0 : 27, room = w - left - (icons == null ? 8 : 4);
            if (icon != null) Kit.centre(g, icon, 5, 0, 26, h);
            Font font = Type.width(Type.PLAIN, part.getText()) <= room ? Type.PLAIN : Type.SMALL;
            Color tone = part.hot() ? Kit.WHITE : Kit.ORANGE;
            boolean noted = i < notes.size() && !notes.get(i).isEmpty();
            int x = left + (w - left) / 2, y = noted ? Type.middle(font, 0, h / 2 + 3) : Type.middle(font, 0, h);
            Type.centre(g, font, Type.fit(font, part.getText(), room), x, y, tone);
            if (noted) Type.centre(g, Type.SMALL, notes.get(i), x, Type.middle(Type.SMALL, h / 2, h / 2 - 1), Kit.YELLOW);
            if (part.ringed()) Kit.ring(g, 3, 3, w - 6, h - 6);
        }

        private void mark()
        {
            for (int i = 0; i < parts.size(); i++)
            {
                parts.get(i).setSelected(i == chosen);
                parts.get(i).getAccessibleContext().setAccessibleDescription(i == chosen ? "Selected" : parts.get(i).getToolTipText());
            }
        }

        int chosen()
        {
            return chosen;
        }

        void notes(List<String> lines)
        {
            if (notes.equals(lines)) return;
            notes = lines;
            repaint();
        }

        List<String> notes()
        {
            return notes;
        }

        /** Used for a click and when the session answers with something else. */
        void choose(int index)
        {
            if (index == chosen) return;
            chosen = index;
            mark();
            repaint();
        }

        private int rows()
        {
            return (parts.size() + columns - 1) / columns;
        }

        @Override public int heightFor(int width)
        {
            return rows() * (height + 2) - 2;
        }

        @Override public Dimension getPreferredSize()
        {
            return new Dimension(186, heightFor(186));
        }

        @Override public void doLayout()
        {
            int w = getWidth();
            for (int i = 0; i < parts.size(); i++)
            {
                int c = i % columns, left = (w + 2) * c / columns, right = (w + 2) * (c + 1) / columns - 2;
                parts.get(i).setBounds(left, i / columns * (height + 2), right - left, height);
            }
        }
    }

    /** A line to type in, with the game's magnifying glass and its asterisk for a cursor. */
    static final class Field extends Part implements Stack.Tall
    {
        final JTextField input;
        private final Kit ui;
        private final Tap clear;

        Field(Kit shared, String hint, String text, Consumer<String> changed)
        {
            ui = shared;
            input = new JTextField(text)
            {
                @Override protected void paintComponent(Graphics graphics)
                {
                    Graphics2D g = Kit.brush(graphics);
                    int y = Type.middle(Type.PLAIN, 0, getHeight());
                    if (getText().isEmpty())
                    {
                        Type.draw(g, Type.PLAIN, isFocusOwner() ? "*" : "", 0, y, Kit.YELLOW);
                        Type.draw(g, Type.PLAIN, hint, isFocusOwner() ? 9 : 0, y, Kit.FAINT);
                    }
                    else
                    {
                        String shown = getText();
                        while (shown.length() > 1 && Type.width(Type.PLAIN, shown + "*") > getWidth()) shown = shown.substring(1);
                        Type.draw(g, Type.PLAIN, shown, 0, y, Kit.WHITE);
                        if (isFocusOwner()) Type.draw(g, Type.PLAIN, "*", Type.width(Type.PLAIN, shown) + 1, y, Kit.YELLOW);
                    }
                    g.dispose();
                }
            };
            input.setOpaque(false);
            input.setBorder(new EmptyBorder(0, 0, 0, 0));
            input.setFont(Type.PLAIN);
            input.getCaret().setBlinkRate(0);
            input.getCaret().setVisible(false);
            input.getAccessibleContext().setAccessibleName(hint);
            input.addCaretListener(e ->
            {
                // The line is typed at its end, like every other line in the game.
                int end = input.getText().length();
                if (e.getDot() != end || e.getMark() != end) javax.swing.SwingUtilities.invokeLater(() -> input.setCaretPosition(input.getText().length()));
            });
            input.addFocusListener(new java.awt.event.FocusAdapter()
            {
                @Override public void focusGained(java.awt.event.FocusEvent e) { repaint(); }
                @Override public void focusLost(java.awt.event.FocusEvent e) { repaint(); }
            });
            clear = new Tap(ui, "Clear", () -> { input.setText(""); input.requestFocusInWindow(); })
            {
                @Override void draw(Graphics2D g, int w, int h)
                {
                    Type.centre(g, Type.PLAIN, "x", w / 2, Type.middle(Type.PLAIN, 0, h) - 1, hot() ? Kit.WHITE : Kit.ORANGE);
                }
            };
            clear.setVisible(!text.isEmpty());
            add(input);
            add(clear);
            input.getDocument().addDocumentListener(new DocumentListener()
            {
                private void edit()
                {
                    clear.setVisible(!input.getText().isEmpty());
                    repaint();
                    changed.accept(input.getText());
                }

                @Override public void insertUpdate(DocumentEvent e) { edit(); }
                @Override public void removeUpdate(DocumentEvent e) { edit(); }
                @Override public void changedUpdate(DocumentEvent e) { edit(); }
            });
        }

        @Override public int heightFor(int width)
        {
            return 24;
        }

        @Override public Dimension getPreferredSize()
        {
            return new Dimension(186, 24);
        }

        @Override public void doLayout()
        {
            input.setBounds(24, 2, getWidth() - 44, getHeight() - 4);
            clear.setBounds(getWidth() - 20, 2, 18, getHeight() - 4);
        }

        @Override protected void paintComponent(Graphics graphics)
        {
            Graphics2D g = Kit.brush(graphics);
            int w = getWidth(), h = getHeight();
            g.setColor(new Color(0, 0, 0, 120));
            g.fillRect(0, 0, w, h);
            g.setColor(new Color(0, 0, 0, 170));
            g.drawRect(0, 0, w - 1, h - 1);
            g.setColor(new Color(255, 255, 255, 30));
            g.drawLine(1, h - 1, w - 1, h - 1);
            Kit.centre(g, ui.art.icon(Stone.GLASS), 2, 0, 20, h);
            g.dispose();
        }
    }
}
