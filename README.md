<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/title-dark.svg">
    <img src="docs/title-light.svg" width="500" alt="FolderTree">
  </picture>
</h1>

Maps a folder on your Android device and saves it as a log: every folder and file inside, as a tree, with name, size and date modified. Built for the AYN Thor and other handhelds as a helper for CoverRelay and other projects.

> [!WARNING]
> **FolderTree is still in alpha.** It works, but it's early and could have bugs. It only reads your folders and never changes them, apart from saving its own logs and any folder you make for them.

> [!NOTE]
> **Written with AI, but with love and lots of testing.** FolderTree's code is written with Claude, Anthropic's AI, and every feature is shaped and tried out by hand before it's released.

## What it does

- **Maps any folder**, including SD cards, and shows the tree with branch lines, sizes, dates and counts.
- **Lets you choose what to show:** folders and files or folders only, hidden items included or left out, how many levels deep, and sorting by name, size or date. Folder totals always count everything inside, even what isn't listed.
- **Saves the log as Text, CSV or JSON.** It asks where to save the first time, then remembers that folder. Change it any time under **Saves to**.
- **Fits the screen:** portrait, landscape (controls beside the tree) or two screens on a Thor (tree on one, controls on the other). Choose **One**, **Two** or **Swap** in Options.
- **Works with a gamepad or touch.** A selects, B goes back, Y saves, X swaps screens.
- **Keeps itself up to date.** New versions [install by themselves](#updates). That's the only thing it uses the internet for.

## Android/data and Android/obb

Android closes these folders to apps even with All files access. **Options › Android folders** opens Android's own folder picker to allow them. This works on Android 11 and 12. Android 13 and later may refuse the folder itself, or only allow single app folders inside it.

## Updates

When you open FolderTree, it checks GitHub for a new version, at most twice a day. It downloads the update, installs it when nothing else is going on, and opens again. Nothing about you or your files is sent.

- **The first time,** Android asks you to allow FolderTree to install apps, and to confirm the update. On Android 11 it asks you to confirm every time.
- **Google Play Protect** may stop and ask to scan a new version it hasn't seen yet. Choose **Scan app** or **Install without scanning** to carry on.
- **To open again by itself,** FolderTree needs **Display over other apps**. Choose **Allow restart** when it asks.
- **To stop automatic updates,** go to **Options**, then **Updates**, and choose **Off**. You can still check by hand there.

Only updates signed with the same key as your copy are installed.

## Text log example

```
FOLDERTREE LOG
Folder     ROMs
Path       /storage/emulated/0/ROMs
Mapped     2026-12-06 10:14:08
Contents   3 folders, 4 files, 13 B
Showing    Folders and files · hidden items left out · all levels · sorted by name

MODIFIED                   SIZE  NAME
2026-12-06 10:00:34        13 B  ROMs/   [3 folders, 4 files]
2026-12-06 10:00:34         5 B  ├── gba/   [1 folder, 2 files]
2026-12-06 10:00:34         2 B  │   ├── saves/   [0 folders, 1 file]
2026-12-06 10:00:34         2 B  │   │   └── a.sav
2026-12-06 10:00:34         3 B  │   └── Pokemon.gba
2026-12-06 10:00:34         6 B  ├── snes/   [0 folders, 1 file]
2026-12-06 10:00:34         6 B  │   └── Mario.sfc
2026-12-06 10:00:34         2 B  └── readme.txt
```

## Building

```bash
./gradlew assembleRelease
```

The APK is signed with the debug key. Re-sign it with your own key before sharing it.
