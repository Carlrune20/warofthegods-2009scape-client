package rts.render;

import rt4.ColorUtils;
import rt4.FloType;
import rt4.FloTypeList;
import rt4.FluType;
import rt4.FluTypeList;
import rt4.Rasteriser;
import rt4.SceneGraph;

/**
 * Builds the ground of one region from {@link WorldData}, following the client's HD tile code
 * (SceneGraph.buildGlPlainTiles / computeGlTileVertex): underlay colours blended over an 11x11
 * area, overlay shapes and rotations, per-corner normals for GL lighting, and the floor textures.
 *
 * <p>Simplified compared to the classic path: textures don't blend into neighbouring tiles, and
 * there is no water material or floor shadows. From RTS height the difference is hard to see.
 */
final class TerrainBuilder {

	/** HD tile lightness without shadows (SceneGraph: 74 - shadow). */
	private static final int LIGHTNESS = 74;

	private final WorldData world;
	/** Blended underlay colour (packed HSL) per tile, -1 where there is no underlay. */
	private final int[][] blended;
	/** Corner normals, unit length, [width + 1][length + 1]. */
	private final float[][] normalX;
	private final float[][] normalY;
	private final float[][] normalZ;

	TerrainBuilder(WorldData world) {
		this.world = world;
		this.blended = blendUnderlays(world);
		int w = world.width + 1;
		int l = world.length + 1;
		normalX = new float[w][l];
		normalY = new float[w][l];
		normalZ = new float[w][l];
		int[][] h = world.heights;
		for (int x = 0; x < w; x++) {
			for (int y = 0; y < l; y++) {
				int dx = h[Math.min(x + 1, w - 1)][y] - h[Math.max(x - 1, 0)][y];
				int dy = h[x][Math.min(y + 1, l - 1)] - h[x][Math.max(y - 1, 0)];
				float len = (float) Math.sqrt(dx * dx + dy * dy + 65536);
				normalX[x][y] = dx / len;
				normalY[x][y] = -256.0F / len;
				normalZ[x][y] = dy / len;
			}
		}
	}

	/** The classic 11x11 box blur of underlay hue, saturation and lightness (SceneGraph, HD and SD). */
	private static int[][] blendUnderlays(WorldData world) {
		int w = world.width;
		int l = world.length;
		int[][] out = new int[w][l];
		// Column sums over y-5..y+5, then a running sum over x-5..x+5.
		long[][] hue = new long[w][l];
		long[][] sat = new long[w][l];
		long[][] light = new long[w][l];
		long[][] chroma = new long[w][l];
		int[][] count = new int[w][l];
		for (int x = 0; x < w; x++) {
			long sh = 0, ss = 0, sl = 0, sc = 0;
			int sn = 0;
			for (int y = -5; y < l; y++) {
				int add = y + 5;
				if (add < l) {
					int u = world.underlays[x][add];
					if (u > 0) {
						FluType t = FluTypeList.get(u - 1);
						sh += t.weightedHue;
						ss += t.saturation;
						sl += t.lightness;
						sc += t.chroma;
						sn++;
					}
				}
				int rem = y - 6;
				if (rem >= 0) {
					int u = world.underlays[x][rem];
					if (u > 0) {
						FluType t = FluTypeList.get(u - 1);
						sh -= t.weightedHue;
						ss -= t.saturation;
						sl -= t.lightness;
						sc -= t.chroma;
						sn--;
					}
				}
				if (y >= 0) {
					hue[x][y] = sh;
					sat[x][y] = ss;
					light[x][y] = sl;
					chroma[x][y] = sc;
					count[x][y] = sn;
				}
			}
		}
		for (int y = 0; y < l; y++) {
			long sh = 0, ss = 0, sl = 0, sc = 0;
			int sn = 0;
			for (int x = -5; x < w; x++) {
				int add = x + 5;
				if (add < w) {
					sh += hue[add][y];
					ss += sat[add][y];
					sl += light[add][y];
					sc += chroma[add][y];
					sn += count[add][y];
				}
				int rem = x - 6;
				if (rem >= 0) {
					sh -= hue[rem][y];
					ss -= sat[rem][y];
					sl -= light[rem][y];
					sc -= chroma[rem][y];
					sn -= count[rem][y];
				}
				if (x >= 0) {
					if (world.underlays[x][y] == 0 || sn <= 0 || sc == 0) {
						out[x][y] = -1;
					} else {
						out[x][y] = ColorUtils.packHsl((int) (sl / sn), (int) (ss / sn), (int) (sh * 256 / sc));
					}
				}
			}
		}
		return out;
	}

	/** Adds the ground of region (rx, ry) (map-local region indices) to {@code mesh}. */
	void build(int rx, int ry, MeshBuilder mesh) {
		int x0 = rx << 6;
		int y0 = ry << 6;
		for (int lx = 0; lx < 64; lx++) {
			for (int ly = 0; ly < 64; ly++) {
				mesh.setChunk((lx >> 3) * 8 + (ly >> 3));
				buildTile(x0 + lx, y0 + ly, x0, y0, mesh);
			}
		}
	}

