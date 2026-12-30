# Session handoff (2026-11-29)

State of the AI-assisted porting session, so it can continue on another PC (same `F:` mapping).
Read this together with [CLAUDE.md](../CLAUDE.md), [Techguns3_design.md](../Techguns3_design.md) (plan, decisions) and
[port_status.md](port_status.md) (what is done, per batch, with notes on what was not ported).

## Where we are: gun motion into model and animation files

- Branch `gun-anim-geckolib` was fast-forward merged into `master` on 2026-11-08 (no PR; the branch still exists
  locally). Continue on `master` or a new branch from it. Plan, decisions and a dated Progress entry per step:
  [gun_animation_plan.md](gun_animation_plan.md). Read its Progress section first.
- Commits of the gun animation work (one per step, the user says "commit and continue" after each):

  | Step | Commit |
  |---|---|
  | Plan | `a369ac5` |
  | Sampler (GeckoLib keyframes sampled from the gun timers), pistol muzzle bone | `619250b` |
  | Pistol recoil/reload/aim from animation files, `common.animation.json`, display files | `e05c0fb` |
  | Pistol hold positions from the item model `display` block | `47e31e0` |
  | 90 degree guns: turn baked into all geo files (`tools/geo_turn.py`) | `2ad2450` |
  | `/tgdebug convertgun` seeds, revolver data-driven, normal/brightness and JOML fixes | `6b87b31` |
  | Charge pull-back as display file `charge` motion, biogun data-driven, `/tgdebug pose charge` | `00a0cae` |
  | Molang queries (`GunQueries`: `q.tg_fire/reload/charge/zoom/ammo/ammo_count/time`), renderer passes its animation input on every in-hand draw | `61a9a74` |
  | Sound, particle and instruction keyframes (`GunAnimationEvents`), `/tgdebug animevents` | `02a4da0` |
  | Phase 4: guns without part motion driven by their model files | `dba6ad8` |
  | Phase 5: part motion in keyframes (SCAR, AUG, combat shotgun, minigun, blaster shotgun, Grim Reaper, M4 Infiltrator, TFG, LMG, mining tools, grappling hook) | `d78a6e1` .. `af666ad` |
  | Phase 6: second render pass for translucent/cutout bones, rocket visibility, flamethrower `idle_fx`, grenade launcher OBJ meshes at mesh bones | `88989aa` .. `8eff3e2` |
  | Phase 7: static part scales and markers baked, effects/scope/parts in the display JSON, JSON out of datagen | `af4cdba`, `015c4ed`, `fdf6202` |
  | Docs, author decision to keep the Java models | `bb0207d`, `0e17da6` |
  | Blockbench gun template (`tools/gun_template/`, based on the M4) | `0df1cc9` |
  | Per-bone textures (`bone_textures`), split part geo files merged | `347858d` |
  | Guns without renderer code (`RenderGunBase.dataDriven`, `GeoGunModel.dataOnly`, namespaced geo ids for addons) | `1959cfe` |
  | OBJ meshes at mesh bones from the display file (`meshes`) | `d528376` |
  | Data file check at resource reload (`GunDisplayCheck`, log lines `Gun data check:`) | `e4b3e06` |
  | Screen effects as files (`techguns/screen_effect/<name>.json`, `ScreenEffects`) | `3975b99` |

- All 44 guns are data-driven: geo, animation, item model (`display` block) and `techguns/gun_display/<gun>.json`
  (motion strengths, texture, parts, bone textures, meshes, effects, scope); muzzle flashes, charge effects and scope
  overlays are `techguns/screen_effect/<name>.json` files. The gun JSON is hand-maintained in `src/main/resources`
  since `fdf6202`; datagen no longer writes it. A `GunItem` with no setup in `TGItemRendererSetup` is drawn from its
  data files alone. After F3+T the log ends with `Gun data check: 44 guns, 44 display files, 18 screen effects, 0
  problem(s)`.
- 2026-11-09 on `master` (`320b6e6`): `runData` leaves the generated files unchanged, build OK, all 378 GameTests
  pass. Local `master` is 32 commits ahead of `origin/master` (not pushed).
