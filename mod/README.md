# Nimbus Core

The mod that ships inside Nimbus Launcher. It replaces Minecraft's red Mojang loading screen with an animated Nimbus one, puts a small Nimbus badge on the title screen, and adds the **Nimbus Menu** and **Skins & Capes** to the title screen and the pause menu.

It runs on Fabric, Quilt, Forge and NeoForge. The launcher puts it into every instance with a mod loader on Minecraft 1.14–1.21.11 and 26.x, and into every Forge instance on 1.6.1–1.13.2, before each launch. If it gets disabled or deleted, it comes back on the next launch.

The menus and the loading screen use the launcher's look: its landscape, a turning grass block, its accent colour (`-Dnimbus.scene`, `-Dnimbus.accent`) and the same square buttons and icons (`Ui`, `NimbusArt`). The pictures are drawn by `tools/art/gui.py` and `tools/art/wordmark.mjs`; everything else is filled rectangles and text.

## Skins & Capes menu

The menu (`SkinsPage`) changes the player's skin, arm model and cape through Mojang's skin service (`SkinApi`), using the access token the game was started with. Its search box looks up players by exact name (Mojang) and skins by keyword (the MineSkin gallery), with results arriving on a background thread. It reads and writes the launcher's wardrobe folder, which the launcher passes in as `-Dnimbus.wardrobe=<folder>`. Without it, it falls back to `nimbus-skins/` in the game folder.

Skins are decoded by a small PNG reader (`Png`) and drawn pixel by pixel (`SkinArt`), so the menu never touches Minecraft's texture code, which changes between versions.

## Nimbus Menu

`FeaturesPage` lists every option (`Features`) in the HUD, Performance, Utilities and Animations tabs; your texts, skins and powers are tabs of the same window. The HUD boxes (`NimbusHud`) are drawn after the vanilla HUD (`HudMixin`) and placed with `HudEditorPage`, which stores each box's position as a fraction of the screen, so layouts survive a window resize. Zoom, fullbright and the background FPS limit (`Tweaks`) bend vanilla options past their normal range through an accessor (`OptionAccess`) and put the real values back when they're switched off. Everything is saved to the file given as `-Dnimbus.features=<file>` (the launcher shares one between all instances), or `config/nimbus-features.json` without it.

**Your texts** (`TextsPage`, `CustomTexts`): up to 20 texts of your own, saved in the same file (`texts`, ids `text.1` to `text.20`). Each one is a `NimbusHud.Module`, so the HUD editor moves, sizes and hides them like the built-in boxes, and an edit shows at once (the module reads its text every frame). A vanilla `EditBox` sits underneath for typing, as in the skins menu; Enter is read straight from the keyboard, so it works the same before and after 1.21.9 changed key events, and the field takes focus back the frame after a button click. `&0`–`&f` colour parts of a text; *Rainbow* colours it letter by letter.

Right Shift opens the menu and C zooms. On 26.3, which reads keys through SDL, the key codes are translated at runtime (F8 for replay clips and Enter for your texts too).

## Crazy animations

`CrazyFx` is off until *Animations → Crazy animations* is switched on (`fx.crazy`), and every effect has its own switch (`fx.transitions`, `fx.cursor`, `fx.buttons`, `fx.sparkles`, `fx.action`, `fx.speed`, `fx.heartbeat`) plus an amount (`fx.level`). It keeps two particle layers, each with its own clock, both drawn with the `Canvas` rectangles like the rest of the art:

- **Menus** (`ScreenFxMixin`, around `Screen.renderWithTooltip`, `extractRenderStateWithTooltipAndSubtitles` on 26.x): a new screen gets a block dissolve, shutters or a zoom slam (the zoom scales the whole screen through the pose stack for 0.4 s), then the cursor trail, click bursts, the glow around the hovered widget (found by position, looking inside lists) and the floating sparkles are drawn on top.
- **In game** (from `NimbusHud.render`): it compares health, XP level and progress, the hotbar slot (`Compat.selectedSlot`: a field up to 1.21.4, a method from 1.21.5), what's in your inventory and how you're moving with the last frame, and plays the matching effect. Hits come from `GameModeMixin` on `MultiPlayerGameMode.attack`, so short clicks at a low frame rate are never missed. Chat opening and closing is ignored, and pickups wait a moment after a container closes so items falling back out of a crafting grid don't count.

