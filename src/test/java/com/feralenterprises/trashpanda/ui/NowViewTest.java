package com.feralenterprises.trashpanda.ui;

import static org.junit.Assert.*;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.google.gson.Gson;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.BeforeClass;
import org.junit.Test;

public class NowViewTest
{
    private static DropTable drops;

    @BeforeClass
    public static void load() throws Exception
    {
        Gson gson = new Gson();
        drops = DropTable.load(gson);
        Art.load();
        Theme.load(drops);
    }

    private static Session fighting()
    {
        Session s = new Session();
        s.setKind(Kind.BOSS);
        s.setEncounter("King Black Dragon");
        s.setLabel("King Black Dragon");
        s.setStart(System.currentTimeMillis() - 36_000);
        s.setEnd(System.currentTimeMillis());
        s.getXp().put("Ranged", 400L);
        return s;
    }

    @Test
    public void suppliesWithMoreClosedDoNotInterruptTheKbdPanel() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            AtomicInteger lookups = new AtomicInteger();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> lookups.incrementAndGet(), id -> false);
            Character account = new Character();
            Session s = fighting();
            view.show(s, State.ACTIVE, Map.of("Ranged", 12_050_000L), account);
            int cards = view.component().getComponentCount();
            assertTrue(cards > 3);
            s.getUsed().put(385, 1L);
            s.setCost(7560);
            for (int i = 0; i < 8; i++)
            {
                view.show(s.copy(), State.ACTIVE, Map.of("Ranged", 12_050_000L), account);
                assertNotNull(view.hero());
                assertEquals(cards, view.component().getComponentCount());
            }
            assertEquals(0, lookups.get());
        });
    }

    @Test
    public void lootDetailFailureKeepsTheKbdHeroAndRecoversAndLogoutClearsIt() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            AtomicInteger lookups = new AtomicInteger();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id ->
            {
                if (lookups.getAndIncrement() == 0)
                {
                    throw new AssertionError("Simulated failed item detail");
                }
                return -1L; // No cached unit price yet, but the rest of the card should still render.
            }, id -> false);
            Session s = fighting();
            Character account = new Character();
            view.show(s, State.ACTIVE, Map.of(), account);
            s.setKills(1);
            s.getItems().put(995, 100L);
            view.show(s, State.ACTIVE, Map.of(), account);
            assertSame(view.hero(), view.component().getComponent(0));
            assertEquals(3, view.component().getComponentCount());
            view.show(s, State.ACTIVE, Map.of(), account);
            assertSame(view.hero(), view.component().getComponent(0));
            assertTrue(view.component().getComponentCount() > 3);
            view.show(null, State.PAUSED, Map.of(), null);
            assertNull(view.hero());
            assertEquals(1, view.component().getComponentCount());
        });
    }

    @Test
    public void uniquesAppearWithoutStarsAndStillUpdateWhileHidden() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            Runnable refresh = () -> view.show(s.copy(), State.ACTIVE, Map.of(), account);
            view.onRedraw(refresh);
            refresh.run();
            assertTrue(account.getTargets().isEmpty());
            assertNotNull(findTooltip(view.component(), "Dragon pickaxe"));
            assertNotNull(findTooltip(view.component(), "Draconic visage"));
            click(findLabel(view.component(), "▾ Uniques"));
            assertNull(findTooltip(view.component(), "Draconic visage"));
            assertNotNull(view.hero());

            int visage = drops.find("King Black Dragon").get().getDrops().stream()
                .filter(d -> d.getName().equals("Draconic visage")).findFirst().get().getId();
            com.feralenterprises.trashpanda.store.Records.Drop d = new com.feralenterprises.trashpanda.store.Records.Drop();
            d.setItemId(visage);
            d.setQuantity(1);
            account.boss("King Black Dragon").getDrops().add(d);
            refresh.run();
            assertNull(findTooltip(view.component(), "Draconic visage"));
            click(findLabel(view.component(), "▸ Uniques"));
            assertNotNull(findTooltip(view.component(), "Draconic visage"));
            assertNotNull(findTooltip(view.component(), "1 account-wide"));
            assertNotNull(findTooltip(view.component(), "1 seen here"));
        });
    }

    @Test
    public void bossDetailHasNoTrackMissingButton() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            BossesView view = new BossesView(null, drops, (boss, id, add) -> { });
            Character account = new Character();
            account.boss("King Black Dragon").setGameKc(112);
            account.getSharedUniques().put(11920, new com.feralenterprises.trashpanda.store.Records.UniqueSnapshot(3, 100));
            view.show(account);
            assertNull(findLabel(view.component(), "Luck across your bosses"));
            view.select("King Black Dragon");
            assertNotNull(findTooltip(view.component(), "Dragon pickaxe"));
            assertNull(findLabel(view.component(), "Track missing drops"));
            assertNull(findLabel(view.component(), "Your luck"));
            assertNotNull(findTooltip(view.component(), "3 account-wide"));
            assertNotNull(findTooltip(view.component(), "0 seen here"));
        });
    }

    private static javax.swing.JComponent findTooltip(java.awt.Component c, String text)
    {
        if (c instanceof javax.swing.JComponent)
        {
            javax.swing.JComponent j = (javax.swing.JComponent) c;
            if (j.getToolTipText() != null && j.getToolTipText().contains(text))
            {
                return j;
            }
            for (java.awt.Component child : j.getComponents())
            {
                javax.swing.JComponent found = findTooltip(child, text);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static javax.swing.JLabel findLabel(java.awt.Component c, String text)
    {
        if (c instanceof javax.swing.JLabel && text.equalsIgnoreCase(((javax.swing.JLabel) c).getText()))
        {
            return (javax.swing.JLabel) c;
        }
        if (c instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) c).getComponents())
            {
                javax.swing.JLabel found = findLabel(child, text);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void click(javax.swing.JLabel label)
    {
        assertNotNull(label);
        java.awt.event.MouseEvent click = new java.awt.event.MouseEvent(label,
            java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 1, 1, 1, false);
        for (java.awt.event.MouseListener listener : label.getMouseListeners())
        {
            listener.mouseClicked(click);
        }
    }

    @Test
    public void repeatedIdleFramesKeepTheSameCardsAndChangesShowOnTheNextFrame() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            long now = System.currentTimeMillis();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            Map<String, Long> xp = Map.of("Ranged", 12_050_000L);
            view.show(s.copy(), State.ACTIVE, xp, account, now);
            javax.swing.JComponent original = view.hero();
            assertNotNull(original);
            for (int i = 1; i <= 50; i++)
            {
                view.show(s.copy(), State.ACTIVE, xp, account, now + i * 1200L);
                assertSame(original, view.hero());
            }

            s.getXp().merge("Ranged", 25L, Long::sum);
            view.show(s.copy(), State.ACTIVE, xp, account, now + 61_000);
            javax.swing.JComponent afterXp = view.hero();
            assertNotSame(original, afterXp);
            s.setKills(1);
            view.show(s.copy(), State.ACTIVE, xp, account, now + 61_600);
            javax.swing.JComponent afterKill = view.hero();
            assertNotSame(afterXp, afterKill);
            view.show(s.copy(), State.BANKING, xp, account, now + 62_800);
            assertNotSame(afterKill, view.hero());
        });
    }

    @Test
    public void celebrationExpiresEvenWithoutANewGameplayEvent() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            s.getXp().clear(); // Keep the XP bars out of it. They change on their own clock.
            long now = System.currentTimeMillis();
            com.feralenterprises.trashpanda.store.Records.Drop drop = new com.feralenterprises.trashpanda.store.Records.Drop();
            drop.setTime(now);
            drop.setKc(97);
            drop.setName("Draconic visage");
            drop.setItemId(11286);
            s.getDrops().add(drop);
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            view.show(s.copy(), State.ACTIVE, Map.of(), account, now);
            javax.swing.JComponent during = view.hero();
            assertNull(findLabel(view.component(), "This session"));
            view.show(s.copy(), State.ACTIVE, Map.of(), account, now + NowView.CELEBRATE_MS - 1);
            assertSame(during, view.hero());
            view.show(s.copy(), State.ACTIVE, Map.of(), account, now + NowView.CELEBRATE_MS);
            assertNotSame(during, view.hero());
            assertNull(findLabel(view.component(), "This session"));
            assertNotNull(findTooltip(view.component(), "This trip: 1"));
        });
    }

    @Test
    public void bothViewsSeparateReportedAccountTotalFromObservedBossDrops() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            com.feralenterprises.trashpanda.odds.DropTable.Drop item = drops.find("King Black Dragon").get().getDrops()
                .stream().filter(d -> d.getName().equals("Dragon pickaxe")).findFirst().get();
            for (int i = 0; i < 3; i++)
            {
                com.feralenterprises.trashpanda.store.Records.Drop d = new com.feralenterprises.trashpanda.store.Records.Drop();
                d.setItemId(item.getId());
                d.setQuantity(1);
                d.setManual(i < 2);
                account.boss("King Black Dragon").getDrops().add(d);
            }
            NowView now = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            now.show(fighting(), State.ACTIVE, Map.of(), account);
            assertNotNull(findTooltip(now.component(), "3 account-wide"));
            assertNotNull(findTooltip(now.component(), "1 seen here"));

            BossesView boss = new BossesView(null, drops, (name, id, add) -> { });
            boss.show(account);
            boss.select("King Black Dragon");
            assertNotNull(findTooltip(boss.component(), "3 account-wide"));
            assertNotNull(findTooltip(boss.component(), "1 seen here"));
            assertNotNull(findTooltip(boss.component(), item.rateText()));
            assertNull(findLabel(now.component(), "Dragon pickaxe"));
            assertNull(findLabel(boss.component(), "Dragon pickaxe"));
            javax.swing.JComponent sprite = findTooltip(boss.component(), item.getName());
            assertEquals(item.getName(), sprite.getAccessibleContext().getAccessibleName());
            assertTrue(sprite.getMouseListeners().length >= 1);
            java.awt.Container grid = sprite.getParent();
            grid.setSize(153, grid.getPreferredSize().height);
            grid.doLayout();
            assertTrue(sprite.getWidth() <= 36);
            assertTrue(grid.getComponentCount() >= 4);
            for (java.awt.Component tile : grid.getComponents())
            {
                assertTrue(tile.getBounds().getMaxX() <= grid.getWidth());
            }
        });
    }

    @Test
    public void oneIconPerPotionShowsDosesAndDoesNotRepeatLegacyStrengths() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            s.setCost(5000);
            s.getPotionDoses().put("Prayer potion", 5L);
            s.getPotionDoses().put("Super restore", 1L);
            s.getUsed().put(143, 1L);
            s.getUsed().put(141, 2L);
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1,
                id -> id == 143 || id == 141);
            Runnable render = () -> view.show(s.copy(), State.ACTIVE, Map.of(), account);
            view.onRedraw(render);
            render.run();
            assertNotNull("the cost is there before anything is opened", findLabel(view.component(), Ui.gp(5000)));
            assertTrue(SessionOutputChecks.press(view.component(), "Supplies used (est.)"));
            assertNull(findLabel(view.component(), "Prayer potion"));
            assertNull(findLabel(view.component(), "Super restore"));
            assertTrue(findTooltip(view.component(), "Prayer potion").getToolTipText().contains("5 doses used"));
            assertTrue(findTooltip(view.component(), "Super restore").getToolTipText().contains("1 dose used"));
            assertEquals(143, PotionSprite.oneDose("Prayer potion"));
            assertEquals(3030, PotionSprite.oneDose("Super restore"));
            assertEquals(2458, PotionSprite.oneDose("Antifire potion"));
            assertEquals(21987, PotionSprite.oneDose("Super antifire potion"));
            assertNull(findLabel(view.component(), "Prayer potion(1)"));
        });
    }

    @Test
    public void aMissingUniqueSpriteUsesTheSameBrightnessAsAnObtainedSprite() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            java.awt.image.BufferedImage sprite = new java.awt.image.BufferedImage(12, 12,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
            sprite.setRGB(6, 6, 0xfff21da8);
            for (int quantity : new int[]{0, 3})
            {
                javax.swing.JLabel tile = (javax.swing.JLabel) UniqueGrid.slot(null, 11286,
                    "Draconic visage", quantity, "Draconic visage");
                tile.setIcon(new javax.swing.ImageIcon(sprite));
                tile.setSize(36, 36);
                java.awt.image.BufferedImage rendered = new java.awt.image.BufferedImage(36, 36,
                    java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D g = rendered.createGraphics();
                tile.paint(g);
                g.dispose();
                assertEquals(0xfff21da8, rendered.getRGB(18, 18));
            }
        });
    }

    @Test
    public void unfoughtBossesAppearWithoutAFilterToggle() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            BossesView view = new BossesView(null, drops, (boss, id, add) -> { });
            view.show(new Character());
            for (com.feralenterprises.trashpanda.odds.DropTable.Encounter e : drops.getEncounters())
            {
                assertNotNull(e.getEncounter(), findTooltip(view.component(), e.getEncounter() + " · "));
            }
        });
    }

    private static java.util.List<Ui.Bar> bars(java.awt.Container c)
    {
        java.util.List<Ui.Bar> found = new java.util.ArrayList<>();
        for (java.awt.Component child : c.getComponents())
        {
            if (child instanceof Ui.Bar) found.add((Ui.Bar) child);
            else if (child instanceof java.awt.Container) found.addAll(bars((java.awt.Container) child));
        }
        return found;
    }

    private static java.awt.image.BufferedImage paint(Ui.Bar bar)
    {
        bar.setSize(200, 16);
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(200, 16, java.awt.image.BufferedImage.TYPE_INT_RGB);
        bar.paint(image.getGraphics());
        return image;
    }

    @Test
    public void barsGlowWhileGainingAndTurnGrayAfterAMinuteOrAPause() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            s.getXp().put("Slayer", 100L);
            Map<String, Long> total = Map.of("Ranged", 12_050_000L, "Slayer", 6_000_000L);
            long now = s.getEnd();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            view.show(s.copy(), State.ACTIVE, total, account, now);
            assertTrue(bars(view.component()).stream().allMatch(b -> b.glow == Ui.Glow.GAINING));
            s.getXp().merge("Ranged", 50L, Long::sum);
            view.show(s.copy(), State.ACTIVE, total, account, now + 50_000);
            view.show(s.copy(), State.ACTIVE, total, account, now + 70_000);
            assertEquals(java.util.List.of(Ui.Glow.GAINING, Ui.Glow.IDLE),
                bars(view.component()).stream().map(b -> b.glow).collect(java.util.stream.Collectors.toList()));
            view.show(s.copy(), State.PAUSED, total, account, now + 71_000);
            assertTrue(bars(view.component()).stream().allMatch(b -> b.glow == Ui.Glow.IDLE));

            java.awt.Color gray = new java.awt.Color(paint(bars(view.component()).get(0)).getRGB(8, 8));
            assertTrue(gray.toString(), Math.max(gray.getRed(), Math.max(gray.getGreen(), gray.getBlue()))
                - Math.min(gray.getRed(), Math.min(gray.getGreen(), gray.getBlue())) < 40);
        });
        assertEquals(0, Ui.Bar.sweep(0), 0);
        assertEquals(0.5, Ui.Bar.sweep(900), 0.001);
        assertEquals("rests between passes", -1, Ui.Bar.sweep(2_500), 0);
    }

    @Test
    public void deathsShowOnlyWhenThereAreSome() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Character account = new Character();
            Session s = fighting();
            NowView view = new NowView(null, new net.runelite.client.game.SkillIconManager(), drops, id -> -1, id -> false);
            view.show(s.copy(), State.ACTIVE, Map.of(), account);
            assertNull(findLabel(view.component(), "Deaths"));
            s.setDeaths(1);
            view.show(s.copy(), State.ACTIVE, Map.of(), account);
            assertNotNull(findLabel(view.component(), "Deaths"));
        });
    }
}
