package rts;

import rt4.Camera;
import rt4.Chat;
import rt4.GlRenderer;
import rt4.JagString;
import rt4.Keyboard;
import rt4.MouseWheel;
import rt4.Player;
import rt4.PlayerList;
import rt4.SceneGraph;
import rt4.ScriptRunner;
import rts.render.WorldRenderer;

/**
 * The RTS view: a free camera that is not tied to the hero (toggle with V while chat is closed).
 *
 * <ul>
 *   <li>W A S D pan, relative to where the camera faces. Hold Shift to pan faster.</li>
 *   <li>Mouse wheel or Page Up / Page Down zooms.</li>
 *   <li>Left / Right arrows (or Q / E) rotate, Up / Down arrows tilt, all the way to straight down.</li>
 *   <li>Space jumps back to the hero.</li>
 * </ul>
 *
 * While it is on, the client tells the server which tile it looks at, so NPC updates follow the
 * camera (see {@link RtsProtocol#sendCamera}). The camera is HD only: the software renderer can only
 * draw 25 tiles around the eye.
 *
 * <p>Positions are in scene fine units (128 per tile, relative to {@link Camera#originX}), like the
 * rest of the client. The focus can leave the 104x104 scene when the whole-map renderer has the map;
 * the classic scene renderer was changed to cope with an eye outside the scene.
 */
public final class RtsCamera {

	public static volatile boolean active = false;

	/** Set by interface code when it used this tick's mouse wheel (scrolling a list), so we don't zoom too. */
	public static boolean wheelConsumed = false;

	public static final int MIN_PITCH = 128;
	/** Straight down. */
	public static final int MAX_PITCH = 512;
	public static final int MIN_ZOOM = 500;
	/** Start angle (2048 units per turn): 45 degrees round, about 35 degrees down, like an isometric view. */
	public static final int ISO_YAW = 256;
	public static final int ISO_PITCH = 200;
	/** Furthest zoom when only the 104x104 scene is drawn. */
	public static final int MAX_ZOOM_SCENE = 9000;
	/** Furthest zoom with the whole-map renderer. */
	public static final int MAX_ZOOM_WORLD = 40000;

	/** Look-at point, scene fine units. */
	private static double focusX;
	private static double focusY;
	private static double focusZ;
	private static double zoom = 2600;
	private static double zoomTarget = 2600;
	private static double pitch = 400;
	private static double yaw = 0;

	/** Scene origin the focus is relative to; the scene moves when the hero walks far. */
	private static int originX;
	private static int originY;

	private static long lastFrameNanos;
	private static int lastSentX = -1;
	private static int lastSentY = -1;
	private static int sendCooldown = 0;
	private static boolean sentInactive = true;

	private RtsCamera() {
	}

	/** Toggles RTS view (the V keybind). */
	public static void toggle() {
		if (active) {
			disable();
		} else {
			enable();
		}
	}

	public static void enable() {
		if (!GlRenderer.enabled) {
			Chat.add(null, 0, JagString.of("RTS view needs HD mode (Graphics options, or Ctrl+O)."));
			return;
		}
		if (PlayerList.self == null) {
			return;
		}
		focusX = PlayerList.self.xFine;
		focusY = PlayerList.self.yFine;
		originX = Camera.originX;
		originY = Camera.originY;
		focusZ = groundHeight(focusX, focusY);
		// Always start at the isometric angle: turned 45 degrees, looking down about 35 degrees.
		yaw = ISO_YAW;
		pitch = ISO_PITCH;
		zoomTarget = zoom = Math.max(MIN_ZOOM, Math.min(zoom, maxZoom()));
		lastFrameNanos = System.nanoTime();
		active = true;
		RtsViewDistance.enter();
		sendCooldown = 0;
		lastSentX = -1;
	}

	public static void disable() {
		if (!active) {
			return;
		}
		active = false;
		Camera.yawTarget = yaw;
		RtsViewDistance.exit();
		sendCamera(false);
	}

	/** Called when the scene is torn down (logout, renderer switch). */
	public static void reset() {
		active = false;
		sentInactive = true;
		RtsViewDistance.exit();
	}

	private static int maxZoom() {
		return WorldRenderer.isReady() ? MAX_ZOOM_WORLD : MAX_ZOOM_SCENE;
	}

