package com.feralenterprises.trashpanda.ui;

import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.*;

public class FocusTest
{
    @Test public void focusIsLimitedToTheDismissedPage() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            JPanel page = new JPanel();
            JPanel nested = new JPanel();
            JTextField focused = new JTextField()
            {
                @Override public boolean isFocusOwner() { return true; }
            };
            page.add(nested);
            nested.add(focused);
            assertTrue(Ui.focusWithin(page));
            assertFalse(Ui.focusWithin(new JPanel()));
            assertFalse(Ui.focusWithin(null));
            nested.remove(focused);
            assertFalse(Ui.focusWithin(page));
        });
    }

    @Test public void unattachedSceneryRestsButOffscreenPreviewRuns() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            Motion motion = new Motion();
            try
            {
                assertTrue(motion.resting());
                motion.scenery(new JPanel(), new Rectangle(1, 1));
                assertTrue(motion.resting());
                motion.staged = true;
                assertFalse(motion.resting());
            }
            finally { motion.dispose(); }
        });
    }
}
