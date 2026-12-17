package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.TrashPandaConfig;
import com.feralenterprises.trashpanda.TrashPandaPlugin;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/** A small box on the game screen with the current activity and its rates. */
public class ActivityOverlay extends OverlayPanel
{
	private final TrashPandaPlugin plugin;
	private final TrashPandaConfig config;

	@Inject
	ActivityOverlay(TrashPandaPlugin plugin, TrashPandaConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Session s = plugin.getLive();
		if (!config.showOverlay() || s == null)
		{
			return null;
		}
		long len = Math.max(1, s.duration());
		panelComponent.getChildren().add(TitleComponent.builder().text(s.getLabel()).color(Art.GOLD).build());
		line("Time", Ui.time(s.duration()));
		if (s.totalXp() > 0)
		{
			line("XP", Ui.num(s.totalXp()) + " (" + Ui.rate(s.totalXp(), len) + ")");
		}
		if (s.getKind() != Kind.SKILLING)
		{
			line("Kills", Ui.exact(s.getKills()) + " (" + Ui.rate(s.getKills(), len) + ")");
		}
		if (s.getValue() > 0)
		{
			line(s.getKind() == Kind.SKILLING ? "Value" : "Loot", Ui.num(s.getValue()) + " (" + Ui.rate(s.getValue(), len)
				+ ")");
		}
		if (!s.getDrops().isEmpty())
		{
			line("Uniques", String.valueOf(s.getDrops().size()));
		}
		return super.render(graphics);
	}

	private void line(String left, String right)
	{
		panelComponent.getChildren().add(LineComponent.builder().left(left).right(right).rightColor(Art.TEXT).build());
	}
}
