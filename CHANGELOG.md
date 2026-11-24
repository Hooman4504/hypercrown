# Changelog

Hypercrown's versions, newest first. The version is set by `mod_version` in `gradle.properties` and ends up in
the jar's name (`build/libs/hypercrown-<version>.jar`) and in the game's mod list.

Numbering: `0.x` while the mod is still being built; `1.0.0` when it goes on the server for real. After that, the
middle number goes up for new features and the last one for fixes only.

## 0.9.0 (2026-11-24)

The first numbered version. Everything before it was built as `1.0-SNAPSHOT`.

- **Shadow Summon** (Shadow Amethyst, move 3): store one item, one creature and one build (up to 30 × 30 × 30)
  in the shadows and summon them back, last in, first out.
- **REAP** reworked: works on mobs (one chain); on players, legs then arms and head are chained, slack floats and
  is reeled in, and the chains always snap. Never kills.
- **Black Hole**: holding H no longer closes it (key repeat was read as new presses).
- Also since the last commit: Shadowstalk, the escape lock, Black Hole, the halo fix, bans and maker's marks.

## Before 0.9.0

Not tracked. Earlier builds all carried the version `1.0-SNAPSHOT`; see the git history for what changed when.
