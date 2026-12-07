package rts;

import rt4.ClientScript;

/**
 * Bigger bank for the RTS fork.
 *
 * The 2009 bank holds 496 slots: the bank inventory type (95) says so, and two bank scripts
 * hardcode it (1466 returns the capacity shown under the bank, 1467 returns the slot range of the
 * "all" view and the main tab). This class raises all three to {@link #SIZE}, which must match
 * {@code rts.RtsBank.SIZE} on the server. Script 1456 (lays out the "all" view) leaves its slot
 * loop by setting the slot to 1000, which only works below 1000 slots, so that sentinel is raised
 * too. The bank scripts build one component per slot, so the
 * script cycle limit is raised to match (see {@link #MAX_SCRIPT_CYCLES}).
 */
public final class RtsBank {

	/** Bank slots. Must match the server's {@code rts.RtsBank.SIZE}. */
	public static final int SIZE = 10000;

	/** Runaway guard for client scripts; the bank scripts loop over every slot. Was 200000. */
	public static final int MAX_SCRIPT_CYCLES = 10_000_000;

	private static final int BANK_INV = 95;
	private static final int OLD_SIZE = 496;
	private static final int SCRIPT_CAPACITY = 1466;
	private static final int SCRIPT_TAB_RANGE = 1467;
	private static final int SCRIPT_ALL_VIEW = 1456;
	private static final int OLD_LOOP_EXIT = 1000;
	private static final int LOOP_EXIT = 1_000_000;
	private static final int OP_PUSH_INT = 0;

	private RtsBank() {
	}

	/** Returns the size to use for inventory type {@code invId}, given the cache's {@code size}. */
	public static int invSize(int invId, int size) {
		return invId == BANK_INV ? SIZE : size;
	}

	/** Replaces the hardcoded bank size in the bank scripts that use it. */
	public static void patchScript(int id, ClientScript script) {
		if (id == SCRIPT_CAPACITY || id == SCRIPT_TAB_RANGE) {
			replacePushInt(script, OLD_SIZE, SIZE);
		} else if (id == SCRIPT_ALL_VIEW) {
			replacePushInt(script, OLD_LOOP_EXIT, LOOP_EXIT);
		}
	}

	private static void replacePushInt(ClientScript script, int from, int to) {
		for (int i = 0; i < script.opcodes.length; i++) {
			if (script.opcodes[i] == OP_PUSH_INT && script.intOperands[i] == from) {
				script.intOperands[i] = to;
			}
		}
	}
}
