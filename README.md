# War of the Gods: 2009scape client

War of the Gods is a real-time strategy game built on top of [2009scape](https://gitlab.com/2009scape/2009scape).
This is its client, a fork of [RT4-Client](https://github.com/Pazaz/RT4-Client), the open source 530 client used by
2009scape. It adds a free RTS camera with a whole-map renderer, unit and building selection, orders and control
groups, and the screens the game needs. It only works with the matching server,
[warofthegods-2009scape-server](https://github.com/carlrune20/warofthegods-2009scape-server).

**This is not the 2009scape client.** It is an independent fork and is not affiliated with or supported by the
2009scape team or the RT4-Client authors. Please don't take War of the Gods bug reports or questions to them.

## Credits

- **RT4-Client and 2009scape**: the base client (deobfuscation, refactoring, HD support, plugins and everything
  listed under [Upstream client changes](#upstream-client-changes)) is the work of Pazaz and the RT4-Client and
  2009scape contributors. War of the Gods would not exist without it. Thank you.
- **All new code in this fork was written by AI.** Every addition on top of RT4-Client (the RTS view and renderer,
  RTS controls and HUD, generated map and world map support, display options, chat changes, testing cheats and
  these docs) was written by Claude, Anthropic's AI model, directed by the project owner.

RuneScape is a trademark of Jagex Ltd. This project is a non-commercial fan project and is not affiliated with Jagex.

## Features

- **RTS view** (V, HD only): a free camera that pans, rotates, tilts to top-down and zooms far out, with the whole
  generated map baked into GPU buffers so you can see the entire battlefield.
- **Commanding an army**: click and box selection, double-click to select every building of a kind, control groups
  (units and buildings together), move, attack-move, attack, rally points and group rally.
- **Economy and building**: workers gather by right-click (hunt, chop, mine, farm), build, repair and lay walls point
  to point. Place buildings with a ghost preview and rotate them with R. Train units, advance ages and research from
  the command bar.
- **Buildings that change**: build stages, damage looks, age looks, and roofs and upper floors drawn on every floor.
- **Game menu** (B): set up teams, start a new game, end it or surrender.
- **Generated maps**: maps the server generates are streamed to the client, shown on the world map with a "You are
  here" marker, and drawn on the minimap.
- **Display options**: GUI scale up to 400% for 4K screens, stretched fixed mode and HD render distance.
- **Toggleable chat** so letter keys work as keybinds, `/` for commands and `::` for clan chat.
- **Testing helpers**: a 10,000-slot bank and a **Change** option on skills to set a level.

## Building and running

Build requirements:
* JDK 8 to 17 (Gradle 7.4 does not run on newer JDKs)

Runtime requirements:
* SD: Java 8+
* HD on Windows: Java 15 or lower. There is a JOGL issue on 16+ related to how they grab the WGL context from the
  window.
* HD on Linux: Java 8+
* HD on macOS: not possible yet on latest macOS. Might work on earlier versions.

Start the [War of the Gods server](https://github.com/carlrune20/warofthegods-2009scape-server) first, then:

```
git clone https://github.com/carlrune20/warofthegods-2009scape-client.git
cd warofthegods-2009scape-client
./gradlew run
```

`client/config.json` points at a server on `127.0.0.1`; change `ip_address` and `ip_management` to play on another
machine. Log in with any name and password, type `/rts quickgame` to start Saradomin against Zamorak, and press V for
the RTS view.

Server and client change the network protocol together, so always run matching versions of both repositories.

## Display options

Open **Client settings** by right-clicking the Options tab, pressing **Ctrl+O**, or typing `/settings`.
Settings are saved to `~/.warofthegods/display.properties`.

- **GUI scale** (100-400%): scales the whole game, HUD and 3D view, in every window mode. 200% suits a 4K screen.
  Resizable mode keeps at least the 765x503 fixed layout, so the scale is capped on small windows.
- **Stretched fixed mode**: fixed mode fills the window, keeping its aspect ratio.
- **Render distance** (25-104 tiles, HD only): the client loads a 104x104 tile area around you, so past about
  52 tiles you reach the edge of what is loaded.

Commands: `/guiscale 2` (or `150`), `/stretch [on|off]`, `/rd <tiles>`.

## Controls

**Chat is toggleable.** Chat starts closed, so letter keys work as keybinds. Press **Enter** to open chat, type,
and press **Enter** again to send (that closes chat too). **Esc** closes chat without sending. Input boxes the
server opens (like "Enter amount") open chat by themselves. The bottom left of the game view shows the state.

**Prefixes.** `/command` runs a command (it used to be `::command`). `::message` talks in clan chat (it used to be
`/message`). `//message` is still global chat.

**Keybinds** (with chat closed):

| Key | Action |
| --- | --- |
| V | Toggle RTS view (HD only) |
| M | Open the world map |
| B | Game menu: set up teams, start a new game, end the game, surrender |
| W A S D | Pan the RTS camera (Shift pans faster) |
| Q / E, Left / Right | Rotate the RTS camera |
| Up / Down | Tilt the RTS camera, all the way to top-down |
| Mouse wheel, Page Up / Page Down | Zoom the RTS camera |
| Space | Jump the RTS camera back to your hero |
| R | Turn the building you're placing a quarter clockwise |

In RTS view the camera is free of your hero, and the server sends NPCs around the point the camera looks at
instead of around your hero (within the 104x104 area the client has loaded).

**Commanding your army** (in RTS view, during a game; `/rts quickgame` starts Saradomin vs Zamorak):

| Input | Action |
| --- | --- |
| Left-click a unit or building | Select it (Shift adds to the selection, units and buildings together) |
| Double-click a building | Select all your buildings of that kind |
| Left-drag | Box select (soldiers are preferred over workers; with no units in the box, your buildings) |
| Ctrl+1 to 0 | Make the selection (units and buildings) a control group |
| Shift+1 to 0 | Add the selection to that control group |
| 1 to 0 | Select the control group; press it twice to centre the camera on it. Groups also show as buttons above the command bar |
| Right-click the ground | Move there (Ctrl: attack-move, fighting anything on the way) |
| Right-click an enemy unit, player or building | Attack it |
| Right-click your own unfinished building, with workers | Help build it |
| Right-click your own damaged building, with workers | Repair it (free, but slower than building) |
| Right-click a tree, rock, animal or farm, with workers | Chop, mine, hunt and carve, or work the farm; workers carry loads back to a town center or storehouse |
| Right-click with only buildings selected | Set the rally point of all of them (a flag shows it while they're selected) |
| Right-click one of your units in a control group, with only buildings selected | Rally to that group: each new unit joins the group and walks over to it |
| Right-click with units and buildings selected | The units get the order, and the buildings rally to where you clicked |
| Command bar (bottom of the view) | Workers: pick a building, then left-click to place it (Shift: place several). Buildings: one Train button per unit kind; each click queues one (Shift: 5) at whichever selected building has the shortest queue. Cancel takes one back, Clear rally removes rally points. A town center advances to the next age, a tower researches Watch towers. Walls: click the start tile, then the end tile (Shift keeps going from the end). Soldiers: attack-move and stop |
| Esc | Cancel placing or attack-move, close the game menu |

The top left shows your god, resources (or "Deathmatch" while everything is free) and units/housing. Team
colours ring every unit and outline every building, with health bars when damaged or selected.

## War of the Gods editor content

NPCs edited in the server's content editor (`rts.editor.RtsEditor`, see `RTS.md` in the server repository) reach the
client on login as RTS message 5: `rts.NpcOverrides` keeps the changed NPC type opcodes and `NpcTypeList.get` decodes
them on top of the cache's type, so edited units show their new models, colours, size and scale. NPCs already in view
are given their changed type at once. Update the server and client together.

## Upstream client changes

These come from RT4-Client, not War of the Gods. Its goals are to group related members into static classes, fix
decompiler output, replace magic numbers with named fields, modernize libraries (High DPI, modern refresh rates),
support existing servers through config flags, and organize classes into packages. OpenRS2 annotations are left in
the source so a deob map can be built from them.

Configurable:
- Packet behaviors to make it compatible with existing servers
- View distance in HD
- Bilinear map filtering in HD/SD
- Tweening enabled by default (existed in client)
- Shift-click behavior on inventory items enabled by default (existed in client)
- Login screen music uses the player's saved Music Volume setting instead of defaulting to max
- Compatibility patch for HD point-light rendering in Diango's Workshop (legacy 2005 Christmas event)

Unconfigurable:
- JOGL was updated to 2.4.0
- Update/render loop was decoupled to tick indepedently from each other
- Camera panning input rewritten to use render loop timing
- Varp array size was extended to 3500 instead of 2500
- Mouse wheel camera movement (click middle button and move mouse)
- Render FPS is set to your monitor's refresh rate

## Libraries Used

- JOGL/Gluegen 2.4.0rc
- Google Gson 2.9.0

## License

This project is licensed under the GNU Affero General Public License v3.0, the same license as RT4-Client (see
[LICENSE](LICENSE)). The full source of this modified client, including every War of the Gods change, is available in
this repository. The upstream code keeps its original copyright and license.
