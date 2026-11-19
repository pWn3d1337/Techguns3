# Tuning gun hand bones in Blockbench

How the first-person hand bones (`hand_right`, `hand_left`) of all 44 guns were set by hand in November 2026, and how
to change one again. Bone conventions: [gun template README](../gun_template/README.md) (Bones) and
[gun_animation_plan.md](../../docs/gun_animation_plan.md) (Progress, 2026-11-09 onward).

## Loop per gun

1. **Open** the gun in Blockbench 5.2 (desktop) with [gun_hands.js](gun_hands.js) loaded:
   `tgOpen('<gun>', 'textures/guns/<texture>.png')`. The texture is the `texture` of
   `assets/techguns/techguns/gun_display/<gun>.json`. Without the script: *File > Open Model* on
   `src/main/resources/assets/techguns/geo/item/<gun>.geo.json`, or the saved project `art/<gun>.bbmodel`.
2. **Move/rotate** the hand bones. Select the bone in the outliner (the script's selection hook also selects its cube),
   then use the Move and Rotate tools. The pivot is the hand end of the arm; the arm runs along the bone's +Y toward the
   shoulder. The game reads only the bone's pivot and rotation, never the preview cube.
3. **Export**: `tgAlignHands()` (repairs a cube that was dragged without its bone), then `tgExport('<gun>')`. It writes
   the geo file and `art/<gun>.bbmodel`. Without the script: *File > Export > Export Bedrock Geometry* over the geo file.
4. **Tidy**: `python tools/geo_tidy.py <gun>` (see below). It prints `changed [...]`: only the hand bones, plus any part
   you meant to change.
5. **Game**: `./gradlew processResources`, then `/tgdebug reloadres` in a running dev client, or start `runClient`.
   `/tgdebug handpreview` draws the preview cubes next to the arms, `/tgdebug pose reload 0.5` freezes a reload.

With Claude Code, the Blockbench MCP plugin (server `blockbench`) runs these steps: the session loads
`gun_hands.js` through `risky_eval` after stripping its comments (`python tools/blockbench/strip_comments.py
tools/blockbench/gun_hands.js`; that tool rejects comments), then the author says "export, then open the next gun".
The helpers live in the Blockbench window and are gone after a Blockbench restart: load the script again.

## Blockbench pitfalls (5.2)

- **Bone vs cube**: selecting only the bone and dragging moves nothing; selecting only the cube moves the cube and
  leaves the pivot (the game ignores the move). The selection hook of `gun_hands.js` selects both; `tgAlignHands()`
  moves a pivot to where a stray cube shows the hand, keeping the look.
- **One texture**: the Bedrock format draws every cube with one texture. `tgOpen` turns that off for the session
  (`Format.single_texture`, `Format.per_texture_uv_size`) so the hand cubes get their own preview texture; it is not
  exported.
- **Renamed bones**: Blockbench keeps bone names unique ignoring case. A part named `Muzzle` next to the `muzzle`
  marker (alien blaster, SCAR) comes back as `Muzzle2` and shifts `Muzzle2` to `Muzzle3`, and so on. `geo_tidy.py`
  renames them back.
- **Whole-file rewrite**: an export reorders bones, writes `0.0` as `0`, recomputes visible bounds, spreads per-face
  UVs over many lines and drops `mirror` on per-face cubes. `geo_tidy.py` restores the committed text of every bone
  that did not change.
- **Undo of bone moves made by script** needs `groups: [...]` in `Undo.initEdit`; `outliner: true` alone restores the
  cubes but not the bone transforms.
- **Orbit view vs game**: the orbit camera makes a hand look higher and closer to the grip than in game, where the arm
  runs toward the camera and mostly leaves the screen. For the game view hold the gun, run `/tgdebug eyepos` and call
  `tgFirstPerson('<gun>', [x, y, z])` with the printed `eye` (fov 70, looking along -Z).
- **OBJ guns**: the grenade launcher's body is two OBJ meshes, invisible in a geo file. `tgAddObj` adds them as locked,
  non-exported reference meshes (see the script header).

## geo_tidy.py

`python tools/geo_tidy.py [--dry] [--base REV] <gun|file> ...` compares the export with the committed file (git
`HEAD`, or `--base`) and writes the committed text back with only the real changes spliced in: committed header and
bone order, unchanged bones as committed text, changed and new bones in the file's own style (per-face UVs on one line
where the file has them), case-renamed bones renamed back. It refuses to write if the result's bones differ from the
export. A file not in git is only reformatted.
