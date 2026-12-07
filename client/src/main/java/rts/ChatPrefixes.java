package rts;

import rt4.JagString;

/**
 * Chat prefixes for War of the Gods.
 *
 * <ul>
 *   <li>{@code /command} runs a command (was {@code ::command}).</li>
 *   <li>{@code ::message} talks in clan chat (was {@code /message}).</li>
 *   <li>{@code //message} is still global chat, unchanged.</li>
 * </ul>
 *
 * The server still sees the old wire format: commands go through {@link rt4.Cheat#execute} as
 * {@code ::command}, and clan messages are sent as public chat starting with {@code /}, which is how
 * the server recognises them. So no server change is needed for the swap.
 */
public final class ChatPrefixes {

	private ChatPrefixes() {
	}

	/** True if the typed line is a command ({@code /x}, but not {@code //x} global chat). */
	public static boolean isCommand(JagString typed) {
		String s = typed.toString();
		return s.length() > 1 && s.charAt(0) == '/' && s.charAt(1) != '/';
	}

	/** Turns a typed {@code /command} into the {@code ::command} form the rest of the client expects. */
	public static JagString toLegacyCommand(JagString typed) {
		return JagString.of("::" + typed.toString().substring(1));
	}

	/** Turns a typed chat line into what the server expects: {@code ::message} becomes clan chat. */
	public static JagString toWireChat(JagString typed) {
		String s = typed.toString();
		if (s.startsWith("::")) {
			return JagString.of("/" + s.substring(2));
		}
		return typed;
	}
}
