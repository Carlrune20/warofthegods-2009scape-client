package rts;

import rt4.Buffer;
import rt4.Npc;
import rt4.NpcList;
import rt4.NpcType;
import rt4.NpcTypeList;
import rt4.Packet;

import java.util.HashMap;
import java.util.Map;

/**
 * NPC type changes made in the War of the Gods editor. The server sends them on login (RTS message 5, see the
 * server's {@code rts.game.RtsNet.MSG_NPC_TYPES}) as NPC type opcodes, which {@link NpcTypeList#get} decodes on top
 * of the cache's type, so edited units get their new models, colours, size and scale.
 */
public final class NpcOverrides {

	private static final Map<Integer, byte[]> overrides = new HashMap<Integer, byte[]>();

	private NpcOverrides() {
	}

	/** Reads one override message: u8 flags (1 = forget earlier ones), u16 count, then u16 id, u16 length, bytes. */
	public static void read(Packet buf) {
		int flags = buf.g1();
		if ((flags & 1) != 0) {
			overrides.clear();
		}
		int count = buf.g2();
		for (int i = 0; i < count; i++) {
			int id = buf.g2();
			int len = buf.g2();
			byte[] data = new byte[len];
			buf.gdata(len, data);
			overrides.put(id, data);
		}
		refresh();
	}

	/** Called by {@link NpcTypeList#get} after the cache's type was decoded. */
	public static void apply(NpcType type) {
		byte[] data = overrides.get(type.id);
		if (data != null) {
			type.decode(new Buffer(data));
		}
	}

	/** Forgets cached types and models, and gives NPCs already in view their changed type. */
	private static void refresh() {
		NpcTypeList.clear();
		for (int i = 0; i < NpcList.npcs.length; i++) {
			Npc npc = NpcList.npcs[i];
			if (npc != null && npc.type != null) {
				npc.setNpcType(NpcTypeList.get(npc.type.id));
			}
		}
	}
}
