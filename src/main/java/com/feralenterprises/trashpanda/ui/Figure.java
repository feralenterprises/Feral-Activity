package com.feralenterprises.trashpanda.ui;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/**
 * A boss in the round: its corners at every moment of its resting movement, with the faces between them already lit by
 * the game. It is drawn here the way the game's own renderer does it, far faces first, so it can stand in the panel and
 * be turned by hand. Shapes and colours come from the running game and only live in memory. Event thread only.
 */
final class Figure
{
    /** One moment: x, y and z of every corner, how see-through each face is or null, and how many 20 ms ticks it lasts. */
    static final class Pose
    {
        private final short[] at;
        private final byte[] clear;
        final int ticks;

        Pose(short[] at, byte[] clear, int ticks)
        {
            this.at = at;
            this.clear = clear;
            this.ticks = Math.max(1, ticks);
        }
    }

    /** What figures are drawn on. One is enough for all of them, because every picture is used at once. */
    static final class Easel
    {
        private int[] fine = new int[0];
        private BufferedImage out;
    }

    /** Every colour of the game: six bits of hue, three of saturation and seven of light. */
    private static final int[] COLOURS = new int[65536];
    /** Twice as fine inside as it is shown, so its edges are clean. */
    private static final int FINE = 2;
    private static final int LAYERS = 1500, DEEP = 200;
    /** The camera looks down a little, from a few body lengths away. */
    private static final double DOWN = .17, FAR = 3.4;

    private final int[] a, b, c, first, second, third;
    private final byte[] order;
    private final Pose[] poses;
    private final int corners, length;
    private final double reach;

    private int[] fine;
    private final float[] sx, sy, sz;
    private final int[] depth, sorted, starts = new int[LAYERS + 1];

    Figure(int[] a, int[] b, int[] c, int[] first, int[] second, int[] third, byte[] order, Pose... poses)
    {
        this.a = a;
        this.b = b;
        this.c = c;
        this.first = first;
        this.second = second;
        this.third = third;
        this.order = order;
        this.poses = poses;
        corners = poses[0].at.length / 3;
        int ticks = 0;
        double far = 1;
        for (Pose pose : poses)
        {
            ticks += pose.ticks;
            for (int i = 0; i < pose.at.length; i += 3)
                far = Math.max(far, Math.sqrt((double) pose.at[i] * pose.at[i] + (double) pose.at[i + 2] * pose.at[i + 2]));
        }
        length = ticks;
        int top = 0, foot = 0;
        for (int i = 1; i < poses[0].at.length; i += 3)
        {
            top = Math.min(top, poses[0].at[i]);
            foot = Math.max(foot, poses[0].at[i]);
        }
        reach = Math.max(far, (foot - top) / 2.0);
        sx = new float[corners];
        sy = new float[corners];
        sz = new float[corners];
        depth = new int[a.length];
        sorted = new int[a.length];
    }

    int faces()
    {
        return a.length;
    }

    boolean moves()
    {
        return poses.length > 1;
    }

    int poses()
    {
        return poses.length;
    }

    /** How far the whole movement reaches: left, top, right and bottom of the figure at scale one. */
    private double[] bounds(double turn)
    {
        double[] box = bounds(turn, true);
        // Something that only lies on the ground is measured like anything else.
        if (box[0] >= box[2] || box[1] >= box[3]) box = bounds(turn, false);
        return box[0] >= box[2] || box[1] >= box[3] ? new double[]{-1, -2, 1, 0} : box;
    }

