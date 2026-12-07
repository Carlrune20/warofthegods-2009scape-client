package rts;

import rt4.Fonts;
import rt4.JagString;
import rt4.client;

/** Small status text in the bottom left of the game view: chat state and RTS view. */
public final class RtsHud {

	private static final JagString CHAT_CLOSED = JagString.of("Press Enter to chat");
	private static final JagString CHAT_OPEN = JagString.of("Chat open (Enter sends, Esc closes)");
	private static final int YELLOW = 0xffff00;
	private static final int WHITE = 0xffffff;

	private RtsHud() {
	}

	public static void draw(int x, int y, int width, int height) {
		if (client.gameState != 30 || Fonts.p12Full == null) {
			return;
		}
		rts.game.RtsControls.drawHud(x, y, width, height);
		rts.game.TeamMenu.draw();
		int left = x + 6;
		int bottom = y + height - 6;
		Fonts.p12Full.renderLeft(RtsInput.chatOpen ? CHAT_OPEN : CHAT_CLOSED, left, bottom, RtsInput.chatOpen ? WHITE : YELLOW, 0);
		String status = rts.render.WorldRenderer.status();
		if (status != null) {
			Fonts.p12Full.renderLeft(JagString.of(status), left, bottom - 30, WHITE, 0);
		}
		if (RtsCamera.active) {
			JagString line = JagString.of("RTS view (V to leave)  " + RtsCamera.focusTileX() + ", " + RtsCamera.focusTileY());
			Fonts.p12Full.renderLeft(line, left, bottom - 15, YELLOW, 0);
		}
	}
}
