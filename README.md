# Omalauncher+

**English** · [Русский](README.ru.md)

Omalauncher+ is an unofficial fork of [Omalauncher](https://github.com/SimonSchubert/omalauncher) by Simon Schubert.
**What the launcher itself is and how to use it is described in the
[original's README](https://github.com/SimonSchubert/omalauncher#readme).** This page lists only what is different here.
The fork is not made, reviewed or supported by the original author, and it is not the app on Google Play.

It installs next to the original as an app of its own (`dev.omalauncher.plus`).

## What this fork adds

### Looks

Settings › style starts with nine whole looks. A tap changes the shape, gaps, glass, icons, font and animations
together; the theme and the wallpaper stay yours, and every setting can still be changed on its own.

| Look | What it is |
|---|---|
| **Liquid Glass** | iOS: large round corners, glass that bends the wallpaper at its edge, icons without tiles |
| **Material Glass** | Material 3 and Liquid Glass in one, after [MaterialGlass](https://github.com/Rahkeen/MaterialGlass): beveled glass tinted with the phone's own color, light split at its edge |
| **Fold** | for squarish foldables such as the Galaxy Z Fold8: small corners close to the screen's own, narrow gaps, pages that curl |
| **Vision** | visionOS: very round, airy, light glass |
| **One UI** | Samsung: round frosted tiles |
| **Material** | Pixel: solid round tiles, round icons |
| **Nothing** | gray icons, pixel symbols, solid tiles |
| **Hyprland** | thin accent borders and frosted glass |
| **Omarchy** | the original square look |

- Liquid Glass for home's widgets, prompt bar and frosted parts, over animated wallpapers too. Text on glass is lighter,
  so it stays readable on a bright wallpaper.
- **Colors** can come from the theme, from the phone (Android's Material You palette, light or dark with it) or from a
  color of your own, picked by hue and saturation. Widgets, settings, animated wallpapers and the terminals follow.
- With round corners, switches, choices and buttons in settings are round too, and follow the finger.
- The phone's own font can be the launcher's (`sans`).

### Animations

- **Opening and closing apps** from and into the icon, in styles after iOS, ColorOS, Pixel and One UI, or fade, slide,
  the system's, or none. Speed, blur and corners can be set.
- **The back gesture follows the finger.** The app's window shrinks under it in every app. Inside the launcher, settings
  pages slide one to one with the finger, and the drawer and panels go down with it. Let go and they settle with the
  finger's speed; turn back and they return; catch them on the way.
- The drawer and the swipe-down panel move one to one with the finger.

### Terminal and coding agents

- **A message field** under the terminal, on by default for agents: write with the phone's usual keyboard, with its
  suggestions, correction and selection, then send it all at once.
- **A tap anywhere in an agent's window** opens the keyboard and writes straight into the agent, with the message field
  still there for a tap on it.
- **Double tap selects a word**, and dragging on extends it; a third tap takes the whole line. A double tap no longer
  zooms by accident. Pinching still does.
- **Buttons** for select all (just what you typed in the agent's prompt), text size, copy, paste, photo, Esc, arrows, Tab
  and Ctrl+C, all in sight in two rows, with nothing to scroll.
- The text size is remembered for each screen of a foldable.
- The terminal can be see-through, with the blurred wallpaper behind it.

### From OmaLauncher++

Merged from [OmaLauncher++](https://github.com/johannSo/omalauncher.pp) 2.9.1 by johannSo, where each is described in
detail:

- Android widgets on home, private space, drawer tabs by swipe, the letter rail
- icon packs, icon shapes and tints, hidden and renamed apps
- the bar searches everything: sums, units, settings, contacts, files, packages, the web
- more gestures, focus mode and app timers, quick settings tiles
- snapshots of Linux, SSH into Linux, Linux notifications
- coding agent status with Allow and Deny in the notification, scheduled agent jobs, an MCP server
- widgets that talk to other apps, location and steps for widgets

### Also here

- **One-tap move** of everything from Omalauncher: widgets, home, style, themes and the whole Linux (needs root).
- Android's wallpaper follows the launcher's, on both screens of a Samsung foldable.
- Your `.owl` widgets, live, in other launchers (needs the module).
- **The original is merged by itself.** Every night GitHub Actions merges the original's new changes, builds them and runs
  the tests. Only if all of that works does `main` move. If the same lines changed in both, `main` stays as it was and the
  run says which files to look at.

## Changes in 2.2.0.1

- Follows Omalauncher 2.2.0.
- New: everything above under *Looks*, *Terminal and coding agents* and *From OmaLauncher++*, the back gesture inside the
  launcher, and the nightly merge.
- Module 2.14: leaves the launcher's settings alone while they play their own back animation.

**What didn't come over or isn't whole**

- OmaLauncher++'s changes to Mali GPU drivers: the original's newer fix is used instead.
- OmaLauncher++'s own art, screenshots and helper scripts.
- Its texts aren't in Dutch and Romanian yet and show in English there.
- A background of its own for each home page isn't drawn while Liquid Glass is on.
- From [copongcopong's fork](https://github.com/copongcopong/omalauncher) only the see-through terminal was missing here:
  the original already has nearly all of its foldable support. Its extra rows of terminal keys weren't taken.

## What it needs

- An arm64 phone with Android 10 or newer; Liquid Glass needs Android 13.
- For the full window animations: **root** (KernelSU or Magisk) and **LSPosed or Vector** with the *Omalauncher+ system
  bridge* module from `vector-module/`, with *System Framework* and *System UI* in its scope. Nothing is mounted into
  `/system`. Without the module the launcher works, with Android's simple opening animation.

Made and tested on Samsung Galaxy Z Fold phones with One UI 9 / Android 17. The animations use Android's private window
APIs, so parts of them may do nothing on other phones.

<details>
<summary><b>The module on its own, with any launcher</b></summary>

The module gives every app a back gesture whose window follows the finger, with any home app. Its settings are in the app
*Omalauncher+ system bridge*, and changes apply at once.

- **Back preview**: on or off, look (card, slide, subtle, follow the finger), strength, corners, what shows behind the
  window, and apps to leave out.
- **Closing with other launchers**: iOS, Pixel / Nothing, OnePlus, simple or Android's own; where the window goes, and how
  fast.
- **Live widgets**: other launchers in the module's scope show your `.owl` widgets live.

</details>

## Getting it

There are no releases. GitHub Actions (`.github/workflows/plus.yml`) builds the APK on every push to `main` and keeps it as
the `omalauncher-plus-apk` artifact. It is signed with a throwaway key: sign it with a key of your own (`apksigner sign`)
and keep using that key, or Android won't install the next build over it. The module builds with `vector-module/build.sh`.

To switch from Omalauncher: install Omalauncher+, open it, tap **move everything from omalauncher**, allow root, and make
it the default home app. Omalauncher keeps its own copy until you remove it.

## Where the changes are

- `theme/Look.kt`, `ui/settings/LookPicker.kt`: the looks; `ui/LiquidGlass.kt`, `ui/MaterialGlass.kt`, `ui/GlassControls.kt`: the glass
- `theme/MaterialColors.kt`, `ui/settings/ColorSection.kt`: the phone's palette and one built from a color
- `anim/`: opening, closing and back to home; `ui/PageSlides.kt`, `ui/home/HomeBack.kt`: back inside the launcher
- `ui/terminal/MessageBar.kt`, `terminal/TypedText.kt`: the message field and finding what's typed
- `scripts/merge-upstream.py`, `.github/workflows/upstream.yml`: the nightly merge
- `vector-module/`: the LSPosed/Vector module

## License and credits

MIT, like Omalauncher: © 2026 Simon Schubert and contributors, see [LICENSE](LICENSE); parts by others are listed in
[THIRD_PARTY.md](THIRD_PARTY.md). The launcher itself is the work of
[Simon Schubert and the original's contributors](https://github.com/SimonSchubert/omalauncher). Thanks to
[johannSo](https://github.com/johannSo/omalauncher.pp) for OmaLauncher++,
[adrianratajczak](https://github.com/adrianratajczak/Omalauncher-Plus), whose ideas for icons and the letter rail came with
it, and [copongcopong](https://github.com/copongcopong/omalauncher) for the see-through terminal.
