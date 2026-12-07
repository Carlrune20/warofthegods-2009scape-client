package rts.render;

import rt4.FogManager;

/**
 * One place for the scene's light, so a day/night cycle can drive it later.
 *
 * <p>Today the 2009 renderer owns the light: {@link FogManager} sets one sun direction and colour
 * per area (from the atmosphere/environment data), a weaker opposite light and an ambient term, all
 * as fixed-function GL lights, and every HD model and tile is lit by them. The whole-map renderer
 * draws with the same GL lights, so near and far geometry always match.
 *
 * <p>The hook: set {@link #override} and {@link #sunDirection} / colours, and call
 * {@link #apply()} each frame (from a {@link RenderPass#beforeScene}) after the atmosphere update.
 * The values go into the same GL lights, so the classic scene, entities and the whole map all follow.
 * Fog colour can be driven the same way through {@link FogManager#setFogColor}.
 */
public final class WorldLighting {

	/** When false (the default) the 2009 atmosphere decides the light, as it always has. */
	public static boolean override = false;

	/** Direction the light comes from, in scene axes (x east, y down, z north). */
	public static final float[] sunDirection = {-50.0F, -60.0F, -50.0F};
	/** Sun colour as 0xRRGGBB, and the strengths used by FogManager.setLightParams. */
	public static int sunColor = 0xffffff;
	public static float ambient = 1.1523438F;
	public static float sunDiffuse = 0.69921875F;
	public static float backDiffuse = 1.2F;

	private WorldLighting() {
	}

	/** Pushes the override into the GL lights. Does nothing unless {@link #override} is set. */
	public static void apply() {
		if (!override) {
			return;
		}
		FogManager.setLightPosition(sunDirection[0], sunDirection[1], sunDirection[2]);
		FogManager.setLightParams(sunColor, ambient, sunDiffuse, backDiffuse);
	}
}
