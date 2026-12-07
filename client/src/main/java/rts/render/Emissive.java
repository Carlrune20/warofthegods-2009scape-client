package rts.render;

import java.util.HashSet;
import java.util.Set;

/**
 * Which geometry gives off light: fire, lava, glowing eyes. The whole-map renderer keeps emissive
 * triangles in their own draw groups ({@link RegionMesh.Group#emissive}) so a later glow/bloom pass
 * can draw just them into a bright buffer, without touching the rest of the scene.
 *
 * <p>Nothing glows yet: this is the tagging half of the hook. To mark something, add its texture id
 * or loc id below (or from a config file later). Textures cover most cases (the 2009 fire and lava
 * are textured); loc ids cover whole objects such as braziers.
 */
public final class Emissive {

	private static final Set<Integer> TEXTURES = new HashSet<Integer>();
	private static final Set<Integer> LOCS = new HashSet<Integer>();

	private Emissive() {
	}

	public static void addTexture(int textureId) {
		TEXTURES.add(textureId);
	}

	public static void addLoc(int locId) {
		LOCS.add(locId);
	}

	public static boolean isEmissiveTexture(int textureId) {
		return textureId >= 0 && TEXTURES.contains(textureId);
	}

	public static boolean isEmissiveLoc(int locId) {
		return LOCS.contains(locId);
	}
}
