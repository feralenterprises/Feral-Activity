package com.feralenterprises.trashpanda.tracker;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/** Reconciles dose changes for completed, drinkable potions, without confusing vial strengths with consumption. */
public final class PotionDoses
{
    private static final int EMPTY_VIAL = 229;
    private static final Pattern DOSED_NAME = Pattern.compile("^(.+?)\\s*\\(([1-4])\\)$");

    private PotionDoses() { }

    @Value
    public static class Vial
    {
        String family;
        int doses;
        int iconId;

        public Vial(String family, int doses)
        {
            this(family, doses, 0);
        }

        public Vial(String family, int doses, int iconId)
        {
            this.family = family;
            this.doses = doses;
            this.iconId = iconId;
        }
    }

    @Value
    public static class Usage
    {
        long doses;
        long cost;
        int iconId;
    }

    public static Vial identify(String name)
    {
        Matcher m = DOSED_NAME.matcher(name == null ? "" : name);
        return m.matches() ? new Vial(m.group(1), Integer.parseInt(m.group(2))) : null;
    }

    /** Repacking the same liquid into other strengths is neither production nor consumption.
     * Match each family separately so an unrelated sip or a genuine product survives the update. */
    public static void removeDecants(Map<Integer, Long> delta, IntFunction<Vial> identify)
    {
        if (delta.size() < 2 || delta.values().stream().noneMatch(q -> q < 0)
            || delta.values().stream().noneMatch(q -> q > 0))
        {
            return;
        }
        Map<Integer, Vial> vials = new HashMap<>();
        Map<String, Long> balance = new HashMap<>();
        delta.forEach((id, amount) ->
        {
            Vial vial = identify.apply(id);
            if (vial != null)
            {
                vials.put(id, vial);
                balance.merge(vial.family, amount * vial.doses, Long::sum);
            }
        });
        long bottles = 0;
        for (Map.Entry<Integer, Vial> entry : vials.entrySet())
        {
            if (balance.get(entry.getValue().family) == 0L)
            {
                bottles += delta.remove(entry.getKey());
            }
        }
        // Extra vials are returned when combining potions and used when splitting them.
        long empty = delta.getOrDefault(EMPTY_VIAL, 0L);
        if ((empty > 0 && bottles < 0) || (empty < 0 && bottles > 0))
        {
            long left = empty > 0 ? Math.max(0, empty + bottles) : Math.min(0, empty + bottles);
            if (left == 0)
            {
                delta.remove(EMPTY_VIAL);
            }
            else
            {
                delta.put(EMPTY_VIAL, left);
            }
        }
    }

    /** Removes drinkable potion variants from a combat inventory delta and returns only evidenced doses used. */
    public static Map<String, Usage> take(Map<Integer, Long> delta, IntFunction<Vial> identify,
        IntToLongFunction price, int lastDoseClicked)
    {
        Map<String, Change> changes = new LinkedHashMap<>();
        long emptyVials = Math.max(0, delta.getOrDefault(EMPTY_VIAL, 0L));
        delta.remove(EMPTY_VIAL); // empty glass is not a consumable in a fight
        delta.entrySet().removeIf(e ->
        {
            Vial vial = identify.apply(e.getKey());
            if (vial == null)
            {
                return false;
            }
            Change group = changes.computeIfAbsent(vial.family, k -> new Change());
            long n = e.getValue();
            group.net += n * vial.doses;
            if (vial.iconId > 0 || vial.doses == 1)
            {
                group.iconId = vial.doses == 1 ? e.getKey() : vial.iconId;
            }
            if (n < 0)
            {
                group.removed.put(e.getKey(), new Loss(vial.doses, -n));
            }
            else
            {
                group.gained[vial.doses] += n;
            }
            return true;
        });

        Map<String, Usage> result = new LinkedHashMap<>();
        // Empty glass alone only identifies the potion if exactly one family lost a one-dose vial.
        long finalFamilies = changes.values().stream().filter(c -> c.net < 0 &&
            c.removed.values().stream().anyMatch(l -> l.strength == 1)).count();
        for (Map.Entry<String, Change> e : changes.entrySet())
        {
            Change c = e.getValue();
            long remaining = -c.net;
            if (remaining <= 0)
            {
                continue; // no liquid lost: gear swaps, adds, and dose-neutral decanting
            }
            long used = 0;
            long cost = 0;
            for (Map.Entry<Integer, Loss> entry : c.removed.entrySet())
            {
                Loss loss = entry.getValue();
                int id = entry.getKey();
                long n;
                if (loss.strength > 1)
                {
                    n = Math.min(remaining, Math.min(loss.count, c.gained[loss.strength - 1]));
                    c.gained[loss.strength - 1] -= n;
                }
                else
                {
                    n = Math.min(remaining, Math.min(loss.count,
                        Math.max(id == lastDoseClicked ? 1 : 0, finalFamilies == 1 ? emptyVials : 0)));
                    emptyVials = Math.max(0, emptyVials - n);
                }
                if (n > 0)
                {
                    used += n;
                    remaining -= n;
                    cost += Math.round(Math.max(0, price.applyAsLong(id)) * (double) n / loss.strength);
                }
            }
            if (used > 0)
            {
                result.put(e.getKey(), new Usage(used, cost, c.iconId));
            }
        }
        return result;
    }

    private static final class Change
    {
        private long net;
        private int iconId;
        private final long[] gained = new long[5];
        private final Map<Integer, Loss> removed = new HashMap<>();
    }

    @Value
    private static class Loss
    {
        int strength;
        long count;
    }
}
