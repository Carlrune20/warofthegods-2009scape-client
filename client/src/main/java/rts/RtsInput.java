package rts;

import rt4.InterfaceList;
import rt4.Keyboard;
import rt4.Protocol;
import rt4.client;

/**
 * Toggleable chat and keybinds.
 *
 * <p>In the 2009 client every key goes to the chat box. Here chat starts closed: letter keys are
 * keybinds, and Enter opens chat. While chat is open, keys type as usual; Enter sends the line and
 * closes chat again, Escape closes it without sending.
 *
 * <p>Keybinds (chat closed): V toggles RTS view, M opens the world map, B opens the game menu
 * ({@link rts.game.TeamMenu}), R turns the building being placed, Escape cancels placing or clears the RTS selection.
 * Digits are control groups ({@link rts.game.RtsControls#controlGroupKey}): Ctrl+digit sets, Shift+digit adds,
 * digit selects (twice: centre).
 * WASD, Q/E and Space move the RTS camera; they are read from the held-key state in {@link RtsCamera}.
 *
 * <p>Input boxes the server opens ("Enter amount", names, long text) open chat by themselves so you
 * can type straight away. Input boxes that interfaces open on their own (like "Add friend") need
 * Enter first.
 */
public final class RtsInput {

	/** True while keys go to the chat box. */
	public static volatile boolean chatOpen = false;

	/** Swallow the newline character AWT sends right after the Enter that opened chat. */
	private static boolean swallowNewline = false;

	private RtsInput() {
	}

	/**
	 * Called for every queued key before interfaces see it. {@code code} is a client key code or -1,
	 * {@code ch} a typed character or -1 (AWT sends a press and a typed event separately).
	 *
	 * @return true to pass the key to interfaces (chat box), false to swallow it.
	 */
	public static boolean filter(int code, int ch) {
		if (client.gameState != 30) {
			return true;
		}
		if (chatOpen) {
			if (swallowNewline && (ch == '\n' || ch == '\r')) {
				swallowNewline = false;
				return false;
			}
			swallowNewline = false;
			if (code == Keyboard.KEY_ENTER) {
				// Let the chat box send the line, then close.
				chatOpen = false;
				return true;
			}
			if (code == RtsCamera.KEY_ESCAPE) {
				chatOpen = false;
				return false;
			}
			return true;
		}
		if (code == Keyboard.KEY_ENTER) {
			chatOpen = true;
			swallowNewline = true;
			return false;
		}
		if (ch >= 0) {
			// Typed characters only ever feed text boxes.
			return false;
		}
		if (code < 0) {
			return true;
		}
		if (keybind(code)) {
			return false;
		}
		// Keys that would edit the chat line or recall chat history stay out of the chat box. The camera
		// reads arrow and Page keys from the held-key state, so it still gets them.
		return !isTextKey(code);
	}

	private static boolean keybind(int code) {
		// Digits are control groups: 1 to 9 are codes 16 to 24, 0 is 25.
		if (code >= 16 && code <= 25 && !Keyboard.pressedKeys[Keyboard.KEY_ALT]) {
			return rts.game.RtsControls.controlGroupKey(code == 25 ? 0 : code - 15,
				Keyboard.pressedKeys[Keyboard.KEY_CTRL], Keyboard.pressedKeys[Keyboard.KEY_SHIFT]);
		}
		if (Keyboard.pressedKeys[Keyboard.KEY_CTRL] || Keyboard.pressedKeys[Keyboard.KEY_ALT]) {
			return false;
		}
		switch (code) {
			case RtsCamera.KEY_V:
				RtsCamera.toggle();
				return true;
			case RtsCamera.KEY_M:
				openWorldMap();
				return true;
			case RtsCamera.KEY_B:
				rts.game.TeamMenu.toggle();
				return true;
			case RtsCamera.KEY_R:
				return rts.game.RtsControls.rotatePlacement();
			case RtsCamera.KEY_ESCAPE:
				if (rts.game.TeamMenu.open) {
					rts.game.TeamMenu.open = false;
					return true;
				}
				return rts.game.RtsControls.escape();
			default:
				return false;
		}
	}

	private static boolean isTextKey(int code) {
		return code == Keyboard.KEY_BACK_SPACE
			|| code == RtsCamera.KEY_SPACE
			|| code >= 16 && code <= 74 // digits, letters and punctuation
			|| code >= 96 && code <= 105; // arrows, Insert, Delete, Home, End, Page Up/Down (chat history and cursor)
	}

	/**
	 * Server input boxes are client scripts 107 (private message), 108 (number), 109 (short text)
	 * and 110 (long text). They are typed in the chat box, so open it.
	 */
	public static void onServerScript(int scriptId) {
		if (scriptId >= 107 && scriptId <= 110) {
			chatOpen = true;
			swallowNewline = false;
		}
	}

	/** Clicks the world map button: 548:66 in fixed mode, 746:110 in resizable mode. */
	private static void openWorldMap() {
		int hash = InterfaceList.topLevelInterface == 746 ? (746 << 16 | 110) : (548 << 16 | 66);
		Protocol.outboundBuffer.p1isaac(155);
		Protocol.outboundBuffer.p4(hash);
		Protocol.outboundBuffer.p2(-1);
	}
}