	/** Once per render frame, instead of the normal arrow key camera. */
	public static void frame() {
		long now = System.nanoTime();
		double dt = Math.min(0.1d, (now - lastFrameNanos) / 1.0e9d);
		lastFrameNanos = now;
		if (!GlRenderer.enabled || PlayerList.self == null) {
			disable();
			return;
		}
		followOrigin();
		boolean keys = !RtsInput.chatOpen;
		boolean[] down = Keyboard.pressedKeys;

		// Rotate and tilt.
		if (down[Keyboard.KEY_LEFT] || keys && down[KEY_Q]) {
			yaw -= 900 * dt;
		}
		if (down[Keyboard.KEY_RIGHT] || keys && down[KEY_E]) {
			yaw += 900 * dt;
		}
		yaw = ((yaw % 2048) + 2048) % 2048;
		if (down[Keyboard.KEY_UP]) {
			pitch += 300 * dt;
		}
		if (down[Keyboard.KEY_DOWN]) {
			pitch -= 300 * dt;
		}
		pitch = Math.max(MIN_PITCH, Math.min(MAX_PITCH, pitch));

		// Zoom with Page Up / Page Down (the wheel is handled per logic tick).
		if (down[KEY_PAGE_UP]) {
			zoomTarget /= Math.pow(2.5d, dt);
		}
		if (down[KEY_PAGE_DOWN]) {
			zoomTarget *= Math.pow(2.5d, dt);
		}
		zoomTarget = Math.max(MIN_ZOOM, Math.min(maxZoom(), zoomTarget));
		zoom += (zoomTarget - zoom) * Math.min(1.0d, dt * 12.0d);

		// Pan relative to the camera's facing. Yaw 0 looks north (+y).
		if (keys) {
			double forward = 0;
			double right = 0;
			if (down[KEY_W]) forward += 1;
			if (down[KEY_S]) forward -= 1;
			if (down[KEY_D]) right += 1;
			if (down[KEY_A]) right -= 1;
			if (forward != 0 || right != 0) {
				double speed = (zoom * 1.1d + 1200.0d) * dt;
				if (down[Keyboard.KEY_SHIFT]) {
					speed *= 2.5d;
				}
				double len = Math.sqrt(forward * forward + right * right);
				forward /= len;
				right /= len;
				double a = yaw * Math.PI * 2.0d / 2048.0d;
				double sin = Math.sin(a);
				double cos = Math.cos(a);
				// Matches Camera.calculateRenderPosition: the eye sits at focus + (sin, -cos) * distance.
				focusX += (-sin * forward + cos * right) * speed;
				focusY += (cos * forward + sin * right) * speed;
			}
			if (down[KEY_SPACE]) {
				focusX = PlayerList.self.xFine;
				focusY = PlayerList.self.yFine;
			}
		}
		clampFocus();
		double ground = groundHeight(focusX, focusY);
		focusZ += (ground - focusZ) * Math.min(1.0d, dt * 8.0d);
	}

	/** Once per logic tick (50 per second), from the main game loop. */
	public static void logicTick() {
		boolean wheelUsed = wheelConsumed;
		wheelConsumed = false;
		if (!active) {
			return;
		}
		int wheel = MouseWheel.wheelRotation;
		if (wheel != 0 && !wheelUsed && mouseOverViewport()) {
			zoomTarget *= Math.pow(1.18d, wheel);
			zoomTarget = Math.max(MIN_ZOOM, Math.min(maxZoom(), zoomTarget));
		}
		RtsViewDistance.update((int) zoom);
		if (sendCooldown > 0) {
			sendCooldown--;
		}
		sendCamera(true);
	}

	/** Keeps the focus on the same world tile when the scene is rebuilt around a new origin. */
	private static void followOrigin() {
		if (originX != Camera.originX || originY != Camera.originY) {
			focusX += (originX - Camera.originX) * 128.0d;
			focusY += (originY - Camera.originY) * 128.0d;
			originX = Camera.originX;
			originY = Camera.originY;
		}
	}

	private static boolean mouseOverViewport() {
		int x = ScriptRunner.interfaceMouseX;
		int y = ScriptRunner.interfaceMouseY;
		return x >= ScriptRunner.viewportLeft && y >= ScriptRunner.viewportTop
			&& x < ScriptRunner.viewportLeft + ScriptRunner.viewportWidth
			&& y < ScriptRunner.viewportTop + ScriptRunner.viewportHeight;
	}