    /** Shadows and pools on the ground may run past the sides, so they can be left out. */
    private double[] bounds(double turn, boolean standing)
    {
        double[] box = {1e9, 1e9, -1e9, -1e9};
        for (int p = 0; p < poses.length; p += Math.max(1, poses.length / 12))
        {
            Pose pose = poses[p];
            place(pose, pose, 0, turn, 1, 0, 0);
            for (int i = 0; i < a.length; i++)
            {
                // Parts that look away, or fade into water or thin air, do not count.
                if (!seen(i, pose) || pose.clear != null && (pose.clear[i] & 255) > 190) continue;
                boolean ground = standing && level(pose, a[i]) && level(pose, b[i]) && level(pose, c[i]);
                for (int k = 0; k < 3; k++)
                {
                    int v = k == 0 ? a[i] : k == 1 ? b[i] : c[i];
                    box[3] = Math.max(box[3], sy[v]);
                    if (ground) continue;
                    box[0] = Math.min(box[0], sx[v]);
                    box[1] = Math.min(box[1], sy[v]);
                    box[2] = Math.max(box[2], sx[v]);
                }
            }
        }
        return box;
    }

    private static boolean level(Pose pose, int corner)
    {
        return Math.abs(pose.at[corner * 3 + 1]) < 14;
    }

    private double[] rest;
    private double restTurn;

    /**
     * The figure at one moment, on a picture of this size and standing on the bottom edge of the box. It is scaled for
     * the way it faces at rest, so turning it does not make it grow and shrink.
     *
     * @param easel holds the picture until the next one is drawn on it
     * @param box where it has to fit. Receives the part it fills at rest.
     */
    BufferedImage draw(Easel easel, int w, int h, Rectangle box, double seconds, double facing, double turn)
    {
        if (rest == null || restTurn != facing)
        {
            rest = bounds(facing);
            restTurn = facing;
        }
        double scale = Math.min(box.width / (rest[2] - rest[0]), box.height / (rest[3] - rest[1]));
        double left = box.x + box.width / 2.0 - (rest[0] + rest[2]) / 2 * scale, top = box.y + box.height - rest[3] * scale;
        box.setBounds((int) Math.round(left + rest[0] * scale), (int) Math.round(top + rest[1] * scale),
            (int) Math.round((rest[2] - rest[0]) * scale), (int) Math.round((rest[3] - rest[1]) * scale));

        // Between two moments of the game every corner moves in a straight line, which is smoother than the game itself.
        double now = seconds * 50 % length;
        int i = 0;
        while (i < poses.length - 1 && now >= poses[i].ticks) now -= poses[i++].ticks;
        Pose from = poses[i], to = poses[(i + 1) % poses.length];
        int fw = w * FINE, fh = h * FINE;
        if (easel.fine.length < fw * fh) easel.fine = new int[fw * fh];
        else Arrays.fill(easel.fine, 0, fw * fh, 0);
        fine = easel.fine;
        place(from, to, (float) Math.min(1, now / from.ticks), turn, scale * FINE, left * FINE, top * FINE);
        paint(from, fw, fh);
        smaller(easel, w, h);
        fine = null;
        return easel.out;
    }

    /** Turn the corners, look at them from the camera and put them on the picture. */
    private void place(Pose from, Pose to, float share, double turn, double scale, double left, double top)
    {
        double sin = Math.sin(turn), cos = Math.cos(turn), dip = Math.sin(DOWN), flat = Math.cos(DOWN), far = reach * FAR;
        short[] p = from.at, q = to.at;
        for (int v = 0, i = 0; v < corners; v++, i += 3)
        {
            double x = p[i] + (q[i] - p[i]) * share, y = p[i + 1] + (q[i + 1] - p[i + 1]) * share, z = p[i + 2] + (q[i + 2] - p[i + 2]) * share;
            double across = z * sin + x * cos, away = z * cos - x * sin, down = y * flat - away * dip, near = y * dip + away * flat;
            double size = scale * far / Math.max(far * .2, far + near);
            sx[v] = (float) (left + across * size);
            sy[v] = (float) (top + down * size);
            sz[v] = (float) near;
        }
    }

    /** Not meant to be seen, or far below the ground that would cover it in the game. */
    private boolean hidden(int i, Pose pose)
    {
        return third[i] == -2 || pose.clear != null && pose.clear[i] == -1 ||
            pose.at[a[i] * 3 + 1] > DEEP && pose.at[b[i] * 3 + 1] > DEEP && pose.at[c[i] * 3 + 1] > DEEP;
    }

