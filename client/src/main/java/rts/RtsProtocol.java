package rts;

import rt4.Protocol;

/**
 * Protocol changes made by the RTS fork. The server side lives in rts.view.RtsView and
 * core.game.world.update.NPCRenderer; the numbers here must match it.
 */
public final class RtsProtocol {

	/** Bits for the local NPC count in the NPC update (530: 8, so at most 255 NPCs). */
	public static final int NPC_COUNT_BITS = 11;

	/** Bits per axis for a new NPC's offset from the local player (530: 5, so +-15 tiles). */
	public static final int NPC_OFFSET_BITS = 8;

	/** Client -> server: where the RTS camera looks. Fixed size 5: x (2), y (2), flags (1). */
	public static final int CLIENT_RTS_CAMERA = 250;

	private RtsProtocol() {
	}

	/** Sign-extends a two's complement value of {@code bits} bits. */
	public static int signed(int value, int bits) {
		int half = 1 << (bits - 1);
		return value >= half ? value - (half << 1) : value;
	}

	/** Tells the server which absolute tile the RTS camera looks at, and whether RTS view is on. */
	public static void sendCamera(int tileX, int tileY, boolean active) {
		Protocol.outboundBuffer.p1isaac(CLIENT_RTS_CAMERA);
		Protocol.outboundBuffer.p2(tileX);
		Protocol.outboundBuffer.p2(tileY);
		Protocol.outboundBuffer.p1(active ? 1 : 0);
	}
}
