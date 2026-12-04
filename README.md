# Chunk Whitelist

## Overview

Chunk Whitelist is a server-side BTA mod that restricts chunk generation, loading, interaction and visibility to a per-dimension whitelist. To players, unwhitelisted chunks appear to act as a border.

## Commands


| Command | Description |
| --- | --- |
| `/chunk whitelist` | Show command usage. |
| `/chunk whitelist <dimensionId>` | Report the whitelist setting for the specified dimension. |
| `/chunk whitelist <dimensionId> add single <x> <z>` | Add one chunk to the dimension whitelist. |
| `/chunk whitelist <dimensionId> add rect <x1> <z1> <x2> <z2>` | Add an inclusive rectangle of chunks. |
| `/chunk whitelist <dimensionId> add radius <number>` | Add a circular area centered on your current chunk. |
| `/chunk whitelist <dimensionId> remove single <x> <z>` | Remove one chunk from the dimension whitelist. |
| `/chunk whitelist <dimensionId> remove rect <x1> <z1> <x2> <z2>` | Remove an inclusive rectangle of chunks. |
| `/chunk whitelist <dimensionId> remove radius <number>` | Remove a circular area centered on your current chunk. |
| `/chunk whitelist <dimensionId> enable` | Enable the whitelist for the specified dimension. |
| `/chunk whitelist <dimensionId> disable` | Disable the whitelist for the specified dimension. |
| `/chunk whitelist <dimensionId> status` | Report the whitelist setting for the specified dimension. |
| `/chunk whitelist <dimensionId> list` | List subscribed whitelisted chunks in the specified dimension. |
| `/chunk whitelist default` | Show the default whitelist files and whether they are set. |
| `/chunk whitelist default save <dimensionId>` | Save the specified loaded dimension's whitelist as the default for its kind of dimension. Operator only. |
| `/chunk whitelist default clear <dimensionId>` | Delete the default whitelist file for the specified dimension's kind. Operator only. |
| `/chunk tp <chunkX> <chunkZ>` | Teleport to a chunk. |

## Data

At server startup, a whitelist file is created for every dimension inside the save folder. Each file holds that dimension's enabled flag and its whitelisted chunks as a compressed bitmap of 32×32-chunk regions.

- Whitelists: `chunkwhitelist.dat` in each dimension's folder.
- Default whitelists (optional): `config/chunkwhitelist/default.dat` applies to a dimension that has no whitelist file yet. With Realms! Core, `config/chunkwhitelist/personal.dat` applies instead to personal realm dimensions. A dimension created from a realm template starts from the template's `chunkwhitelist.dat` before the default. Existing dimension whitelists are never changed by a default file.

Worlds from earlier versions are migrated on first load from `data/chunkwhitelist/<dimensionId>.csv` and `data/chunkwhitelist/dimensions.dat`. The old files are left in place and are no longer read after migration.

## Features

- Non-whitelisted chunks are sent to the player as empty/fake chunks, and all interactions are rejected/intercepted.
  - Block placing/breaking gets reverted (items don't delete from inventory). Items teleport back. Entities and projectiles bounce back.  Mobs don't pathfind outside of whitelisted chunks.
- Players in creative and spectator mode can move outside of whitelisted chunks.
- You can enable/disable your current dimension's whitelist and the client will receive chunk updates
