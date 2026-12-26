package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

import static org.junit.Assert.*;

public class KrakenTest
{
	private static final int POOL = NpcID.SLAYER_KRAKEN_BOSS_WHIRLPOOL;
	private static final int SMALL = NpcID.SLAYER_KRAKEN_BOSS_TENTACLE_WHIRLPOOL;
	private static final int ARM = NpcID.SLAYER_KRAKEN_BOSS_TENTACLE;
	private static final int BOSS = NpcID.SLAYER_KRAKEN_BOSS;
	private static final int EXPLOSIVE = ItemID.FISHING_EXPLOSIVE;
	private static final int UNIQUE = 12004;

	private Sim player()
	{
		return new Sim().login(new Character(), Map.of("Magic", 2000, "Hitpoints", 1000, "Slayer", 500),
			Map.of(EXPLOSIVE, 3L, 385, 4L));
	}

	@Test
	public void fourPoolsAndMorphStayOnOneBoss()
	{
		Sim s = player();
		s.service.slayer(65);
		long start = s.now;
		for (int i = 0; i < 4; i++)
		{
			s.service.npcTarget(SMALL, "Whirlpool", s.now);
			s.gain("Magic", 20);
			s.pass(1800);
			s.service.npcEngagement(ARM, "Enormous Tentacle", s.now);
			assertEquals("boss:Kraken", s.live().getKey());
		}
		s.service.npcLoot(ARM, "Enormous Tentacle", Map.of(995, 9L), s.now);
		s.service.npcLoot(SMALL, "Whirlpool", Map.of(995, 9L), s.now);
		s.service.npcTarget(POOL, "Whirlpool", s.now);
		s.item(385, -1);
		for (int i = 0; i < 35; i++)
		{
			s.pass(600);
			s.service.npcEngagement(BOSS, null, s.now);
		}
		assertFalse(s.service.tracker().paused());
		assertEquals(0, s.live().getKills());
		assertTrue(s.live().getItems().isEmpty());
		s.gain("Magic", 110);
		s.gain("Hitpoints", 30);
		s.gain("Slayer", 255);
		s.service.slayer(64);
		s.service.npcLoot(POOL, "Whirlpool", Map.of(UNIQUE, 1L), s.now);
		s.pass(600);
		s.chat("Your Kraken kill count is: <col=ff0000>1,240</col>.");
		s.chat("Your Kraken kill count is: 1,240.");
		assertEquals(1, s.live().getKills());
		assertEquals(1, s.data().boss("Kraken").getTrackedKills());
		assertEquals(1240, s.data().boss("Kraken").kc());
		assertEquals(1, s.live().getDrops().size());
		assertEquals(1240, s.live().getDrops().get(0).getKc());
		assertEquals(1, s.data().boss("Kraken").getDrops().size());
		assertEquals(64, s.live().getSlayerLeft());
		assertEquals(475, s.live().totalXp());
		assertEquals(Map.of(385, 1L), s.live().getUsed());
		assertEquals(start, s.live().getStart());
		assertTrue(s.data().getSessions().isEmpty());
	}

	@Test
	public void explosiveRespawnAndChatBeforeLoot()
	{
		Sim s = player();
		long start = s.now;
		for (int i = 1; i <= 3; i++)
		{
			s.service.explosiveTarget(POOL, s.now);
			s.pass(600);
			s.item(EXPLOSIVE, -1);
			assertEquals("Kraken", s.live().getEncounter());
			s.service.npcEngagement(BOSS, "Kraken", s.now);
			s.pass(6000);
			s.gain("Magic", 300);
			s.chat("Your Kraken kill count is: " + (200 + i) + ".");
			s.service.npcLoot(BOSS, "Kraken", Map.of(995, 100L), s.now);
			assertEquals(i, s.live().getKills());
			for (int t = 0; t < 30; t++)
			{
				s.pass(600);
				s.service.npcEngagement(POOL, "Whirlpool", s.now);
			}
			assertTrue(s.service.tracker().paused());
		}
		assertEquals(3, s.data().boss("Kraken").getTrackedKills());
		assertEquals(3, (long) s.live().getUsed().get(EXPLOSIVE));
		assertEquals(300, s.live().getValue());
		assertEquals(start + 600, s.live().getStart());
		assertEquals(900, s.live().totalXp());
		assertTrue(s.data().getSessions().isEmpty());
	}

