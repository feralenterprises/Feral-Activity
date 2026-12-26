package com.feralenterprises.trashpanda;

import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.log.CollectionLog;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.odds.TeamOdds.Estimate;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.google.gson.Gson;
import java.util.Map;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static net.runelite.api.gameval.NpcID.*;
import static org.junit.Assert.*;

public class ContributionTest
{
	private static final String H = "Hueycoatl", N = "Nex", M = "The Nightmare";
	private static final double EPS = 1e-12;
	private static final int WAND = 30070, PET = 30152, HORN = 26372, STAFF = 24422, ORB = 24514;

	private static Sim login()
	{
		return new Sim().login(new Character(), Map.of(), Map.of());
	}

	private static Estimate odds(Boss b, int id) throws Exception
	{
		DropTable.Encounter e = DropTable.load(new Gson()).find(b.getEncounter()).orElseThrow();
		return TeamOdds.estimate(b.getEncounter(), b, e.drop(id).orElseThrow());
	}

	@Test public void oldKcStaysAtFloorAcrossResyncAndReload() throws Exception
	{
		Sim s = login();
		Boss b = s.data().boss(H);
		b.setLogKc(390);
		b.setLogRead(s.now);
		assertEquals(390, odds(b, WAND).getAssumed());
		assertEquals(1.0 / 2100, odds(b, WAND).getAverage(), EPS);
		assertEquals(1.0 / 160000, odds(b, PET).getAverage(), EPS);
		s.service.damage(HUEY_BODY_PART, 105, true, s.now);
		s.service.damage(HUEY_TAIL, 100, true, s.now);
		s.service.damage(HUEY_HEAD_ENRAGED, 200, true, s.now);
		s.chat("Your The Hueycoatl kill count is: 391.");
		b.setLogKc(391);
		b.setKillsAtLogRead(1);
		s.pass(15_000);
		s.service.damage(HUEY_BODY_PART, 205, true, s.now);
		s.service.damage(HUEY_HEAD, 605, true, s.now);
		s.chat("Your The Hueycoatl kill count is: 392.");
		s.chat("Your The Hueycoatl kill count is: 392.");
		b = s.roundTrip().boss(H);
		Estimate o = odds(b, WAND);
		assertEquals(390, o.getAssumed());
		assertEquals(392, o.getSamples());
		assertEquals(.2 / 105, o.getLatest(), EPS);
		assertEquals((390 * .05 + .1 + .2) / (392 * 105), o.getAverage(), EPS);
		assertEquals(1 - Math.pow(1 - .05 / 105, 390) * (1 - .1 / 105) * (1 - .2 / 105), o.getAtLeastOne(), EPS);
		assertEquals(.15, b.getTeamOdds().averageShare(H), EPS);
		assertEquals(2, b.getTrackedKills());
	}

	@Test public void latePenaltyAffectsPetSeparatelyFromWand() throws Exception
	{
		Sim s = login();
		s.service.damage(HUEY_BODY_PART, 25, true, s.now);
		s.service.damage(HUEY_HEAD, 380, true, s.now);
		s.chat("Your Hueycoatl kill count is: 1.");
		Boss b = s.data().boss(H);
		assertEquals(.1 / 400, odds(b, PET).getLatest(), EPS);
		s.chat("You receive fewer rewards for your contribution.");
		assertEquals(.1 / 8000, odds(b, PET).getLatest(), EPS);
		assertEquals(.1 / 105, odds(b, WAND).getLatest(), EPS);
	}

	@Test public void missingLiveEvidenceNeverBecomesAnAssumedPriorKill() throws Exception
	{
		Sim s = login();
		s.chat("Your Hueycoatl kill count is: 51.");
		Estimate e = odds(s.data().boss(H), WAND);
		assertEquals(50, e.getAssumed());
		assertEquals(50, e.getSamples());
		assertEquals(-1, e.getLatest(), EPS);
	}

	@Test public void nexIncludesOnlyEncounterMinionsAndCorrectsMvpOnce() throws Exception
	{
		Sim s = login();
		s.service.damage(NEX, 3000, false, s.now);
		assertNull(s.live());
		s.service.damage(NEX_PRISON_BLOOD_REAVER, 250, true, s.now);
		assertNull(s.live());
		s.service.damage(NEX_SOULSPLIT, 800, true, s.now);
		s.service.damage(NEX_ICEMAGE, 100, true, s.now);
		s.service.damage(NEX_PRISON_BLOOD_REAVER_BOSS, 100, true, s.now);
		s.service.reportLoot(NEX_DYING, N, Map.of(995, 1L), s.now, false);
		s.pass(4200);
		s.chat("Your Nex kill count is: 51.");
		s.service.reportLoot(NEX, N, Map.of(532, 1L, 995, 5L), s.now, true);
		Boss b = s.roundTrip().boss(N);
		assertEquals(1, b.getTrackedKills());
		assertEquals(.25, b.getTeamOdds().averageShare(N), EPS);
		assertEquals(1, odds(b, HORN).getSamples());
		assertEquals(.25 * 1.1 / 258, odds(b, HORN).getLatest(), EPS);
		assertEquals(0, odds(b, 26348).getSamples());
		assertEquals(5L, (long) s.live().getItems().get(995));
	}