	private void buildTile(int x, int y, int x0, int y0, MeshBuilder mesh) {
		int under = world.underlays[x][y];
		int over = world.overlays[x][y];
		if (under == 0 && over == 0) {
			return;
		}
		int shape = world.shapes[x][y];
		int rotation = world.rotations[x][y];

		if (under > 0) {
			FluType flu = FluTypeList.get(under - 1);
			int texture = flu.texture;
			float scale = flu.textureScale <= 0 ? 128.0F : flu.textureScale;
			int hsl = blended[x][y];
			int sw = underColor(texture, x, y, hsl);
			int se = underColor(texture, x + 1, y, hsl);
			int ne = underColor(texture, x + 1, y + 1, hsl);
			int nw = underColor(texture, x, y + 1, hsl);
			// The underlay part of an overlay tile is the shape's remainder (OVERLAY_SHAPE_VERTICES).
			int[] polygon = over == 0 ? SceneGraph.UNDERLAY_SHAPE_VERTICES[0] : SceneGraph.OVERLAY_SHAPE_VERTICES[shape];
			addPolygon(mesh, polygon, over == 0 ? 0 : rotation, x, y, x0, y0, texture, scale, sw, se, ne, nw);
		}
		if (over > 0) {
			FloType flo = FloTypeList.get(over - 1);
			int texture = flo.texture;
			if (texture >= 0 && !Rasteriser.textureProvider.isTextureRepeating(texture)) {
				texture = -1;
			}
			int hsl;
			if (texture >= 0) {
				// Textured floors: the texture carries the colour; light it like a plain white floor.
				hsl = 127;
			} else if (flo.baseColor == -1) {
				return; // invisible overlay
			} else {
				hsl = flo.baseColor;
			}
			int color = (SceneGraph.getTexturedColor(texture, hsl, LIGHTNESS) << 8) | 0xFF;
			float scale = flo.textureScale <= 0 ? 128.0F : flo.textureScale;
			addPolygon(mesh, SceneGraph.UNDERLAY_SHAPE_VERTICES[shape], rotation, x, y, x0, y0, texture, scale, color, color, color, color);
		}
	}

	/** Packed RGBA of the underlay at corner (cx, cy), falling back to the tile's own colour. */
	private int underColor(int texture, int cx, int cy, int fallbackHsl) {
		int hsl = -1;
		if (cx < world.width && cy < world.length) {
			hsl = blended[cx][cy];
		}
		if (hsl == -1) {
			hsl = fallbackHsl;
		}
		if (hsl == -1) {
			hsl = 127;
		}
		return (SceneGraph.getTexturedColor(texture, hsl, LIGHTNESS) << 8) | 0xFF;
	}

	/**
	 * Adds a convex tile polygon (points 0..128 in tile space, as in the classic shape tables) as a
	 * triangle fan. Positions are relative to the region's south-west corner.
	 */
	private void addPolygon(MeshBuilder mesh, int[] points, int rotation, int x, int y, int x0, int y0, int texture, float scale, int sw, int se, int ne, int nw) {
		int n = points.length / 2;
		if (n < 3) {
			return;
		}
		int first = -1;
		int prev = -1;
		for (int i = 0; i < n; i++) {
			int vx = points[i * 2];
			int vy = points[i * 2 + 1];
			int tmp;
			if (rotation == 1) {
				tmp = vx;
				vx = vy;
				vy = 128 - tmp;
			} else if (rotation == 2) {
				vx = 128 - vx;
				vy = 128 - vy;
			} else if (rotation == 3) {
				tmp = vx;
				vx = 128 - vy;
				vy = tmp;
			}
			int[][] h = world.heights;
			int south = vx * h[x + 1][y] + (128 - vx) * h[x][y] >> 7;
			int north = vx * h[x + 1][y + 1] + (128 - vx) * h[x][y + 1] >> 7;
			int height = south * (128 - vy) + north * vy >> 7;
			float fx = vx / 128.0F;
			float fy = vy / 128.0F;
			float nx = lerp2(normalX, x, y, fx, fy);
			float ny = lerp2(normalY, x, y, fx, fy);
			float nz = lerp2(normalZ, x, y, fx, fy);
			int color = SceneGraph.getSmoothedHeight(vy, SceneGraph.getSmoothedHeight(vx, sw, se), SceneGraph.getSmoothedHeight(vx, nw, ne));
			float px = ((x - x0) << 7) + vx;
			float py = ((y - y0) << 7) + vy;
			// Texture coordinates continue across regions (region size is a multiple of every scale).
			float u = (float) ((x << 7) + vx) / scale;
			float v = (float) ((y << 7) + vy) / scale;
			int index = mesh.vertex(px, height, py, color, nx, ny, nz, u, v);
			if (i == 0) {
				first = index;
			} else if (i >= 2) {
				mesh.triangle(texture, false, first, prev, index);
			}
			prev = index;
		}
	}

	private static float lerp2(float[][] a, int x, int y, float fx, float fy) {
		float s = a[x][y] + (a[x + 1][y] - a[x][y]) * fx;
		float n = a[x][y + 1] + (a[x + 1][y + 1] - a[x][y + 1]) * fx;
		return s + (n - s) * fy;
	}
}
