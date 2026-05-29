# Towns – Build & Modernization Guide

This document covers the modernized build (Phase 1) and the planned
migration roadmap. The original game is from 2014; the source was released
under GPLv3 in 2025/2026 by the original author.

---

## 1. Required tools

| Tool  | Version            | Notes                                       |
|-------|--------------------|---------------------------------------------|
| JDK   | **21** (LTS)       | Temurin / Liberica / Zulu all work.         |
| Maven | **3.9+**           | The wrapper is not committed; use system Maven. |
| Git   | any                | Just to clone.                              |

Verify:
```powershell
java -version    # should print 21.x
mvn -v           # should report Java 21 in use
```

---

## 2. Game assets (NOT in this repo)

> **Important:** `README.md` already states this — the original
> graphics, audio, fonts and game-data XMLs are **proprietary** and are
> deliberately not redistributed. Without them the JAR builds, but the
> game window will fail at first asset access.

You need to place the following folders into `src/` (next to `towns.ini`):

```
src/
├── audio.ini
├── graphics.ini
├── towns.ini
└── data/
    ├── graphics/   ← from your Steam install
    ├── audio/      ← from your Steam install
    ├── languages/  ← already in this repo
    └── …xml files  ← already in this repo
```

### Where to get the assets

The original game (Steam App ID `221020`) was delisted from sale in 2017,
but **prior owners can still re-download it** from their Steam library:

