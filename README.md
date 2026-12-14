# Chunk Whitelist

## Overview

Chunk Whitelist is a server-side BTA mod that restricts chunk generation, loading, interaction and visibility to a per-dimension whitelist. To players, unwhitelisted chunks appear to act as a border.

Spawn chunks always generate normally, so a new dimension cannot crash while its spawn is prepared. The spawn area and a 3×3 chunk area around each player stay real on the server even when those chunks are unwhitelisted. The client still receives fake data for every unwhitelisted chunk, including chunks near players.

## Commands


| Command | Description |
| --- | --- |
| `/chunk tp <chunkX> <chunkZ>` | Teleport to a chunk. The chunk does not need to be whitelisted. |
| `/chunk this` | Same as `/chunk this info`. |
| `/chunk this info` | Show your current chunk, dimension, whitelist state and fake chunk settings. |
| `/chunk this whitelist` | Report the whitelist setting for your current dimension. |
| `/chunk this whitelist add` | Add your current chunk to the whitelist of your current dimension. Operator only. |
| `/chunk this whitelist remove` | Remove your current chunk from the whitelist of your current dimension. Operator only. |
| `/chunk this whitelist info` | Report the whitelist setting for your current dimension. |
| `/chunk this whitelist enable` | Enable the whitelist for your current dimension. Operator only. |
| `/chunk this whitelist disable` | Disable the whitelist for your current dimension. Operator only. |
| `/chunk this whitelist settings` | List the fake chunk settings for your current dimension. |
| `/chunk this whitelist settings fillerBlock <block>` | Fill fake chunks with a block in your current dimension. Operator only. |
| `/chunk this whitelist settings fillerBiome <biome>` | Set the fake chunk biome for your current dimension. Operator only. |
| `/chunk this whitelist settings fillerBiome reset` | Use the default biome for fake chunks in your current dimension. Operator only. |
| `/chunk this whitelist settings renderDistance <3-32>` | Set the chunk render distance for your current dimension. Operator only. |
| `/chunk whitelist` | Show command usage. |
| `/chunk whitelist this` | Report the whitelist setting for your current dimension. It accepts the same subcommands as a dimension. |
| `/chunk whitelist this info` | Report the whitelist setting for your current dimension. |
| `/chunk whitelist this settings` | List the fake chunk settings for your current dimension. |
| `/chunk whitelist <dimensionId>` | Report the whitelist setting for the specified dimension. |
| `/chunk whitelist <dimensionId> add single <x> <z>` | Add one chunk to the dimension whitelist. |
| `/chunk whitelist <dimensionId> add rect <x1> <z1> <x2> <z2>` | Add an inclusive rectangle of chunks. |
| `/chunk whitelist <dimensionId> add radius <number>` | Add a circular area centered on your current chunk. |
| `/chunk whitelist <dimensionId> add radius <x> <z> <number>` | Add a circular area centered on chunk `<x> <z>`. |
| `/chunk whitelist <dimensionId> remove single <x> <z>` | Remove one chunk from the dimension whitelist. |
| `/chunk whitelist <dimensionId> remove rect <x1> <z1> <x2> <z2>` | Remove an inclusive rectangle of chunks. |
| `/chunk whitelist <dimensionId> remove radius <number>` | Remove a circular area centered on your current chunk. |
| `/chunk whitelist <dimensionId> remove radius <x> <z> <number>` | Remove a circular area centered on chunk `<x> <z>`. |
| `/chunk whitelist <dimensionId> enable` | Enable the whitelist for the specified dimension. |
| `/chunk whitelist <dimensionId> disable` | Disable the whitelist for the specified dimension. |
| `/chunk whitelist <dimensionId> settings` | List the fake chunk settings for the dimension. |
| `/chunk whitelist <dimensionId> settings fillerBlock <block>` | Fill fake chunks with a block in the dimension. |
| `/chunk whitelist <dimensionId> settings fillerBiome <biome>` | Set the fake chunk biome for the dimension. |
| `/chunk whitelist <dimensionId> settings fillerBiome reset` | Use the default biome for fake chunks in the dimension. |
| `/chunk whitelist <dimensionId> settings renderDistance <3-32>` | Set the chunk render distance for the dimension. |
| `/chunk whitelist <dimensionId> info` | Report the whitelist setting for the specified dimension. |
| `/chunk whitelist <dimensionId> list` | List subscribed whitelisted chunks in the specified dimension. |
| `/chunk whitelist defaults` | Show both default whitelist files. |
| `/chunk whitelist defaults base` | Show the base default file, its chunks, fillerBlock, fillerBiome, renderDistance, and what it applies to. |
| `/chunk whitelist defaults base info` | Same as `/chunk whitelist defaults base`. |
| `/chunk whitelist defaults base save <dimensionId>` | Save the loaded dimension's whitelist as the base default. Operator only. |
| `/chunk whitelist defaults base clear` | Delete the base default whitelist file. Operator only. |
| `/chunk whitelist defaults personal` | Show the personal realm default file, its chunks, fillerBlock, fillerBiome, renderDistance, and what it applies to. |
| `/chunk whitelist defaults personal info` | Same as `/chunk whitelist defaults personal`. |
| `/chunk whitelist defaults personal save <dimensionId>` | Save the loaded dimension's whitelist as the personal realm default. Operator only. |
| `/chunk whitelist defaults personal clear` | Delete the personal realm default whitelist file. Operator only. |

