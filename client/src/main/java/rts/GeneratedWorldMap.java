package rts;

import rt4.Buffer;
import rt4.JagString;
import rt4.LocType;
import rt4.LocTypeList;
import rt4.Map;
import rt4.MapChunk;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;

/**
 * Builds the world map for a generated RTS map from the terrain and location files the server
 * streamed to us, so every match gets its own world map instead of the RuneScape one.
 *
 * The world map normally reads four files per map from the "worldmap" JS5 archive (underlay,
 * overlay, overlay2, loc). Their layout per 64x64 region is simple, so we write the same files
 * from the generated regions and feed them through the stock decoders. Icons come from locs whose
 * type has a map function, and the little tree/rock pictures come from loc map scenes, exactly
 * like the real map.
 */
public final class GeneratedWorldMap {

	/** Group name of the synthetic map. Never fetched from the archive. */
	public static final JagString GROUP = JagString.parse("rts_generated");
	private static final JagString NAME = JagString.parse("Battlefield");

	/** Shown outside the generated regions: the dark green of the tree line. */
	private static final int BACKGROUND = 0x1f2d12;

	/** World map zoom presets are 37, 50, 75, 100 and 200 percent. 50 fits a 512x512 map well. */
	private static final int DEFAULT_ZOOM = 50;

	private static Map cached;
	private static int cachedMinRx, cachedMinRy, cachedMaxRx, cachedMaxRy;

	private GeneratedWorldMap() {
	}

	/** The most recently built generated world map, or null. */
	public static Map current() {
		return cached;
	}

	public static boolean isGenerated(Map map) {
		return map != null && map.group.strEquals(GROUP);
	}

	/**
	 * Returns the world map for the generated map that contains world tile (x, y), or null if the
	 * tile is not on a generated map.
	 */
	public static Map mapAt(int x, int y) {
		int rx = x >> 6;
		int ry = y >> 6;
		if (!GeneratedMaps.has(rx << 8 | ry)) {
			return null;
		}
		// The generated regions that touch this one make up the match map.
		int minRx = rx, minRy = ry, maxRx = rx, maxRy = ry;
		boolean[] seen = new boolean[256 * 256];
		ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
		queue.add(rx << 8 | ry);
		seen[rx << 8 | ry] = true;
		while (!queue.isEmpty()) {
			int id = queue.poll();
			int cx = id >> 8, cy = id & 0xFF;
			minRx = Math.min(minRx, cx);
			maxRx = Math.max(maxRx, cx);
			minRy = Math.min(minRy, cy);
			maxRy = Math.max(maxRy, cy);
			int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (int[] s : steps) {
				int nx = cx + s[0], ny = cy + s[1];
				if (nx < 0 || ny < 0 || nx > 255 || ny > 255) {
					continue;
				}
				int n = nx << 8 | ny;
				if (!seen[n] && GeneratedMaps.has(n)) {
					seen[n] = true;
					queue.add(n);
				}
			}
		}
		if (cached != null && minRx == cachedMinRx && minRy == cachedMinRy && maxRx == cachedMaxRx && maxRy == cachedMaxRy) {
			return cached;
		}
		Map map = new Map(GROUP, NAME, (minRx + maxRx + 1) * 32 >> 6, (minRy + maxRy + 1) * 32 >> 6, BACKGROUND, true, DEFAULT_ZOOM);
		// MapChunk's argument names are swapped by the deobfuscator: (minX, minY, maxX, maxY) in world tiles.
		map.chunks.addTail(new MapChunk(minRx * 64, minRy * 64, maxRx * 64 + 63, maxRy * 64 + 63));
		map.computeBounds();
		cached = map;
		cachedMinRx = minRx;
		cachedMinRy = minRy;
		cachedMaxRx = maxRx;
		cachedMaxRy = maxRy;
		return map;
	}

	private static final rt4.JagString YOU_ARE_HERE = rt4.JagString.parse("You are here");

	/**
	 * Draws a pulsing "You are here" marker at the player's tile. The stock marker is placed by a
	 * client script that only knows the RuneScape map, so generated maps draw their own.
	 * Arguments are the destination rectangle in pixels and the visible map rectangle in map
	 * columns and rows, as WorldMap.render computes them.
	 */
	public static void drawPlayerMarker(int dstLeft, int dstTop, int dstRight, int dstBottom, int srcLeft, int srcTop, int srcRight, int srcBottom) {
		if (rt4.PlayerList.self == null || srcRight <= srcLeft || srcBottom <= srcTop) {
			return;
		}
		int worldX = (rt4.PlayerList.self.xFine >> 7) + rt4.Camera.originX;
		int worldY = (rt4.PlayerList.self.yFine >> 7) + rt4.Camera.originY;
		int col = worldX - rt4.WorldMap.originX;
		int row = rt4.WorldMap.originY + rt4.WorldMap.length - worldY - 1;
		int px = dstLeft + (int) (((long) (dstRight - dstLeft) * (col * 2 + 1 - srcLeft * 2)) / ((srcRight - srcLeft) * 2L));
		int py = dstTop + (int) (((long) (dstBottom - dstTop) * (row * 2 + 1 - srcTop * 2)) / ((srcBottom - srcTop) * 2L));
		int pulse = (int) (System.currentTimeMillis() / 60L % 20L);
		int alpha = pulse < 10 ? pulse * 10 : (20 - pulse) * 10;
		rt4.SoftwareRaster.fillCircleAlpha(px, py, 13, alpha);
		rt4.SoftwareRaster.fillCircleAlpha(px, py, 9, alpha);
		rt4.SoftwareRaster.fillRect(px - 3, py - 3, 7, 7, 0x000000);
		rt4.SoftwareRaster.fillRect(px - 2, py - 2, 5, 5, 0xffff00);
		if (!rt4.GlRenderer.enabled) rt4.Fonts.b12Full.renderCenter(YOU_ARE_HERE, px, py - 12, 0xffff00, 0);
	}

