package com.feralenterprises.trashpanda;

import org.junit.Test;

/** Run the private event harnesses in the test JVM. No login, game client or previous workspace is required. */
public class ClientReplayTest
{
	@Test public void menuActionsAndNineteenTransferScreens() throws Exception
	{
		MenuReplay.main(new String[0]);
	}

	@Test public void everyEntryFromIdleAndAfterAnotherActivity() throws Exception
	{
		CallbackReplay.main(new String[0]);
	}

	@Test public void twentyLocalHitAndRewardOrders() throws Exception
	{
		HueyEvents.main(new String[0]);
	}

	@Test public void alternateSignalsAndFourTransfersPerEntry() throws Exception
	{
		ExtraReplay.main(new String[0]);
	}

	@Test public void allOrderedActivityChanges()
	{
		TransitionReplay.main(new String[0]);
	}
}