    /** Turned towards the camera. The game never draws the back of a face. */
    private boolean seen(int i, Pose pose)
    {
        int va = a[i], vb = b[i], vc = c[i];
        return !hidden(i, pose) && (sx[va] - sx[vb]) * (sy[vc] - sy[vb]) - (sy[va] - sy[vb]) * (sx[vc] - sx[vb]) > 0;
    }

    /** Far faces first. Where the game gave faces an order of their own, that order is kept the way the game keeps it. */
    private void paint(Pose pose, int w, int h)
    {
        byte[] clear = pose.clear;
        float least = Float.MAX_VALUE, most = -Float.MAX_VALUE;
        for (float z : sz)
        {
            least = Math.min(least, z);
            most = Math.max(most, z);
        }
        float step = (LAYERS - 1) / Math.max(1, most - least);
        Arrays.fill(starts, 0);
        int count = 0;
        for (int i = 0; i < a.length; i++)
        {
            depth[i] = -1;
            if (!seen(i, pose)) continue;
            depth[i] = LAYERS - 1 - (int) (((sz[a[i]] + sz[b[i]] + sz[c[i]]) / 3 - least) * step);
            starts[depth[i] + 1]++;
            count++;
        }
        for (int i = 0; i < LAYERS; i++) starts[i + 1] += starts[i];
        for (int i = 0; i < a.length; i++) if (depth[i] >= 0) sorted[starts[depth[i]]++] = i;
        if (order == null)
        {
            for (int i = 0; i < count; i++) face(sorted[i], clear, w, h);
            return;
        }
        int[] sums = new int[12], sizes = new int[12];
        for (int i = 0; i < count; i++)
        {
            int group = order[sorted[i]];
            sums[group] += depth[sorted[i]];
            sizes[group]++;
        }
        // Groups ten and eleven slip in between the others by how far away they are.
        int[] late = new int[sizes[10] + sizes[11]];
        int n = 0;
        for (int group = 10; group < 12; group++) for (int i = 0; i < count; i++) if (order[sorted[i]] == group) late[n++] = sorted[i];
        int[] gates = {middle(sums, sizes, 1, 2), -1, -1, middle(sums, sizes, 3, 4), -1, middle(sums, sizes, 6, 8)};
        int next = 0;
        for (int group = 0; group < 10; group++)
        {
            if (group < gates.length && gates[group] >= 0)
                while (next < n && depth[late[next]] < gates[group]) face(late[next++], clear, w, h);
            if (sizes[group] > 0) for (int i = 0; i < count; i++) if (order[sorted[i]] == group) face(sorted[i], clear, w, h);
        }
        while (next < n) face(late[next++], clear, w, h);
    }

    private static int middle(int[] sums, int[] sizes, int one, int other)
    {
        int n = sizes[one] + sizes[other];
        return n == 0 ? LAYERS : (sums[one] + sums[other]) / n;
    }

