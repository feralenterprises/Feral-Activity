package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.Presentation;
import java.awt.Color;
import java.util.Locale;
import java.util.function.ToLongFunction;

/** Compare elapsed rates only when both samples are long enough and have matching activity keys. */
final class Pace
{
    final String unit, value, note;
    final Color color;

    private Pace(String unit, String value, String note, Color color)
    {
        this.unit = unit;
        this.value = value;
        this.note = note;
        this.color = color;
    }

    String hint()
    {
        return value + " " + unit + " · " + note + ". Elapsed time includes banking and travel.";
    }

    static Pace of(Session s, Presentation type, Character data)
    {
        String unit = "XP / hour";
        ToLongFunction<Session> count = Session::totalXp;
        if (type == Presentation.AGILITY)
        {
            unit = "Laps / hour";
            count = Session::getLaps;
        }
        else if (type == Presentation.BOSS || type == Presentation.SLAYER ||
            type == Presentation.COMBAT && s.getKills() > 0)
        {
            unit = "Kills / hour";
            count = Session::getKills;
        }
        Long rate = Ui.perHour(count.applyAsLong(s), s.elapsed());
        if (rate == null) return new Pace(unit, "-", "Rates appear after 30 seconds", Art.MUTED);
        String value = Ui.num(rate);
        if (s.getKey() != null && !s.getKey().isBlank())
        {
            for (int i = data.getSessions().size() - 1; i >= 0; i--)
            {
                Session old = data.getSessions().get(i);
                if (!s.getKey().equals(old.getKey()) || old.getKind() != s.getKind()
                    || old.getEnd() > s.getStart() || old.getStart() >= s.getStart()
                    || Presentation.of(old) != type) continue;
                if (old.elapsed() < 300_000 || s.elapsed() < 300_000)
                    return new Pace(unit, value, "No trip to compare with yet", Art.MUTED);
                long previous = count.applyAsLong(old);
                if (previous <= 0) break;
                double ratio = count.applyAsLong(s) * (double) old.elapsed() / (previous * (double) s.elapsed());
                long change = Math.round((ratio - 1) * 100);
                long prior = Ui.perHour(previous, old.elapsed());
                String delta = change == 0 ? "Even" : String.format(Locale.ROOT, "%+d%%", change);
                return new Pace(unit, value, "Last trip " + Ui.num(prior) + "/h  ·  " + delta,
                    change == 0 ? Art.MUTED : change > 0 ? Art.GREEN : Art.RED);
            }
        }
        String note = s.getTrips() > 0 ? Ui.time(s.elapsed() / s.getTrips()) + " per trip" : Ui.num(s.totalXp()) + " XP gained";
        return new Pace(unit, value, note, Art.MUTED);
    }
}
