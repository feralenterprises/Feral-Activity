package com.feralenterprises.trashpanda.ui;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JToolTip;

/** A drawn component that screen readers can still find and name. */
class Part extends JComponent
{
    @Override public AccessibleContext getAccessibleContext()
    {
        if (accessibleContext == null) accessibleContext = new AccessibleJComponent()
        {
            @Override public AccessibleRole getAccessibleRole()
            {
                return AccessibleRole.LABEL;
            }
        };
        return accessibleContext;
    }

    @Override public JToolTip createToolTip()
    {
        return new Tip(this);
    }
}