	@Test public void nightmareLateTeamSizeAndSecondRollAreIndependentOfPet() throws Exception
	{
		Sim s = login();
		s.service.damage(NIGHTMARE_PHASE_01, 480, true, s.now);
		s.service.damage(NIGHTMARE_TOTEM_4_READY, 480, true, s.now);
		s.chat("Your Nightmare kill count is: 1.");
		s.chat("Team size: <col=ff0000>15 players</col>. Fight duration: 3:36.");
		s.service.reportLoot(NIGHTMARE_DYING, M, Map.of(532, 1L), s.now, true);
		Boss b = s.roundTrip().boss(M);
		assertEquals(.05, b.getTeamOdds().averageShare(M), EPS);
		double p = .05 / 300;
		assertEquals(p + (1 - p) * .1 * p, odds(b, STAFF).getLatest(), EPS);
		double q = .05 / 960;
		assertEquals(q + (1 - q) * .1 * q, odds(b, ORB).getLatest(), EPS);
		assertEquals(1.05 / 4000, odds(b, 24491).getLatest(), EPS);
	}

	@Test public void nightmareSoloAndSmallTeamUseTheRightPetAndNoExtraRolls() throws Exception
	{
		for (int size : new int[]{1, 2, 3, 4, 5})
		{
			Sim s = login();
			s.service.damage(NIGHTMARE_PHASE_02, 6000 / size, true, s.now);
			s.service.damage(NIGHTMARE_TOTEM_2_READY, 3600 / size, true, s.now);
			s.chat("Team size: " + (size == 1 ? "Solo" : size + " players") + ".");
			s.chat("Your Nightmare kill count is: 1.");
			Boss b = s.data().boss(M);
			assertEquals(1.0 / (300 * size), odds(b, STAFF).getLatest(), EPS);
			assertEquals(1.0 / (800 * size), odds(b, 24491).getLatest(), EPS);
		}
	}

	@Test public void nightmareMissingTeamOrPartialDamageIsFlagged() throws Exception
	{
		Sim s = login();
		s.service.damage(NIGHTMARE_PHASE_01, 240, true, s.now);
		s.service.damage(NIGHTMARE_TOTEM_3_READY, 160, true, s.now);
		s.chat("Your Nightmare kill count is: 1.");
		Boss b = s.data().boss(M);
		assertEquals(0, odds(b, STAFF).getSamples());
		s.pass(24000);
		s.service.damage(NIGHTMARE_PHASE_01, 100, true, s.now);
		s.service.progress(VarbitID.NIGHTMARE_TOTEM_1_BASEHP, 330, s.now);
		s.chat("Your Nightmare kill count is: 2.");
		assertEquals(0, odds(b, STAFF).getSamples());
		assertEquals(1, odds(b, 24491).getSamples());
	}

	@Test public void hopAndLoginClearPartialDamage() throws Exception
	{
		Sim s = login();
		s.service.damage(HUEY_BODY_PART, 405, true, s.now);
		s.service.worldChanged();
		s.chat("Your Hueycoatl kill count is: 1.");
		assertEquals(0, odds(s.data().boss(H), WAND).getSamples());
		s.service.damage(HUEY_BODY_PART, 405, true, s.now);
		s.service.unbind();
		s.login(new Character(), Map.of(), Map.of());
		s.chat("Your Hueycoatl kill count is: 1.");
		assertEquals(0, odds(s.data().boss(H), WAND).getSamples());
	}

	@Test public void aDeniedAttemptDoesNotLeakToTheNextSpawn() throws Exception
	{
		Sim s = login();
		s.service.damage(HUEY_HEAD, 900, true, s.now);
		s.chat("You are not eligible to receive a drop.");
		s.service.newAttempt(HUEY_HEAD_RESPAWN_PLACEHOLDER);
		s.service.damage(HUEY_BODY_PART, 25, true, s.now);
		s.chat("Your Hueycoatl kill count is: 1.");
		assertEquals(.05 / 105, odds(s.data().boss(H), WAND).getLatest(), EPS);
	}

	@Test public void unknownOldNexAndNightmareHaveNoFakeShare() throws Exception
	{
		Sim s = login();
		Boss n = s.data().boss(N), m = s.data().boss(M);
		n.setGameKc(987);
		m.setGameKc(123);
		assertEquals(0, odds(n, HORN).getSamples());
		assertEquals(0, odds(m, STAFF).getSamples());
		assertEquals(123, odds(m, 24491).getAssumed());
	}

	@Test public void repeatedAndStaleCollectionPagesDoNotAbsorbNewKills() throws Exception
	{
		Sim s = login();
		DropTable table = DropTable.load(new Gson());
		CollectionLog.Page old = new CollectionLog.Page(H, Map.of(H, 200), Map.of(), 0, 4);
		CollectionLog.apply(old, s.data(), table, s.now);
		s.service.damage(HUEY_BODY_PART, 405, true, s.now);
		s.service.reportLoot(HUEY_HEAD, H, Map.of(995, 2L), s.now, true);
		CollectionLog.apply(old, s.data(), table, s.now + 1);
		Boss b = s.data().boss(H);
		assertEquals(201, b.kc());
		assertEquals(200, odds(b, WAND).getAssumed());
		CollectionLog.Page current = new CollectionLog.Page(H, Map.of(H, 201), Map.of(), 0, 4);
		CollectionLog.apply(current, s.data(), table, s.now + 2);
		CollectionLog.apply(current, s.data(), table, s.now + 3);
		assertEquals(201, odds(b, WAND).getSamples());
		assertEquals(.1 / 105, odds(b, WAND).getLatest(), EPS);
	}

	@Test public void placeholderBeforeKillMessageKeepsTheFinalHit() throws Exception
	{
		Sim s = login();
		s.service.damage(HUEY_BODY_PART, 405, true, s.now);
		s.service.newAttempt(HUEY_HEAD_RESPAWN_PLACEHOLDER);
		s.chat("Your Hueycoatl kill count is: 1.");
		assertEquals(.1 / 105, odds(s.data().boss(H), WAND).getLatest(), EPS);
	}
}
