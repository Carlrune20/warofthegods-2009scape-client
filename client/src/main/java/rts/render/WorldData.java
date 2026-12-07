package rts.render;

import rt4.Buffer;
import rt4.PerlinNoise;
import rts.GeneratedMaps;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole generated map, decoded from the terrain and location files the server streamed
 * ({@link GeneratedMaps}), independent of the client's 104x104 scene. Only plane 0 is kept: the
 * generated maps have no upper floors.
 *
 * <p>Tile arrays are indexed [x][y] from the map's south-west corner ({@link #baseX}, {@link #baseY}).
 */
final class WorldData {

	/** One location (scenery) placement. Tile coordinates are map-local. */
	static final class Loc {
		final int id;
		final int x;
		final int y;
		final int shape;
		final int rotation;

		Loc(int id, int x, int y, int shape, int rotation) {
			this.id = id;
			this.x = x;
			this.y = y;
			this.shape = shape;
			this.rotation = rotation;
		}
	}

	/** World tile of the south-west corner. */
	final int baseX;
	final int baseY;
	/** Size in tiles. */
	final int width;
	final int length;
	final int minRegionX;
	final int minRegionY;
	final int regionsX;
	final int regionsY;

	/** Corner heights, [width + 1][length + 1]; negative is up, as in the client. */
	final int[][] heights;
	final int[][] underlays;
	final int[][] overlays;
	final int[][] shapes;
	final int[][] rotations;
	/** Per region (rx * regionsY + ry) the locs on plane 0, or null if the region is missing. */
	final List<Loc>[] locs;
	final boolean[] present;

	@SuppressWarnings("unchecked")
	private WorldData(int minRx, int minRy, int maxRx, int maxRy) {
		minRegionX = minRx;
		minRegionY = minRy;
		regionsX = maxRx - minRx + 1;
		regionsY = maxRy - minRy + 1;
		baseX = minRx << 6;
		baseY = minRy << 6;
		width = regionsX << 6;
		length = regionsY << 6;
		heights = new int[width + 1][length + 1];
		underlays = new int[width][length];
		overlays = new int[width][length];
		shapes = new int[width][length];
		rotations = new int[width][length];
		locs = new List[regionsX * regionsY];
		present = new boolean[regionsX * regionsY];
	}

	/** Decodes every complete generated region, or returns null when there are none. */
	static WorldData decode() {
		List<Integer> ids = GeneratedMaps.completeRegions();
		if (ids.isEmpty()) {
			return null;
		}
		int minRx = Integer.MAX_VALUE, minRy = Integer.MAX_VALUE, maxRx = Integer.MIN_VALUE, maxRy = Integer.MIN_VALUE;
		for (int id : ids) {
			int rx = id >> 8;
			int ry = id & 0xFF;
			minRx = Math.min(minRx, rx);
			minRy = Math.min(minRy, ry);
			maxRx = Math.max(maxRx, rx);
			maxRy = Math.max(maxRy, ry);
		}
		// Generated maps are one rectangle of regions; refuse anything absurdly large.
		if ((maxRx - minRx + 1) * (maxRy - minRy + 1) > 400) {
			return null;
		}
		WorldData data = new WorldData(minRx, minRy, maxRx, maxRy);
		for (int id : ids) {
			int rx = (id >> 8) - minRx;
			int ry = (id & 0xFF) - minRy;
			byte[] terrain = GeneratedMaps.terrain(id);
			byte[] locs = GeneratedMaps.locs(id);
			if (terrain == null || locs == null) {
				continue;
			}
			data.readTerrain(terrain, rx << 6, ry << 6);
			data.locs[rx * data.regionsY + ry] = readLocs(locs, rx << 6, ry << 6);
			data.present[rx * data.regionsY + ry] = true;
		}
		// The far edges have no tile beyond them; repeat the last row of corners.
		for (int x = 0; x <= data.width; x++) {
			data.heights[x][data.length] = data.heights[Math.min(x, data.width - 1)][data.length - 1];
		}
		for (int y = 0; y <= data.length; y++) {
			data.heights[data.width][y] = data.heights[data.width - 1][Math.min(y, data.length - 1)];
		}
		return data;
	}

	/** Same format as SceneGraph.readTile, plane 0 kept, planes 1-3 skipped. */
	private void readTerrain(byte[] src, int offX, int offY) {
		Buffer buffer = new Buffer(src);
		for (int plane = 0; plane < 4; plane++) {
			for (int x = 0; x < 64; x++) {
				for (int y = 0; y < 64; y++) {
					int tx = offX + x;
					int ty = offY + y;
					while (true) {
						int opcode = buffer.g1();
						if (opcode == 0) {
							if (plane == 0) {
								heights[tx][ty] = -PerlinNoise.getTileHeight(baseY + ty + 556238, baseX + tx + 932731) * 8;
							}
							break;
						}
						if (opcode == 1) {
							int height = buffer.g1();
							if (height == 1) {
								height = 0;
							}
							if (plane == 0) {
								heights[tx][ty] = -height * 8;
							}
							break;
						}
						if (opcode <= 49) {
							int overlay = buffer.g1();
							if (plane == 0) {
								overlays[tx][ty] = overlay;
								shapes[tx][ty] = (opcode - 2) / 4;
								rotations[tx][ty] = (opcode - 2) & 0x3;
							}
						} else if (opcode > 81) {
							if (plane == 0) {
								underlays[tx][ty] = opcode - 81;
							}
						}
						// 50-81: tile settings, not needed for drawing.
					}
				}
			}
		}
	}

	/** Same format as SceneGraph.readLocs; keeps plane 0. */
	private static List<Loc> readLocs(byte[] src, int offX, int offY) {
		List<Loc> out = new ArrayList<Loc>();
		Buffer b = new Buffer(src);
		int id = -1;
		while (b.offset < src.length) {
			int idOffset = b.gVarSmart();
			if (idOffset == 0) {
				break;
			}
			id += idOffset;
			int position = 0;
			while (true) {
				int posOffset = b.gsmarts();
				if (posOffset == 0) {
					break;
				}
				position += posOffset - 1;
				int y = position & 0x3F;
				int x = position >> 6 & 0x3F;
				int plane = position >> 12;
				int flags = b.g1();
				if (plane == 0) {
					out.add(new Loc(id, offX + x, offY + y, flags >> 2, flags & 0x3));
				}
			}
		}
		return out;
	}

	/** Height (scene units, negative up) at a fine position relative to the map's south-west corner. */
	int heightAt(int fineX, int fineY) {
		int x = fineX >> 7;
		int y = fineY >> 7;
		if (x < 0 || y < 0 || x >= width || y >= length) {
			return 0;
		}
		int fx = fineX & 0x7F;
		int fy = fineY & 0x7F;
		int south = heights[x][y] * (128 - fx) + heights[x + 1][y] * fx >> 7;
		int north = heights[x][y + 1] * (128 - fx) + heights[x + 1][y + 1] * fx >> 7;
		return south * (128 - fy) + north * fy >> 7;
	}
}
