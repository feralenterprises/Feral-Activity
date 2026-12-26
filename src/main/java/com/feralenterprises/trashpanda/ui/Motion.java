package com.feralenterprises.trashpanda.ui;

import java.awt.Window;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.LongSupplier;
import javax.swing.JComponent;
import javax.swing.Timer;
import javax.swing.SwingUtilities;

/**
 * One Swing timer for the whole panel. It runs at 60 frames a second only while something is changing and at 30 for
 * the boss scenery. The scenery rests while the client is in the background, while the panel is hidden, and once the
 * pointer has been away from the panel for a while, so it costs nothing during a fight.
 */
final class Motion
{
    static final int QUICK = 120, NORMAL = 260;
    private static final int FRAME = 16, IDLE = 33, REST = 700;
    private static final long PATIENCE = 40_000_000_000L;

    private static final class Tween
    {
        double from, to;
        long begun, length;
        DoubleConsumer step;
        Runnable done;
        /** The same speed all the way, instead of starting fast and settling. */
        boolean even;
    }

    private final Map<Object, Tween> tweens = new LinkedHashMap<>();
    private final Timer timer = new Timer(FRAME, e -> tick());
    private JComponent scene;
    private Rectangle moving;
    /** Nanoseconds. Replaced by tests and previews. */
    LongSupplier clock = System::nanoTime;
    /** Previews draw off screen, where nothing counts as visible. */
    boolean staged;
    private long last = clock.getAsLong(), touched = last;
    private double age;
    /** Speed of the scenery. It slows to a stop when it rests and picks up again when it wakes. */
    private double flow = 1;
    /** The player turned effects off, so every change is immediate. */
    private boolean still;

    /** Scenery time. It stops while the scenery rests, so nothing jumps when it wakes. */
    double seconds()
    {
        return still ? 0 : age;
    }

    boolean still()
    {
        return still;
    }

    void still(boolean quiet)
    {
        if (still == quiet) return;
        still = quiet;
        if (quiet) finish();
        if (scene != null) scene.repaint();
        wake();
    }

    /** A later change under the same key takes over from wherever the first one got to. */
    void run(Object key, double from, double to, int millis, DoubleConsumer step, Runnable done)
    {
        tweens.remove(key);
        if (still || from == to || millis <= 0)
        {
            step.accept(to);
            if (done != null) done.run();
            return;
        }
        Tween t = new Tween();
        t.from = from;
        t.to = to;
        t.begun = clock.getAsLong();
        t.length = millis * 1000000L;
        t.step = step;
        t.done = done;
        step.accept(from);
        tweens.put(key, t);
        wake();
    }

    void run(Object key, double from, double to, int millis, DoubleConsumer step)
    {
        run(key, from, to, millis, step, null);
    }

    /** Even all the way, for things that are counted in frames or seconds. */
    void beat(Object key, double from, double to, int millis, DoubleConsumer step)
    {
        run(key, from, to, millis, step, null);
        Tween t = tweens.get(key);
        if (t != null) t.even = true;
    }

    boolean busy(Object key)
    {
        return tweens.containsKey(key);
    }

    void stop(Object key)
    {
        tweens.remove(key);
    }

    /** Jump every change to its end. */
    void finish()
    {
        while (!tweens.isEmpty())
        {
            Tween t = tweens.remove(tweens.keySet().iterator().next());
            t.step.accept(t.to);
            if (t.done != null) t.done.run();
        }
    }

    /** The one part that moves by itself, and the area that has to be redrawn for it. */
    void scenery(JComponent component, Rectangle area)
    {
        scene = component;
        moving = area;
        wake();
    }

    /** Something happened that the player is looking at. */
    void wake()
    {
        touched = clock.getAsLong();
        pace();
    }

    private void pace()
    {
        boolean alive = alive();
        if (tweens.isEmpty() && !alive)
        {
            timer.stop();
            return;
        }
        int delay = !tweens.isEmpty() ? FRAME : flow <= 0 && resting() ? REST : IDLE;
        if (timer.getDelay() != delay)
        {
            timer.setInitialDelay(delay);
            timer.setDelay(delay);
            if (timer.isRunning()) timer.restart();
        }
        if (!timer.isRunning()) timer.start();
    }

    private boolean alive()
    {
        return !still && scene != null && (staged || scene.isShowing());
    }

    boolean resting()
    {
        if (staged) return false;
        Window window = scene == null ? null : SwingUtilities.getWindowAncestor(scene);
        return clock.getAsLong() - touched > PATIENCE || window == null || !window.isActive();
    }

    boolean running()
    {
        return timer.isRunning();
    }

    void tick()
    {
        long now = clock.getAsLong();
        double passed = Math.min(.1, (now - last) / 1e9);
        last = now;
        for (Object key : new ArrayList<>(tweens.keySet()))
        {
            Tween t = tweens.get(key);
            if (t == null) continue;
            double p = Math.min(1, Math.max(0, (now - t.begun) / (double) t.length));
            t.step.accept(t.from + (t.to - t.from) * (t.even ? p : ease(p)));
            if (p < 1 || tweens.get(key) != t) continue;
            tweens.remove(key);
            if (t.done != null) t.done.run();
        }
        if (alive())
        {
            // Pointing anywhere at the panel counts as looking at it.
            if (!staged && scene.getRootPane() != null && over()) touched = now;
            flow = Math.max(0, Math.min(1, flow + (resting() ? -passed / 1.6 : passed / .5)));
            if (flow > 0)
            {
                age += passed * flow;
                scene.repaint(moving.x, moving.y, moving.width, moving.height);
            }
        }
        pace();
    }

    private boolean over()
    {
        java.awt.Container panel = javax.swing.SwingUtilities.getAncestorOfClass(TrashPandaPanel.class, scene);
        return panel != null && panel.getMousePosition(true) != null;
    }

    void dispose()
    {
        timer.stop();
        tweens.clear();
        scene = null;
    }

    /** Fast start, long settle. */
    static double ease(double t)
    {
        double u = 1 - t;
        return 1 - u * u * u * u;
    }

    /** 0 at both ends of the period and 1 in the middle. */
    static double wave(double seconds, double period)
    {
        return .5 - .5 * Math.cos(2 * Math.PI * seconds / period);
    }
}
