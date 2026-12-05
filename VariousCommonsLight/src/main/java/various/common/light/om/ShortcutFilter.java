package various.common.light.om;

import java.awt.event.KeyEvent;

@FunctionalInterface
public interface ShortcutFilter {
	
	public boolean isShortcutEnabled(KeyEvent e);

}
