package rts.render;

import com.jogamp.opengl.GL2;
import rt4.Camera;
import rt4.GlCleaner;
import rt4.GlRenderer;
import rt4.Preferences;
import rt4.client;
import rts.GeneratedMaps;
import rts.RtsCamera;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole-map renderer (HD only).
 *
 * <p>The 2009 client only knows a 104x104 tile scene and draws it model by model. On a generated map
 * we have every region in memory ({@link GeneratedMaps}), so this renderer decodes the whole map
 * ({@link WorldData}), bakes each 64x64 region once into a GPU vertex and index buffer
 * ({@link TerrainBuilder}, {@link LocBuilder}, {@link RegionMesh}), and draws a region in a handful of
 * calls. That is what lets the RTS camera see all of a 512x512 map at full detail: no level of
 * detail, just batching.
 *
 * <p>It draws around the classic scene, not instead of it: the live 104x104 scene keeps everything
 * that moves or changes (NPCs, players, opened doors, felled trees, ground items), and the baked map
 * leaves out the chunks the live scene covers. The baked copy uses the same models, textures and GL
 * lights as the live one, so the seam doesn't show.
 *
 * <p>Hooks for later effects: {@link RenderPass} (before/after the scene), {@link WorldLighting}
 * (day/night), {@link Emissive} and {@link #drawEmissive} (glow/bloom).
 *
 * <p>Today it draws in RTS view only. In normal view the render distance stays within the live scene.
 */
public final class WorldRenderer {

	/** Milliseconds of baking per frame, so a new map streams in without a long freeze. */
	private static final long BAKE_BUDGET_NANOS = 6_000_000L;

	/** The classic scene uses ints for camera-relative maths; past this distance it would overflow. */
	private static final int CLASSIC_SCENE_MAX_DISTANCE = 22000;

	/** Depth bias layers (see GlRenderer.setDepthLayer): baked ground sits just behind live ground. */
	private static final float TERRAIN_LAYER = 240.0F;
	private static final float OBJECT_LAYER = 151.5F;

	/** Set to false to turn the whole-map renderer off (for comparing, or if a driver misbehaves). */
	public static volatile boolean enabled = true;

	private static WorldData world;
	private static TerrainBuilder terrainBuilder;
	private static LocBuilder locBuilder;
	private static RegionMesh[] terrain;
	private static RegionMesh[] objects;
	private static boolean[] baked;
	private static int bakedCount;
	private static int regionCount;
	private static int nextBake;

	private static int builtVersion = -1;
	/** A map arrives one region at a time; wait until it stops changing before decoding it all. */
	private static final long SETTLE_NANOS = 1_000_000_000L;
	private static int seenVersion = -1;
	private static long seenVersionAt;
	private static int builtContext = -1;
	private static boolean builtHdLighting;
	private static long triangles;

	private static final List<RenderPass> passes = new ArrayList<RenderPass>();

	/** Whether the classic scene is drawn this frame (false when the eye is too far from it). */
	private static boolean classicVisible = true;

	private WorldRenderer() {
	}

	public static void addPass(RenderPass pass) {
		passes.add(pass);
	}

	public static void removePass(RenderPass pass) {
		passes.remove(pass);
	}

	/** True once at least one region is baked. */
	public static boolean isReady() {
		return enabled && world != null && bakedCount > 0;
	}

	/** Map bounds in world tiles (inclusive). Only meaningful when {@link #isReady()}. */
	public static int minTileX() {
		return world == null ? 0 : world.baseX;
	}

	public static int minTileY() {
		return world == null ? 0 : world.baseY;
	}

	public static int maxTileX() {
		return world == null ? 0 : world.baseX + world.width - 1;
	}

	public static int maxTileY() {
		return world == null ? 0 : world.baseY + world.length - 1;
	}

	/** Ground height at a world fine position (128 per tile), negative is up. */
	public static int heightAt(int worldFineX, int worldFineY) {
		WorldData w = world;
		if (w == null) {
			return 0;
		}
		return w.heightAt(worldFineX - (w.baseX << 7), worldFineY - (w.baseY << 7));
	}

	/** Progress text for the HUD, or null when there is nothing to say. */
	public static String status() {
		if (!enabled || world == null) {
			return null;
		}
		if (bakedCount < regionCount) {
			return "Building map " + bakedCount + "/" + regionCount;
		}
		return null;
	}

	public static long triangleCount() {
		return triangles;
	}

	/** Per frame on the GL thread: notices a new map, and bakes regions within the frame budget. */
	public static void tick() {
		if (!GlRenderer.enabled || !enabled) {
			return;
		}
		int version = GeneratedMaps.version;
		if (version != seenVersion) {
			seenVersion = version;
			seenVersionAt = System.nanoTime();
		}
		boolean mapSettled = System.nanoTime() - seenVersionAt >= SETTLE_NANOS;
		if (builtVersion != version && mapSettled || builtContext != GlCleaner.contextId || builtHdLighting != Preferences.highDetailLighting) {
			rebuild();
		}
		if (world == null || bakedCount >= regionCount) {
			return;
		}
		if (client.gameState != 30) {
			// Let the live scene finish loading first: it needs the cache downloads more.
			return;
		}
		long start = System.nanoTime();
		int tried = 0;
		while (tried < regionCount && System.nanoTime() - start < BAKE_BUDGET_NANOS) {
			int r = nextBake;
			nextBake = (nextBake + 1) % regionCount;
			tried++;
			if (baked[r] || !world.present[r]) {
				continue;
			}
			int rx = r / world.regionsY;
			int ry = r % world.regionsY;
			if (!locBuilder.ready(rx, ry)) {
				continue; // models still downloading; try again next frame
			}
			bake(r, rx, ry);
		}
	}

	private static void rebuild() {
		builtVersion = GeneratedMaps.version;
		builtContext = GlCleaner.contextId;
		builtHdLighting = Preferences.highDetailLighting;
		terrain = null;
		objects = null;
		bakedCount = 0;
		triangles = 0;
		nextBake = 0;
		world = WorldData.decode();
		if (world == null) {
			regionCount = 0;
			terrainBuilder = null;
			locBuilder = null;
			return;
		}
		regionCount = world.regionsX * world.regionsY;
		terrain = new RegionMesh[regionCount];
		objects = new RegionMesh[regionCount];
		baked = new boolean[regionCount];
		int missing = 0;
		for (int r = 0; r < regionCount; r++) {
			if (!world.present[r]) {
				baked[r] = true;
				missing++;
			}
		}
		bakedCount = missing;
		terrainBuilder = new TerrainBuilder(world);
		locBuilder = new LocBuilder(world);
	}

	private static void bake(int r, int rx, int ry) {
		MeshBuilder ground = new MeshBuilder();
		terrainBuilder.build(rx, ry, ground);
		RegionMesh.Data groundData = ground.finish();
		if (groundData != null) {
			terrain[r] = new RegionMesh(groundData);
			triangles += groundData.triangleCount;
		}
		MeshBuilder locs = new MeshBuilder();
		locBuilder.build(rx, ry, locs);
		RegionMesh.Data locData = locs.finish();
		if (locData != null) {
			objects[r] = new RegionMesh(locData);
			triangles += locData.triangleCount;
		}
		baked[r] = true;
		bakedCount++;
	}

	/** True if the baked map should be drawn this frame. */
	public static boolean active() {
		return enabled && GlRenderer.enabled && RtsCamera.active && world != null && bakedCount > 0;
	}

	/**
	 * Decides whether the classic scene can be drawn this frame. The eye position is in scene units
	 * (relative to the scene origin), as in Camera.renderX/Y/Z.
	 */
	public static boolean classicSceneVisible(int eyeX, int eyeZ, int eyeY) {
		if (!active()) {
			classicVisible = true;
			return true;
		}
		double dx = eyeX - 52 * 128;
		double dy = eyeY - 52 * 128;
		double dz = eyeZ;
		classicVisible = Math.sqrt(dx * dx + dy * dy + dz * dz) < CLASSIC_SCENE_MAX_DISTANCE;
		return classicVisible;
	}

	public static void beforeScene() {
		for (int i = 0; i < passes.size(); i++) {
			passes.get(i).beforeScene();
		}
		WorldLighting.apply();
	}

	public static void afterScene() {
		for (int i = 0; i < passes.size(); i++) {
			passes.get(i).afterScene();
		}
	}

	/**
	 * Draws the baked map. Call with the scene's projection and camera rotation set, before the
	 * classic scene. The eye position is in scene units, as in Camera.renderX/Y/Z.
	 */
	public static void drawWorld(int eyeX, int eyeZ, int eyeY) {
		if (!active()) {
			return;
		}
		draw(eyeX, eyeZ, eyeY, false);
	}

	/** Draws only emissive geometry of the baked map: for a future glow pass. */
	public static void drawEmissive(int eyeX, int eyeZ, int eyeY) {
		if (!active()) {
			return;
		}
		draw(eyeX, eyeZ, eyeY, true);
	}

	private static void draw(int eyeX, int eyeZ, int eyeY, boolean emissiveOnly) {
		GL2 gl = GlRenderer.gl;
		WorldData w = world;
		// Scene chunks, in world chunk coordinates.
		int sceneChunkX = Camera.originX >> 3;
		int sceneChunkY = Camera.originY >> 3;
		boolean hole = classicVisible;
		for (int pass = 0; pass < 2; pass++) {
			boolean transparent = pass == 1;
			for (int r = 0; r < regionCount; r++) {
				RegionMesh ground = terrain[r];
				RegionMesh locs = objects[r];
				if (ground == null && locs == null) {
					continue;
				}
				int rx = r / w.regionsY;
				int ry = r % w.regionsY;
				int regionTileX = w.baseX + (rx << 6);
				int regionTileY = w.baseY + (ry << 6);
				long groundHidden = 0L;
				long locsHidden = 0L;
				if (hole) {
					// Live scene: chunks 0-12 from its origin. Its outermost tiles aren't drawn, so the
					// baked ground stays under the outer ring of chunks (just behind the live ground).
					groundHidden = chunkMask(regionTileX >> 3, regionTileY >> 3, sceneChunkX + 1, sceneChunkY + 1, sceneChunkX + 11, sceneChunkY + 11);
					locsHidden = chunkMask(regionTileX >> 3, regionTileY >> 3, sceneChunkX, sceneChunkY, sceneChunkX + 12, sceneChunkY + 12);
				}
				gl.glPushMatrix();
				gl.glTranslatef((float) (((regionTileX - Camera.originX) << 7) - eyeX), (float) -eyeZ, (float) (((regionTileY - Camera.originY) << 7) - eyeY));
				if (ground != null && groundHidden != -1L) {
					GlRenderer.setDepthLayer(TERRAIN_LAYER);
					ground.draw(groundHidden, transparent, emissiveOnly);
				}
				if (locs != null && locsHidden != -1L) {
					GlRenderer.setDepthLayer(OBJECT_LAYER);
					locs.draw(locsHidden, transparent, emissiveOnly);
				}
				gl.glPopMatrix();
			}
		}
		GlRenderer.setDepthLayer(0.0F);
	}

	/** Bit c (x * 8 + y) set for each of the region's chunks inside [minX..maxX] x [minY..maxY]. */
	private static long chunkMask(int regionChunkX, int regionChunkY, int minX, int minY, int maxX, int maxY) {
		long mask = 0L;
		for (int cx = 0; cx < 8; cx++) {
			int wx = regionChunkX + cx;
			if (wx < minX || wx > maxX) {
				continue;
			}
			for (int cy = 0; cy < 8; cy++) {
				int wy = regionChunkY + cy;
				if (wy >= minY && wy <= maxY) {
					mask |= 1L << (cx * 8 + cy);
				}
			}
		}
		return mask;
	}
}
