[Fork of Pazaz/RT4-Client](https://github.com/pazaz/rt4-client)

## Goals

* Create new static classes by grouping related members
* Fix poor decompiler behavior (fernflower)
* Replace magic numbers and bitmasks with named final fields
* Refactor code to improve behavior/readability
* Modernize code/libraries (High DPI support, modern refresh rates, ...)
* Support existing servers via global config flags that adjust packet behaviors
* Organize classes into packages

OpenRS2 annotations are left in the source to build a deob map from, in case some of my changes aren't desirable.  
That mapping can be used to generate a new deob with everything renamed for you.

## Instructions

Build requirements:
* Java 8+

Runtime requirements:
* SD: Java 8+
* HD on Windows, use Java 15 or lower. There is a JOGL issue on 16+ related to how they grab the WGL context from the window.
* HD on Linux: Java 8+
* HD on macOS: Not possible yet on latest macOS. Might work for earlier OS versions.

```
git clone https://github.com/Pazaz/RT4-Client.git
cd RT4-Client
./gradlew run
```

You will be connected to a test server automatically.  
This server is provided by 2009scape for their own internal developments.

## War of the Gods display options

Open **Client settings** by right-clicking the Options tab, pressing **Ctrl+O**, or typing `/settings`.
Settings are saved to `~/.warofthegods/display.properties`.

- **GUI scale** (100-400%): scales the whole game, HUD and 3D view, in every window mode. 200% suits a 4K screen.
  Resizable mode keeps at least the 765x503 fixed layout, so the scale is capped on small windows.
- **Stretched fixed mode**: fixed mode fills the window, keeping its aspect ratio.
- **Render distance** (25-104 tiles, HD only): the client loads a 104x104 tile area around you, so past about
  52 tiles you reach the edge of what is loaded.

Commands: `/guiscale 2` (or `150`), `/stretch [on|off]`, `/rd <tiles>`.

## War of the Gods controls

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
| Right-click with only buildings selected | Set the rally point of all of them (a flag shows it while they're selected) |
| Right-click one of your units in a control group, with only buildings selected | Rally to that group: each new unit joins the group and walks over to it |
| Right-click with units and buildings selected | The units get the order, and the buildings rally to where you clicked |
| Command bar (bottom of the view) | Workers: pick a building, then left-click to place it (Shift: place several). Buildings: one Train button per unit kind; each click queues one (Shift: 5) at whichever selected building has the shortest queue. Cancel takes one back, Clear rally removes rally points. Soldiers: attack-move and stop |
| Esc | Cancel placing or attack-move, close the game menu |

The top left shows your god, resources (or "Deathmatch" while everything is free) and units/housing. Team
colours ring every unit and outline every building, with health bars when damaged or selected.

## War of the Gods editor content

NPCs edited in the server's content editor (`rts.editor.RtsEditor`, see `RTS.md` in the server repository) reach the
client on login as RTS message 5: `rts.NpcOverrides` keeps the changed NPC type opcodes and `NpcTypeList.get` decodes
them on top of the cache's type, so edited units show their new models, colours, size and scale. NPCs already in view
are given their changed type at once. Update the server and client together.

## Deviations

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


## Policy on Use of AI Tools

You, the contributor, agree to submit quality code to the best of your ability which you have tested yourself and confirmed that it works as intended, and if it doesn’t work, you agree to take constructive feedback and fix it. 

You should be able to explain or defend how any part of your code works, without the use of AI or any other assistive tools. 

2009scape reserves the right to reject your MR on grounds of poor quality, poor functionality, poor code style, poor attitudes or unethical over-reliance on assistive tools.  

2009scape reserves the right to bar an individual from contributing due to patterns of aforementioned behavior, and close or delete all future MRs or issues or suggestions from said person without given explanation.

AI may not be used to generate your MR description, your issue description, or any responses to any discourse present on the Gitlab at any time or in any fashion. If you use AI in any of these places, it will be assumed that your entire contribution is AI and that you have no clue how it functions, and the remainder of the policy outlined above will be applied to you immediately.

## Libraries Used

- JOGL/Gluegen 2.4.0rc
- Google Gson 2.9.0
