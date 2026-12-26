package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.store.Records.Boss;
import javax.swing.JComponent;

final class TeamView
{
	private TeamView() {}

	static void summary(JComponent card, String name, Boss b, boolean detail)
	{
		if (!TeamOdds.supported(name)) return;
		TeamOdds t = b.getTeamOdds();
		if (t != null && t.getLast() != null)
		{
			TeamOdds.Kill k = t.getLast();
			double last = k.share(name);
			card.add(Ui.row("Last share (est.)", last < 0 ? "Unknown" : share(last), Art.GOLD));
			double mean = t.averageShare(name);
			if (mean >= 0) card.add(Ui.row("Avg. share (est.)", share(mean), Art.TEXT));
			if (detail)
			{
				String parts = TeamOdds.HUEY.equals(name) ? "Body / head + tail"
					: TeamOdds.NEX.equals(name) ? "Nex / adds" : "Shield / totems";
				if (k.getDirect() + k.getSecondary() > 0)
					card.add(Ui.row(parts, Ui.exact(k.getDirect()) + " / " + Ui.exact(k.getSecondary()), Art.TEXT));
				if (k.getTeam() > 0) card.add(Ui.row("Team size", Ui.exact(k.getTeam()), Art.TEXT));
				if (k.isMvp()) card.add(Ui.row("Last kill", "MVP", Art.GOLD));
				if (k.isPenalty()) card.add(Ui.wrap("Reduced rewards reported.", Art.small(), Art.MUTED));
			}
		}
		int old = TeamOdds.prior(b);
		if (old > 0 && (detail || TeamOdds.HUEY.equals(name)))
		{
			String msg = TeamOdds.HUEY.equals(name)
				? " older kills at 5% weight. Extra pet penalty assumed."
				: " older kills without damage data excluded from unique odds.";
			card.add(Ui.wrap(Ui.exact(old) + msg, Art.small(), Art.MUTED));
		}
		if (detail) card.add(Ui.wrap("Point at a drop for your odds, or click it for its Wiki page. Missed hits can affect the odds.",
			Art.small(), Art.MUTED));
	}

	private static String share(double p)
	{
		return String.format("%.1f%%", p * 100);
	}

	private static String rate(double p)
	{
		return p == 0 ? "0%" : "1 in " + Ui.exact(Math.round(1 / p));
	}

	static void add(StringBuilder tip, String name, Boss boss, Drop drop)
	{
		if (!TeamOdds.supported(name)) return;
		TeamOdds.Estimate estimate = TeamOdds.estimate(name, boss, drop);
		if (estimate.getSamples() == 0)
		{
			tip.append("<br>Personal odds unavailable");
			return;
		}
		tip.append("<br><b>Estimated personal odds</b>");
		if (estimate.getLatest() >= 0) tip.append("<br>Last kill · ").append(rate(estimate.getLatest()));
		tip.append("<br>Average · ").append(rate(estimate.getAverage()));
		tip.append("<br>At least one over ").append(Ui.exact(estimate.getSamples()))
			.append(" kills · ").append(UniqueGrid.html(Ui.percent(estimate.getAtLeastOne())));
		if (estimate.getAssumed() > 0)
		{
			tip.append("<br>").append(Ui.exact(estimate.getAssumed())).append(" at assumed minimum");
		}
		int missing = boss.kc() - estimate.getSamples();
		if (missing > 0) tip.append("<br>").append(Ui.exact(missing)).append(" unknown kills omitted");
	}
}
