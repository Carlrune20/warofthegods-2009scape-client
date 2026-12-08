package rts.game;

import rt4.Camera;
import rt4.Cs1ScriptRunner;
import rt4.Keyboard;
import rt4.Mouse;
import rt4.Npc;
import rt4.NpcList;
import rt4.Player;
import rt4.PlayerList;
import rt4.SceneGraph;
import rt4.ScriptRunner;
import rts.RtsCamera;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RTS controls in the RTS view (V): selecting units and buildings, giving orders, placing buildings,
 * and the command bar.
 *
 * <ul>
 *   <li>Left-click a unit or building of yours to select it, drag a box to select units, Shift adds.</li>
 *   <li>Right-click: soldiers attack the enemy unit, player or building under the mouse, otherwise move there
 *   (Ctrl: attack-move). Workers hunt the animal, chop the tree or mine the rock under the mouse, build, farm or
 *   drop off at one of your buildings, otherwise walk there. With only a building selected, right-click sets
 *   its rally point.</li>
 *   <li>The command bar: workers get build buttons, a building gets train and cancel buttons, soldiers
 *   get stop and attack-move.</li>
 *   <li>Placing: a footprint follows the mouse (green where it fits as far as the client knows, red where it
 *   overlaps a building); left-click places it, Shift-click places and keeps placing, right-click or Escape
 *   cancels.</li>
 * </ul>
 *
 * Screen positions are worked out while the 3D scene is drawn ({@link #drawWorldOverlay}), with the same
 * projection the client uses for overhead text, and used for picking on the next logic tick.
 */
public final class RtsControls {

	private static final List<Integer> selected = new ArrayList<Integer>();
	private static int selectedBuilding = -1;

	/** Building kind being placed, or -1. */
	private static int placing = -1;
	/** Next left-click in the world attack-moves the selection. */
	private static boolean attackMoveArmed = false;

	private static boolean dragging = false;
	private static boolean pressInWorld = false;
	private static int dragX, dragY, dragEndX, dragEndY;

	/** Screen positions from the last frame: npc index -> {footX, footY, topY}. */
	private static final Map<Integer, int[]> npcScreen = new HashMap<Integer, int[]>();
	/** Player index -> {footX, footY, topY}. */
	private static final Map<Integer, int[]> playerScreen = new HashMap<Integer, int[]>();
	private static int hoverTileX = -1, hoverTileY = -1;

	private static final List<Draw.Button> buttons = new ArrayList<Draw.Button>();

	/** Projection parameters of the frame being drawn. */
	private static int viewLeft, viewTop, viewWidth, viewHeight, viewZoom;

	private RtsControls() {
	}

	public static boolean active() {
		return RtsCamera.active && RtsState.inGame && RtsState.myTeam != RtsState.NONE && RtsState.gameState == 1;
	}

	public static void clearSelection() {
		selected.clear();
		selectedBuilding = -1;
		placing = -1;
		attackMoveArmed = false;
	}

	/** Drops units that died and a building that fell. */
	static void onState() {
		for (int i = selected.size() - 1; i >= 0; i--) {
			RtsState.Unit u = RtsState.units.get(selected.get(i));
			if (u == null || u.team != RtsState.myTeam) {
				selected.remove(i);
			}
		}
		if (selectedBuilding >= 0 && RtsState.building(selectedBuilding) == null) {
			selectedBuilding = -1;
		}
		if (RtsState.gameState != 1) {
			clearSelection();
		}
	}

	// ---------------------------------------------------------------- input

	/** Escape: cancel placing, then the armed attack-move, then the selection. */
	public static boolean escape() {
		if (placing >= 0 || attackMoveArmed) {
			placing = -1;
			attackMoveArmed = false;
			return true;
		}
		if (!selected.isEmpty() || selectedBuilding >= 0) {
			clearSelection();
			return true;
		}
		return false;
	}

	/**
	 * A mouse click this logic tick, before the client's own menu handling.
	 *
	 * @return true if the RTS controls used it (the client must not walk or open its menu).
	 */
	public static boolean onClick() {
		int button = Mouse.clickButton;
		if (button == 0 || Cs1ScriptRunner.isMenuOpen) {
			return false;
		}
		int mx = Mouse.clickX;
		int my = Mouse.clickY;
		if (TeamMenu.onClick(mx, my, button)) {
			return true;
		}
		if (!active()) {
			return false;
		}
		if (button == 1) {
			for (Draw.Button b : buttons) {
				if (b.contains(mx, my)) {
					if (b.enabled) {
						b.action.run();
					}
					return true;
				}
			}
		}
		if (!inWorld(mx, my)) {
			return false;
		}
		if (button == 1) {
			if (placing >= 0) {
				place();
				return true;
			}
			if (attackMoveArmed) {
				attackMoveArmed = false;
				if (hoverTileX >= 0 && !selected.isEmpty()) {
					RtsOrders.move(selected, hoverTileX, hoverTileY, true);
				}
				return true;
			}
			// Selection happens on release, so a drag can become a box.
			pressInWorld = true;
			dragging = false;
			dragX = dragEndX = mx;
			dragY = dragEndY = my;
			return true;
		}
		// Right click.
		if (placing >= 0 || attackMoveArmed) {
			placing = -1;
			attackMoveArmed = false;
			return true;
		}
		if (selected.isEmpty() && selectedBuilding < 0) {
			return false;
		}
		rightClick(mx, my);
		return true;
	}

	/** Once per logic tick: tracks box drags and finishes selection clicks. */
	/** Logic ticks left before the RTS camera jumps to the player (after a new game starts). */
	private static int recentreTicks = 0;

	static void newGame() {
		clearSelection();
		placing = -1;
		attackMoveArmed = false;
		recentreTicks = 100; // two seconds: time for the teleport and the new map to arrive
	}

	public static void logicTick() {
		if (recentreTicks > 0 && --recentreTicks == 0 && rts.RtsCamera.active) {
			rts.RtsCamera.disable();
			rts.RtsCamera.enable();
		}
		if (!active()) {
			pressInWorld = false;
			dragging = false;
			if (!RtsState.inGame || RtsState.gameState != 1) {
				placing = -1;
			}
			return;
		}
		if (!pressInWorld) {
			return;
		}
		if (Mouse.pressedButton == 1) {
			dragEndX = Mouse.lastMouseX;
			dragEndY = Mouse.lastMouseY;
			if (Math.abs(dragEndX - dragX) > 5 || Math.abs(dragEndY - dragY) > 5) {
				dragging = true;
			}
			return;
		}
		pressInWorld = false;
		boolean add = Keyboard.pressedKeys[Keyboard.KEY_SHIFT];
		if (dragging) {
			dragging = false;
			boxSelect(Math.min(dragX, dragEndX), Math.min(dragY, dragEndY), Math.max(dragX, dragEndX), Math.max(dragY, dragEndY), add);
		} else {
			clickSelect(dragX, dragY, add);
		}
	}

	private static boolean inWorld(int x, int y) {
		return x >= ScriptRunner.viewportLeft && y >= ScriptRunner.viewportTop
			&& x < ScriptRunner.viewportLeft + ScriptRunner.viewportWidth
			&& y < ScriptRunner.viewportTop + ScriptRunner.viewportHeight;
	}

	private static void clickSelect(int mx, int my, boolean add) {
		int npc = npcAt(mx, my, true);
		if (npc >= 0) {
			if (!add) {
				selected.clear();
			}
			selectedBuilding = -1;
			if (selected.contains(npc)) {
				selected.remove((Integer) npc);
			} else {
				selected.add(npc);
			}
			return;
		}
		RtsState.Building b = hoverTileX >= 0 ? RtsState.buildingAt(hoverTileX, hoverTileY) : null;
		if (b != null && b.team == RtsState.myTeam) {
			selected.clear();
			selectedBuilding = b.id;
			return;
		}
		if (!add) {
			clearSelection();
		}
	}

	private static void boxSelect(int x1, int y1, int x2, int y2, boolean add) {
		if (!add) {
			selected.clear();
		}
		selectedBuilding = -1;
		List<Integer> army = new ArrayList<Integer>();
		List<Integer> workers = new ArrayList<Integer>();
		for (Map.Entry<Integer, int[]> e : npcScreen.entrySet()) {
			RtsState.Unit u = RtsState.units.get(e.getKey());
			if (u == null || u.team != RtsState.myTeam) {
				continue;
			}
			int[] p = e.getValue();
			int midY = (p[1] + p[2]) / 2;
			if (p[0] >= x1 && p[0] <= x2 && midY >= y1 && midY <= y2) {
				(u.kind == RtsState.UNIT_WORKER ? workers : army).add(e.getKey());
			}
		}
		// A box over soldiers and workers takes the soldiers, as in most RTS games.
		for (Integer id : army.isEmpty() ? workers : army) {
			if (!selected.contains(id)) {
				selected.add(id);
			}
		}
	}

	/** The NPC under the mouse: mine only if {@code mine}, else enemies only. Returns the npc index or -1. */
	private static int npcAt(int mx, int my, boolean mine) {
		int best = -1;
		int bestDist = Integer.MAX_VALUE;
		for (Map.Entry<Integer, int[]> e : npcScreen.entrySet()) {
			RtsState.Unit u = RtsState.units.get(e.getKey());
			if (mine && (u == null || u.team != RtsState.myTeam)) {
				continue;
			}
			if (!mine && u != null && u.team == RtsState.myTeam) {
				continue;
			}
			int[] p = e.getValue();
			int halfW = Math.max(10, (p[1] - p[2]) / 3);
			if (mx < p[0] - halfW || mx > p[0] + halfW || my < p[2] - 4 || my > p[1] + 6) {
				continue;
			}
			int d = Math.abs(mx - p[0]) + Math.abs(my - (p[1] + p[2]) / 2);
			if (d < bestDist) {
				bestDist = d;
				best = e.getKey();
			}
		}
		return best;
	}

	private static int playerAt(int mx, int my) {
		for (Map.Entry<Integer, int[]> e : playerScreen.entrySet()) {
			int[] p = e.getValue();
			int halfW = Math.max(10, (p[1] - p[2]) / 3);
			if (mx >= p[0] - halfW && mx <= p[0] + halfW && my >= p[2] - 4 && my <= p[1] + 6) {
				return e.getKey();
			}
		}
		return -1;
	}

	private static void rightClick(int mx, int my) {
		List<Integer> army = new ArrayList<Integer>();
		List<Integer> workers = new ArrayList<Integer>();
		for (Integer id : selected) {
			RtsState.Unit u = RtsState.units.get(id);
			if (u != null) {
				(u.kind == RtsState.UNIT_WORKER ? workers : army).add(id);
			}
		}
		if (selected.isEmpty() && selectedBuilding >= 0) {
			if (hoverTileX >= 0) {
				RtsOrders.rally(selectedBuilding, hoverTileX, hoverTileY);
			}
			return;
		}
		int npc = npcAt(mx, my, false);
		// An NPC that is no team's unit is a wild animal (or monster): workers hunt it.
		boolean wild = npc >= 0 && RtsState.units.get(npc) == null;
		RtsState.Building b = hoverTileX >= 0 ? RtsState.buildingAt(hoverTileX, hoverTileY) : null;
		if (!army.isEmpty()) {
			int player = npc >= 0 ? -1 : playerAt(mx, my);
			if (npc >= 0) {
				RtsOrders.attackEntity(army, false, npc);
			} else if (player >= 0) {
				RtsOrders.attackEntity(army, true, player);
			} else if (b != null && b.team != RtsState.myTeam) {
				RtsOrders.building(army, b.id);
			} else if (hoverTileX >= 0) {
				RtsOrders.move(army, hoverTileX, hoverTileY, Keyboard.pressedKeys[Keyboard.KEY_CTRL]);
			}
		}
		if (!workers.isEmpty()) {
			if (b != null && b.team == RtsState.myTeam) {
				// Build it, farm it, or bring it what they carry.
				RtsOrders.building(workers, b.id);
			} else if (wild || hoverTileX >= 0) {
				// The server decides: hunt the animal, carve a carcass, chop the tree, mine the rock, or just walk there.
				RtsOrders.work(workers, hoverTileX, hoverTileY, wild ? npc : -1);
			}
		}
	}

	private static void place() {
		if (hoverTileX < 0 || placing < 0 || placing >= RtsState.buildingWidth.length) {
			return;
		}
		int w = RtsState.buildingWidth[placing];
		int h = RtsState.buildingHeight[placing];
		List<Integer> workers = new ArrayList<Integer>();
		for (Integer id : selected) {
			RtsState.Unit u = RtsState.units.get(id);
			if (u != null && u.kind == RtsState.UNIT_WORKER) {
				workers.add(id);
			}
		}
		RtsOrders.place(placing, hoverTileX - w / 2, hoverTileY - h / 2, workers);
		if (!Keyboard.pressedKeys[Keyboard.KEY_SHIFT]) {
			placing = -1;
		}
	}

	// ---------------------------------------------------------------- 3D overlay

	/**
	 * Called while the 3D scene's projection is set up (right after overhead text is drawn): works out
	 * screen positions for picking and draws rings, building outlines, the placement footprint and the
	 * selection box.
	 */
	public static void drawWorldOverlay(int top, int width, int left, int height, int zoom) {
		npcScreen.clear();
		playerScreen.clear();
		hoverTileX = hoverTileY = -1;
		if (!active()) {
			return;
		}
		viewLeft = left;
		viewTop = top;
		viewWidth = width;
		viewHeight = height;
		viewZoom = zoom;

		for (int i = 0; i < NpcList.size; i++) {
			int index = NpcList.ids[i];
			Npc npc = NpcList.npcs[index];
			if (npc == null || !npc.isVisible()) {
				continue;
			}
			int[] foot = project(npc.xFine, npc.yFine, 0);
			int[] head = project(npc.xFine, npc.yFine, npc.getModelHeight());
			if (foot == null || head == null) {
				continue;
			}
			npcScreen.put(index, new int[]{foot[0], foot[1], head[1]});
		}
		for (int i = 0; i < PlayerList.size; i++) {
			int index = PlayerList.ids[i];
			Player p = PlayerList.players[index];
			if (p == null || !p.isVisible()) {
				continue;
			}
			int[] foot = project(p.xFine, p.yFine, 0);
			int[] head = project(p.xFine, p.yFine, p.getModelHeight());
			if (foot != null && head != null) {
				playerScreen.put(index, new int[]{foot[0], foot[1], head[1]});
			}
		}
		findHoverTile(ScriptRunner.interfaceMouseX, ScriptRunner.interfaceMouseY);

		// Buildings: a footprint outline in the team colour, brighter when selected; health while damaged.
		for (RtsState.Building b : RtsState.buildings) {
			boolean sel = b.id == selectedBuilding;
			boolean hover = hoverTileX >= 0 && b.contains(hoverTileX, hoverTileY);
			int colour = RtsState.teamColour(b.team);
			outline(b.x, b.y, b.width, b.height, sel ? 0xffffff : colour);
			if (sel || hover || b.hpPercent < 100 || b.progress < 100) {
				int cx = tileFineX(b.x) + b.width * 64, cy = tileFineY(b.y) + b.height * 64;
				int[] c = insideScene(cx, cy) ? project(cx, cy, 300) : null;
				if (c != null) {
					Draw.bar(c[0] - 25, c[1], 50, b.hpPercent, colour);
					if (b.progress < 100) {
						Draw.textCentre("Building " + b.progress + "%", c[0], c[1] - 4, 0xffffff);
					} else if (b.training != RtsState.NONE) {
						Draw.textCentre(RtsState.UNIT_NAMES[b.training] + " " + b.trainPercent + "%" + (b.queue > 0 ? " +" + b.queue : ""), c[0], c[1] - 4, 0xffffff);
					}
				}
			}
		}

		// Units: a small square on the ground in the team colour; the selection in white with health.
		for (Map.Entry<Integer, int[]> e : npcScreen.entrySet()) {
			RtsState.Unit u = RtsState.units.get(e.getKey());
			if (u == null) {
				continue;
			}
			Npc npc = NpcList.npcs[e.getKey()];
			boolean sel = selected.contains(e.getKey());
			int colour = RtsState.teamColour(u.team);
			ring(npc.xFine, npc.yFine, npc.getSize() * 64 + 8, sel ? 0xffffff : colour);
			if (sel || u.hpPercent < 100) {
				int[] p = e.getValue();
				Draw.bar(p[0] - 12, p[2] - 8, 24, u.hpPercent, colour);
			}
		}

		// Placement footprint.
		if (placing >= 0 && hoverTileX >= 0 && placing < RtsState.buildingWidth.length) {
			int w = RtsState.buildingWidth[placing];
			int h = RtsState.buildingHeight[placing];
			int x0 = hoverTileX - w / 2;
			int y0 = hoverTileY - h / 2;
			boolean fits = fits(x0, y0, w, h);
			int colour = fits ? 0x40ff40 : 0xff3030;
			outline(x0, y0, w, h, colour);
			outline(x0 + 1, y0 + 1, w - 2, h - 2, colour);
			int cx = tileFineX(x0) + w * 64, cy = tileFineY(y0) + h * 64;
			int[] c = insideScene(cx, cy) ? project(cx, cy, 0) : null;
			if (c != null) {
				Draw.textCentre(RtsState.BUILDING_NAMES[placing] + (fits ? "" : " (blocked)"), c[0], c[1], colour);
			}
		}

		if (dragging) {
			int x1 = Math.min(dragX, dragEndX);
			int y1 = Math.min(dragY, dragEndY);
			Draw.fillAlpha(x1, y1, Math.abs(dragEndX - dragX), Math.abs(dragEndY - dragY), 0x40ff40, 40);
			Draw.rect(x1, y1, Math.abs(dragEndX - dragX), Math.abs(dragEndY - dragY), 0x40ff40);
		}
	}

	/** Client-side guess: inside the map and clear of known buildings (2 tiles). The server decides. */
	private static boolean fits(int x0, int y0, int w, int h) {
		if (RtsState.mapWidth > 0) {
			int m = 10;
			if (x0 < RtsState.mapX + m || y0 < RtsState.mapY + m || x0 + w > RtsState.mapX + RtsState.mapWidth - m || y0 + h > RtsState.mapY + RtsState.mapHeight - m) {
				return false;
			}
		}
		for (RtsState.Building b : RtsState.buildings) {
			int gapX = Math.max(b.x - (x0 + w), x0 - (b.x + b.width));
			int gapY = Math.max(b.y - (y0 + h), y0 - (b.y + b.height));
			if (gapX < 2 && gapY < 2) {
				return false;
			}
		}
		return true;
	}

	private static int tileFineX(int tileX) {
		return (tileX - Camera.originX) * 128;
	}

	private static int tileFineY(int tileY) {
		return (tileY - Camera.originY) * 128;
	}

	/** Screen position of a scene point ({@code height} above the ground), or null when off screen. */
	private static int[] project(int xFine, int yFine, int height) {
		ScriptRunner.projectToScreen(viewWidth >> 1, viewZoom, yFine, height, viewHeight >> 1, xFine, viewZoom);
		if (ScriptRunner.screenX == -1) {
			return null;
		}
		return new int[]{viewLeft + ScriptRunner.screenX, viewTop + ScriptRunner.screenY};
	}

	private static void outline(int tileX, int tileY, int w, int h, int colour) {
		if (w <= 0 || h <= 0) {
			return;
		}
		int fx = tileFineX(tileX);
		int fy = tileFineY(tileY);
		// Walk the edge in one-tile steps so the outline follows the ground.
		int[] prev = null;
		int[][] corners = {{0, 0}, {w, 0}, {w, h}, {0, h}, {0, 0}};
		for (int c = 0; c < 4; c++) {
			int sx = corners[c][0], sy = corners[c][1], ex = corners[c + 1][0], ey = corners[c + 1][1];
			int steps = Math.max(Math.abs(ex - sx), Math.abs(ey - sy));
			for (int s = 0; s <= steps; s++) {
				int px = fx + (sx + (ex - sx) * s / Math.max(1, steps)) * 128;
				int py = fy + (sy + (ey - sy) * s / Math.max(1, steps)) * 128;
				// Parts outside the loaded scene have no ground height here: leave a gap there.
				int[] p = insideScene(px, py) ? project(px, py, 0) : null;
				if (p != null && prev != null) {
					Draw.line(prev[0], prev[1], p[0], p[1], colour);
				}
				prev = p;
			}
		}
	}

	private static boolean insideScene(int xFine, int yFine) {
		int max = SceneGraph.width * 128 - 129;
		return xFine >= 128 && yFine >= 128 && xFine <= max && yFine <= max;
	}

	private static void ring(int xFine, int yFine, int radius, int colour) {
		int[][] pts = new int[9][];
		for (int i = 0; i <= 8; i++) {
			double a = Math.PI * 2 * i / 8;
			pts[i] = project(xFine + (int) (Math.cos(a) * radius), yFine + (int) (Math.sin(a) * radius), 0);
		}
		for (int i = 0; i < 8; i++) {
			if (pts[i] != null && pts[i + 1] != null) {
				Draw.line(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1], colour);
			}
		}
	}

	/** The scene tile whose centre projects nearest to the mouse. */
	private static void findHoverTile(int mx, int my) {
		if (!inWorld(mx, my)) {
			return;
		}
		int best = Integer.MAX_VALUE;
		int focusX = RtsCamera.focusTileX() - Camera.originX;
		int focusY = RtsCamera.focusTileY() - Camera.originY;
		int reach = (int) Math.min(60, 12 + RtsCamera.zoom() / 128);
		for (int pass = 0; pass < 2; pass++) {
			int step = pass == 0 ? 4 : 1;
			int cx = pass == 0 ? focusX : hoverTileX - Camera.originX;
			int cy = pass == 0 ? focusY : hoverTileY - Camera.originY;
			int r = pass == 0 ? reach : 5;
			if (pass == 1 && hoverTileX < 0) {
				return;
			}
			for (int tx = cx - r; tx <= cx + r; tx += step) {
				for (int ty = cy - r; ty <= cy + r; ty += step) {
					if (tx < 1 || ty < 1 || tx >= SceneGraph.width - 1 || ty >= SceneGraph.length - 1) {
						continue;
					}
					int[] p = project(tx * 128 + 64, ty * 128 + 64, 0);
					if (p == null) {
						continue;
					}
					int d = (p[0] - mx) * (p[0] - mx) + (p[1] - my) * (p[1] - my);
					if (d < best) {
						best = d;
						hoverTileX = tx + Camera.originX;
						hoverTileY = ty + Camera.originY;
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- HUD and command bar

	/** Resources, team and command bar. Called from the game screen's HUD hook every frame. */
	/** Height of the chat box (with its buttons) over the bottom of the view in resizable mode. */
	private static final int RESIZABLE_BOTTOM_INSET = 172;

	public static void drawHud(int x, int y, int width, int height) {
		buttons.clear();
		if (!RtsState.inGame) {
			return;
		}
		int left = ScriptRunner.viewportLeft + 8;
		int top = ScriptRunner.viewportTop + 34; // below the hover text in the top-left corner
		if (RtsState.myTeam != RtsState.NONE && RtsState.myTeam < RtsState.teams.length) {
			int god = RtsState.teams[RtsState.myTeam].god;
			String res = RtsState.deathmatch ? "Deathmatch: everything is free" : RtsState.food + " food   " + RtsState.wood + " wood   " + RtsState.gold + " gold   " + RtsState.favor + " favor";
			String line = RtsState.GODS[god] + "   " + RtsState.ageName(RtsState.age) + "   " + res + "   Units " + RtsState.population + "/" + RtsState.populationCap;
			Draw.fillAlpha(left - 4, top - 13, Draw.width(line) + 8, 17, 0x000000, 140);
			Draw.text(line, left, top, RtsState.GOD_COLOURS[god]);
		} else {
			Draw.text("Watching the war", left, top, 0xffffff);
		}
		int lineY = top + 18;
		for (int i = 0; i < RtsState.teams.length; i++) {
			RtsState.Team t = RtsState.teams[i];
			if (t.countdown >= 0 && !t.defeated) {
				Draw.textBold(RtsState.GODS[t.god] + " must build a town center: " + t.countdown / 60 + ":" + pad(t.countdown % 60), left, lineY, 0xff8040);
				lineY += 16;
			}
		}
		if (RtsState.gameState == 2) {
			String msg = RtsState.winner == RtsState.NONE ? "The war is over" : RtsState.GODS[RtsState.teams[RtsState.winner].god] + " has won the war!";
			Draw.fillAlpha(ScriptRunner.viewportLeft + ScriptRunner.viewportWidth / 2 - 130, ScriptRunner.viewportTop + 40, 260, 26, 0x000000, 160);
			Draw.textCentre(msg + "  (B: new game)", ScriptRunner.viewportLeft + ScriptRunner.viewportWidth / 2, ScriptRunner.viewportTop + 58, 0xffd27a);
		}
		if (RtsState.myTeam == RtsState.NONE || RtsState.gameState != 1) {
			return;
		}
		if (!RtsCamera.active) {
			Draw.text("Press V for the RTS view to command your army", left, lineY, 0xffd27a);
			return;
		}
		drawCommandBar();
	}

	private static String pad(int n) {
		return n < 10 ? "0" + n : String.valueOf(n);
	}

	private static void drawCommandBar() {
		int workers = 0, army = 0;
		for (Integer id : selected) {
			RtsState.Unit u = RtsState.units.get(id);
			if (u != null) {
				if (u.kind == RtsState.UNIT_WORKER) workers++;
				else army++;
			}
		}
		final List<Draw.Button> bar = new ArrayList<Draw.Button>();
		String title;
		int bw = 96, bh = 34, gap = 4;
		if (selectedBuilding >= 0) {
			final RtsState.Building b = RtsState.building(selectedBuilding);
			if (b == null) {
				return;
			}
			title = RtsState.BUILDING_NAMES[b.kind] + "  " + b.hpPercent + "% health" + (b.progress < 100 ? ", building " + b.progress + "%" : "")
				+ (b.training != RtsState.NONE ? ", training " + RtsState.UNIT_NAMES[b.training] + " " + b.trainPercent + "%" : "") + (b.queue > 0 ? ", " + b.queue + " queued" : "");
			if (b.id == RtsState.ageUpBuilding) {
				title += ", advancing to " + RtsState.ageName(RtsState.age + 1) + " " + RtsState.ageUpPercent + "%";
			}
			final int trains = b.kind < RtsState.BUILDING_TRAINS.length ? RtsState.BUILDING_TRAINS[b.kind] : -1;
			if (b.kind == RtsState.BUILDING_TOWN_CENTER && b.progress >= 100 && RtsState.nextAge > 0) {
				final int[] ageCost = RtsState.nextAgeCost;
				boolean busy = RtsState.ageUpBuilding >= 0;
				bar.add(new Draw.Button(0, 0, bw, bh, RtsState.ageName(RtsState.nextAge), busy ? "advancing" : RtsState.costText(ageCost),
					!busy && RtsState.canAfford(ageCost), new Runnable() {
					public void run() {
						RtsOrders.ageUp(b.id);
					}
				}));
			}
			if (trains >= 0 && b.progress >= 100) {
				final int[] cost = trains < RtsState.unitCost.length ? RtsState.unitCost[trains] : null;
				bar.add(new Draw.Button(0, 0, bw, bh, "Train " + RtsState.UNIT_NAMES[trains], RtsState.costText(cost), RtsState.canAfford(cost), new Runnable() {
					public void run() {
						RtsOrders.train(b.id, trains, Keyboard.pressedKeys[Keyboard.KEY_SHIFT] ? 5 : 1);
					}
				}));
				bar.add(new Draw.Button(0, 0, bw, bh, "Cancel", "last in queue", b.queue > 0 || b.id == RtsState.ageUpBuilding, new Runnable() {
					public void run() {
						RtsOrders.cancel(b.id);
					}
				}));
			}
		} else if (workers > 0) {
			int[] carried = new int[3];
			for (Integer id : selected) {
				int[] c = RtsState.carrying.get(id);
				if (c != null && c[0] >= 0 && c[0] < 3) {
					carried[c[0]] += c[1];
				}
			}
			StringBuilder load = new StringBuilder();
			for (int r = 0; r < 3; r++) {
				if (carried[r] > 0) {
					load.append(load.length() == 0 ? ", carrying " : " and ").append(carried[r]).append(' ').append(RtsState.RESOURCE_NAMES[r]);
				}
			}
			title = workers + " worker" + (workers == 1 ? "" : "s") + (army > 0 ? ", " + army + " soldiers" : "") + load
				+ "  (right-click a tree, rock or animal to gather): build";
			for (int k = 0; k < RtsState.BUILDING_NAMES.length && k < RtsState.buildingCost.length; k++) {
				final int kind = k;
				int[] cost = RtsState.buildingCost[k];
				int needs = RtsState.minAge(k);
				boolean unlocked = needs <= RtsState.age;
				bar.add(new Draw.Button(0, 0, bw, bh, RtsState.BUILDING_NAMES[k], unlocked ? RtsState.costText(cost) : "needs " + RtsState.ageName(needs),
					unlocked && RtsState.canAfford(cost), new Runnable() {
					public void run() {
						placing = kind;
						attackMoveArmed = false;
					}
				}));
			}
		} else if (army > 0) {
			title = army + " soldier" + (army == 1 ? "" : "s") + "  (right-click: move or attack, Ctrl+right-click: attack-move)";
			bar.add(new Draw.Button(0, 0, bw, bh, "Attack-move", "then click", true, new Runnable() {
				public void run() {
					attackMoveArmed = true;
					placing = -1;
				}
			}));
			bar.add(new Draw.Button(0, 0, bw, bh, "Stop", null, true, new Runnable() {
				public void run() {
					RtsOrders.stop(selected);
				}
			}));
		} else {
			title = "Drag a box or click to select. Right-click to give orders. B: game menu";
		}
		if (placing >= 0) {
			title = "Place the " + RtsState.BUILDING_NAMES[placing].toLowerCase() + ": left-click (Shift: several), right-click or Esc to cancel";
		} else if (attackMoveArmed) {
			title = "Attack-move: left-click where to go, Esc to cancel";
		}
		int totalW = Math.max(Draw.width(title) + 16, bar.size() * (bw + gap) - gap + 16);
		int vx = ScriptRunner.viewportLeft + ScriptRunner.viewportWidth / 2 - totalW / 2;
		// In resizable mode the chat box and the tab bar sit over the bottom of the 3D view: stay above them.
		int bottom = ScriptRunner.viewportTop + ScriptRunner.viewportHeight - (rt4.DisplayMode.getWindowMode() >= 2 ? RESIZABLE_BOTTOM_INSET : 0);
		int vy = bottom - (bar.isEmpty() ? 26 : bh + 34);
		Draw.fillAlpha(vx, vy, totalW, bottom - vy - 4, 0x000000, 150);
		Draw.text(title, vx + 8, vy + 15, 0xffffff);
		int bx = vx + 8;
		int mx = ScriptRunner.interfaceMouseX, my = ScriptRunner.interfaceMouseY;
		for (Draw.Button b : bar) {
			Draw.Button placed = new Draw.Button(bx, vy + 22, b.w, b.h, b.label, b.line2, b.enabled, b.action);
			Draw.button(placed, placed.contains(mx, my), placed.enabled);
			buttons.add(placed);
			bx += bw + gap;
		}
		// The bar itself swallows clicks so they don't fall through to the world.
		buttons.add(new Draw.Button(vx, vy, totalW, bottom - vy, "", null, false, null));
	}
}
