# Deadwake: notes for working on this repository

## Versions and releases
- Version numbers go **X.1, X.2 … X.10, then (X+1).0**: 3.1, 3.2 … 3.10, 4.0, 4.1 … 4.10, 5.0. Never 3.11, never three parts.
- 3.1 was the first release with this numbering (0.3.0 was never published); the next new version is **3.2**.
- A new version means: raise `version` in `gradle.properties` and add a `## <version>` section at the top of `CHANGELOG.md`. Pushing to `main` then creates the release; pushing again without a version change replaces the current release's jar.
- The release job in `.github/workflows/build.yml` rejects versions that don't follow this numbering.
- `release_stage` in `gradle.properties`: empty for a full release; `alpha` or `beta` publishes a pre-release titled e.g. "Deadwake 4.0 (alpha)", and the last full release stays the latest.

## Before pushing to main
- `./gradlew build` and `./gradlew runClientGameTest` (headless: Xvfb with `DEADWAKE_HEADLESS_TEST=1` and `LIBGL_ALWAYS_SOFTWARE=1`) must pass.
- Update `README.md`, `DESIGN.md` and `CHANGELOG.md` for anything players will notice, with screenshots in `docs/screenshots/` when it's visual.

## Credits
- The mod is made with Claude and tested by TrapNouz; keep that credit in the README and `fabric.mod.json`.
