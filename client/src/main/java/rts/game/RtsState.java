package rts.game;

import rt4.Packet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the server tells the client about the RTS game and lobby (server packet {@link #OPCODE}).
 * Must match rts.game.RtsNet on the server.
 */
public final class RtsState {

	/** Server -> client, variable short length. */
	public static final int OPCODE = 251;

	private static final int MSG_STATE = 1;
	private static final int MSG_LOBBY = 2;
	private static final int MSG_NO_GAME = 3;
	/** Objects on upper floors (roofs): the normal loc packets only reach the plane the player stands on. */
	private static final int MSG_LOCS = 4;
	/** NPC type changes from the editor, see {@link rts.NpcOverrides}. */
	private static final int MSG_NPC_TYPES = 5;
	public static final int NONE = 255;

	public static final String[] GODS = {"Saradomin", "Zamorak"};
	public static final int[] GOD_COLOURS = {0x3a6fe0, 0xd02020};
	public static final String[] UNIT_NAMES = {"Worker", "Warrior", "Archer", "Mage", "Knight"};
	public static final int UNIT_WORKER = 0;
	public static final String[] BUILDING_NAMES = {"Town center", "House", "Barracks", "Archery range", "Wizard tower", "Fortress", "Tower", "Storehouse", "Farm", "Wall"};
	/** Which unit each building trains (index into UNIT_NAMES), or -1. */
	public static final int[] BUILDING_TRAINS = {0, -1, 1, 2, 3, 4, -1, -1, -1, -1};
	public static final int BUILDING_TOWN_CENTER = 0;
	/** The wall kind: placed as a line from one tile to another. */
	public static final int BUILDING_WALL = 9;
	/** Building look codes: 0 finished, 1..3 build stage, 4..6 damage stage. */
	public static final String[] LOOK_NAMES = {"", "foundations", "walls going up", "roofing", "worn", "burning", "badly burning"};
	/** Team-wide research (index into the server's research table). Watch towers make every tower shoot. */
	public static final String[] RESEARCH_NAMES = {"Watch towers"};
	public static final String[] RESOURCE_NAMES = {"food", "wood", "gold"};
	public static final String[] AGE_NAMES = {"", "Age I", "Age II", "Age III", "Age IV"};

	public static final class Team {
		public int god;
		public boolean defeated;
		public boolean ai;
		/** Seconds left to rebuild a town center, or -1. */
		public int countdown;
	}

	public static final class Unit {
		public int npcIndex;
		public int team;
		public int kind;
		public int hpPercent;
		/** Tile the unit stands on. */
		public int x, y;
		/** Id of the building that trained it, or -1. */
		public int from;
	}

	public static final class Building {
		public int id;
		public int team;
		public int kind;
		public int x;
		public int y;
		public int width;
		public int height;
		public int hpPercent;
		public int progress;
		public int queue;
		public int training;
		public int trainPercent;
		/** Rally point tile, or -1 when the building has none. */
		public int rallyX = -1;
		public int rallyY = -1;
		/** Quarter turns clockwise. */
		public int rotation;
		/** See {@link #LOOK_NAMES}. */
		public int look;

		public boolean contains(int tileX, int tileY) {
			return tileX >= x && tileY >= y && tileX < x + width && tileY < y + height;
		}
	}

	/** A team-wide research, as the server reports it for my team. */
	public static final class Research {
		public int[] cost;
		/** The building kind it is researched at. */
		public int at;
		/** 0 not started, 1 under way, 2 done. */
		public int status;
		public int percent;
		/** The building researching it, or 0xFFFF. */
		public int building;
	}

	public static final class LobbyTeam {
		public int god;
		public boolean ai;
		public final List<String> members = new ArrayList<String>();
	}

	// ---- game ----
	public static boolean inGame = false;
	public static int myTeam = NONE;
	/** 1 running, 2 over. */
	public static int gameState = 0;
	public static boolean deathmatch;
	public static int winner = NONE;
	public static int food, wood, gold, favor;
	public static int population, populationCap;
	public static int mapX, mapY, mapWidth, mapHeight;
	public static Team[] teams = new Team[0];
	public static final Map<Integer, Unit> units = new HashMap<Integer, Unit>();
	public static final List<Building> buildings = new ArrayList<Building>();
	public static int[] buildingWidth = new int[0];
	public static int[] buildingHeight = new int[0];
	public static int[][] buildingCost = new int[0][];
	public static int[][] unitCost = new int[0][];
	public static Research[] research = new Research[0];
	/** My team's age (1 is Age I), the age each building kind needs, and the next age (0 at the last). */
	public static int age = 1;
	public static int[] buildingMinAge = new int[0];
	public static int nextAge;
	public static int[] nextAgeCost = new int[3];
	/** The town center advancing my age, or -1, and how far along it is. */
	public static int ageUpBuilding = -1;
	public static int ageUpPercent;
	/** What my workers carry: npc index -> {resource, amount}. */
	public static final Map<Integer, int[]> carrying = new HashMap<Integer, int[]>();
	/** Bumped on every state message. */
	public static int version = 0;

	// ---- lobby ----
	public static boolean lobbyOpen;
	/** 0 none, 1 running, 2 over. */
	public static int lobbyGameState;
	public static int lobbyMapSize = 256;
	public static boolean lobbyDeathmatch = true;
	public static int lobbyUnitCap = 100;
	public static int lobbyMyPick = NONE;
	public static final List<LobbyTeam> lobbyTeams = new ArrayList<LobbyTeam>();

	private RtsState() {
	}

	public static void read(Packet buf) {
		int type = buf.g1();
		if (type == MSG_STATE) {
			readState(buf);
		} else if (type == MSG_LOBBY) {
			readLobby(buf);
		} else if (type == MSG_LOCS) {
			readLocs(buf);
		} else if (type == MSG_NPC_TYPES) {
			rts.NpcOverrides.read(buf);
		} else if (type == MSG_NO_GAME) {
			inGame = false;
			units.clear();
			buildings.clear();
			RtsControls.clearSelection();
		}
	}

	private static void readState(Packet buf) {
		if (!inGame) {
			// A new game: we have just been moved to our base, so bring the RTS camera along.
			RtsControls.newGame();
		}
		inGame = true;
		myTeam = buf.g1();
		gameState = buf.g1();
		deathmatch = buf.g1() == 1;
		winner = buf.g1();
		food = buf.g4();
		wood = buf.g4();
		gold = buf.g4();
		favor = buf.g4();
		population = buf.g2();
		populationCap = buf.g2();
		mapX = buf.g2();
		mapY = buf.g2();
		mapWidth = buf.g2();
		mapHeight = buf.g2();
		int teamCount = buf.g1();
		Team[] ts = new Team[teamCount];
		for (int i = 0; i < teamCount; i++) {
			Team t = new Team();
			t.god = buf.g1();
			t.defeated = buf.g1() == 1;
			t.ai = buf.g1() == 1;
			int c = buf.g2();
			t.countdown = c == 0xFFFF ? -1 : c;
			ts[i] = t;
		}
		teams = ts;
		units.clear();
		int unitCount = buf.g2();
		for (int i = 0; i < unitCount; i++) {
			Unit u = new Unit();
			u.npcIndex = buf.g2();
			u.team = buf.g1();
			u.kind = buf.g1();
			u.hpPercent = buf.g1();
			u.x = buf.g2();
			u.y = buf.g2();
			int from = buf.g2();
			u.from = from == 0xFFFF ? -1 : from;
			units.put(u.npcIndex, u);
		}
		buildings.clear();
		int buildingCount = buf.g2();
		for (int i = 0; i < buildingCount; i++) {
			Building b = new Building();
			b.id = buf.g2();
			b.team = buf.g1();
			b.kind = buf.g1();
			b.x = buf.g2();
			b.y = buf.g2();
			b.width = buf.g1();
			b.height = buf.g1();
			b.hpPercent = buf.g1();
			b.progress = buf.g1();
			b.queue = buf.g1();
			b.training = buf.g1();
			b.trainPercent = buf.g1();
			int rx = buf.g2();
			int ry = buf.g2();
			if (rx != 0xFFFF) {
				b.rallyX = rx;
				b.rallyY = ry;
			}
			b.rotation = buf.g1();
			b.look = buf.g1();
			buildings.add(b);
		}
		int kinds = buf.g1();
		buildingWidth = new int[kinds];
		buildingHeight = new int[kinds];
		buildingCost = new int[kinds][];
		for (int i = 0; i < kinds; i++) {
			buildingWidth[i] = buf.g1();
			buildingHeight[i] = buf.g1();
			buildingCost[i] = new int[]{buf.g2(), buf.g2(), buf.g2()};
		}
		int unitKinds = buf.g1();
		unitCost = new int[unitKinds][];
		for (int i = 0; i < unitKinds; i++) {
			unitCost[i] = new int[]{buf.g2(), buf.g2(), buf.g2()};
		}
		int researchCount = buf.g1();
		Research[] rs = new Research[researchCount];
		for (int i = 0; i < researchCount; i++) {
			Research r = new Research();
			r.cost = new int[]{buf.g2(), buf.g2(), buf.g2()};
			r.at = buf.g1();
			r.status = buf.g1();
			r.percent = buf.g1();
			r.building = buf.g2();
			rs[i] = r;
		}
		research = rs;
		age = buf.g1();
		int ageKinds = buf.g1();
		buildingMinAge = new int[ageKinds];
		for (int i = 0; i < ageKinds; i++) {
			buildingMinAge[i] = buf.g1();
		}
		int advancing = buf.g2();
		ageUpBuilding = advancing == 0xFFFF ? -1 : advancing;
		ageUpPercent = buf.g1();
		nextAge = buf.g1();
		nextAgeCost = new int[]{buf.g2(), buf.g2(), buf.g2()};
		carrying.clear();
		int carriers = buf.g2();
		for (int i = 0; i < carriers; i++) {
			int npc = buf.g2();
			carrying.put(npc, new int[]{buf.g1(), buf.g1()});
		}
		version++;
		RtsControls.onState();
	}

	/** Adds or removes objects on any plane, in absolute tile coordinates, through the client's own loc change queue. */
	private static void readLocs(Packet buf) {
		int count = buf.g2();
		for (int i = 0; i < count; i++) {
			int plane = buf.g1();
			int x = buf.g2() - rt4.Camera.originX;
			int y = buf.g2() - rt4.Camera.originY;
			int id = buf.g2();
			int shape = buf.g1();
			int rotation = buf.g1();
			if (x < 0 || y < 0 || x >= 104 || y >= 104 || plane > 3) {
				continue;
			}
			rt4.ChangeLocRequest.push(plane, y, rotation, x, -1, id == 0xFFFF ? -1 : id, rt4.Loc.LAYERS[shape], shape, 0);
		}
	}

	private static void readLobby(Packet buf) {
		lobbyOpen = buf.g1() == 1;
		lobbyGameState = buf.g1();
		lobbyMapSize = buf.g2();
		lobbyDeathmatch = buf.g1() == 1;
		lobbyUnitCap = buf.g2();
		lobbyMyPick = buf.g1();
		int count = buf.g1();
		lobbyTeams.clear();
		for (int i = 0; i < count; i++) {
			LobbyTeam t = new LobbyTeam();
			t.god = buf.g1();
			t.ai = buf.g1() == 1;
			int members = buf.g1();
			for (int m = 0; m < members; m++) {
				t.members.add(buf.gjstr().toString());
			}
			lobbyTeams.add(t);
		}
	}

	public static Building building(int id) {
		for (Building b : buildings) {
			if (b.id == id) {
				return b;
			}
		}
		return null;
	}

	public static Building buildingAt(int tileX, int tileY) {
		for (Building b : buildings) {
			if (b.contains(tileX, tileY)) {
				return b;
			}
		}
		return null;
	}

	public static int teamColour(int team) {
		if (team < 0 || team >= teams.length) {
			return 0xffffff;
		}
		int god = teams[team].god;
		return god >= 0 && god < GOD_COLOURS.length ? GOD_COLOURS[god] : 0xffffff;
	}

	public static String costText(int[] cost) {
		if (cost == null) {
			return "";
		}
		if (deathmatch) {
			return "free";
		}
		StringBuilder sb = new StringBuilder();
		String[] names = {"F", "W", "G"};
		for (int i = 0; i < 3; i++) {
			if (cost[i] > 0) {
				if (sb.length() > 0) sb.append(' ');
				sb.append(cost[i]).append(names[i]);
			}
		}
		return sb.length() == 0 ? "free" : sb.toString();
	}

	public static String ageName(int a) {
		return a >= 0 && a < AGE_NAMES.length ? AGE_NAMES[a] : "Age " + a;
	}

	/** The age building kind {@code kind} needs, 1 when unknown. */
	public static int minAge(int kind) {
		return kind >= 0 && kind < buildingMinAge.length ? buildingMinAge[kind] : 1;
	}

	public static boolean canAfford(int[] cost) {
		return cost == null || deathmatch || food >= cost[0] && wood >= cost[1] && gold >= cost[2];
	}
}
