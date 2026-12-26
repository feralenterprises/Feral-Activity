package com.feralenterprises.trashpanda.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.image.BufferedImage;

/**
 * What drifts through a boss's lair: snow, embers, bubbles, wisps, spores or dust, in whole pixels like the game's own
 * particles. A pure function of time, with every particle on its own fixed path, so one frame is a few dozen small squares.
 */
final class Air
{
    private static final Color[] SPARKS = {new Color(0xFFFF40), new Color(0xFF9820), new Color(0x60FF50), new Color(0x50E8FF), Color.WHITE};

    private Air() {}

    /** Far particles go behind the boss and near ones in front. */
    static void paint(Graphics2D g, Place look, int w, int h, double time, boolean far)
    {
        int n = look.air == Place.Air.WISPS ? 8 : look.air == Place.Air.SNOW ? 60 : look.air == Place.Air.BUBBLES ? 20 : 34;
        BufferedImage fog = look.air == Place.Air.WISPS ? fog(look.spark) : null;
        for (int i = 0; i < n; i++)
        {
            // Three layers of depth. The nearest third passes in front.
            boolean back = i % 3 != 0;
            if (back != far) continue;
            double near = back ? .6 + .2 * (i % 3) : 1.25, seed = frac(i * .618034), other = frac(i * .754878);
            switch (look.air)
            {
                case SNOW:
                {
                    double t = frac(time / (8.5 / near) + other), x = w * seed + 10 * Math.sin(time * .7 * near + i) - 26 * t;
                    dot(g, wrap(x, w), (h + 6) * t - 3, back ? 1 : 2, Color.WHITE, back ? .55 : .85);
                    break;
                }
                case EMBERS:
                {
                    double t = frac(time / (4.8 / near) + other), x = w * seed + 10 * Math.sin(time * 1.3 * near + seed * 20) * t;
                    Color hot = t < .3 ? new Color(0xFFE880) : t < .65 ? new Color(0xFF9A2C) : new Color(0xC23A14);
                    if (frac(time * 7 + seed * 9) > .12) dot(g, x, h - h * .95 * t, back ? 1 : 2, hot, Math.min(1, (1 - t) * 1.8));
                    break;
                }
                case BUBBLES:
                {
                    double t = frac(time / (6.8 / near) + other), x = w * seed + 7 * Math.sin(time * 1.5 * near + seed * 20);
                    int r = back ? 2 : 3 + i % 2, y = (int) (h - (h + 8) * t);
                    Kit.shade(g, .55 * Math.min(1, (1 - t) * 3), () ->
                    {
                        g.setColor(Place.mix(look.spark, Color.WHITE, .45));
                        g.drawOval((int) x - r, y - r, 2 * r, 2 * r);
                        g.fillRect((int) x - r / 2, y - r / 2, 1, 1);
                    });
                    break;
                }
                case WISPS:
                {
                    double t = frac(time / (19 / near) + other), x = -110 + (w + 220) * t, y = h * (.30 + .55 * seed) + 8 * Math.sin(time * .5 + i);
                    Kit.shade(g, Math.sin(Math.PI * t) * (back ? .30 : .20), () -> g.drawImage(fog, (int) x - 55, (int) y - 16, null));
                    dot(g, x + 14 * Math.sin(time + i), y, 1, Place.mix(look.spark, Color.WHITE, .5), Math.sin(Math.PI * t) * .8);
                    break;
                }
                default:
                {
                    boolean spore = look.air == Place.Air.SPORES;
                    double t = frac(time / ((spore ? 9.0 : 13.0) / near) + other), a = time * .55 * near + seed * 25;
                    double x = w * seed + 16 * Math.sin(a), y = h * (.24 + .74 * other) - 36 * t + 5 * Math.cos(a * 1.3);
                    dot(g, wrap(x, w), y, spore && !back ? 2 : 1, spore ? look.spark : Place.mix(look.spark, Color.WHITE, .3),
                        Math.sin(Math.PI * t) * (spore ? .9 : .7));
                    break;
                }
            }
        }
    }

    /** Fireworks, as for a new level. They last a little over two seconds. */
    static void cheer(Graphics2D g, int w, int h, double t)
    {
        for (int k = 0; k < 4; k++)
        {
            double at = t - .38 * k;
            if (at < 0 || at > 1.15) continue;
            double cx = w * (.22 + .56 * frac(k * .618 + .2)), cy = h * (.24 + .2 * frac(k * .41));
            for (int i = 0; i < 28; i++)
            {
                double angle = i * 2.39996, speed = 26 + 46 * frac(i * .7548), slow = 1 - Math.exp(-3.2 * at);
                dot(g, cx + Math.cos(angle) * speed * slow, cy + Math.sin(angle) * speed * slow + 34 * at * at, 2,
                    SPARKS[(k + i % 3) % SPARKS.length], Math.min(1, (1.15 - at) * 2.4));
            }
        }
    }

    private static void dot(Graphics2D g, double x, double y, int size, Color color, double opacity)
    {
        if (opacity <= .04) return;
        g.setColor(Place.alpha(color, opacity));
        g.fillRect((int) Math.floor(x), (int) Math.floor(y), size, size);
    }

    private static BufferedImage last;
    private static Color lastTint;

    private static BufferedImage fog(Color tint)
    {
        if (last == null || !tint.equals(lastTint))
        {
            BufferedImage out = new BufferedImage(110, 32, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.scale(1, 32 / 110.0);
            g.setPaint(new RadialGradientPaint(55, 55, 55, new float[]{0, .5f, 1}, new Color[]{tint, Place.alpha(tint, .4), Place.alpha(tint, 0)}));
            g.fillRect(0, 0, 110, 110);
            g.dispose();
            last = out;
            lastTint = tint;
        }
        return last;
    }

    private static double wrap(double x, int w)
    {
        double span = w + 8;
        return (x + 4) % span + (x + 4 < 0 ? span : 0) - 4;
    }

    private static double frac(double v)
    {
        return v - Math.floor(v);
    }
}
