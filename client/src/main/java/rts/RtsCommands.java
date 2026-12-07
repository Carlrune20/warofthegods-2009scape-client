package rts;

import rt4.Chat;
import rt4.JagString;
import rts.render.WorldRenderer;

/**
 * Client-side commands for the RTS view and the whole-map renderer. Commands reach here in their
 * internal "::name" form (typed as /name, see {@link ChatPrefixes}).
 */
public final class RtsCommands {

	private RtsCommands() {
	}

	/** @return true if the command was handled here (and must not go to the server). */
	public static boolean handle(String command) {
		String[] parts = command.trim().toLowerCase().split("\\s+");
		if (parts.length == 0) {
			return false;
		}
		switch (parts[0]) {
			case "::rts":
				// Bare /rts toggles the view; /rts <command> is a game command for the server.
				if (parts.length > 1) {
					return false;
				}
				RtsCamera.toggle();
				return true;
			case "::worldrender":
				if (parts.length > 1) {
					WorldRenderer.enabled = parts[1].equals("on") || parts[1].equals("1") || parts[1].equals("true");
				} else {
					WorldRenderer.enabled = !WorldRenderer.enabled;
				}
				say("Whole-map renderer " + (WorldRenderer.enabled ? "on" : "off") + ".");
				return true;
			case "::worldinfo":
				String status = WorldRenderer.status();
				say("Whole-map renderer: " + (WorldRenderer.enabled ? "on" : "off")
					+ (WorldRenderer.isReady() ? ", map " + (WorldRenderer.maxTileX() - WorldRenderer.minTileX() + 1) + "x" + (WorldRenderer.maxTileY() - WorldRenderer.minTileY() + 1) : ", no generated map")
					+ ", " + WorldRenderer.triangleCount() + " triangles baked" + (status != null ? " (" + status + ")" : "") + ".");
				return true;
			default:
				return false;
		}
	}

	private static void say(String text) {
		Chat.add(null, 0, JagString.of(text));
	}
}
