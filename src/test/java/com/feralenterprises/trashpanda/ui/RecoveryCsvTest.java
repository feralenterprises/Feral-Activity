package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecoveryCsvTest
{
	@Test public void coverageColumnsAreOptInAndLegacyEvidenceStaysUnknown()
	{
		Character c = new Character();
		Session s = new Session();
		s.setKind(Kind.BOSS);
		s.setLabel("Hueycoatl");
		s.setKey("boss:Hueycoatl");
		s.setKills(1);
		c.finish(s, 10);
		String original = "start,end,activity,kind,elapsed_min,active_min,xp,kills,value_gp,cost_gp,trips,notable_drops\n"
			+ "1970-01-01T00:00:00Z,1970-01-01T00:00:00Z,\"Hueycoatl\",BOSS,0,0,0,1,0,0,0,0\n";
		assertEquals(original, HistoryView.csv(c));
		assertTrue(HistoryView.csv(c, true).endsWith(",,\n"));
		s.setRewardsSeen(1);
		s.setLootClassified(true);
		s.setEstimatedLoot(true);
		assertTrue(HistoryView.csv(c, true).endsWith(",1,true\n"));
		assertEquals(original, HistoryView.csv(c));
	}
}
