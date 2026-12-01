# Create Draft

**[English](README.md)** · **[Русский](README.ru.md)**

A **Minecraft 1.21.1** mod for **NeoForge**. A mob on an ordinary vanilla lead, tied to a fence on a physical [Sable](https://modrinth.com/mod/sable) contraption, pushes that contraption: a minecart or a Create Aeronautics airship, when those are assembled as a Sable sub-level.

The mod's own code is [MPL-2.0](LICENSE). Sable is not inside the jar.

## Why NeoForge only

Create 6 for Minecraft 1.21.1 has no Fabric build, and Create Aeronautics is built for NeoForge only. This mod calls Sable's physics, so it is NeoForge only too. That is a deliberate exception to the usual rule of shipping NeoForge and Fabric together.

You need:

- NeoForge **21.1.228** or newer. Sable 2.0.6 itself requires that range. The workshop catalog pin 21.1.209 is too old for this mod.
- Kotlin for Forge **5.8** or newer.
- Sable **2.0.6** up to but not including **3.0.0**. The build coordinate is `dev.ryanhcode.sable:sable-neoforge-1.21.1:2.0.6`.
- Create 6 and Create Aeronautics, for Create minecarts and airships. The mod itself does not require them: with no assembled Sable contraption there is nothing to push.

The GitHub release also carries the official jars, separate from this mod: Sable 2.0.6, Kotlin for Forge 5.8.0, Create 6.0.10, and Create Aeronautics 1.3.3. Aeronautics is the optional one. The same files are uploaded to the Nexus page.

## This is not a second rope

Create Aeronautics can already tie two contraptions together with Rope Connector blocks, a Rope Winch, and the Rope Coupling item. This mod does not repeat that rope and does not add a second way to tie two contraptions together.

How it differs from [Create: Towed](https://modrinth.com/mod/create-towed) 1.3.0:

| | Create: Towed | Create Draft |
| --- | --- | --- |
| What attaches the mob | The Rope Coupling item, to a Rope Connector or a Rope Winch | A vanilla lead, to a fence (`#minecraft:fences`) on the contraption |
| Where the force comes from | The mob's hitbox size | The server config: type, tag, potions, water, mob count |
| Fatigue | No | Yes: Slowness afterwards, and the force pauses |
| Cruise with no rider | No | Yes, for vanilla rideable mounts, as far as the server allows |
| Dependency | Sable, and its own rope | Sable. Towed is not required and is not placed in the jar |

Both mods can be installed together. Create Draft has no shared mixins in `Entity.move` or in the rider movement packet. If the same mob is on a Towed rope and on a vanilla lead, both mods can add force.

## How it is meant to work

1. The player ties a living creature to a fence that stands on a Sable contraption, using a vanilla lead. The lead knot rides with the contraption. While the mob simply stands there, it does not push the contraption: Sable pulls the mob toward the knot, and that pull has no reverse force by itself.
2. Once per server tick, on Sable's first physics substep, a pull is applied at the knot. The direction is the mob's movement relative to the contraption. A flying creature (`FlyingAnimal`, or elytra flight) also contributes vertical movement. The contraption gains a small speed from that step, scaled by the configured strength and by the contraption's mass. A standing mob adds nothing. A position jump adds nothing. A tick has several physics substeps, and the pull is not repeated on each of them.
3. Strength comes from the `strength` list (an exact type first, then the highest matching tag), otherwise `default_strength`. Then the potion multiplier and the water multiplier. Strength I at `potion_multiplier` 0.5 multiplies the pull by 1.5. Slowness I divides it by 1.5.
4. Only the first `max_mobs` mobs on one contraption, ordered by UUID, add force. The others keep the lead, but they do not push and they do not accumulate fatigue.
5. After `fatigue_interval_ticks` ticks of pulling, the mob receives Slowness I for `rest_duration_ticks` and adds no force during that time. If it is a tamed phantom from the `tamedphantoms` mod and the class has `setOrderedToSit`, it sits. The public `TamedPhantomsApi` has no sit method. If the mod or the method is missing, the server does not crash: the force is simply not added. `fatigue_interval_ticks = 0` turns fatigue off.
6. Cruise: the player dismounts a vanilla rideable mount (horse, donkey, mule, camel, skeleton horse, zombie horse, pig, strider) while it is tied to a fence on the contraption. The server sets a flag, and the mount keeps walking the way it was walking (if that movement was almost zero, the way it was looking) until the lead leaves the contraption or the player crouch-clicks it. A crouch-click clears cruise and does not break the lead.

Cruise is a fallback. While a player is riding, the rider's client owns the position, and the server does not see every step. The flag turns on after dismount, when the server owns the mount again. In practice a horse can walk unevenly: vanilla goals also want to wander, and a lead shorter than ten blocks still breaks under Minecraft's own rules.

## Turning a shaft or cog

A mob that can walk, on a vanilla lead tied to a Create shaft, cog, or large cog, walks in a circle and turns that block. The block does not need to be glued into a contraption: the mob is turning the kinetic block, not pulling a ship. Right-click the block to take the lead off. Right-click the mob with a Create wrench to reverse the circle and the rotation. Particles draw the path. Breaking the block drops the lead and clears the kinetic visual.

A lead on a fence that belongs to a Sable contraption pulls that contraption. A horse at strength 140 and a normal walk adds about a tenth of a block per tick. The pull is divided by the contraption's mass, so a light airship only creeps forward.

The strength numbers in the config are a playtest estimate, not a measurement in a world. A horse is 140, a cow 70, a wolf 25, the other listed types sit near that order, and everything else is 40.

## Config keys

World file: `config/createdraft-server.toml`, section `[draft]`.

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Master switch |
| `default_strength` | `40.0` | Pull scale when the type is not listed. 40 is a normal walk |
| `strength` | type list | `namespace:path=number` or `#namespace:tag=number` |
| `potion_multiplier` | `0.5` | Step for Strength and Slowness. `0` means potions do nothing |
| `water_multiplier` | `0.6` | Multiplier while the mob is in water |
| `max_mobs` | `4` | How many mobs on one contraption add force |
| `fatigue_interval_ticks` | `1200` | Ticks of pulling before a rest. `0` turns fatigue off |
| `rest_duration_ticks` | `200` | Ticks of rest and of Slowness I |

A line that cannot be parsed is skipped. A line with `//` is a comment.

## Build

The local `gradle build` was not run on the machine where this was written: decompiling Minecraft had already killed the process for lack of memory. GitHub Actions builds the jar on a push to `main` and puts it on the `minecraft-1.21.1-neoforge` release. The Nexus workflow then uploads those jars. This repository does not publish to Modrinth, CurseForge, or McnCDN.

## What has not been checked in game

1.0.1 was tested in a world by the owner. 1.0.2 changes the shaft circle, taking the lead off, the cog that stayed visible after the block broke, and the pull that threw an assembled contraption. This copy was not launched into a world. Fatigue, potions, water, the mob cap, making the phantom sit, cruise after dismount, and running alongside Create: Towed are still only covered by the formula tests in `src/test`.