	@Test
	public void idlePoolCanceledClickAndOtherWhirlpoolsAreNotTheBoss()
	{
		Sim s = player();
		s.service.npcEngagement(POOL, "Whirlpool", s.now);
		s.service.explosiveTarget(POOL, s.now);
		s.pass(6600);
		s.item(EXPLOSIVE, -1);
		s.service.explosiveTarget(NpcID.SLAYER_KRAKEN_SUB, s.now);
		s.item(EXPLOSIVE, -1);
		s.service.npcTarget(NpcID.KRAKEN_PET, "Kraken", s.now);
		s.service.npcEngagement(NpcID.POH_KRAKEN_PET, "Kraken", s.now);
		assertNull(s.live());
		s.service.npcTarget(NpcID.TEMPOROSS_BOSS_WHIRLPOOL, "Whirlpool", s.now);
		s.gain("Magic", 42);
		assertNull(s.live().getEncounter());
		s.service.npcTarget(NpcID.TRAWLER_TENTACLE, "Enormous Tentacle", s.now);
		s.gain("Magic", 42);
		assertNull(s.live().getEncounter());
		assertTrue(s.data().getBosses().isEmpty());
	}

	@Test
	public void ordinaryCaveKrakensDoNotAddBossKillsOrLoot()
	{
		Sim s = player();
		s.service.npcTarget(BOSS, "Kraken", s.now);
		s.service.npcLoot(BOSS, "Kraken", Map.of(995, 50L), s.now);
		s.pass(1200);
		s.service.npcTarget(NpcID.SLAYER_KRAKEN_SUB, "Whirlpool", s.now);
		s.gain("Magic", 56);
		s.service.npcEngagement(NpcID.SLAYER_KRAKEN, "Cave kraken", s.now);
		s.service.npcLoot(NpcID.SLAYER_KRAKEN_SUB, "Whirlpool", Map.of(UNIQUE, 1L), s.now);
		assertEquals(Kind.COMBAT, s.live().getKind());
		assertEquals("Cave kraken", s.live().getLabel());
		assertEquals(1, s.live().getKills());
		assertEquals(1, s.data().getSessions().size());
		assertEquals(1, s.data().boss("Kraken").getTrackedKills());
		assertEquals(50, s.data().boss("Kraken").getLootValue());
		assertTrue(s.data().boss("Kraken").getDrops().isEmpty());
	}

	@Test
	public void noPendingThrowOrKillPassesToAnotherAccount()
	{
		Sim s = player();
		s.service.npcTarget(BOSS, "Kraken", s.now);
		s.service.npcLoot(BOSS, "Kraken", Map.of(995, 3L), s.now);
		s.service.explosiveTarget(POOL, s.now);
		s.service.unbind();
		s.login(new Character(), Map.of("Magic", 900), Map.of(EXPLOSIVE, 2L));
		s.item(EXPLOSIVE, -1);
		assertNull(s.live());
		s.chat("Your Kraken kill count is: 1.");
		assertEquals(1, s.live().getKills());
		assertTrue(s.live().getUsed().isEmpty());
	}

	@Test
	public void missingInteractionAndChangingChatSettingsKeepOneKillPerPile()
	{
		Sim s = player();
		s.gain("Magic", 20);
		s.chat("Your Kraken kill count is: 89.");
		s.service.npcLoot(BOSS, "Kraken", Map.of(995, 5L), s.now);
		s.pass(600);
		s.service.npcLoot(POOL, "Whirlpool", Map.of(995, 5L), s.now);
		assertEquals(1, s.live().getKills());
		assertEquals(5, s.live().getValue());
		s.pass(30_000);
		s.service.npcLoot(POOL, "Whirlpool", Map.of(UNIQUE, 1L), s.now);
		s.pass(600);
		s.chat("Your Kraken kill count is: 90.");
		assertEquals(90, s.data().boss("Kraken").getDrops().get(0).getKc());
		assertEquals(2, s.live().getDrops().get(0).getObservedKill());
		s.pass(30_000);
		s.service.npcLoot(BOSS, "Kraken", Map.of(995, 5L), s.now);
		assertEquals(3, s.live().getKills());
		assertEquals(3, s.data().boss("Kraken").getTrackedKills());
		assertEquals(10, (long) s.live().getItems().get(995));
	}
}