## Nimbus coins

`Progress` counts what you do for the launcher's daily tasks and achievements, all from the client so it works on any server: `TickMixin` runs it every client tick (time played, time with other players and in the Nether or the End, distance walked, sprinted, swum, flown and ridden with a per-tick cap so teleports don't count, food going up just after you used an item, experience, levels, nights slept, fish turning up in your bag while a line is out, and mobs you hit that die within four seconds, each counted once). `GameModeMixin` adds blocks you break (`destroyBlock`: all, ores, diamond ores, logs) and blocks you place (`useItemOn`: a block appearing where there was room for one, so opening doors doesn't count). Creative and spectator don't count for mining, placing or fighting. Today's totals (by UTC day) go to `-Dnimbus.progress` every 15 seconds and when the game closes; today's tasks come back from the launcher in `-Dnimbus.tasks`, for the *Daily tasks* HUD box and the card that drops in when one is done.

## Cosmetics

`CosmeticModel` reads `assets/nimbus/cosmetics.json` (built by `tools/cosmetics`): parts made of boxes, with animations (spin, sway, flap, bob, orbit, pulse, hop, trick, twitch) evaluated with the same maths as the launcher's previews. `Cosmetics` works out, for each player drawn, where each slot sits (hats ride the head, wings the body, auras the feet, pets follow a point beside the shoulder with a little lag), fills a `CosmeticMesh` with camera-relative quads in three batches (solid, see-through, glowing particles) and runs the particles. Yours come from the file the launcher writes (`-Dnimbus.cosmetics`); other players' from the friends service (`-Dnimbus.api`, `cosmetics/get`), asked in batches in the background and kept for three minutes, looked up by name when the server is in offline mode. `cosmetics.others` switches other players' off.

Drawing is the version-specific part (`CosmeticsDraw`, `LevelRendererMixin`):

- **1.20–1.21.8:** after `LevelRenderer.renderEntity` for each player, straight into the frame's buffers. The vertex call is found at run time (float colours up to 1.20.6, an int after), and so are the render types.
- **1.21.9–1.21.11:** entities are submitted instead of drawn; after `submitEntities` (hooked by its intermediary name) every player's cosmetics are submitted as custom geometry through a proxy of the callback interface, which this jar, built against 1.21.1, can only name at run time. 1.21.11 moved the render type factories to `RenderTypes`.
- **26.x:** the same, called directly.

The white texture everything is tinted from is registered at run time: assets inside the mod jar only load with Fabric API, which Nimbus doesn't need.

## Ping

Vanilla only updates your latency in the tab list every 30 seconds, and many servers never send it, so a Ping box that read it sat at 0. `Ping` sends the same ping F3's network chart uses (`ServerboundPingRequestPacket`, 1.20.2 and later) every two seconds while the box is on, and `PingMixin` times the answer (`handlePongResponse`). The packet's time field changed name in 1.20.5, so it's found by type. On 1.20 and 1.20.1, which have no in-game ping, the box falls back to the tab list.

## Nimbus badges

`Badge` puts a ☁ in your accent colour before the names of players on Nimbus: above their heads (`BadgeMixin` on `Player.getDisplayName`, only for players drawn on this client) and in the Tab list (`TabBadgeMixin` on `PlayerTabOverlay.getNameForDisplay`). Who is on Nimbus comes from the answers the cosmetics lookup already gets (`Cosmetics.isNimbus`), so it costs no extra requests. `GameProfile.getId()` became `id()` when profiles turned into records in 1.21.9, so the uuid is read through `Badge.profileId`. *Nimbus badges* in *Utilities* turns it off (`badge.nametag`).

## Replay clips

The launcher records the game window itself (`src/core/clips.js` and a hidden window with WebCodecs, `src/renderer/js/clip.js`), so the mod only has to ask. It knows the window by the game's process (`src/core/gamewindow.js`), never by a title alone. `electron test/clips/run.js` records a stand-in game among other windows called Minecraft; the release does that on Windows before anything is published. F8 comes from the game's own key events (`KeyMixin`, or `Hooks.key` on the old versions), so it counts in every menu and a quick tap between two frames isn't missed. `Clips` posts `/clip` to the launcher's bridge; the answer shows at the top of the screen, over menus too, as "Clip saved (30 s). Watch it in Nimbus Menu, Gallery", or why it couldn't. *F8 saves a replay clip* in *Utilities* turns the key off (`clips.key`).

## Nimbus LAN

The *Nimbus LAN* page (`LanPage`; in the pause menu, the title screen and the Nimbus menu) hosts and joins. All of it goes through the launcher's local HTTP bridge (`-Dnimbus.bridge=http://127.0.0.1:<port>/<token>~<instance>`, `Bridge`; `src/core/lan.js` on the other side).

`NimbusLan` keeps one background thread that asks the bridge for `/news` for as long as the game runs: friends who want in, how a join is going, and where to connect. **Hosting** opens the world on a local port (`Compat.publishLan`: `publishServer(GameType, cheats, port)`, and on 26.3 `publishServer(MultiplayerScope.LAN, guestCommands, port)`). A request shows **"NICK wants to join your world"** at the top of the screen, over any menu. **Y** or **N** answers it (SDL scancodes on 26.3). Hosting stops once the world it opened closes (`NimbusLan.tick`). **Joining** posts `/join` with the friend's id; when they say yes and the two launchers are connected (WebRTC), the news has the local address of the tunnel, and `Game.connect` leaves the world or server the game is in and goes there. `/friends` has the list, with who hosts a world this version can join (`canMeet`).

`GameStatus` also sends the launcher where you are (menus, singleplayer, server address) over the same bridge, for the Discord status and to know when a visit is over.

## Gallery

`GalleryPage` and `ViewerPage` show what the launcher's Gallery has (`/gallery`, `src/core/gamemedia.js`). The game can't read videos and shouldn't read big pictures on its own threads, so the launcher sends plain pixels, already the right size: `/picture` for one picture (`Pictures` loads them on three background threads and keeps the last 80), `/movie` for a clip. That answer never ends: a hidden window of the launcher plays the clip, with its sound, and each frame goes out as a small header and its pixels once the one before has left, so a slow game skips frames instead of falling behind. `Movie` keeps the newest; `Game.makePicture` puts it in a texture on the render thread. `/movie-do` plays, pauses, seeks and sets the volume; closing the page closes the answer, and the launcher closes its window.

## Menu background

`MenuBackground` replaces the spinning panorama behind the title screen and the menus with the Nimbus landscape or a picture (`PanoramaMixin`; 1.20–1.20.4 draw it from `TitleScreenMixin`). The picture comes from `-Dnimbus.menu.image=<png>` (the launcher's `menu-background.png`), or `config/nimbus-background.png`. It is decoded by `Png`, scaled and cropped to the window by `Picture` on a background thread, written back out as a PNG and handed to Minecraft's own image loader, so the only texture calls are the few in `Compat`. *Choose…* opens LWJGL's tinyfd file dialog, or SDL's on 26.3, which no longer ships tinyfd.

## Animation options

The launcher passes *Settings → Animations* in as system properties: `nimbus.anim.loading`, `particles`, `badge`, `menus` (each `true`/`false`), `nimbus.anim.speed` (a multiplier), and `nimbus.anim.style` / `nimbus.anim.reloadStyle` (`spin`, `bounce`, `splash`, `pulse`, `flip` or `still`) for the logo while the game starts and while resource packs reload. With `loading=false` every loading-screen hook steps aside and Mojang's screen shows as usual.

The loading screen times its fades with vanilla's `Util.getMillis()`, never `System.nanoTime()`: on 26.x the two clocks differ, and mixing them made the Nimbus screen vanish (and Mojang's logo flash) when loading finished.

## One jar, four loaders

There is no Fabric API, no Forge event and no NeoForge class in the code: everything hangs on Mixins, which all four loaders run. What differs is the metadata and the names. (Forge up to 1.13.2 is another world: see below.)

- **Metadata.** Every jar carries `fabric.mod.json`, `META-INF/mods.toml` and a `MixinConfigs` manifest line, the newer two `META-INF/neoforge.mods.toml` too. `loader/ForgeEntry` and `loader/NeoForgeEntry` are the empty `@Mod` classes those two want (compiled against the two-line stubs in `stubs/`).
- **26.x** isn't obfuscated, so the same jar runs everywhere. It's compiled for Java 21 and against Mixin 0.8.7, because Forge's Mixin reads neither Java 25 classes nor the newer annotation format.
- **1.14–1.21.11** is built with Fabric's intermediary names (`method_1753`), in one jar for 1.20–1.21.11 and eight before that (1.14, 1.15, 1.16, 1.17, 1.18, 1.19–1.19.2, 1.19.3, 1.19.4). NeoForge and newer Forges name Minecraft's code with Mojang's names; Forge up to 1.20.4 (with NeoForge 1.20.1) has its own SRG ones for methods and fields (`m_280421_`), and before 1.17 (`func_228181_a_`) for classes too. `tools/names.mjs` works out what each name a jar uses is called in every version, from Fabric's intermediary, Mojang's mappings and Forge's MCPConfig, into `resources/mods/names.json`. When the launcher puts the mod in a Forge or NeoForge instance, `src/core/modnames.js` rewrites the names in the class files and keeps the result in its cache.
- Forge up to 1.20.4 draws the HUD in a class of its own (`ForgeGui`), which `ForgeHudMixin` hooks by name on 1.20. The older jars draw the HUD from `GameRenderer`, after whichever class did.
- **Java 8.** 1.14–1.16.5 run on it. The code is Java 17 all the same: [JvmDowngrader](https://github.com/unimined/JvmDowngrader) turns the finished jar into Java 8 classes and packs the newer library calls it needs into `dev/flayniks/nimbus/java`.
- **Forge 1.14–1.15.1** has no Mixin. There the launcher adds [MixinBootstrap](https://github.com/LXGaming/MixinBootstrap) (Apache 2.0, from Modrinth), unless the instance has it already.

### Forge 1.6.1–1.12.2

These have no Mixin, and the mods that bring one don't agree on which. So `ancient/` is a small coremod: `forge/NimbusPlugin` tells Forge about `forge/Weaver`, which puts some twenty calls to `Hooks` into the game's classes while they load. A hook goes in at the start or the end of a method, or next to one call inside it, and one whose place isn't there is left out. Hooks at the end of a method take none of its arguments, because the game's own code has often forgotten them by then; another hook at the start notes what's needed.

- Five jars (1.6.1–1.6.4, 1.7.2–1.7.10, 1.8–1.8.9, 1.9–1.10.2, 1.11–1.12.2) from one set of sources, with the same `//#if` comments as `legacy/`. The build reads the game with MCP's names for 1.12 whatever the version, and writes Forge's SRG names into the jar, so the launcher has nothing to translate.
- Everything is drawn in plain OpenGL, inside `glPushAttrib`, so the game's own idea of what's switched on stays right. Text is the exception: the game's font draws it.
- The loading screen is drawn from the thread Forge draws its own from (`Splash`). Up to 1.7.2 there is no such thread, and the game is busy from its first picture to its last; but it can't get on without loading classes, and the `Weaver` hears of every one, so that's when `EarlyScreen` draws the next frame.
- Up to 1.6.3 Forge has other coremods see the classes before it has given them their names. `NimbusPlugin` keeps the `Weaver` behind the one that does.
- Forge 1.7.2 sorts its list of tweakers in a way Java 8 no longer allows, and crashes. `NimbusPlugin` puts a list there that can be sorted.
- The game keeps a player whose surroundings were unloaded and loaded again in its list twice, and forgets only one of them when they leave. `GameImpl.players()` counts everyone once.
- Up to 1.7.10 players don't send each other their skin layers, so a character's face and powers show on your own screen only. The character itself shows for everyone.

### Forge 1.13.2

This one is in between: a game much like 1.14, on a new Forge that has no Mixin yet and, unlike every other version, nobody has published Mojang's names for. The jar comes from `legacy/`'s sources, with what's different in `ancient/src/flat`.

- The names. Forge's numbers (`func_71407_l`) stayed the same from one version to the next, and for 1.14.4 there are Mojang's names too, so the build works out what each number is called and uses that for 1.13.2 (`flatTable` in `build.gradle`). The few that got a new number are listed in `SINCE`. The finished jar has Forge's names, so the launcher has nothing to translate.
- `META-INF/nimbus-hooks.js` is a coremod the way Forge 1.13 wants them, in JavaScript. It does what the Mixins do elsewhere: some twenty calls to `Hooks`, put into the game's classes while they load. None of them branches, so there are no stack frames to keep right.
- There is no loading screen in this version, only Mojang's still picture. Everything the game loads has a name, though, about a million of them, and `EarlyScreen` draws the next frame whenever another is made. Until loading is over it keeps the window's events to itself, because the game can't handle a key press or a new size yet.

`tools/Check.java` compares a jar with a game jar in the same names and lists every class, method, field and hook that doesn't exist there.

## How it's put together

| Folder | What's in it |
|---|---|
| `common/` | Everything that isn't Minecraft: the menus, the HUD, cosmetics, player models, coins, the skin service. It never names a Minecraft class; it asks `Game` and draws on `Canvas`. Java 17 syntax, no newer library calls |
| `modern/` | `GameImpl` (the `Game` for 1.20 and up), `PageHost` (a Minecraft screen that shows a Nimbus `Page`), the title and pause menu buttons, and the mixins every version from 1.20 shares |
| `fabric-1.21/` | What differs on 1.20–1.21.11 (`Compat`, `PageScreen`, `GuiCanvas`, `CosmeticsDraw`, mixins) |
| `fabric-26/` | The same for 26.x |
| `legacy/` | 1.14–1.19.4: one set of sources for eight jars (and most of the one for 1.13.2). `//#if MC >= 11600` … `//#else` … `//#endif` comments pick the lines for each before it's compiled (`pickSource` in `build.gradle`), against the version `FAMILIES` names |
| `ancient/` | Forge 1.6.1–1.12.2: one set of sources for five jars, with the `Weaver` in place of Mixins. `src/flat` is what 1.13.2 needs besides `legacy/` |

A menu is a `Page` (`FeaturesPage`, `TextsPage`, `SkinsPage`, `PowersPage`, `HudEditorPage`) made of `Btn`s and `Field`s inside a `Win`. `PageHost` puts an unpainted vanilla button under each `Btn` and a vanilla text box behind each `Field`, so keyboard focus, narration, typing and copy and paste stay Minecraft's own.

## Building

```bash
cd fabric-1.21 && ./gradlew build     # JDK 21
cd fabric-26 && ./gradlew build       # JDK 25
cd legacy && ./gradlew build          # JDK 21; one version only: ./gradlew :1.16:build
cd ancient && ./gradlew assemble      # JDK 21
node tools/pack.mjs                   # puts them in ../resources/mods/
node tools/names.mjs <cache folder>   # writes ../resources/mods/names.json
```

Every jar brings the same 8 MB of pictures and models. So `tools/pack.mjs` ships them once, as `assets-<version>.zip` with class-only jars next to it, and the launcher joins the two when it puts the mod in an instance (`src/core/joinzip.js`).

Bump `version` in `package.json` and the four `gradle.properties` files when the mod changes, so existing instances get the new jar.

## Safety

The mod can't be removed, so it must never break a game:

- Every hook is optional (`"required": false`, `defaultRequire: 0`). If a future Minecraft changes a method, that hook simply doesn't apply.
- Hiding the Mojang logo means zeroing a local variable by its position. That position was checked by bytecode on every release from 1.20 to 26.3. If a later version ever shuffles it, a watchdog notices the loading screen isn't finishing and switches the trick off for the rest of the session.
- The HUD, the Nimbus menu and the tweaks catch their own errors: an option that doesn't exist in a version is simply skipped.
- The skins menu only opens when you click its button. Its game calls were checked against every release from 1.20 to 26.3. The ones that moved between versions (drawing text, opening a screen) are looked up at runtime, with a fallback.
