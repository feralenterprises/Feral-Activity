package com.feralenterprises.trashpanda.ui;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.SoundEffectID;
import net.runelite.client.callback.ClientThread;

/**
 * Asks the running game for its interface pieces and the shapes of its bosses, for one panel. They come out of the player's
 * own copy of the game, a few at a time, and never leave memory.
 */
public final class Dresser
{
    private final Client client;
    private final ClientThread thread;
    private final TrashPandaPanel panel;
    private final BooleanSupplier sound;
    private volatile boolean done;

    public Dresser(Client client, ClientThread thread, TrashPandaPanel panel, BooleanSupplier sound)
    {
        this.client = client;
        this.thread = thread;
        this.panel = panel;
        this.sound = sound;
    }

    /** Swing thread. */
    public void start()
    {
        if (done) return;
        panel.connect(this::click, this::sculpt);
        List<Integer> wanted = new ArrayList<>(Stone.wanted());
        int[] rounds = {0};
        thread.invokeLater(() ->
        {
            if (done) return true;
            if (!ready()) return false;
            Map<Integer, BufferedImage> found = new HashMap<>();
            for (int i = wanted.size() - 1; i >= 0 && found.size() < 60; i--)
            {
                BufferedImage piece = piece(wanted.get(i));
                if (piece == null) continue;
                found.put(wanted.remove(i), piece);
            }
            if (!found.isEmpty()) hand(() -> panel.art(found));
            // Pieces this game version does not have are given up after a while.
            return wanted.isEmpty() || found.isEmpty() && ++rounds[0] > 500;
        });
    }

    /** Stop asking, and let go of everything that came from the game. */
    public void stop()
    {
        done = true;
        if (SwingUtilities.isEventDispatchThread()) panel.dispose();
        else SwingUtilities.invokeLater(panel::dispose);
    }

    private void hand(Runnable to)
    {
        SwingUtilities.invokeLater(() -> { if (!done) to.run(); });
    }

    private boolean ready()
    {
        return client.getGameState().getState() >= GameState.LOGIN_SCREEN.getState();
    }

    private void sculpt(Place place)
    {
        Sculptor sculptor = new Sculptor(client, place, (boss, figure) -> hand(() -> panel.shape(boss, figure)));
        thread.invokeLater(() -> done || ready() && sculptor.work());
    }

    /** The game's own click. It follows the player's sound volume. */
    private void click()
    {
        if (!sound.getAsBoolean()) return;
        thread.invokeLater(() ->
        {
            if (!done && client.getGameState() == GameState.LOGGED_IN) client.playSoundEffect(SoundEffectID.INTERFACE_SELECT1);
        });
    }

    /** One picture on its whole canvas. The game stores them without their empty edges. */
    private BufferedImage piece(int id)
    {
        SpritePixels[] all = client.getSprites(client.getIndexSprites(), id, 0);
        if (all == null || all.length == 0 || all[0] == null || all[0].getWidth() <= 0 || all[0].getHeight() <= 0) return null;
        SpritePixels cut = all[0];
        BufferedImage whole = new BufferedImage(Math.max(cut.getMaxWidth(), cut.getOffsetX() + cut.getWidth()),
            Math.max(cut.getMaxHeight(), cut.getOffsetY() + cut.getHeight()), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = whole.createGraphics();
        g.drawImage(cut.toBufferedImage(), cut.getOffsetX(), cut.getOffsetY(), null);
        g.dispose();
        return whole;
    }
}