    /** One face, light running evenly from corner to corner. */
    private void face(int i, byte[] clear, int w, int h)
    {
        int va = a[i], vb = b[i], vc = c[i], flat = third[i];
        float ax = sx[va], ay = sy[va], bx = sx[vb], by = sy[vb], cx = sx[vc], cy = sy[vc];
        int base = first[i] & 0xff80;
        float la = first[i] & 127, lb = flat == -1 ? la : second[i] & 127, lc = flat == -1 ? la : flat & 127;
        float area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
        if (area == 0) return;
        float across = ((lb - la) * (cy - ay) - (lc - la) * (by - ay)) / area, down = ((lc - la) * (bx - ax) - (lb - la) * (cx - ax)) / area;
        float dark = Math.min(la, Math.min(lb, lc)), light = Math.max(la, Math.max(lb, lc));
        int solid = clear == null ? 255 : 255 - (clear[i] & 255);
        float top = Math.min(ay, Math.min(by, cy)), foot = Math.max(ay, Math.max(by, cy));
        int from = Math.max(0, (int) Math.ceil(top - .5f)), to = Math.min(h - 1, (int) Math.ceil(foot - .5f) - 1);
        for (int y = from; y <= to; y++)
        {
            float line = y + .5f, left = Float.MAX_VALUE, right = -Float.MAX_VALUE;
            for (int e = 0; e < 3; e++)
            {
                float px = e == 0 ? ax : e == 1 ? bx : cx, py = e == 0 ? ay : e == 1 ? by : cy;
                float qx = e == 0 ? bx : e == 1 ? cx : ax, qy = e == 0 ? by : e == 1 ? cy : ay;
                // Always from the upper corner, so two faces that share an edge agree on it.
                if (py > qy)
                {
                    float tx = px, ty = py;
                    px = qx;
                    py = qy;
                    qx = tx;
                    qy = ty;
                }
                if (line < py || line >= qy) continue;
                float x = px + (qx - px) * (line - py) / (qy - py);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
            int start = Math.max(0, (int) Math.ceil(left - .5f)), end = Math.min(w - 1, (int) Math.ceil(right - .5f) - 1);
            float lum = la + across * (start + .5f - ax) + down * (line - ay);
            for (int x = start, at = y * w + start; x <= end; x++, at++, lum += across)
            {
                int rgb = COLOURS[base | (int) (lum < dark ? dark : lum > light ? light : lum)];
                fine[at] = solid == 255 ? 0xff000000 | rgb : over(fine[at], rgb, solid);
            }
        }
    }

    /** Part of a colour over what is there already. Both are kept multiplied by how solid they are. */
    private static int over(int under, int rgb, int solid)
    {
        int rest = 255 - solid, out = 0;
        for (int shift = 24; shift >= 0; shift -= 8)
        {
            int top = shift == 24 ? 255 : rgb >> shift & 255;
            out |= (top * solid + (under >>> shift & 255) * rest) / 255 << shift;
        }
        return out;
    }

    /** Four fine points make one. */
    private void smaller(Easel easel, int w, int h)
    {
        if (easel.out == null || easel.out.getWidth() != w || easel.out.getHeight() != h)
            easel.out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        int[] to = ((DataBufferInt) easel.out.getRaster().getDataBuffer()).getData();
        int wide = w * FINE;
        for (int y = 0; y < h; y++)
            for (int x = 0, at = y * FINE * wide; x < w; x++, at += FINE)
            {
                int p = fine[at], q = fine[at + 1], r = fine[at + wide], s = fine[at + wide + 1];
                if ((p | q | r | s) == 0)
                {
                    to[y * w + x] = 0;
                    continue;
                }
                // Two channels at a time, with room between them for the sum of four.
                int even = (p & 0xff00ff) + (q & 0xff00ff) + (r & 0xff00ff) + (s & 0xff00ff) + 0x20002;
                int odd = (p >>> 8 & 0xff00ff) + (q >>> 8 & 0xff00ff) + (r >>> 8 & 0xff00ff) + (s >>> 8 & 0xff00ff) + 0x20002;
                to[y * w + x] = even >>> 2 & 0xff00ff | (odd >>> 2 & 0xff00ff) << 8;
            }
    }

    static
    {
        // The game's own palette, at the brightness it starts with.
        for (int i = 0; i < 512; i++)
        {
            double hue = (i >> 3) / 64.0 + .0078125, full = (i & 7) / 8.0 + .0625;
            for (int j = 0; j < 128; j++)
            {
                double lum = j / 128.0, high = lum < .5 ? lum * (1 + full) : lum + full - lum * full, low = 2 * lum - high;
                COLOURS[i << 7 | j] = channel(low, high, hue + 1 / 3.0) << 16 | channel(low, high, hue) << 8 | channel(low, high, hue - 1 / 3.0);
            }
        }
    }

    private static int channel(double low, double high, double at)
    {
        double t = at > 1 ? at - 1 : at < 0 ? at + 1 : at;
        double v = 6 * t < 1 ? low + (high - low) * 6 * t : 2 * t < 1 ? high : 3 * t < 2 ? low + (high - low) * (2 / 3.0 - t) * 6 : low;
        return (int) Math.min(255, Math.pow(Math.max(0, v), .8) * 256);
    }
}
