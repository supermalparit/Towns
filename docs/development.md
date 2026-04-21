# Development Notes

This branch adds a Gradle build around the original source drop without changing the legacy runtime layout.

## What Changed

- Added a Gradle application build that treats `src/` as the Java source root.
- Wired the `run` task to launch from `src/`, because the game loads `towns.ini`, `graphics.ini`, `audio.ini`, and `data/` from the filesystem rather than the classpath.
- Added an `extractLwjglNatives` task so LWJGL 2 natives are unpacked automatically before `run`.
- Added a `verifyRuntimeLayout` task so missing runtime assets fail fast with a clear message.
- Added tiny compatibility shims for the legacy PNG decoder and Slick audio utility classes that are otherwise awkward to restore today.
- Generated the Gradle wrapper, so the project can now be driven with `./gradlew`.
- Updated the branch build target to Java 11 and set the compiler source encoding to `ISO-8859-1`, which matches the legacy source files much better than UTF-8.
- Added `tools/GeneratePlaceholderAssets.java` so a clean-room placeholder graphics/font pack can still be regenerated if needed.
- Verified the runtime against a local Steam install under `~/Library/Application Support/Steam/steamapps/common/towns/data/`, but those `graphics/`, `fonts/`, and `audio/` folders are intentionally not tracked in Git.
- Restored real OGG playback by replacing the temporary no-op Slick audio shim with a Java Sound backend and Vorbis SPI dependencies.
- Added a `verifyAudio` Gradle task and a small `tools.VerifyAudio` harness to confirm music/FX playback outside the full game.
- On Apple Silicon, the build now uses an arm64 LWJGL 2 natives artifact instead of the original x86-only macOS natives.

## Current Limits

- Audio now plays through Java Sound instead of the original Slick/OpenAL pipeline, so behavior may still differ slightly from the historical release.
- The repository does not ship the original runtime art/audio assets. Anyone testing the port needs to restore `src/data/graphics/`, `src/data/fonts/`, and `src/data/audio/` from their own local copy of the game.
- The branch now builds cleanly with Java 11, but the original game likely targeted Java 8-era tooling.
- Before publishing or redistributing this fork, double-check whether any non-code assets you add locally can legally be shared.

## Current Toolchain

- Current branch compile target: Java 11
- Current wrapper version: Gradle 9.4.1
- Gradle 9.4.1 needs a Java 17+ launcher JVM. On this machine, the wrapper was verified with Homebrew `openjdk@25`.
- Historical note: the original game almost certainly targeted an older Java 8-era stack, but Java 8 was not a practical toolchain to restore on this Apple Silicon machine.

If `java` is not already on your `PATH`, this Homebrew-based setup works for launching Gradle:

```bash
export PATH="/opt/homebrew/opt/openjdk@25/bin:$PATH"
export JAVA_HOME="/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home"
```

After that, normal usage is:

```bash
./gradlew build
./gradlew verifyAudio
./gradlew run
```

## Runtime Layout

The game expects to run with `src/` as the working directory. Important files and folders:

- `src/towns.ini`
- `src/graphics.ini`
- `src/audio.ini`
- `src/data/`
- `src/data/graphics/` required for boot, but not tracked in Git
- `src/data/fonts/` required for the bitmap font, but not tracked in Git
- `src/data/audio/` required for sound tests and in-game audio, but not tracked in Git
- `tools/GeneratePlaceholderAssets.java` remains available as a clean-room fallback for graphics/font experiments

## First Restore Goal

The shortest path to first boot is:

1. Ensure a Java 17+ runtime is on `PATH` for Gradle. This branch still compiles the game code to Java 11 bytecode.
2. Restore `graphics/`, `fonts/`, and `audio/` from a local Towns install into `src/data/`.
3. Run `./gradlew verifyAudio` if you want a quick decoder/playback check before opening the full game.
4. Run `./gradlew run`.

## Current Status

- `./gradlew clean build` succeeds.
- `./gradlew verifyAudio` succeeds and confirms music/FX start and stop through the restored backend.
- The branch works when `src/data/graphics/`, `src/data/fonts/`, and `src/data/audio/` are restored locally from an installed copy of Towns.
- The placeholder generator remains available as a fallback for clean-room testing or replacement art experiments.
- `./gradlew run` now stays up with a locally restored asset pack and audio enabled in `src/towns.ini`.
- The next milestone is deciding how to handle asset redistribution for the fork and whether to keep the Java Sound backend or continue restoring the original audio stack.