	private static void sendCamera(boolean on) {
		if (!on) {
			if (!sentInactive) {
				RtsProtocol.sendCamera(lastSentX < 0 ? 0 : lastSentX, lastSentY < 0 ? 0 : lastSentY, false);
				sentInactive = true;
			}
			return;
		}
		int tileX = Camera.originX + ((int) focusX >> 7);
		int tileY = Camera.originY + ((int) focusY >> 7);
		boolean moved = Math.abs(tileX - lastSentX) + Math.abs(tileY - lastSentY) >= 2;
		if (sentInactive || moved && sendCooldown == 0) {
			RtsProtocol.sendCamera(tileX, tileY, true);
			lastSentX = tileX;
			lastSentY = tileY;
			sentInactive = false;
			sendCooldown = 10; // at most 5 per second
		}
	}

	/** Keeps the focus on the map: the generated map when the whole-map renderer has it, else the scene. */
	private static void clampFocus() {
		double minX = 0;
		double minY = 0;
		double maxX = SceneGraph.width * 128 - 1;
		double maxY = SceneGraph.length * 128 - 1;
		if (WorldRenderer.isReady()) {
			minX = Math.min(minX, (WorldRenderer.minTileX() - Camera.originX) * 128.0d);
			minY = Math.min(minY, (WorldRenderer.minTileY() - Camera.originY) * 128.0d);
			maxX = Math.max(maxX, (WorldRenderer.maxTileX() + 1 - Camera.originX) * 128.0d - 1);
			maxY = Math.max(maxY, (WorldRenderer.maxTileY() + 1 - Camera.originY) * 128.0d - 1);
		}
		focusX = Math.max(minX, Math.min(maxX, focusX));
		focusY = Math.max(minY, Math.min(maxY, focusY));
	}

	private static int groundHeight(double x, double y) {
		int fx = (int) x;
		int fy = (int) y;
		if (fx >= 0 && fy >= 0 && fx < SceneGraph.width * 128 && fy < SceneGraph.length * 128) {
			return SceneGraph.getTileHeight(Player.plane, fx, fy);
		}
		if (WorldRenderer.isReady()) {
			return WorldRenderer.heightAt(Camera.originX * 128 + fx, Camera.originY * 128 + fy);
		}
		return (int) focusZ;
	}

	/** Sets {@link Camera#renderX} etc. for this frame. Called from the scene renderer. */
	public static void applyRenderPosition() {
		followOrigin();
		double p = pitch * Math.PI * 2.0d / 2048.0d;
		double a = yaw * Math.PI * 2.0d / 2048.0d;
		double horizontal = Math.cos(p) * zoom;
		double up = Math.sin(p) * zoom;
		Camera.renderX = (int) Math.round(focusX + Math.sin(a) * horizontal);
		Camera.renderY = (int) Math.round(focusY - Math.cos(a) * horizontal);
		Camera.renderZ = (int) Math.round(focusZ - 50 - up);
		Camera.cameraPitch = (int) Math.round(pitch) & 0x7FF;
		Camera.cameraYaw = (int) Math.round(yaw) & 0x7FF;
	}

	/** Look-at tile in absolute coordinates, for the HUD. */
	public static int focusTileX() {
		return Camera.originX + ((int) focusX >> 7);
	}

	public static int focusTileY() {
		return Camera.originY + ((int) focusY >> 7);
	}

	/** Moves the look-at point to the centre of an absolute tile (control group double-tap). */
	public static void lookAt(int tileX, int tileY) {
		if (!active) {
			return;
		}
		followOrigin();
		focusX = (tileX - Camera.originX) * 128.0d + 64;
		focusY = (tileY - Camera.originY) * 128.0d + 64;
		clampFocus();
	}

	public static double zoom() {
		return zoom;
	}

	// Client key codes (see Keyboard.CODE_MAP).
	static final int KEY_W = 33;
	static final int KEY_A = 48;
	static final int KEY_S = 49;
	static final int KEY_D = 50;
	static final int KEY_Q = 32;
	static final int KEY_E = 34;
	static final int KEY_R = 35;
	static final int KEY_V = 67;
	static final int KEY_B = 68;
	static final int KEY_M = 70;
	static final int KEY_SPACE = 83;
	static final int KEY_PAGE_UP = 104;
	static final int KEY_PAGE_DOWN = 105;
	static final int KEY_ESCAPE = 13;
}