	private interface RegionWriter {
		void write(ByteArrayOutputStream out, int regionX, int regionY, byte[] terrain, byte[] locs);
	}

	private static Buffer build(Map map, RegionWriter writer) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int rx = map.displayMinX >> 6; rx <= map.displayMaxZ >> 6; rx++) {
			for (int ry = map.displayMaxX >> 6; ry <= map.displayMinZ >> 6; ry++) {
				byte[] terrain = GeneratedMaps.terrain(rx << 8 | ry);
				byte[] locs = GeneratedMaps.locs(rx << 8 | ry);
				if (terrain == null || locs == null) {
					continue;
				}
				out.write(0); // whole region, not an 8x8 sub-chunk
				out.write(rx);
				out.write(ry);
				writer.write(out, rx, ry, terrain, locs);
			}
		}
		return new Buffer(out.toByteArray());
	}

	/** Decodes plane 0 of a terrain file into underlay ids, overlay ids and overlay shapes (all 64x64, [x][y]). */
	private static int[][][] decodeTerrain(byte[] terrain) {
		int[][] underlay = new int[64][64];
		int[][] overlay = new int[64][64];
		int[][] shape = new int[64][64];
		Buffer b = new Buffer(terrain);
		for (int plane = 0; plane < 4; plane++) {
			for (int x = 0; x < 64; x++) {
				for (int y = 0; y < 64; y++) {
					while (true) {
						int op = b.g1();
						if (op == 0) {
							break;
						}
						if (op == 1) {
							b.g1();
							break;
						}
						if (op <= 49) {
							int id = b.g1();
							if (plane == 0) {
								overlay[x][y] = id;
								shape[x][y] = op - 2; // shape << 2 | rotation, as the world map stores it
							}
						} else if (op <= 81) {
							// collision settings
						} else if (plane == 0) {
							underlay[x][y] = op - 81;
						}
					}
				}
			}
		}
		return new int[][][]{underlay, overlay, shape};
	}

	public static Buffer underlay(Map map) {
		return build(map, new RegionWriter() {
			@Override
			public void write(ByteArrayOutputStream out, int rx, int ry, byte[] terrain, byte[] locs) {
				int[][] underlay = decodeTerrain(terrain)[0];
				for (int x = 0; x < 64; x++) {
					for (int y = 0; y < 64; y++) {
						out.write(underlay[x][y]);
					}
				}
			}
		});
	}

	public static Buffer overlay(Map map) {
		return build(map, new RegionWriter() {
			@Override
			public void write(ByteArrayOutputStream out, int rx, int ry, byte[] terrain, byte[] locs) {
				int[][][] t = decodeTerrain(terrain);
				for (int x = 0; x < 64; x++) {
					for (int y = 0; y < 64; y++) {
						int id = t[1][x][y];
						out.write(id);
						if (id != 0) {
							out.write(t[2][x][y]);
						}
					}
				}
			}
		});
	}

	/** Generated maps have no second overlay layer. */
	public static Buffer overlay2(Map map) {
		return new Buffer(new byte[0]);
	}

	public static Buffer locs(Map map) {
		return build(map, new RegionWriter() {
			@Override
			public void write(ByteArrayOutputStream out, int rx, int ry, byte[] terrain, byte[] locs) {
				int[][] scene = new int[64][64];
				int[][] function = new int[64][64];
				Buffer b = new Buffer(locs);
				int id = -1;
				while (true) {
					int delta = b.gVarSmart();
					if (delta == 0) {
						break;
					}
					id += delta;
					int pos = 0;
					while (true) {
						int p = b.gsmarts();
						if (p == 0) {
							break;
						}
						pos += p - 1;
						int flags = b.g1();
						if (pos >> 12 != 0) {
							continue;
						}
						int x = pos >> 6 & 0x3F;
						int y = pos & 0x3F;
						LocType type = LocTypeList.get(id);
						if (type == null) {
							continue;
						}
						if (type.mapfunction != -1) {
							function[x][y] = id + 1;
						}
						if (type.mapscene != -1 && scene[x][y] == 0) {
							int rotation = flags & 0x3;
							int angle = type.mapSceneRotated ? (rotation + type.mapSceneAngleOffset) & 0x3 : 0; // same rule as the minimap
							scene[x][y] = (type.mapscene + 1) | angle << 14 | (type.width & 0xF) << 16 | (type.length & 0xF) << 20;
						}
					}
				}
				for (int x = 0; x < 64; x++) {
					for (int y = 0; y < 64; y++) {
						int flags = (scene[x][y] != 0 ? 0x2 : 0) | (function[x][y] != 0 ? 0x4 : 0);
						out.write(flags);
						if (scene[x][y] != 0) {
							write3(out, scene[x][y]);
						}
						if (function[x][y] != 0) {
							write3(out, function[x][y]);
						}
					}
				}
			}
		});
	}

	private static void write3(ByteArrayOutputStream out, int v) {
		out.write(v >> 16);
		out.write(v >> 8);
		out.write(v);
	}
}