- 2026-11-09: **first-person arms** (plan doc Progress entry of that date): `hand_right` / `hand_left` bones in all 44
  geo files and the template, `FirstPersonArms`, client config `firstPersonArms`, `tools/hand_bones.py`, new
  `/tgdebug handpreview`, `mainarm`, `reloadres`, `shot`, `shotseq`. Hand positions are drafts for the author to polish.
  Tuning loop without a client restart: `hand_bones.py --set ...`, `./gradlew processResources`, `/tgdebug reloadres`,
  then `/tgdebug shotseq 40 <guns>` and a contact sheet of `run/screenshots/<gun>.png` (crop 860..2560 x 380..1080).
- 2026-11-11: the author wants the hand positions adjusted on most guns. The dev client now uses a wide-arm skin
  (`techguns_dev` `DevSkin`, `-Pdev_skin=...`); the first tuning pass was done with slim arms (`Dev` = slim Efe).
- 2026-11-12: hands retuned lower with `tools/hand_retune.py` and the wide skin (plan doc Progress entry), committed
  with the arms as `5a764a2`.
- 2026-11-19: **all 44 guns' hands set by hand in Blockbench** by the author (M4, AK-47, both revolvers and pistol in
  `5a764a2`, the other 39 in `fac0f67`), each export tidied with `tools/geo_tidy.py`. Not yet checked gun by gun in
  game; the dev client was started for that. A few hands were left at the draft: bolt action, flamethrower and
  sawed-off `hand_right`. Also fixed: the bolt action scope's end boxes show the lens outside (Techguns 2 mirrored it
  inside). **How a gun is exported, the helper script and the Blockbench pitfalls: [tools/blockbench/README.md](../tools/blockbench/README.md).**
  The Blockbench projects are in `art/<gun>.bbmodel` (all 44 plus the user's own), which is **untracked**: copy `art/`
  to the other PC by hand, or open the geo files directly (`tgOpen`), which works just as well. `/tgdebug eyepos`
  (`FirstPersonArms.eyeReport`) prints the in-game camera in the held gun's model space for a matching Blockbench
  camera.
- 2026-11-19: storage blocks for lead, tin, titanium and uranium, their raw-ore blocks and a uranium ingot, made in
  a side session (`d4c0964`, `TGStorageBlockTests`, `tools/storage_block_textures.py`, port_status entry). Build OK;
  its GameTests ran in that session.
- 2026-11-22: **Blockbench MCP** connected: Blockbench 5.2.2 with the jasonjgardner MCP plugin (`mcp.js`, 1.10.1),
  user-scope MCP server `blockbench` at `http://localhost:3000/bb-mcp` (Blockbench must be running with the plugin).
  `gun_hands.js` is loaded through `risky_eval` (comments stripped); its helpers (`tgOpen`, `tgExport`,
  `tgAlignHands`) are lost on a Blockbench restart and must be loaded again.
- 2026-11-22: hand bones can follow moving parts: markers are captured during GeckoLib's recursive draw, so a
  `hand_*` bone parented to an animated bone moves with it. Combat shotgun `hand_left` parented to `pump`
  (`0596dac`; `pump` carries the keyframes, `pump_body` is its child). **Not yet checked in game.** Other guns with
  moving grip parts can get the same treatment.
- 2026-11-22: turret guns fired out of their stock: `TurretRenderer` yaw fixed to the Techguns 2 one (`1bd6b6e`,
  checked in game). Turrets keep friendly fire (author decision): one in another's line of fire gets killed.
- 2026-11-22, committed 2026-11-29 (build and all 385 GameTests pass):
  - `GunItem.fireFromNpc` sends the fire FX and `TGNetwork.sendGunFired` (recoil, muzzle flash) for NPCs and turrets,
    so watchers see them in third person. Not seen in game yet (the flash is 2-3 ticks; MCP screenshots repeat
    frames), check by eye.
  - `GenericProjectileRenderer.hidden`: advanced/gauss rounds also hidden for their first 2.5 blocks (Techguns 2
    `RenderAdvancedBulletProjectile`); `GenericProjectile.speed()` getter. No visible change with the current guns.
  - port_status entry "Turret and NPC fire fixes" describes both.
- 2026-11-28: **night vision device look** (`NightVisionShader`, `shaders/post/night_vision.json`, client config
  `nightVisionEffect` = `VANILLA` / `ANIMATED` / `STATIC`, 2026-11-29): green post-processing pass while Techguns night
  vision is on, with the Techguns 2 toggle sounds and the goggle flip synced to other players. Committed; build
  and all 385 GameTests pass. Modes, third person and goggle flip checked in game; open: sounds by ear, goggles on a
  second player, the option in the config screen. MCP screenshots do show the pass, but the first one after a change
  can be stale: use `/tgdebug shot` with a delay or take a second one.
- Test world `TestworldFlat` (saved when the client closes normally): turrets at x 0,2,4,6,8, y -60, z -50 (M4,
  minigun, rocket launcher, lasergun, AK-47), a hanging M4 turret at 12,-57,-50, `techguns_dev:creative_power` at
  -1,-60,-50, a zombie with resistance near -6,-60,-50; player in creative with Resistance 255.
- Local `master` is 40 commits ahead of `origin/master`, not pushed. The `full_tech` branch (titanium dust and other
  ore work, 27 commits not on `master`) is separate and unmerged.
- MCP token: on 2026-11-09 `run/config/mcpfabric.config.json` again held a token other than the MCP server's (this PC);
  synced from `~/.claude.json` with a Python script (`ConvertFrom-Json` fails on that file: duplicate keys differing in
  case), never printed. Write the client TOML config with Python, not PowerShell `Set-Content -Encoding utf8` (BOM: the
  config is recreated with defaults).

### Next steps (gun animation)

0. Check NPC and turret muzzle flashes and the combat shotgun pump hand in game.
1. Check the hands in game gun by gun (`runClient`, `/give @s techguns:<gun>`, `/tgdebug handpreview`,
   `/tgdebug pose reload 0.5`, `/tgdebug mainarm` for the mirrored left hand); fix any in Blockbench as in
   [tools/blockbench/README.md](../tools/blockbench/README.md). Then a full `build runData runGameTestServer` and push.

1. Author decision (2026-11-06): **keep** the Java gun models, the fallback code path and the conversion tools
   (`/tgdebug geo`, `exportgeo`, `convertgun`, `GunConversion`, `TGGeoExporter`, `GunAnimation`) for now. Don't
   delete them unless the author asks.
2. Open: whether Blockbench's Display tab previews the item model `display` values exactly (GeckoLib plugin, animated
   item format).
