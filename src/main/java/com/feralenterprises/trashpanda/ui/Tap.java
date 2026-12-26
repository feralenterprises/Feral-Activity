package com.feralenterprises.trashpanda.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.JButton;
import javax.swing.JToolTip;
import javax.swing.KeyStroke;

/** A real Swing button with its own drawing. It answers at once, like the game's own buttons, and makes the game's click. */
abstract class Tap extends JButton
{
    final Kit ui;
    private boolean keyboard;

    Tap(Kit ui, String name, Runnable click)
    {
        super(name);
        this.ui = ui;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setBorder(null);
        setRolloverEnabled(true);
        // A click leaves the keyboard with the game. Tab can still reach every button.
        setRequestFocusEnabled(false);
        getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "pressed");
        getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released");
        getAccessibleContext().setAccessibleName(name);
        addActionListener(e ->
        {
            ui.click.run();
            if (click != null) click.run();
        });
        addFocusListener(new FocusAdapter()
        {
            @Override public void focusGained(FocusEvent e)
            {
                // Only Tab draws the outline.
                keyboard = e.getCause().name().startsWith("TRAVERSAL");
                if (keyboard) scrollRectToVisible(new java.awt.Rectangle(0, 0, getWidth(), getHeight()));
                repaint();
            }

            @Override public void focusLost(FocusEvent e)
            {
                keyboard = false;
                repaint();
            }
        });
    }

    Tap hint(String text)
    {
        setToolTipText(text);
        getAccessibleContext().setAccessibleDescription(text);
        return this;
    }

    Tap label(String text)
    {
        setText(text);
        getAccessibleContext().setAccessibleName(text);
        return this;
    }

    /** Under the pointer. */
    boolean hot()
    {
        return isEnabled() && getModel().isRollover();
    }

    boolean ringed()
    {
        return keyboard && isFocusOwner();
    }

    @Override public JToolTip createToolTip()
    {
        return new Tip(this);
    }

    @Override protected void paintComponent(Graphics graphics)
    {
        Graphics2D g = Kit.brush(graphics);
        if (isEnabled()) draw(g, getWidth(), getHeight());
        else Kit.shade(g, .42, () -> draw(g, getWidth(), getHeight()));
        g.dispose();
    }

    abstract void draw(Graphics2D g, int w, int h);
}
