<h1 align="center"><img src="docs/logo.svg" width="96" alt=""><br>FolderTree</h1>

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
- **Stays offline.** It has no internet permission.

## Android/data and Android/obb

Android closes these folders to apps even with All files access. **Options › Android folders** opens Android's own folder picker to allow them. This works on Android 11 and 12. Android 13 and later may refuse the folder itself, or only allow single app folders inside it.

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