3. Candidates for the next step (none chosen): a full `build runData runGameTestServer` run and push of `master`;
   projectile and beam looks as data files; sounds in data; ammo-to-projectile mapping; arm pose / NPC offsets in the
   display file; guns defined entirely by data (stats too). The data-only checks of `GunDisplayCheck` are untested
   with a real data-only gun (none ships).

### Checking a gun against the code path

1. `runClient`, hold the gun. `/tgdebug pose <fire|reload|zoom|charge> <progress>` freezes the timers,
   `/tgdebug geo` switches to the Java fallback (code path). MCP screenshots are saved under
   `C:\Users\<user>\.claude\projects\F--Techguns3Work-Techguns3\<session>\tool-results\`; diff the gun area with
   Pillow (threshold 8). Ground pixels next to the gun differ between shots; the gun pixels should be identical.
   Third person only by eye (the arm sways between frames). `/tgdebug pose off` afterwards.
2. Source asset changes need a client restart (it loads the processed resources).
3. Known difference not caused by this work: the Java model lights mirrored boxes' end faces from the inside (darker
   when aiming); the geo files light them from the outside.

### Gun animation notes

- MCP token: on 2026-11-05 `run/config/mcpfabric.config.json` held a different token than the MCP server config
  (`unauthorized`); it was set to the server's token (read from `~/.claude.json`, never printed) and the client restarted.

- The test world is not saved when the client is killed (MCP supervised control, which can save and quit, is off), so
  inventory changes are lost: put the gun into a hotbar slot with `item replace entity Dev hotbar.<n> with
  techguns:<gun>` after each join (slot 7 holds the guided missile launcher on disk). Ammo:
  `techguns:<gun>[techguns:gun_ammo={loaded:0}]`.
- The first screenshots after switching slots show the equip animation (gun missing or the old one); take another.
- Windows PowerShell 5.1: `git commit -F -` with a here-string does not work; write the message to a scratchpad file
  and use `git commit -F <file>`.
- Space conventions (file/GeckoLib frames, root pivot = hand origin, aim offset formula) are in the plan doc's Progress
  entries and the `RenderGunBase#export*` javadocs.

## Earlier phases

