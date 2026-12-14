# Chunk Whitelist

> 📖 **Jump to:** [Features](#features) · [Requirements](#requirements) · [Install](#install) · [Quick start](#quick-start) · [Commands](#commands) · [Data](#data) · [Compatibility](#compatibility)

Chunk Whitelist is a server-side Fabric mod for [Better than Adventure](https://www.betterthanadventure.net/) 8.0.1. It limits chunk generation, loading, interaction and visibility to a per-dimension whitelist. To players, unwhitelisted chunks act like a border.

Spawn chunks always generate normally, so a new dimension cannot crash while its spawn is prepared. The spawn area and a 3×3 chunk area around each player stay real on the server, even when those chunks are unwhitelisted. The client still receives fake data for every unwhitelisted chunk, including chunks near players.

## Features

- **Per-dimension whitelists**: each dimension has its own enabled flag and chunk list.
- **Fake chunks**: unwhitelisted chunks are sent as filler chunks. Set a filler block and an optional filler biome.
- **Render distance**: set a separate chunk view distance for each dimension.
- **Safe spawn**: spawn chunks generate normally, so a new dimension cannot crash while its spawn is prepared.
- **Real player area**: the 3×3 chunks around each player stay real on the server. The client sees fake data when those chunks are unwhitelisted.
- **Interaction control**: block placing, breaking, item use, entity movement and projectiles are rejected in unwhitelisted chunks.
- **Creative and spectator movement**: players in these modes can move outside whitelisted chunks.
- **Realms! Core support**: works with realm dimensions and personal realms.
- **Defaults**: optional base and personal realm default whitelists.

## Requirements

- Better than Adventure **8.0.1** with the BTA Fabric loader
- [HalpLibe](https://github.com/Turnip-Labs/halplibe) 6.2.0 for BTA 8.0.1
- Java 17 or newer

## Install

Download `chunkwhitelist-<version>.jar` from the [Releases](https://github.com/foulscar/BTA_Chunk_Whitelist/releases) page. Put it in the server's `mods/` directory and start the server.

The mod is server-side. Clients do not need it. A dimension with no whitelist file starts with its whitelist disabled, so adding the mod to an existing world changes nothing until an operator enables a whitelist.

## Quick start

Run these commands in game as an operator:

```text
/chunk whitelist this enable
/chunk whitelist this add radius 3
/chunk whitelist this settings fillerBlock stone
/chunk whitelist this settings renderDistance 10
```

`/chunk whitelist this` uses your current dimension. `/chunk whitelist` shows command usage.

## Commands

Commands that change a whitelist, settings, defaults, or teleport need operator permission.

### Inspect

| Command | Description |
| --- | --- |
| `/chunk this` | Show your current chunk, dimension, whitelist state and fake chunk settings. |
| `/chunk whitelist <dimension> info` | Show the whitelist state and settings for a dimension. |
| `/chunk whitelist <dimension> list` | List the whitelisted chunks you are subscribed to. |
| `/chunk whitelist defaults` | Show the base and personal realm default files. |

### Edit chunks

| Command | Description |
| --- | --- |
| `/chunk whitelist <dimension> add single <x> <z>` | Add one chunk. |
| `/chunk whitelist <dimension> add rect <x1> <z1> <x2> <z2>` | Add an inclusive rectangle of chunks. |
| `/chunk whitelist <dimension> add radius <number>` | Add a circle around your current chunk. |
| `/chunk whitelist <dimension> add radius <x> <z> <number>` | Add a circle around a chunk. |
| `/chunk whitelist <dimension> remove single <x> <z>` | Remove one chunk. |
| `/chunk whitelist <dimension> remove rect <x1> <z1> <x2> <z2>` | Remove an inclusive rectangle of chunks. |
| `/chunk whitelist <dimension> remove radius <number>` | Remove a circle around your current chunk. |
| `/chunk whitelist <dimension> remove radius <x> <z> <number>` | Remove a circle around a chunk. |
| `/chunk whitelist <dimension> enable` | Enable the whitelist for the dimension. |
| `/chunk whitelist <dimension> disable` | Disable the whitelist for the dimension. |

`<dimension>` is a dimension ID, or a `realm:dimension` name when Realms! Core is installed. Use `this` in place of `<dimension>` for your current dimension.

### Settings

| Command | Description |
| --- | --- |
| `/chunk whitelist <dimension> settings` | Show the fake chunk settings. |
| `/chunk whitelist <dimension> settings fillerBlock <block>` | Fill fake chunks with a block. The default is air. |
| `/chunk whitelist <dimension> settings fillerBiome <biome>` | Set the fake chunk biome. |
| `/chunk whitelist <dimension> settings fillerBiome reset` | Use the default biome for fake chunks. |
| `/chunk whitelist <dimension> settings renderDistance <3-32>` | Set the chunk render distance. The default is 10. |

### Teleport

| Command | Description |
| --- | --- |
| `/chunk tp <chunkX> <chunkZ>` | Teleport to a chunk. The chunk does not need to be whitelisted. |

### Defaults

| Command | Description |
| --- | --- |
| `/chunk whitelist defaults base` | Show the base default file. |
| `/chunk whitelist defaults base save <dimension>` | Save a loaded dimension as the base default. |
| `/chunk whitelist defaults base clear` | Delete the base default file. |
| `/chunk whitelist defaults personal` | Show the personal realm default file. |
| `/chunk whitelist defaults personal save <dimension>` | Save a loaded dimension as the personal realm default. |
| `/chunk whitelist defaults personal clear` | Delete the personal realm default file. |

Chunk coordinates take a chunk number, or `~` for your current chunk. `~2` is two chunks east and `~-3` is three chunks west. The command suggestions show your current chunk coordinates. In `/chunk whitelist` edits, relative coordinates need you to be in the dimension you change.

The render distance includes real and fake chunks. When the whitelist is enabled, it replaces the server view distance for that dimension. The minimum is 3 chunks and the maximum is 32 chunks.

## How it works

- **Fake chunks**: unwhitelisted chunks are sent to the client as filler chunks. One shared template serves every fake chunk with the same filler block and biome, so a fake chunk holds almost no server chunk data.
- **Real chunks**: spawn chunks and the 3×3 chunks around each player stay real on the server. The client still receives fake data for them when they are unwhitelisted.
- **Interactions**: block placing and breaking are reverted. Items return to the inventory. Entities and projectiles bounce back. Mobs do not pathfind outside whitelisted chunks.
- **Lighting**: fake chunks use normal sky light and block light. They darken with the daylight cycle and stay dark in ceiling dimensions.
- **Movement**: players in creative and spectator mode can move outside whitelisted chunks. Other players are stopped at the border.

## Data

A whitelist file is created inside each dimension's folder when that dimension's whitelist is first changed. It is read again when the dimension loads. Each file holds the enabled flag, filler block, filler biome, render distance, and whitelisted chunks as a compressed bitmap of 32×32-chunk regions.

- Whitelists: `chunkwhitelist.dat` in each dimension's folder.
- Base default: `config/chunkwhitelist/default.dat`. It applies to a dimension that has no whitelist file yet.
- Personal realm default: `config/chunkwhitelist/personal.dat`. With Realms! Core, it applies to personal realm dimensions instead of the base default.
- Realm templates: a dimension created from a realm template starts from the template's `chunkwhitelist.dat` before the default.

Existing dimension whitelists are never changed by a default file. Worlds from earlier versions are migrated on first load from `data/chunkwhitelist/<dimensionId>.csv` and `data/chunkwhitelist/dimensions.dat`. The old files are left in place and are no longer read after migration.

## Compatibility

Chunk Whitelist works with Realms! Core. It uses realm dimension names in commands and can save a personal realm default. Realms! Core is optional; without it, use numeric dimension IDs.
