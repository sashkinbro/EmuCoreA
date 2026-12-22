# Native renderer

The XMB scene is drawn by `xmb::XmbRenderer` (`android/src/main/cpp/`), a plain
C++ class with no emulator, SDL or PPSSPP dependency. It draws the firmware's
own images, wave model and PGF font from the resource tree built on the device
(see the [README](../README.md#firmware-and-resources)). This page describes
what it draws and how a frame is produced. The remaining differences from the
firmware are listed in the README.

## Path of a frame

```text
XmbScreen (app module, Compose)
  GLSurfaceView (GLES 3 context, continuous rendering)
    XmbSurfaceRenderer.onSurfaceCreated -> XmbSession.initialize -> XmbResources
                                       -> nativeInit
    onSurfaceChanged -> nativeResize
    onDrawFrame      -> nativeDraw -> xmb::XmbRenderer::Draw
```

The standalone `preview` app uses the same `XmbSurfaceRenderer`.

`XmbRenderer` owns:

- `png_image.cpp`: a small PNG reader for the 8-bit RGBA images the extractor
  writes.
- `pgf_font.cpp`: a reader for the firmware's `ltn0.pgf`: char map, compact
  metric tables, nibble-RLE glyph bitmaps and the V_ROWS-to-row-major
  transposition. Glyph textures are created lazily, one per
  codepoint, with the letter in the left half and its blurred shadow in the
  right one, so shadowed text binds no more textures than plain text.
  Codepoints the font lacks are rasterised by `XmbFontFallback` with the Android
  system font and cached the same way.
- `xmb_upscale.h`: enlarges icons and letters once, when they are loaded, so
  they have clean edges on high-resolution screens (a cubic filter, then
  steeper edges between the local minimum and maximum). Everything is drawn at
  the screen's own resolution. Pictures are decoded on several cores
  (`LoadTextures`) and uploaded by the GL thread; frames cost the same.
- `xmb_renderer.cpp`: the GLES 3 shaders, one dynamic quad buffer, a texture
  cache, the wave passes and all scene drawing.
- `xmb_wave.h`: the shape and colours of the Original theme's wave, and the
  colour of the option panels for each background.

`Draw()` renders into a virtual screen 272 units high. The width is 480 for the
original aspect, 362.67 for 4:3, or follows the device aspect ratio (clamped to
360..680) in the default Full Screen mode, so units stay square. The viewport is
centred and letterboxed when the surface has another shape. Coordinates in the
scene are always these virtual pixels.

The order within a frame is: background, wave, the active page (category row
and item columns, game list, Saved Data, a Settings sub-page, or an empty media
page), status bar, touch hint bar, opening and resume transitions, toast,
dialogs, touch tutorial, then the gameboot sequence while a launch is running.

## Scene

Categories and items

- The category row sits at y = 70 (73 for the icons beside the selected one).
  The selected category is drawn at scale 1.0 and the others at 0.8 and dimmer.
  The row slides so the selected icon stays at its anchor, x = 109.5.
- The selected item is at y = 136 and the next ones follow every 65 units. The
  previous one stays in view above the category row. Only the Settings column
  names the items around the selected one; the others show their icons.
- Eight categories: Settings, Extras, Photo, Music, Video, Game, Network and
  Online. Their items (`RebuildCategories`) carry the firmware's icons and
  labels. An item whose icon is missing from the installed firmware is removed
  from its column, except in the Game column.
- Category slides and item scrolling use a one-pole ease-out with a 45 ms and a
  60 ms time constant. The previous column fades out over 0.18 s while the new
  one fades in. Every icon has its own shadow and focus light
  in `topmenu_icon` (`LoadIconEffects`); the light pulses with a period of
  1.2 s. Their labels are positional, so they are used when the tree comes from
  6.60 or 6.61, or when `.complete` has the `icon-effects` line that
  `XmbResources` writes after placing them by digest. Otherwise the selected
  icon gets the generic `tex_3x3_focus` glow.
- Items without an EmuCoreA counterpart open a notice dialog (System Update,
  USB Connection, Game Sharing, Remote Play, Online Store and similar) or an
  empty media page (Photo, Music, Video, Digital Comics). Internet Browser and
  Internet Search ask for confirmation and then open the device browser.

Game column

- Memory Card opens the game list. The selected game shows its PIC1 as a
  fullscreen background that fades in once scrolling settles, its PIC0 banner
  stretched over the firmware's 310x180 frame at (165, 87), whatever its size
  (or the title when there is no banner), and a vertical list of ICON0 images
  with a soft shadow under the selected one. A loading indicator is shown while
  the library loads, and "There are no games" when it is empty.
- The host reads ICON0, PIC0, PIC1 and SND0 from each game and passes the paths
  in `GameInfo`. Moving the selection calls `XmbHost.onGameFocused`, which
  starts that game's SND0 preview in `XmbAudio`.
- Saved Data Utility lists the app's save states with preview image, title,
  slot, date and size.
- On both lists the Options key (Triangle, Y, Menu, or a long press) opens a
  panel with Start, Delete and Information. On the save list, Confirm opens it.
  Delete asks for confirmation. Information shows title, size, version,
  required version, disc ID, region and date for a game.

Settings column

- Sub-pages for Theme, Sound, Date & Time, System, Video, Photo, Power Save,
  Security, Network, RSS, Connected Display and Bluetooth. A page slides the menu aside:
  the Settings icon and the entry stay at the left, the rows follow with the
  wrench icon, and each opens a picker in a right-hand panel
  (`tex_optionmenu_base`, tinted for the background). A label and value too long
  for the screen are shrunk, then put on two lines. Theme changes update the background and wave
  immediately. Changes reach the host as an int array
  (`XmbHost.onSettingsChanged`), which stores them in preferences and applies
  the audio, keep-screen-on and confirm-button ones.
- System offers System Information (it names EmuCoreA, not a Sony model or
  firmware release) and Restore Default Settings with a confirmation.

Dialogs

- Quit, delete, restore-defaults and browser confirmations share one Yes/No
  dialog. Notice, system information and game information dialogs close with
  Back or Confirm. A toast shows short messages.

## Themes and wave

- The background is a gradient image from the installed firmware
  (`images/themes/`: `orig_NN`, `classic_NN`, `ext_NN`, plus the Cookie
  images). The Original theme picks the monthly colour from the date.
- At start-up `LoadThemeSwatches` reads the centre pixel of each of the 12
  monthly (`orig_00` to `orig_11`) and 22 extended (`ext_00` to `ext_21`)
  swatch images and uses it as that colour. A colour whose swatch is missing,
  and November, keep built-in values. The centre pixel of the chosen theme
  image also gives the wave tint. If a theme image cannot be loaded, a gradient
  built from measured row medians is tinted with the swatch instead.
- The Original theme's wave is two filled layers. Their edges are sums of sines
  (`FillWaveCrests`, a 96 s loop) and their light comes from a table for each
  month and colour, both fitted to frames of the 6.60 shell. It is one strip
  with its own shader, so it costs less than the line wave.
- The Classic theme's wave is the firmware's `mdl_bg.gmo` (22x11 control grid, two morph
  targets, a 128x128 reflection map, a track at 30 fps), parsed by the
  vendored Vlnky reader and tessellated each frame. It is drawn with additive
  blending through a camera fitted to the same frames. The Cookie theme has no
  wave, and draws the entries with the theme's own icons. The wave setting selects normal speed, slow, static or off. The
  gameboot sequence draws it too.

## Opening, resume and gameboot

- Entering the mode from the app plays the opening transition: a fade from
  black and light sweeps built from the `opening_plugin` glow textures, with
  the EmuCoreA name shimmering where the firmware shows its company emblem.
  Touch input or a key skips ahead.
- Returning from a game plays a shorter fade from black with the firmware's
  busy spinner.
- Launching a game plays the gameboot sequence: a light backdrop (a firmware
  theme gradient), the wave, glow beams, and the name EMUCOREA in tracked
  capitals with a light sweep, then a fade to black. The gameboot sound is
  extracted from `gameboot.pmf` as `snd_gameboot.at3` and decoded by
  `at3_decoder.cpp`. After 2.1 s the renderer calls `XmbHost.onGameSelected`
  and the host starts emulation. No Sony logo or name is drawn.

## Status bar

Top right: battery (firmware sheet, with a charging animation and a blink when
low), Wi-Fi, Bluetooth, AVLS and mute indicators, and the clock in the selected
date and 12/24-hour format. A memory card indicator slides in at the top left
during the opening and while the game or save lists load. On screens wider than
490 units, or in touch mode, the bar is inset from the corners. The host pushes
battery, network, Bluetooth and mute state through the `nativeSet*` calls.

## Input

`XmbHost.handleKeyEvent` maps the D-pad, Enter, Start, A/B (swappable with the Confirm
Button setting) and Y/Menu/Space to `nativeKey` (Up, Down, Left, Right,
Confirm, Back, Options). `XmbRenderer::KeyPressed` is the single entry point for
key input.

Touch is handled in `XmbScreen` and forwarded as `nativeTouchTap(x, y)` and
`nativeTouchSwipe(direction)`:

- a swipe moves like the D-pad, so the content follows the finger. Inside
  dialogs and the options panel it moves the highlight or closes the panel;
- a tap on Yes/No, on a picker row, on the back arrow or on the hint bar acts
  on that control, and any other tap confirms;
- a long press (420 ms) opens the options panel, and a second finger acts as
  Back;
- a first-use tutorial dialog explains the gestures. Online Instruction Manuals
  shows it again.

## Audio

`XmbAudio` loads the navigation sounds (`snd_cursor`, `snd_decide`,
`snd_cancel`, `snd_category_decide`, `snd_option`, `snd_gameboot` and others)
into a `SoundPool` and plays them on the renderer's `PlaySound` events. Game
SND0 previews are decoded to WAV by the host and streamed in a gapless
`AudioTrack` loop. Key tone and background music can be switched off, and AVLS
lowers the volume.

## Looking at frames on the PC

`tools/render_frames.py` builds the renderer for the PC (MSYS2 `g++` and the
OpenGL ES libraries of the Android emulator) and draws the scene off screen at any size, with key presses,
taps and settings given as commands:

```text
python native-ui/tools/render_frames.py OUT_DIR 1920x1088 set:color=11 wait:2 shot:a.ppm key:up wait:1 shot:b.ppm stats
```

It reads the Python extractor's tree in `native-ui/resources`. `stats` prints
the mean frame time, to compare a change with the code before it. The commands
are listed at the top of `tests/xmb_frames.cpp`.

## Running the preview

```text
gradlew :native-ui:preview:installDebug
adb shell am start -n com.sbro.emucorea.xmb.preview/.MainActivity
```

The preview has no updater unpacker. Push an unpacked flash0 first (see the
README); it installs the resources from there on start, logs
`scene initialized with N textures`, and shows the scene fullscreen. Frames are compared against `native-ui/reference`, captured by
`tools/reference_capture.py`.
