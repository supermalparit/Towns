# Towns
Repository for the [Towns game][]

This game was originally developed over a decade ago. For a while, it built a small but active community. Today, that community is much smaller, but the project still lives on in different ways.

Over the years, several people have reached out asking for access to the source code to understand how it works, modify it, or create their own versions. Until now, I had always chosen to keep it private.

I think it’s time to change that.

This repository is the result of that decision.


# Repository Contents

- Full source code of the game
- Basic game data (.ini files, .xml files)

# Development

This fork now includes a Gradle build scaffold for the legacy source layout.

- Build notes: [docs/development.md](./docs/development.md)
- Wrapper entrypoint: `./gradlew`
- Gradle `9.4.1` needs a Java `17+` launcher JVM, even though the game itself is currently built to run as Java `11` bytecode.
- This repository intentionally does not include the original `src/data/graphics/`, `src/data/fonts/`, or `src/data/audio/` assets.
- Audio playback is restored through a Java Sound/Vorbis compatibility layer, and `./gradlew verifyAudio` provides a quick playback check.
- Important caveat: code licensing is clear in this repo, but art/audio redistribution may be a separate question. Review that before publishing a playable fork.

# Code License

The source code is released under the [GNU GPL v3 license][LICENSE].

In simple terms:

- You can use, study, and modify the code
- You can redistribute it
- If you distribute a modified version, you must also release it under GPL and make the source code available

See the [LICENSE][] file for the full text.


# Contributions & Forks

You are welcome to fork the project, experiment, or create your own versions.

I don’t guarantee reviewing pull requests or maintaining the project, but I’d genuinely enjoy seeing what comes out of it.

If you build something interesting, feel free to share it :)


# Modern Port Notes

If you want to test the current port on your machine, this is the quickest path:

1. Install Java `17+`.
2. Clone the repository.
3. From the repo root, run:

```bash
./gradlew clean build
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

What these commands do:

- `./gradlew clean build` checks that the project compiles.
- `./gradlew verifyAudio` does a small music/FX playback test without opening the whole game.
- `./gradlew run` launches the game from the legacy `src/` runtime layout.

Current port expectations:

- Gradle `9.4.1` needs Java `17+` to launch.
- The game code itself is still compiled as Java `11` bytecode.
- Audio is restored through a Java Sound/Vorbis compatibility layer rather than the original legacy stack.
- The current branch was restored and tested on Apple Silicon macOS, but the Gradle setup is intended to be usable on other machines too.

Before `verifyAudio` or `run` can work, you need to restore these folders under `src/data/` from a local Towns install:

- `graphics/`
- `fonts/`
- `audio/`

Typical local install sources:

- macOS Steam: `~/Library/Application Support/Steam/steamapps/common/towns/data/`
- Other platforms: your local Steam `towns/data/` folder

After copying those folders into `src/data/`, rerun:

```bash
./gradlew verifyAudio
./gradlew run
```

For more implementation detail, limitations, and branch-specific notes, see [docs/development.md](./docs/development.md).


Thanks to everyone who has been part of this project.

[Towns game]: https://store.steampowered.com/app/221020/Towns/
[LICENSE]: ./LICENSE
