package rts;

import rt4.Component;
import rt4.JagString;

/**
 * Client-side additions for the RTS fork's testing cheats.
 *
 * Adds a "Change" right-click option to every skill in the skills tab (interface 320). Choosing it
 * sends button option 2 for that skill; the server answers with a prompt for the new level.
 */
public final class ClientCheats {

	private static final int STATS_INTERFACE = 320;
	private static final int FIRST_SKILL_CHILD = 125;
	private static final int LAST_SKILL_CHILD = 148;
	private static final JagString CHANGE = JagString.parse("Change");

	private ClientCheats() {
	}

	/** Returns an extra option text for {@code component} at {@code opIndex}, or null. */
	public static JagString extraOp(Component component, int opIndex) {
		if (opIndex != 1 || component == null) {
			return null;
		}
		int iface = component.id >>> 16;
		int child = component.id & 0xFFFF;
		if (iface == STATS_INTERFACE && child >= FIRST_SKILL_CHILD && child <= LAST_SKILL_CHILD) {
			return CHANGE;
		}
		return null;
	}
}
