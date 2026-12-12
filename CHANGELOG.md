# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.3.0] - 2026-12-12

### Added

- Minecraft 26.4 support, with the settings screen. The same file loads on later 26.4.x updates

### Fixed

- The game's own quiet step playing along on carpets and snow layers

## [1.2.1] - 2026-12-12

### Changed

- Polished tuff and tuff bricks sound like their own slabs and stairs instead of plain tuff

### Fixed

- Modded blocks with their own step sound, like Deeper and Darker's sculk stone, playing the sound of the vanilla block they were made from
- Modded slabs and stairs with their own step sound playing the block beneath them
- Walking along modded walls and fences with their own step sound being silent
- The F3 readout and block report treating every block as mapped, which left the report empty

## [1.2.0] - 2026-11-18

### Added

- An icon in the Mods list
- Footsteps on Create Aeronautics ships and anything else Sable moves, on 1.21.1

### Fixed

- Blocks no sound pack maps, like Vanilla Backport's sulfur or Deeper and Darker's sculk stone, playing far quieter than other footsteps
- Those same blocks sounding like the block beside them, mostly while sprinting
- Swimming along the water's surface being barely audible

## [1.1.1] - 2026-11-12

### Fixed

- Swimming along the water's surface making no sound
- Walking on water with mods that allow it making no sound, or splashing like swimming
- Blocks without a sound map entry, like sulfur, going silent near edges or sounding like the block beside them

## [1.1.0] - 2026-09-23

### Added

- Minecraft 1.21.11, 26.1, 26.2 and 26.3 support, with the 26.1 build also covering 26.1.1 and 26.1.2
- Iron and copper chains jingle underfoot and as you brush past them
- The F3 readout has its own entry in the debug options on 1.21.11 and later, `treadlightly:footsteps`, so it can be switched off
- Happy ghasts float silently like other ghasts instead of walking
- A sources jar beside each download

### Changed

- File names end with the loader, like `TreadLightly-1.1.0+26.3-neoforge.jar`
- No config screen on 26.3 until YetAnotherConfigLib has a build that loads there. The mod works without it

### Fixed

- Your own player climbing ladders silently

## [1.0.0] - 2026-09-05

First release.

[Unreleased]: https://github.com/aspctt/tread-lightly/compare/1.3.0...HEAD
[1.3.0]: https://github.com/aspctt/tread-lightly/compare/1.2.1...1.3.0
[1.2.1]: https://github.com/aspctt/tread-lightly/compare/1.2.0...1.2.1
[1.2.0]: https://github.com/aspctt/tread-lightly/compare/1.1.1...1.2.0
[1.1.1]: https://github.com/aspctt/tread-lightly/compare/1.1.0...1.1.1
[1.1.0]: https://github.com/aspctt/tread-lightly/compare/1.0.0...1.1.0
[1.0.0]: https://github.com/aspctt/tread-lightly/releases/tag/1.0.0
