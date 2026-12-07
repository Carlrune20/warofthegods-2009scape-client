package rts.game;

import rt4.Cheat;
import rt4.JagString;
import rt4.PlayerList;
import rt4.ScriptRunner;
import rt4.client;

import java.util.ArrayList;
import java.util.List;

/**
 * The game menu (B): set up a new game and manage teams. It shows the server's lobby (team gods,
 * computer players, who joined where, map size, deathmatch) and its buttons send the same `/rts`
 * commands you could type, so the server stays the one place the rules live.
 */
public final class TeamMenu {

	public static boolean open = false;
	private static final List<Draw.Button> buttons = new ArrayList<Draw.Button>();
	private static final int W = 420;

	private TeamMenu() {
	}

	public static void toggle() {
		open = !open;
		if (open) {
			RtsOrders.requestLobby();
		}
	}

	private static void command(String cmd) {
		Cheat.sendCheatPacket(JagString.of("::rts " + cmd));
	}

	/** @return true if the click was on the menu. */
	static boolean onClick(int mx, int my, int button) {
		if (!open) {
			return false;
		}
		for (Draw.Button b : buttons) {
			if (b.contains(mx, my)) {
				if (button == 1 && b.enabled && b.action != null) {
					b.action.run();
				}
				return true;
			}
		}
		return false;
	}

	public static void draw() {
		buttons.clear();
		if (!open || client.gameState != 30) {
			return;
		}
		int teams = RtsState.lobbyTeams.size();
		int h = 108 + teams * 28 + 70;
		int x = ScriptRunner.viewportLeft + ScriptRunner.viewportWidth / 2 - W / 2;
		int y = ScriptRunner.viewportTop + Math.max(8, ScriptRunner.viewportHeight / 2 - h / 2);
		int mx = ScriptRunner.interfaceMouseX, my = ScriptRunner.interfaceMouseY;
		Draw.fillAlpha(x, y, W, h, 0x14110c, 225);
		Draw.rect(x, y, W, h, 0x8a7650);
		Draw.textBold("War of the Gods", x + 10, y + 18, 0xffd27a);
		String state = RtsState.lobbyGameState == 1 ? "A game is running." : RtsState.lobbyGameState == 2 ? "The last game is over." : "No game running.";
		Draw.text(state + (RtsState.lobbyOpen ? " New game being set up:" : " Settings for the next game:"), x + 10, y + 36, 0xffffff);
		add(x + W - 26, y + 4, 22, 20, "X", null, true, new Runnable() {
			public void run() {
				open = false;
			}
		}, mx, my);

		int row = y + 50;
		String me = PlayerList.self == null ? "" : PlayerList.self.getName().toString().toLowerCase().replace(' ', '_');
		for (int i = 0; i < teams; i++) {
			final int n = i + 1;
			RtsState.LobbyTeam t = RtsState.lobbyTeams.get(i);
			int colour = t.god < RtsState.GOD_COLOURS.length ? RtsState.GOD_COLOURS[t.god] : 0xffffff;
			StringBuilder who = new StringBuilder();
			for (String m : t.members) {
				if (who.length() > 0) who.append(", ");
				who.append(m);
			}
			boolean mine = RtsState.lobbyMyPick == i || t.members.contains(me);
			Draw.textBold(n + ". " + RtsState.GODS[t.god], x + 10, row + 16, colour);
			Draw.text(who.length() > 0 ? who.toString() : t.ai ? "computer" : "open", x + 110, row + 16, mine ? 0xffd27a : 0xcccccc);
			final String nextGod = RtsState.GODS[(t.god + 1) % RtsState.GODS.length].toLowerCase();
			add(x + W - 214, row, 50, 22, mine ? "Joined" : "Join", null, !mine, new Runnable() {
				public void run() {
					command("join " + n);
				}
			}, mx, my);
			add(x + W - 160, row, 50, 22, "God", null, true, new Runnable() {
				public void run() {
					command("team god " + n + " " + nextGod);
				}
			}, mx, my);
			final boolean ai = t.ai;
			add(x + W - 106, row, 50, 22, ai ? "AI on" : "AI off", null, true, new Runnable() {
				public void run() {
					command("team ai " + n + (ai ? " off" : " on"));
				}
			}, mx, my);
			add(x + W - 52, row, 40, 22, "-", null, teams > 1, new Runnable() {
				public void run() {
					command("team remove " + n);
				}
			}, mx, my);
			row += 28;
		}
		add(x + 10, row, 96, 22, "+ Saradomin", null, teams < 8, new Runnable() {
			public void run() {
				command("team add saradomin");
			}
		}, mx, my);
		add(x + 110, row, 96, 22, "+ Zamorak", null, teams < 8, new Runnable() {
			public void run() {
				command("team add zamorak");
			}
		}, mx, my);
		row += 32;

		final int size = RtsState.lobbyMapSize;
		Draw.text("Map " + size + "x" + size, x + 10, row + 15, 0xffffff);
		add(x + 110, row, 24, 22, "-", null, size > 128, new Runnable() {
			public void run() {
				command("set size " + Math.max(128, size - 64));
			}
		}, mx, my);
		add(x + 138, row, 24, 22, "+", null, size < 512, new Runnable() {
			public void run() {
				command("set size " + Math.min(512, size + 64));
			}
		}, mx, my);
		final boolean dm = RtsState.lobbyDeathmatch;
		add(x + 180, row, 120, 22, dm ? "Deathmatch: on" : "Deathmatch: off", null, true, new Runnable() {
			public void run() {
				command("deathmatch " + (dm ? "off" : "on"));
			}
		}, mx, my);
		Draw.text("Cap " + RtsState.lobbyUnitCap, x + 310, row + 15, 0xcccccc);
		row += 34;

		add(x + 10, row, 96, 26, "New game", null, true, new Runnable() {
			public void run() {
				command("newgame");
			}
		}, mx, my);
		add(x + 110, row, 96, 26, "Start", null, true, new Runnable() {
			public void run() {
				command("start");
				open = false;
			}
		}, mx, my);
		add(x + 210, row, 96, 26, "End game", null, RtsState.lobbyGameState != 0, new Runnable() {
			public void run() {
				command("end");
			}
		}, mx, my);
		add(x + 310, row, 96, 26, "Surrender", null, RtsState.lobbyGameState == 1 && RtsState.myTeam != RtsState.NONE, new Runnable() {
			public void run() {
				command("surrender");
			}
		}, mx, my);
		row += 34;
		Draw.text("Teams nobody joins are played by the computer. B or Esc closes.", x + 10, row + 10, 0x9a9a9a);
		// The panel swallows clicks.
		buttons.add(new Draw.Button(x, y, W, h, "", null, false, null));
	}

	private static void add(int x, int y, int w, int h, String label, String line2, boolean enabled, Runnable action, int mx, int my) {
		Draw.Button b = new Draw.Button(x, y, w, h, label, line2, enabled, action);
		Draw.button(b, b.contains(mx, my), enabled);
		buttons.add(b);
	}
}
