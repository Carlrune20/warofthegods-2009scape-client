package rts;

import rt4.FogManager;
import rt4.GlobalConfig;
import rt4.GlRenderer;
import rt4.SceneGraph;

/**
 * View distance while the RTS camera is on. The eye is far above the ground, so the far plane, fog
 * and tile culling distance follow the zoom, and the scene's visibility grid covers the whole
 * 104x104 scene. Leaving RTS view puts the player's render distance setting back.
 */
public final class RtsViewDistance {

	/** Whole scene: the grid is centred on a tile inside the scene, so 104 always reaches every tile. */
	private static final int RTS_VISIBILITY = 104;

	private static int appliedDistance = -1;

	private RtsViewDistance() {
	}

	static void enter() {
		if (!GlRenderer.enabled || SceneGraph.visibleTiles == null) {
			return;
		}
		setVisibility(RTS_VISIBILITY);
		appliedDistance = -1;
	}

	static void exit() {
		appliedDistance = -1;
		// Same path as changing the render distance in the settings window.
		DisplaySettings.requestRenderDistance();
	}

	/** Per logic tick: far plane and fog far enough to see the ground (and the horizon) from the eye. */
	static void update(int zoom) {
		if (!GlRenderer.enabled) {
			return;
		}
		if (SceneGraph.visibility != RTS_VISIBILITY && SceneGraph.visibleTiles != null) {
			setVisibility(RTS_VISIBILITY);
		}
		int distance = zoom + 160 * 128;
		if (Math.abs(distance - appliedDistance) < 256) {
			return;
		}
		appliedDistance = distance;
		GlobalConfig.VIEW_DISTANCE = distance;
		// Fog only at the very edge, so the map reads clearly from above.
		GlobalConfig.VIEW_FADE_DISTANCE = 2048.0f;
		FogManager.invalidateFog();
	}

	/**
	 * Reference distance for {@link GlRenderer#setDepthLayer}. Depth layers keep ground behind the
	 * objects standing on it. The client tunes them for eyes about 3000 units away; much further away
	 * their order flips (ground ends up in front of trees), which RTS zoom easily reaches. In RTS view
	 * the reference grows with the far plane, so the order holds for everything that is drawn.
	 */
	public static float depthReference() {
		if (!RtsCamera.active) {
			return 3000.0F;
		}
		return Math.max(3000.0F, GlobalConfig.VIEW_DISTANCE * 0.5F);
	}

	private static void setVisibility(int visibility) {
		SceneGraph.visibility = visibility;
		SceneGraph.visibleTiles = new boolean[visibility + visibility + 1][visibility + visibility + 1];
		SceneGraph.visibilityPoints = new boolean[visibility + visibility + 2][visibility + visibility + 2];
	}
}