- Phases 5 (PR pWn3d1337/Techguns3#6), 6 (PR pWn3d1337/Techguns3#7), 7 (PR pWn3d1337/Techguns3#8), 8 (PR pWn3d1337/Techguns3#9) and 9 (PR pWn3d1337/Techguns3#10) are merged into `master`.
- Progress (one commit per batch):

  | Batch | Content | Commit |
  |---|---|---|
  | 5a1 | Decorative cube blocks | `3778bd8` |
  | 5a2 | Shaped blocks (lamps, ladders, nets, sandbags, crates, doors) + GameTest target fixes | `ebf2f80` |
  | fix | Extra slot modifier map per side (Phase 4 crash: CME with client + integrated server thread) | `100afd2` |
  | 5b1 | Machine framework + Metal Press + machine upgrade item | `0e7122b` |
  | 5b2a | Ammo Press, Blast Furnace, Grinder | `ca87676` |
  | 5b2b | Chem Lab (fluid tanks), Charging Station, creeper acid fluid | `c9a082e` |
  | 5b3 | Repair, Camo, Upgrade and Ammo Bench, armor upgrades, Grinder armor recycling | `7341f36` |
  | 5c1 | Multiblock framework + Fabricator, Fabric fallback recipes removed | `af3babb` |
  | 5c2 | Reaction Chamber | `2cf2c17` |
  | 5c3 | Ore Drill + ore clusters | `3c01ee6` |
  | 5d | Explosive charges, turrets (camp flag dropped: no 1.12 implementation) | `a8726f5` |
  | 5e | JEI plugin (optional) | `c1d0c5d` (Phase 5 merged, PR #6) |
  | 6a | NPC framework + undead NPCs | `04a9f8b` |
  | 6b | Human NPCs | `32eabb9` |
  | 6c | Super mutants | `200da58` |
  | 6d | Nether and bosses: cyber demon, ghastling, attack helicopter | `60bc107` |
  | 6e | Alien bugs | `ea56533` |
  | 6f | Natural NPC spawning, TG spawner blocks | `2949812` (Phase 6 merged, PR #7) |
  | 7a | Ore generation | `4391c43` |
  | 7b | Structure converter, legacy palette processor, chest loot | `9276054` |
  | 7c | Small and medium overworld structures, alien bug nest | `b03ca09` |
  | 7d | Nether structures | `06405a6` |
  | 7e1 | Ore cluster structures, aircraft carrier | `124f6e7` |
  | 7e2 | Military base | `1d90379` |
  | 7f | Maze dungeons (castle) | `38b66b1` (Phase 7 merged, PR #8) |
  | 8a1 | Radiation core | `7570517` |
  | 8a2 | Radiation sources and cures | `d680ea5` |
  | 8b | Knockback multipliers, elytra gun pose | `02d5c0e` |
  | 8c | Advancements | `53e3d3e` |
  | 8d | Guide book (Patchouli and Modonomicon from one source) | `9d9370d` |
  | 8e | Tier 2 compat recipes (Create, Mekanism, IE, MI, Oritech) | `ef63f2f` |
  | 8f1 | Team integration (vanilla teams, FTB Teams, Open Parties and Claims), 4 machine security levels | `700fa44` |
  | 8f2 | Mekanism radiation bridge, fuel tag and fuel tank recipe | `20aa707` (Phase 8 merged, PR #9) |
  | 9a | Nether fortress (branch `phase9`, rebased onto `master` after #9) | `df6ca49` |
  | 9b | City | `2483b98` |
  | 9c | Translations (German, Russian from Techguns 2) | `cc22291` |
  | 9d | Performance profiling and fixes | `128f3bd` |
  | 9e | Multiplayer test pass on a dedicated server | `c0fca44` |
  | 9g | Release preparation (changelog, metadata, publishing setup) | `5a5a905` |
  | 9h | FOV lock client option, datapack gun and armor stat overrides | `1b8e915` |
  | 9i | Decorative mod blocks in structures (Factory Blocks, Chisel Reborn, Laboratory Blocks), Rechiseled groups | `d0741a9` |
  | 9j | Connected textures through Fusion (the 19 Techguns 2 CTM textures) | `ecac8ff` |

- At the end of phase 9 all 353 GameTests passed (now 378) (`alienBugBitesItsTarget` is flaky: it waits for the bug's AI) (the alien bug climb test was made deterministic in 7a); each batch was checked in game via MCP where visual (7a: counted in fresh default worlds on the dedicated server; `run/world_ore_test_7a` / `_7a2` are throwaway worlds).

## Other open work (besides the gun animation branch)

1. Phase 9 is merged into `master` (PR #10, after two code review passes). Left: 9f balancing and the release, both the author's: create the CurseForge and Modrinth projects, put their ids into `gradle.properties`, add the `CURSEFORGE_TOKEN` and `MODRINTH_TOKEN` secrets and run the Release workflow (see README). Phase 9 batch plan in the design doc. Phase 8 batch plan in the design doc.
2. Book content: the manual is the 1.12 text with ids remapped. Outdated topics (TG inventory tab buttons, RF) are for the author to rewrite in `src/legacy/book/techguns_manual` (Patchouli format; `runData` regenerates both books).
3. Later: EMI plugin, JEI views of the special crafting recipes.

## Notes

- The Techguns 2 workspace runs (`./gradlew runClient` in `F:\Techguns3Work\Techguns2`, RetroFuturaGradle, JDK 8). On this PC the 2020 ForgeGradle MCP cache `~/.gradle/caches/minecraft/de/oceanlabs/mcp/mcp_snapshot/20180104` blocked RFG; it was renamed to `20180104.fg2-backup-2020` and RFG re-downloaded the mappings.
- `-Popac=true` adds Open Parties and Claims to the dev runtime (not with GameTests: it crashes the GameTest server). `run/saves/TestworldNether9a` is a throwaway copy of `TestworldFlat` for the fortress check (a fortress at Nether 4624, 4624). `run/saves/TestworldCompat8f` is a throwaway copy of `TestworldFlat` that has been opened with the compat and team mods.
- `-Pcompat_mods=true` adds Create, Mekanism, Immersive Engineering, Modern Industrialization and Oritech (plus GuideME, Architectury, Athena) and FTB Teams + FTB Library to the dev runtime (Mekanism is also `compileOnly` for the radiation bridge) to check the tier 2 compat recipes (`runGameTestServer -Pcompat_mods=true`); off by default.
- Run `runData` on its own before `build runGameTestServer` when datagen output changed: in one Gradle call the resources are processed before datagen writes them, so the GameTest server sees the old files.
- `TestworldFlat` has the 7b check structures placed at x 100..180, z 0..70. Throwaway dedicated-server worlds: `run/world_ore_test_7a*`, `run/world_struct_test_7c*`, `run/world_struct_test_7d`, `run/world_struct_test_7e*` (7e2b and 7e2c share a seed; forest camp at 1392, 96), `run/world_struct_test_7f` (castles at -1904, 2208 and 3440, 1440), `run/world_city_test_9b` (a city at 3152, -576).
- Profiling (9d): `/tgdebug bench <gun> <shots per tick> <seconds>` in singleplayer (throwaway copy `run/saves/TestworldBench9d`); JFR via `jcmd <pid> JFR.start name=x settings=profile filename=...`, `JFR.dump`, then `jfr print --stack-depth 64 --events jdk.ExecutionSample` (the JSON export is far too big). `run/options.txt` has vsync and a 120 fps cap, so frame times below 8.3 ms don't show. `run/world_perf_9d` is the throwaway worldgen profiling world.
- NeoForge: development uses `neo_version` (21.1.264), the mod declares `neo_min_version` (21.1.238, the minimum of JEI and Modern Industrialization) as its oldest supported NeoForge; CI builds and runs the GameTests on both, and runs them a third time with `-Pcompat_mods=true` (the compat tests only assert with the mods present). MCP Fabric needs 21.1.251, so in-game checks on the minimum need `-Puse_mcpfabric=false`.
- Test pack: the Prism instance `F:\minecraft\PrismLauncherPortable\instances\Techguns3Modpack` (57 mods, mostly the All The Mods 10 jars: Techguns 3 from `build/libs`, the big tech mods, the decorative block mods, performance mods, JEI; the newest NeoForge 21.1, now 21.1.265); copy a new Techguns jar into its `minecraft/mods` to test.
- Decorative mods (9i): `-Pdecor_mods=true` puts Rechiseled, Chisel Reborn, Factory Blocks and Laboratory Blocks (with their libraries) on the dev runtime; `run/saves/TestworldDecor9i` is a throwaway copy of `TestworldFlat` with placed structures at x 600..720 and 900, cities at 1300, 0 and 1300, 300.
- Multiplayer (9e): `runServer -Puse_mcpfabric=false`, then `runClient` (MCP, user `Dev`) and `runClient2 -Puse_mcpfabric=false` (second player `Dev2`, game dir `run2/`, joins `localhost` directly; not controllable, equip it with `/item replace entity Dev2 ...` and `/curios replace back 0 Dev2 with ...`). `run/world_mp_9e` is the throwaway test world (point `level-name` in `run/server.properties` at it and restore `world` afterwards).
- Background `./gradlew` launches sometimes fail with exit 127 right after the shell's working directory moved to `run/`; launching with the absolute wrapper path (`/f/Techguns3Work/Techguns3/gradlew -p /f/Techguns3Work/Techguns3 ...`) works.

## Open decision for the user

- Release details (9g left them as they were): a logo (`logoFile` in `neoforge.mods.toml`, none in Techguns 2 or the Fabric port), the authors line (`mod_authors=pWn3d`; Techguns 2 listed pWn3d_1337 and Th3_St4lk3r, now in `credits`), the license (Q10: the Techguns Mod License from Techguns 2 is in place).

## Working rule

- The user works on other assets (e.g. the ice shard rifle in `art/`, `geo/item/`, `textures/guns/`) in the same tree: stage batch files explicitly, never `git add -A`.

## Decisions made in this session (also in the design doc)

- Fabric fallback crafting recipes for machine-made items removed; Techguns 2 recipes only (laser focus follows with the Reaction Chamber).
- Raw steel / raw obsidian steel ingots (Fabric interim) removed: steel and obsidian steel only from the Blast Furnace (2026-10-27).
- Q6: port **both** Ammo Press (1.12, powered, build plans) and the Fabric Ammo Bench (unpowered).
- Camo Bench: 1.12 scope with a Fabric-style named camo list.
- Reference priority: Fabric port only for gun mechanics/effects; Techguns 2 (1.12) for everything else.
- 5b was split into 5b1 (framework + Metal Press), 5b2a (item machines), 5b2b (fluid machines), 5b3 (benches).

## Machine framework (package `techguns.machine`), for the next batches

- `TGMachineBlockEntity`: inventory with slot rules (`canPlace`, `isOutputSlot`, `upgradeSlot`), insert-only FE buffer
  (`MachineEnergy`), redstone mode, owner + owner-only security, one `MachineOperation` (outputs, multiplier, time,
  power per tick) with progress; hooks `checkAndStartOperation`, `finishOperation`, `idleTick` (server, no job),
  `clientIdleTick`, `playWorkSound` (client), `useItem`/`canUseItem` (held item on the block, e.g. buckets),
  `keepOperation` (cancel a running job, Ore Drill head change), `pressMachineButton` (menu buttons), extra synced data (`extraDataCount`/`getExtraData`); helpers `has`, `consume`,
  `canOutput`, `deliver`, `canInsertAll`/`insertAll`, `maxStackMultiplier`.
- `TGMachineBlock`: facing (renderer-drawn machines store the look direction, block-model machines face the placer),
  owner on placement, menu, drops contents. `RenderShape.ENTITYBLOCK_ANIMATED` for Java-model machines, `MODEL` for
  JSON/OBJ block models with renderer extras.
- `TGMachineMenu` (data slots, buttons via `clickMenuButton`, slot icons), `TGMachineScreen` (1.12 GUI textures, power
  bar, redstone/security buttons, `IconButton`, `drawFluid`, `tankTooltip`).
- Multiblocks (`techguns.multiblock`): `MultiblockSchematic` (`canFormFromSide`, `check` for a size/target message,
  `parts`), `MultiblockPart` (block or air, connector, `hidden`), `MultiblockMasterBlockEntity` (`tryForm`/`unform`,
  linked parts, works only formed), `MultiblockPartBlock` (`FORMED`, `formedState`/`unformedState` hooks), one shared
  `MULTIBLOCK_PART` block entity type (add every new part block to it).
- Recipes are data-driven types in `techguns.recipe` (`MachineInput`, `MachineRecipe`), generated in `TGRecipeProvider`.
- 1.12 Java machine models are converted with a small script (`convmodel.py`, see below) into vanilla
  `LayerDefinition`s (`client/model/machine`), drawn by `TGMachineRenderer` (+ translucent pass).
- Client-only effects from common code go through hook interfaces installed by the client (`MachineClientEffects`,
  `GunClientEffects`).

## Environment and workflow notes

- Java 21: `export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-21.0.12.101-hotspot"` (Git Bash). Installed on both PCs; on the second PC the user/machine `JAVA_HOME` points to it.
- Build + tests: `./gradlew build runGameTestServer -Puse_mcpfabric=false`; data: `./gradlew runData`.
- Dev client runs windowed at 2560x1080 (`--width/--height` in `build.gradle`, `fullscreen:false` in the git-ignored `run/options.txt`) so it doesn't cover the screen. Per PC: `client_width` / `client_height` in the user's `~/.gradle/gradle.properties` (this PC: 1280x720).
- MCP screenshots: the first one after an item swap can be stale; send any chat command (e.g. `/tgdebug geo`) before the screenshot. `scratchpad/shotdiff.py`-style diffs should ignore the chat band and the hunger bar (it shakes).
- Dev client: `./gradlew runClient` in the background; ready when the log shows "Sound engine started", world joined
  when `run/logs/latest.log` shows "Dev joined". Join with MCP `join_world` `sp:TestworldFlat`.
- MCP on a new PC: Node.js 20+, then `claude mcp add mcpfabric --scope user -e MCPFABRIC_URL=http://127.0.0.1:25599 -e MCPFABRIC_TOKEN=<token> -- node F:/Techguns3Work/tools/mcpfabric/mcp-server/dist/index.js` (server already built on F:). The token must match `run/config/mcpfabric.config.json` (git-ignored); `enableUiControl` is on there for `get_ui`/`click_widget`. The MCP `container_transfer take` cannot take from machine (`SlotItemHandler`) slots; use GameTests for that.
- Never kill all java processes; stop only Techguns3 clients (filter `Win32_Process` command lines on
  `fml.modFolders` and `Techguns3`). Don't print the MCP token.
- Shell quirk on Windows: long bash heredocs sometimes fail with "unexpected EOF". Write Python edit scripts to the
  scratchpad with the Write tool and run them, or use `<<'PY'` heredocs for short ones.
- The model converter (1.12 `ModelRenderer` constructor → `addOrReplaceChild` lines) was a scratchpad script. It is
  saved as [tools/convmodel.py](../tools/convmodel.py) so it survives the move.
- Commits: imperative English subject; trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; commit or
  push only when the user asks (the user has been saying "commit and go on with ..." per batch).

## Claude memory (recreate on the new PC)

These live outside the repo in `C:\Users\<user>\.claude\projects\F--Techguns3Work-Techguns3\memory\`. Recreate them
there (or just keep following them):

- **English only**: replies, commits, docs and code always in English, even for German prompts.
- **Default branch `master`**: not `main`; PR base is `master`.
- **Visual testing allowed**: since the Max plan (2026-10-26), do MCP in-game checks yourself (proportional to the
  change); if token limits come up again, switch back to manual test checklists.
- **In-game test setup**: after joining the world, `kill @e[type=slime]`, `gamerule doMobSpawning false`,
  `gamerule doDaylightCycle false`, `time set noon` before firing tests.
- **Reference source priority**: Fabric only for gun mechanics/effects; 1.12 for armor, gear, machines and everything
  else.
- **No `git add -A`**: stage only the batch's files (`git add -u` plus named new files); the user's own assets live
  untracked in the tree (`art/`, `temp/`, `geo/entity/`, `geo/item/ice_shard_rifle.geo.json`,
  `textures/entity/t34_tank.png`, `textures/guns/ice_shard_rifle.png`, `textures/item/copper_ladder.png`).
- **Java home**: `jdk-21.0.12.101-hotspot`; `JAVA_HOME` set to it (old shells may still see 17).
- **MCP setup**: token synced with `run/config/mcpfabric.config.json`, `enableUiControl` on; `container_transfer take`
  cannot take from machine slots.
- **Techguns 2 runtime dump**: the 1.12 workspace runs; dump 1.12 data via a temporary client tool instead of parsing
  Java.
- **`/place` masks worldgen shape bugs**: placing in a live level reshapes neighbours; check natural generation on a
  fresh server world.
