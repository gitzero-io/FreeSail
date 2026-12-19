# 0007 Sizing: one design unit, scaled to the real screen

Date: 2026-12-17. Status: accepted (Phase 1 plan §6.3, decision D6; release 0.10, roadmap PR 13).
Code: `tv-app/app/src/main/java/app/freesail/tv/ui/Theme.kt` (`Sizing`).

## Problem
The designs in `docs/designs` are drawn on a 1280×720 canvas. The TV app turned design px into dp with
a fixed 0.75 (`20.px` = 15 dp), which assumes every TV's screen is 960×540 dp. Most are: 720p at
tvdpi, 1080p at xhdpi, and 4K at xxxhdpi or rendering the UI at 1080p. Some aren't:
- Boxes, projectors and TVs at 240 dpi report 1280×720 dp. They got a UI drawn at 75% of its
  intended size: small text and a lot of empty space.
- Rarer 160 dpi devices report 1920×1080 dp and got 50%.

Four screens (Browse, Categories, My apps, Enter code, plus the setup guide) also used raw `dp`,
so they followed different rules than the rest.

## Decision
- **One unit.** Sizes are written in design px (`.px`); text in design px as `.fs`. The UI code has no
  raw `dp`: the old `dp` values became the nearest design px, at most 0.25 dp off on a standard TV.
  Borders are tokens: `Hairline` (1 dp) and `FocusBorder` (2 dp) on a standard TV.
- **The scale comes from the screen:**
  `Sizing.scale = min(screenWidthDp / 1280, screenHeightDp / 720)`, kept between 0.6 and 1.6.
  - 960×540 dp: exactly 0.75, the old value, so nothing changes on most TVs.
  - 1280×720 dp: 1.0.
  - 1920×1080 dp: 1.5.
  - A wider or taller shape: the design fits, with extra margin on the long side.
- **Text stays in sp,** so the TV's font size setting still applies on top of the scale.
- **When it's set:**
  - first in `FreeSailApplication.onCreate`
  - again in `MainActivity.onCreate`, before `setContent`

  A change of screen size or density recreates the activity (the manifest doesn't handle those
  changes itself), but the process lives on.
- **No sizes kept in a `val` at the top of a file or object.** Such a value is worked out once, when
  its class loads, and would keep the scale of that moment. Shared sizes are getters:
  - `CardShape`
  - the `FsType` styles
  - `Hairline` and `FocusBorder`

  `SizingTest` checks this, along with the absence of raw `dp`.

## Scope: what of §6.3 is and isn't done
- **Overscan frame of 5% of the screen** (§6.3 item 6): screen margins use `FsSpacing.ScreenHorizontal`
  at 64 design px (48 dp on a standard 960×540 dp TV) and `FsSpacing.ScreenTop` /
  `FsSpacing.ScreenBottom` at 36 design px (27 dp on a standard TV), matching Google TV's 5%
  overscan safe-area guidelines.
- **Minimum instead of fixed sizes for boxes that hold text** (§6.3 item 5): all text-bearing
  containers (`TopBar`, `AppScreen` `Hero`, `HomeCategoryCard`, `SearchField`, and `EnterCode`
  keypad keys) use `.heightIn(min = ...)` instead of fixed vertical heights so they expand cleanly
  at 1.3× font scale, and `MainActivity` tracks the measured `TopBar` height for non-immersive
  content insets. Every `Text` call that sets `maxLines` also sets `TextOverflow.Ellipsis`.
  `SizingTest` enforces these rules statically.
- **Known, not fixed here:** at font size 1.3 the centered tab pill is wider than the space
  between the logo and the right-hand buttons, so "My apps" runs into "Settings". Main has the same
  problem; fixing it means changing the top bar's layout.

## How it was checked
- Screenshots on the `Television_1080p` emulator:
  - 960×540 dp (density 320): compared with the previous build
  - 1280×720 dp: `adb shell wm density 240`
  - font size 1.3: `adb shell settings put system font_scale 1.3`
- `SizingTest`.
- Still to check: a real 1280×720 dp device (plan §7 item 9).
