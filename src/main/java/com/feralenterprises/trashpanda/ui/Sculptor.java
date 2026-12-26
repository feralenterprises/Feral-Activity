package com.feralenterprises.trashpanda.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import net.runelite.api.Animation;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;

/**
 * Takes the shape of one boss from the running game, a little on every client tick so the game never waits for it.
 * It only reads: nothing is added to the scene. Client thread only.
 */
final class Sculptor
{
    /** How the game lights everything that walks. */
    private static final int LIGHT = 64, CONTRAST = 850, X = -30, Y = -50, Z = -30;
    /** Moments taken per tick, tries before giving up on a part that never loads, and the pace of the newer kind of movement. */
    private static final int BATCH = 6, TRIES = 400, PACE = 3;
    /** Ticks to wait for the game to fetch a movement, and for a moment in it that looks as if it was not fetched. */
    private static final int REST = 100, BLINK = 10;

    private final Client client;
    private final Place look;
    private final BiConsumer<Place, Figure> done;
    private int tries, rests, next;
    private boolean awake;
    private Model model;
    private NPCComposition npc;
    private Animation move;
    private int[][] paint;
    private final List<Figure.Pose> poses = new ArrayList<>();

    Sculptor(Client client, Place look, BiConsumer<Place, Figure> done)
    {
        this.client = client;
        this.look = look;
        this.done = done;
    }

    /** One tick's work. True when finished, with or without a figure. */
    boolean work()
    {
        try
        {
            if (model == null && !gather())
            {
                if (++tries <= TRIES) return false;
                done.accept(look, null);
                return true;
            }
            boolean smooth = move != null && move.isMayaAnim();
            int moments = move == null ? 1 : smooth ? Math.max(1, move.getNumFrames() / PACE) : move.getNumFrames();
            int pace = smooth ? PACE : 1;
            if (!awake)
            {
                // Until its movement is there, the game leaves a shape exactly as it was put together.
                awake = move == null || !still(pose(0)) || !still(pose(moments / 2 * pace)) || ++rests > REST;
                if (!awake) return false;
                rests = 0;
            }
            for (int i = 0; i < BATCH && next < moments; i++, next++)
            {
                Model posed = move == null ? model : pose(next * pace);
                if (move != null && rests < BLINK && still(posed))
                {
                    rests++;
                    return false;
                }
                int ticks = move == null || smooth ? PACE : move.getFrameLengths()[next];
                poses.add(new Figure.Pose(corners(posed), clear(posed), ticks));
            }
            if (next < moments) return false;
            byte[] order = model.getFaceRenderPriorities();
            done.accept(look, new Figure(model.getFaceIndices1().clone(), model.getFaceIndices2().clone(), model.getFaceIndices3().clone(),
                paint[0], paint[1], paint[2], order == null ? null : order.clone(), poses.toArray(new Figure.Pose[0])));
        }
        catch (RuntimeException unavailable)
        {
            // The painted portrait stays.
            done.accept(look, null);
            org.slf4j.LoggerFactory.getLogger(Sculptor.class).debug("Feral Activity could not read the shape of {}", look.name, unavailable);
        }
        return true;
    }

    /** Put the parts together, in this boss's own colours. False while the game is still fetching one. */
    private boolean gather()
    {
        npc = client.getNpcDefinition(look.npc);
        int[] ids = npc == null ? null : npc.getModels();
        if (ids == null || ids.length == 0) throw new IllegalStateException("No model for " + look.npc);
        ModelData[] parts = new ModelData[ids.length];
        boolean all = true;
        for (int i = 0; i < ids.length; i++)
        {
            parts[i] = client.loadModelData(ids[i]);
            all &= parts[i] != null;
        }
        if (!all) return false;
        ModelData whole = (parts.length == 1 ? parts[0].shallowCopy() : client.mergeModels(parts)).cloneColors();
        short[] from = npc.getColorToReplace(), to = npc.getColorToReplaceWith();
        if (from != null && to != null) for (int i = 0; i < Math.min(from.length, to.length); i++) whole.recolor(from[i], to[i]);
        model = whole.light(LIGHT + look.ambient, CONTRAST + look.contrast, X, Y, Z);
        move = look.stand < 0 ? null : client.loadAnimation(look.stand);
        if (move != null && move.getNumFrames() <= 0) move = null;
        paint = colours(model);
        return true;
    }

    private Model pose(int frame)
    {
        return client.applyTransformations(model, move, frame, null, 0);
    }

    private boolean still(Model posed)
    {
        return same(posed.getVerticesX(), model.getVerticesX()) && same(posed.getVerticesY(), model.getVerticesY()) &&
            same(posed.getVerticesZ(), model.getVerticesZ());
    }

    private boolean same(float[] a, float[] b)
    {
        int n = model.getVerticesCount();
        return a == b || Arrays.equals(a, 0, n, b, 0, n);
    }

    private short[] corners(Model posed)
    {
        int n = posed.getVerticesCount(), wide = npc.getWidthScale(), tall = npc.getHeightScale();
        float[] x = posed.getVerticesX(), y = posed.getVerticesY(), z = posed.getVerticesZ();
        short[] at = new short[n * 3];
        for (int v = 0, i = 0; v < n; v++)
        {
            at[i++] = fit(x[v] * wide / 128);
            at[i++] = fit(y[v] * tall / 128);
            at[i++] = fit(z[v] * wide / 128);
        }
        return at;
    }

    private static short fit(float v)
    {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(v)));
    }

    private static byte[] clear(Model posed)
    {
        byte[] clear = posed.getFaceTransparencies();
        return clear == null ? null : clear.clone();
    }

    /** The light the game put on every corner. Textured faces take the average colour of their texture. */
    private int[][] colours(Model lit)
    {
        int n = lit.getFaceCount();
        int[][] all = {lit.getFaceColors1().clone(), lit.getFaceColors2().clone(), lit.getFaceColors3().clone()};
        short[] cloth = lit.getFaceTextures();
        if (cloth != null) for (int i = 0; i < n; i++)
        {
            if (cloth[i] == -1) continue;
            int average = client.getTextureProvider().getDefaultColor(cloth[i]) & 0xffff;
            for (int[] corner : all)
                if (corner[i] >= 0) corner[i] = average & 0xff80 | Math.max(2, Math.min(126, (average & 127) * corner[i] >> 7));
        }
        return all;
    }
}
