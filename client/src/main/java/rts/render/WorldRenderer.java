package rts.render;

/** Placeholder; filled in with the whole-map renderer. */
public final class WorldRenderer {
	private WorldRenderer() {
	}

	public static boolean isReady() {
		return false;
	}

	public static int minTileX() { return 0; }
	public static int minTileY() { return 0; }
	public static int maxTileX() { return 0; }
	public static int maxTileY() { return 0; }

	public static int heightAt(int worldFineX, int worldFineY) {
		return 0;
	}
}