1. Open Steam → *View* → *Hidden Games* (the title may be hidden).
2. Right-click *Towns* → *Install*.
3. After installation, copy the `data/graphics/` and `data/audio/` folders
   from the install directory (typically `…\steamapps\common\Towns\data\`)
   into `src/data/` of this repo.

If you do not own the game, the redistribution restriction means we cannot
provide the assets. The community Discord linked in the [README](README.md)
sometimes has pointers; please respect the original authors' rights.

---

## 3. Slick-Util JAR (one-time)

The original game uses `org.newdawn.slick.openal.*` for audio and
`org.newdawn.slick.opengl.*` helpers. Slick-Util was never published to
Maven Central, so we resolve it from a local `lib/` folder.

1. Create the folder:
   ```powershell
   New-Item -ItemType Directory -Path lib -Force | Out-Null
   ```
2. Download `slick-util.jar` (BSD-3-Clause, freely redistributable) from
   any of the historical mirrors, e.g.
   - `http://slick.ninjacave.com/slick-util.jar` (legacy upstream),
   - or any GitHub mirror of the Slick repository.
3. Place it as `lib/slick-util.jar` (exact filename matters; see `pom.xml`).

> If the JAR is missing, the Maven build fails fast with
> `Cannot find system-scoped dependency`. Audio is disabled by default in
> `towns.ini`, but the classes are still referenced at compile time.

## 4. Build

```powershell
mvn clean package
```

This produces:
- `target/towns-15.0.0-SNAPSHOT.jar` – the runnable fat-jar
- `target/natives/` – the LWJGL native libraries for your OS

---

## 5. Run

### The easy way (recommended)

```powershell
.\run.ps1            # Windows / PowerShell
```
```bash
./run.sh             # Linux / macOS
```

The launcher
- locates a JDK 21 (via `JAVA_HOME` or `PATH`),
- runs `mvn package -DskipTests` if the jar/natives are missing,
- warns when `src/data/graphics` or `src/data/audio` is missing,
- launches the jar with the correct `java.library.path`.

Useful flags:
- `.\run.ps1 -Source` — run via `mvn exec:java` instead of the packaged jar (faster iteration).
- `.\run.ps1 -Build`  — force a clean rebuild before launching.

### Manual launch

```powershell
cd src
java -Djava.library.path="..\target\natives" `
     -Dorg.lwjgl.librarypath="..\target\natives" `
     --enable-native-access=ALL-UNNAMED `
     -jar ..\target\towns-15.0.0-SNAPSHOT.jar
```

> The working directory **must** be `src/` (or wherever `towns.ini` lives).
> The game uses relative paths to its data folder.

---

## 6. Languages

Translation files live in `src/data/languages/messages_<lang>_<COUNTRY>.properties`.

| Locale  | File                          | Status                    |
|---------|-------------------------------|---------------------------|
| en      | `messages.properties`         | original, complete (740/740) |
| es_ES   | `messages_es_ES.properties`   | original, complete (739/740) |
| de_DE   | `messages_de_DE.properties`   | **complete (740/740)** — needs native review |
| fr_FR   | `messages_fr_FR.properties`   | **complete (740/740)** — needs native review |
| ru_RU   | `messages_ru_RU.properties`   | **complete (740/740)** — needs native review |

The in-game language picker (Main menu → Options) auto-discovers any
`messages_*.properties` and uses the `LANGUAGE_NAME=` value as the display
label.

### How the fallback works

Java's `ResourceBundle` automatically falls back to `messages.properties`
(English) for any key missing in the locale-specific file. So a partial
translation never breaks the game — untranslated strings just appear in
English.

### Cyrillic / Russian rendering

The original bitmap font (`cantarell_17.fnt` / `cantarell_17.png`) only
contains Latin-1 glyphs (IDs 32–255). Russian characters are in the
Cyrillic Unicode block (U+0401, U+0410–U+044F, U+0451) and would render
as nothing.

The repo includes a generator that produces an extended atlas
(`cantarell_17_full.png` / `.fnt`, 256×512) by appending Cyrillic glyphs
rendered from a Windows TTF (default: Arial) below the original Latin
atlas — the original glyphs are copied pixel-perfect, only the new ones
are freshly rasterized.

```powershell
.\tools\generate-cyrillic-font.ps1                       # Arial
.\tools\generate-cyrillic-font.ps1 -FontFamily 'Segoe UI'
```

The generator and the patched `UtilFont.parseCommon()` (which now reads
`scaleW` / `scaleH` from the .fnt header instead of hard-coding 256)
make this an opt-in upgrade: switch fonts in `src/graphics.ini`:

```ini
TILESET_FONT_FILE = cantarell_17_full.png
FONT_FILE = data/fonts/cantarell_17_full.fnt
```

Roll back by restoring the original two lines.

### Contributing translations

The DE/FR/RU files were drafted in one pass and are functionally complete
but have not been reviewed by native speakers. To improve a string:

1. Open the locale file (UTF-8).
2. Find the key (e.g. `Building.0=Gebäude im Bau`).
3. Edit the value. No `\uXXXX` escapes needed — Java 9+ reads
   `.properties` as UTF-8.
4. Preserve trailing-space markers `\u0020` and leading-space escapes `\ `
   exactly — the game concatenates these with names/numbers at runtime,
   so removing them breaks formatting.

---

## 7. Modernization roadmap

| Phase | Goal | Status |
|-------|------|--------|
| **1** | Maven build, Java 21, LWJGL 2.9.3, language scaffolding | **done** |
| **2** | Source encoding → UTF-8, deprecated APIs (`new Locale`, `new Integer`, `new URL`), launcher scripts, robust startup without assets | **done** |
| **3** | Port LWJGL 2 → LWJGL 3 / GLFW | **deferred** — see below |

### Why Phase 3 is currently deferred

The critical insight from Phase 2: **LWJGL 2.9.3 still works on Java 21**.
The display, OpenGL context, OpenAL, mouse and keyboard all initialize
correctly. Java 21 is an LTS release supported until 2031.

A full LWJGL 3 port would touch every piece of the rendering, input and
audio subsystems (`Display` → GLFW, `Mouse`/`Keyboard` → GLFW callbacks,
`Sys` removed, `org.lwjgl.openal.AL` rewritten, AWT integration removed,
font rendering helpers altered). This is several days of careful work and
is risky to validate without the original art assets to compare
visually.

Recommended trigger for Phase 3: when LWJGL 2.9.3 stops working on a
future JDK (likely Java 25 or later), or when someone wants Wayland /
Apple Silicon native support.

---

## 8. Known issues on Java 21 (with LWJGL 2.9.3)

The `run.ps1` / `run.sh` launchers already pass `--enable-native-access=ALL-UNNAMED`
to silence Java 24+ FFM warnings.

If you launch manually and see `InaccessibleObjectException`, also add:

```
--add-opens java.base/java.lang=ALL-UNNAMED
--add-opens java.base/java.nio=ALL-UNNAMED
```

LWJGL 2 internally uses the legacy `AccessController` API; on Java 21 this
produces a one-line deprecation notice on stderr but is harmless.

---

## 9. Project layout reminder

```
.
├── pom.xml              ← Maven build (this repo)
├── SETUP.md             ← you are here
├── README.md            ← original release notes from author
├── CHANGELOG.md         ← historical patch notes
├── LICENSE              ← GPLv3
└── src/
    ├── towns.ini        ← runtime config; working dir during launch
    ├── audio.ini
    ├── graphics.ini
    ├── data/            ← XML data + languages (graphics/audio NOT in repo)
    └── xaos/            ← Java sources (176 files)
```
