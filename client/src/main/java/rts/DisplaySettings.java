package rts;

import rt4.DisplayMode;
import rt4.FogManager;
import rt4.GameShell;
import rt4.GlRenderer;
import rt4.GlobalConfig;
import rt4.SceneGraph;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * Client display options added by the RTS fork: GUI scale, stretched fixed mode and render distance.
 *
 * <p>GUI scale and stretched mode work by keeping the game's own (logical) resolution, which the
 * interfaces and the 3D view are laid out in, separate from the size of the AWT canvas on screen.
 * The canvas is {@link #scale} times larger than the logical resolution. In HD the OpenGL viewport
 * and scissor are multiplied by {@link GameShell#canvasScale}, so the GPU draws straight to the
 * full-size canvas; in SD the software frame buffer is scaled when it is drawn to the canvas. Mouse
 * coordinates are divided by {@link #scale} on the way in.
 *
 * <p>Settings are saved to {@code ~/.warofthegods/display.properties}.
 */
public final class DisplaySettings {

	public static final int FIXED_WIDTH = 765;
	public static final int FIXED_HEIGHT = 503;

	/** GUI scale choices offered in the settings window, in percent. */
	public static final int[] GUI_SCALES = {100, 125, 150, 175, 200, 250, 300, 400};

	/** Render distance limits in tiles (radius around the camera). The scene is 104x104 tiles. */
	public static final int MIN_RENDER_DISTANCE = 25;
	public static final int MAX_RENDER_DISTANCE = 104;
	public static final int DEFAULT_RENDER_DISTANCE = 56;

	/** GUI scale in percent, applied to resizable mode and (when not stretched) to fixed mode. */
	public static volatile int guiScalePercent = 100;

	/** Fixed mode fills the window, keeping its aspect ratio. */
	public static volatile boolean stretchedFixed = false;

	/** Render distance in tiles, HD only (SD keeps the original 25). */
	public static volatile int renderDistance = DEFAULT_RENDER_DISTANCE;

	/** Factor from logical game pixels to AWT canvas units, for the current layout. */
	public static double scale = 1.0d;

	/** AWT size of the canvas for the current layout. */
	private static int canvasPixelWidth = -1;
	private static int canvasPixelHeight = -1;

	private static volatile boolean layoutDirty = false;
	private static volatile boolean renderDistanceDirty = false;

	private DisplaySettings() {
	}

	/**
	 * Works out the logical canvas size, margins and scale for the current frame size, and stores them in
	 * {@link GameShell}. Replaces the size code that was repeated in GameShell and DisplayMode.
	 */
	public static void layout(boolean resizable) {
		int frameWidth = GameShell.frameWidth;
		int frameHeight = GameShell.frameHeight;
		double fit = Math.min(frameWidth / (double) FIXED_WIDTH, frameHeight / (double) FIXED_HEIGHT);
		double s;
		if (resizable) {
			// Never let the logical size drop below the fixed layout, or the interfaces break.
			s = Math.max(1.0d, Math.min(guiScalePercent / 100.0d, fit));
			GameShell.canvasWidth = Math.max(1, (int) (frameWidth / s));
			GameShell.canvasHeight = Math.max(1, (int) (frameHeight / s));
			canvasPixelWidth = frameWidth;
			canvasPixelHeight = frameHeight;
			GameShell.leftMargin = 0;
			GameShell.topMargin = 0;
		} else {
			s = stretchedFixed ? fit : Math.min(guiScalePercent / 100.0d, fit);
			s = Math.max(1.0d, s);
			GameShell.canvasWidth = FIXED_WIDTH;
			GameShell.canvasHeight = FIXED_HEIGHT;
			canvasPixelWidth = (int) Math.round(FIXED_WIDTH * s);
			canvasPixelHeight = (int) Math.round(FIXED_HEIGHT * s);
			GameShell.leftMargin = (frameWidth - canvasPixelWidth) / 2;
			GameShell.topMargin = stretchedFixed ? Math.max(0, (frameHeight - canvasPixelHeight) / 2) : 0;
		}
		scale = s;
		updateCanvasScale();
	}

	/** Sets {@link GameShell#canvasScale}: the OS HiDPI factor times our own scale. */
	public static void updateCanvasScale() {
		double osScale = 1.0d;
		try {
			osScale = GameShell.getCurrentDevice().getDefaultConfiguration().getDefaultTransform().getScaleX();
		} catch (Throwable ignored) {
		}
		double canvasScale = osScale * scale;
		if (canvasScale != GameShell.canvasScale) {
			GameShell.canvasScale = canvasScale;
			if (GlRenderer.enabled && GlRenderer.gl != null) {
				GlRenderer.gl.glLineWidth((float) canvasScale);
			}
		}
	}

	public static int canvasPixelWidth() {
		return canvasPixelWidth > 0 ? canvasPixelWidth : GameShell.canvasWidth;
	}

	public static int canvasPixelHeight() {
		return canvasPixelHeight > 0 ? canvasPixelHeight : GameShell.canvasHeight;
	}

	/** Converts an AWT canvas coordinate (mouse event) to a logical game coordinate. */
	public static int toLogical(int awtCoordinate) {
		if (scale == 1.0d) {
			return awtCoordinate;
		}
		return (int) Math.floor(awtCoordinate / scale);
	}

	/** Tile radius the scene should be built with for the current renderer. */
	public static int sceneVisibility() {
		return GlRenderer.enabled ? GlobalConfig.TILE_DISTANCE : 25;
	}

	/** Asks the client to apply new GUI scale / stretch settings on the next frame. */
	public static void requestLayout() {
		layoutDirty = true;
	}

	/** Asks the client to apply a new render distance on the next frame. */
	public static void requestRenderDistance() {
		renderDistanceDirty = true;
	}

	/** Called by the client once per frame, on the game thread. */
	public static void tick() {
		if (layoutDirty) {
			layoutDirty = false;
			// Same path as a window resize: recompute sizes now, then let DisplayMode redo the rest.
			GameShell.updateCanvasSize();
			DisplayMode.canvasReplaceTime = 1L;
		}
		if (renderDistanceDirty) {
			renderDistanceDirty = false;
			applyRenderDistance();
		}
	}

	private static void applyRenderDistance() {
		setViewDistance(renderDistance);
		if (!GlRenderer.enabled || SceneGraph.visibleTiles == null) {
			return;
		}
		int visibility = GlobalConfig.TILE_DISTANCE;
		SceneGraph.visibility = visibility;
		SceneGraph.visibleTiles = new boolean[visibility + visibility + 1][visibility + visibility + 1];
		SceneGraph.visibilityPoints = new boolean[visibility + visibility + 2][visibility + visibility + 2];
		FogManager.invalidateFog();
	}

	private static void setViewDistance(int tiles) {
		tiles = Math.max(MIN_RENDER_DISTANCE, Math.min(MAX_RENDER_DISTANCE, tiles));
		GlobalConfig.TILE_DISTANCE = tiles;
		GlobalConfig.VIEW_DISTANCE = tiles * 128;
		GlobalConfig.VIEW_FADE_DISTANCE = ((float) tiles / 28.0f) * 256.0f;
	}

	private static File file() {
		return new File(System.getProperty("user.home"), ".warofthegods" + File.separator + "display.properties");
	}

	/** Loads saved settings. Call once at startup, before the first layout. */
	public static void load() {
		File file = file();
		if (file.isFile()) {
			Properties props = new Properties();
			try (InputStream in = new FileInputStream(file)) {
				props.load(in);
				guiScalePercent = clamp(Integer.parseInt(props.getProperty("guiScale", "100").trim()), 50, 400);
				stretchedFixed = Boolean.parseBoolean(props.getProperty("stretchedFixed", "false").trim());
				renderDistance = clamp(Integer.parseInt(props.getProperty("renderDistance", String.valueOf(DEFAULT_RENDER_DISTANCE)).trim()), MIN_RENDER_DISTANCE, MAX_RENDER_DISTANCE);
			} catch (Exception ex) {
				System.err.println("Could not read " + file + ": " + ex);
			}
		}
		setViewDistance(renderDistance);
	}

	public static void save() {
		File file = file();
		Properties props = new Properties();
		props.setProperty("guiScale", String.valueOf(guiScalePercent));
		props.setProperty("stretchedFixed", String.valueOf(stretchedFixed));
		props.setProperty("renderDistance", String.valueOf(renderDistance));
		try {
			file.getParentFile().mkdirs();
			try (OutputStream out = new FileOutputStream(file)) {
				props.store(out, "War of the Gods client display settings");
			}
		} catch (Exception ex) {
			System.err.println("Could not write " + file + ": " + ex);
		}
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
