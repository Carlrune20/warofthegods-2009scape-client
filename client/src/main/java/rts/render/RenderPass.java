package rts.render;

/**
 * A step that runs around the 3D scene each frame, HD only. This is where future effects plug in:
 * a day/night pass adjusts {@link WorldLighting} in {@link #beforeScene}, a bloom pass redirects
 * drawing into its own framebuffer in {@link #beforeScene} and composites the glow
 * ({@link WorldRenderer#drawEmissive}) in {@link #afterScene}.
 *
 * <p>Register passes with {@link WorldRenderer#addPass}. Both methods run on the GL thread with the
 * scene's projection and camera rotation set.
 */
public interface RenderPass {

	/** Before anything of the 3D scene is drawn (after the colour/depth clear). */
	void beforeScene();

	/** After the classic scene (and entities) are drawn, before the 2D interfaces. */
	void afterScene();
}