`/chunk whitelist this` uses your current dimension. Every subcommand after a dimension works after `this` too, for example `/chunk whitelist this add single 0 0`.
`/chunk whitelist this settings` accepts `fillerBlock <block>`, `fillerBiome <biome>`, `fillerBiome reset` and `renderDistance <3-32>`.
The render distance includes real and fake chunks. When the whitelist is enabled, it replaces the server view distance for that dimension. The default is 10 chunks. The minimum is 3 and the maximum is 32.

Chunk coordinates take a chunk number, or `~` for your current chunk. The number after `~` is a chunk offset: `~2` is two chunks east and `~-3` is three chunks west. The command suggestions show your current chunk coordinates. In the `/chunk whitelist` edits, relative coordinates need you to be in the dimension you change.

## Data

A whitelist file is created inside each dimension's folder when that dimension's whitelist is first changed, and is read again when the dimension loads. Each file holds that dimension's enabled flag, its `fillerBlock`, `fillerBiome` and `renderDistance`, and its whitelisted chunks as a compressed bitmap of 32×32-chunk regions. A dimension with no whitelist file starts with the whitelist disabled, so adding the mod to an existing world changes nothing until an operator turns a whitelist on.

- Whitelists: `chunkwhitelist.dat` in each dimension's folder.
- Default whitelists (optional): the base default `config/chunkwhitelist/default.dat` applies to a dimension that has no whitelist file yet. With Realms! Core, the personal default `config/chunkwhitelist/personal.dat` applies instead to personal realm dimensions. A dimension created from a realm template starts from the template's `chunkwhitelist.dat` before the default. Existing dimension whitelists are never changed by a default file.

`fillerBlock` defaults to air. Air makes fake chunks empty. A block fills every fake chunk with that block. Block names are the same names that `/setblock` accepts, such as `stone`. `fillerBiome` is optional; when it is not set, fake chunks keep the default biome. Biome names are the same names that `/biome set` accepts, such as `overworld.plains`. `renderDistance` limits how many chunks the dimension sends, including fake chunks. These settings apply to the whole whitelist, not to one chunk. They are copied with the whitelist when it is saved as a default or used as a template.

Worlds from earlier versions are migrated on first load from `data/chunkwhitelist/<dimensionId>.csv` and `data/chunkwhitelist/dimensions.dat`. The old files are left in place and are no longer read after migration.

## Features

- Non-whitelisted chunks are sent to the player as filler/fake chunks, and all interactions are rejected/intercepted.
  - Block placing/breaking gets reverted (items don't delete from inventory). Items teleport back. Entities and projectiles bounce back.  Mobs don't pathfind outside of whitelisted chunks.
- Fake chunks use normal sky light and block light, so they darken with the daylight cycle and stay dark in ceiling dimensions.
- One shared fake-chunk template serves every fake chunk with the same filler block and biome, so a fake chunk holds almost no server chunk data.
- Spawn chunks and the 3×3 chunks around each player have real server chunks even when unwhitelisted. The client still receives fake data for those chunks when they are unwhitelisted.
- Each dimension's whitelist gives its fake chunks a filler block and optional filler biome.
- Players cannot see entities in unwhitelisted chunks.
- Players in creative and spectator mode can move outside of whitelisted chunks.
- You can enable/disable your current dimension's whitelist and the client will receive chunk updates.
