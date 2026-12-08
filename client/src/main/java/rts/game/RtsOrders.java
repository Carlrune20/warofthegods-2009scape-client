package rts.game;

import rt4.Protocol;

import java.util.List;

/**
 * Client -> server RTS orders (opcode {@link #OPCODE}, variable short length). Must match
 * rts.game.RtsNet on the server.
 */
public final class RtsOrders {

	public static final int OPCODE = 251;
	/** Units per packet; a bigger selection is split over several packets. */
	private static final int MAX_UNITS = 200;

	private RtsOrders() {
	}

	private static int start(int action) {
		Protocol.outboundBuffer.p1isaac(OPCODE);
		Protocol.outboundBuffer.p2(0);
		int body = Protocol.outboundBuffer.offset;
		Protocol.outboundBuffer.p1(action);
		return body;
	}

	private static void end(int body) {
		int length = Protocol.outboundBuffer.offset - body;
		Protocol.outboundBuffer.data[body - 2] = (byte) (length >> 8);
		Protocol.outboundBuffer.data[body - 1] = (byte) length;
	}

	private static void units(List<Integer> ids, int from, int to) {
		Protocol.outboundBuffer.p2(to - from);
		for (int i = from; i < to; i++) {
			Protocol.outboundBuffer.p2(ids.get(i));
		}
	}

	public static void move(List<Integer> ids, int x, int y, boolean attack) {
		for (int from = 0; from < ids.size(); from += MAX_UNITS) {
			int body = start(1);
			Protocol.outboundBuffer.p1(attack ? 1 : 0);
			Protocol.outboundBuffer.p2(x);
			Protocol.outboundBuffer.p2(y);
			units(ids, from, Math.min(ids.size(), from + MAX_UNITS));
			end(body);
		}
	}

	public static void attackEntity(List<Integer> ids, boolean player, int index) {
		for (int from = 0; from < ids.size(); from += MAX_UNITS) {
			int body = start(2);
			Protocol.outboundBuffer.p1(player ? 1 : 0);
			Protocol.outboundBuffer.p2(index);
			units(ids, from, Math.min(ids.size(), from + MAX_UNITS));
			end(body);
		}
	}

	public static void building(List<Integer> ids, int buildingId) {
		for (int from = 0; from < ids.size(); from += MAX_UNITS) {
			int body = start(3);
			Protocol.outboundBuffer.p2(buildingId);
			units(ids, from, Math.min(ids.size(), from + MAX_UNITS));
			end(body);
		}
	}

	public static void place(int kind, int x, int y, List<Integer> workers, int rotation) {
		int body = start(4);
		Protocol.outboundBuffer.p1(kind);
		Protocol.outboundBuffer.p2(x);
		Protocol.outboundBuffer.p2(y);
		units(workers, 0, Math.min(workers.size(), MAX_UNITS));
		Protocol.outboundBuffer.p1(rotation);
		end(body);
	}

	/** Workers repair one of our damaged buildings. */
	public static void repair(List<Integer> workers, int buildingId) {
		int body = start(14);
		Protocol.outboundBuffer.p2(buildingId);
		units(workers, 0, Math.min(workers.size(), MAX_UNITS));
		end(body);
	}

	/** Lays a wall from one tile to another; the workers build it piece by piece. */
	public static void wall(int x1, int y1, int x2, int y2, List<Integer> workers) {
		int body = start(15);
		Protocol.outboundBuffer.p2(x1);
		Protocol.outboundBuffer.p2(y1);
		Protocol.outboundBuffer.p2(x2);
		Protocol.outboundBuffer.p2(y2);
		units(workers, 0, Math.min(workers.size(), MAX_UNITS));
		end(body);
	}

	public static void train(int buildingId, int unitKind, int count) {
		int body = start(5);
		Protocol.outboundBuffer.p2(buildingId);
		Protocol.outboundBuffer.p1(unitKind);
		Protocol.outboundBuffer.p1(count);
		end(body);
	}

	/**
	 * Queues {@code count} units over the buildings, each at whichever has the shortest queue (the server skips
	 * the ones that can't train it).
	 */
	public static void train(List<Integer> buildingIds, int unitKind, int count) {
		for (int from = 0; from < buildingIds.size(); from += MAX_UNITS) {
			int body = start(10);
			Protocol.outboundBuffer.p1(unitKind);
			Protocol.outboundBuffer.p1(count);
			units(buildingIds, from, Math.min(buildingIds.size(), from + MAX_UNITS));
			end(body);
		}
	}

	public static void cancel(int buildingId) {
		int body = start(6);
		Protocol.outboundBuffer.p2(buildingId);
		end(body);
	}

	public static void rally(int buildingId, int x, int y) {
		int body = start(7);
		Protocol.outboundBuffer.p2(buildingId);
		Protocol.outboundBuffer.p2(x);
		Protocol.outboundBuffer.p2(y);
		end(body);
	}

	/** Removes a building's rally point: new units stay by the building. */
	public static void clearRally(int buildingId) {
		rally(buildingId, 0xFFFF, 0xFFFF);
	}

	public static void stop(List<Integer> ids) {
		for (int from = 0; from < ids.size(); from += MAX_UNITS) {
			int body = start(8);
			units(ids, from, Math.min(ids.size(), from + MAX_UNITS));
			end(body);
		}
	}

	/** Starts research {@code research} at a building, or with {@link RtsState#NONE} cancels the research under way there. */
	public static void research(int buildingId, int research) {
		int body = start(11);
		Protocol.outboundBuffer.p2(buildingId);
		Protocol.outboundBuffer.p1(research);
		end(body);
	}

	/** Workers right-clicked something: the server picks the job (hunt, chop, mine, farm, build or move). */
	public static void work(List<Integer> workers, int x, int y, int npcIndex) {
		for (int from = 0; from < workers.size(); from += MAX_UNITS) {
			int body = start(12);
			Protocol.outboundBuffer.p2(x);
			Protocol.outboundBuffer.p2(y);
			Protocol.outboundBuffer.p2(npcIndex < 0 ? 0xFFFF : npcIndex);
			units(workers, from, Math.min(workers.size(), from + MAX_UNITS));
			end(body);
		}
	}

	public static void ageUp(int buildingId) {
		int body = start(13);
		Protocol.outboundBuffer.p2(buildingId);
		end(body);
	}

	public static void requestLobby() {
		int body = start(9);
		end(body);
	}
}
