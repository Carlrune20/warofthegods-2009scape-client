package rts.render;

import rt4.GlModel;
import rt4.LocType;
import rt4.LocTypeList;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bakes the locations (trees, rocks, walls...) of one region into a {@link MeshBuilder}, using the
 * client's own HD loc models ({@link LocType#getBakedModel}), so they look exactly like the ones in
 * the live scene. Models shared by many locs (every tree of a kind) are made once per bake.
 *
 * <p>Animated locs are baked in their first pose. Wall decorations are not pushed out from their
 * wall (a few units, invisible from RTS height).
 */
final class LocBuilder {

	private final WorldData world;
	private final Map<Long, GlModel> shared = new HashMap<Long, GlModel>();

	LocBuilder(WorldData world) {
		this.world = world;
	}

	/**
	 * True when every model the region needs is loaded. Asking also starts the downloads, so call it
	 * again later until it says yes.
	 */
	boolean ready(int rx, int ry) {
		List<WorldData.Loc> locs = world.locs[rx * world.regionsY + ry];
		if (locs == null) {
			return true;
		}
		boolean ready = true;
		for (WorldData.Loc loc : locs) {
			LocType type = resolve(loc.id);
			if (type == null) {
				continue;
			}
			int shape = modelShape(loc.shape);
			if (!type.isReady(shape)) {
				ready = false;
			}
		}
		return ready;
	}

	private static LocType resolve(int id) {
		LocType type = LocTypeList.get(id);
		if (type != null && type.multiLocs != null) {
			type = type.getMultiLoc();
		}
		if (type == null || type.render) {
			return null;
		}
		return type;
	}

	/** The shape a loc's model is stored under (see SceneGraph.addLoc). */
	private static int modelShape(int shape) {
		if (shape == LocType.CENTREPIECE_DIAGONAL) {
			return LocType.CENTREPIECE_STRAIGHT;
		}
		if (shape >= LocType.WALLDECOR_STRAIGHT_XOFFSET && shape <= LocType.WALLDECOR_DIAGONAL_BOTH) {
			return LocType.WALLDECOR_STRAIGHT_XOFFSET;
		}
		return shape;
	}

	void build(int rx, int ry, MeshBuilder mesh) {
		List<WorldData.Loc> locs = world.locs[rx * world.regionsY + ry];
		if (locs == null) {
			return;
		}
		int x0 = rx << 6;
		int y0 = ry << 6;
		for (WorldData.Loc loc : locs) {
			LocType type = resolve(loc.id);
			if (type == null) {
				continue;
			}
			int r = loc.rotation;
			int width = (r == 1 || r == 3) ? type.length : type.width;
			int length = (r == 1 || r == 3) ? type.width : type.length;
			int west = Math.min(loc.x + (width >> 1), world.width);
			int east = Math.min(loc.x + (width + 1 >> 1), world.width);
			int south = Math.min(loc.y + (length >> 1), world.length);
			int north = Math.min(loc.y + (length + 1 >> 1), world.length);
			int[][] h = world.heights;
			int avg = h[west][north] + h[east][south] + h[west][south] + h[east][north] >> 2;
			int xFine = (loc.x << 7) + (width << 6);
			int yFine = (loc.y << 7) + (length << 6);

			mesh.setChunk(((loc.x - x0) >> 3) * 8 + ((loc.y - y0) >> 3));
			mesh.setEmissive(Emissive.isEmissiveLoc(loc.id));
			int s = loc.shape;
			if (s == LocType.CENTREPIECE_DIAGONAL) {
				add(mesh, type, r + 4, LocType.CENTREPIECE_STRAIGHT, xFine, avg, yFine, x0, y0);
			} else if (s == LocType.WALL_L) {
				add(mesh, type, r + 4, LocType.WALL_L, xFine, avg, yFine, x0, y0);
				add(mesh, type, r + 1 & 0x3, LocType.WALL_L, xFine, avg, yFine, x0, y0);
			} else if (s == LocType.WALLDECOR_DIAGONAL_XOFFSET) {
				add(mesh, type, r + 4, LocType.WALLDECOR_STRAIGHT_XOFFSET, xFine, avg, yFine, x0, y0);
			} else if (s == LocType.WALLDECOR_DIAGONAL_YOFFSET) {
				add(mesh, type, (r + 2 & 0x3) + 4, LocType.WALLDECOR_STRAIGHT_XOFFSET, xFine, avg, yFine, x0, y0);
			} else if (s == LocType.WALLDECOR_DIAGONAL_BOTH) {
				add(mesh, type, r + 4, LocType.WALLDECOR_STRAIGHT_XOFFSET, xFine, avg, yFine, x0, y0);
				add(mesh, type, (r + 2 & 0x3) + 4, LocType.WALLDECOR_STRAIGHT_XOFFSET, xFine, avg, yFine, x0, y0);
			} else if (s == LocType.WALLDECOR_STRAIGHT_YOFFSET) {
				add(mesh, type, r, LocType.WALLDECOR_STRAIGHT_XOFFSET, xFine, avg, yFine, x0, y0);
			} else {
				add(mesh, type, r, s, xFine, avg, yFine, x0, y0);
			}
		}
		mesh.setEmissive(false);
	}

	private void add(MeshBuilder mesh, LocType type, int rotation, int shape, int xFine, int height, int yFine, int x0, int y0) {
		GlModel model;
		if (type.followsGround()) {
			model = type.getBakedModel(rotation, shape, world.heights, xFine, height, yFine);
		} else {
			long key = (long) type.id << 16 | (long) shape << 8 | rotation;
			model = shared.get(key);
			if (model == null && !shared.containsKey(key)) {
				model = type.getBakedModel(rotation, shape, null, 0, 0, 0);
				shared.put(key, model);
			}
		}
		if (model != null) {
			model.exportTo(mesh, xFine - (x0 << 7), height, yFine - (y0 << 7));
		}
	}
}
