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
2. Once per server tick, on Sable's first physics substep, a taut lead pulls the contraption toward the mob. The lead has to be tighter than three blocks, and the mob has to be ridden or in cruise. A flying mob (`FlyingMob` such as a phantom, a bee or parrot, or elytra flight) also pulls vertically. A phantom does not implement `FlyingAnimal`, so without that check the lead only pulled along the ground. When the lead pulls upward, the ship's weight is cancelled. The climb on top of that is the same added speed as the horizontal pull. `pull_multiplier` scales both the shove and the weight a flying lead can hold: 1 keeps the formula, 2 is twice as strong. A standing mob adds nothing. A tick has several physics substeps, and the pull is not repeated on each of them.
3. Strength comes from the `strength` list (an exact type first, then the highest matching tag), otherwise `default_strength`. Then the potion multiplier and the water multiplier. Strength I at `potion_multiplier` 0.5 multiplies the pull by 1.5. Slowness I divides it by 1.5.
4. Only the first `max_mobs` mobs on one contraption, ordered by UUID, add force. The others keep the lead, but they do not push and they do not accumulate fatigue.
5. After `fatigue_interval_ticks` ticks of pulling, the mob receives Slowness I for `rest_duration_ticks` and adds no force during that time. If it is a tamed phantom from the `tamedphantoms` mod and the class has `setOrderedToSit`, it sits. The public `TamedPhantomsApi` has no sit method. If the mod or the method is missing, the server does not crash: the force is simply not added. `fatigue_interval_ticks = 0` turns fatigue off.
6. Cruise: while riding a controllable vanilla mount (a tamed horse, donkey, mule, camel, skeleton horse, or zombie horse, and a pig or strider with their stick items), double-tap the forward key within a short window. An overlay says the mount walks on by itself, and it keeps walking the way you are looking without the key held. Another forward press after you release the key, or backward, strafe, jump, or sneak, stops it and says the mount listens again. A crouch-click on the mount also stops it and does not break the lead. An untamed horse never enters cruise. Getting off keeps cruise only while the mount is harnessed to a Sable contraption; otherwise cruise clears. A tied mount that is not ridden and not in cruise stands still, and it does not take fatigue until it is actually pulling.

## Turning a shaft or cog

A mob that can walk, on a vanilla lead tied to a Create shaft, cog, or large cog, walks to the next point on a circle of radius 3 and looks at that point. The lead does not reel the mob in toward the block. A mob that is catching up to another one on the same circle slows a little so they do not shove. A lead tied to an ordinary fence does not start that circle. The block does not need to be glued into a contraption: the mob is turning the kinetic block, not pulling a ship. Shaft speed is the sum of the angles the mobs actually moved in the tick, multiplied by `shaft_speed` (default 1). Two mobs on one block spin it faster than one, and each adds 16 SU per rpm. A jump larger than one step is ignored, the sum stays at or below 96 rpm, and a wobble of a couple of rpm does not rebuild the network. Reversing stops the block for one tick before the new direction is applied: Create breaks the block when the speed sign flips in place. The cog is a network source and it passes rotation to a neighbouring shaft. A Create wrench on the mob reverses the walk and the kinetic network. The lead knot sits at the centre of the block, at the same height as a vanilla fence knot, and the rope ends on the centre of that knot. If the mobs on one block are not all walking the same way, the block breaks, which is what Create does when two sources disagree. The path particles are smaller than before. Right-click the block with an empty hand to take the lead off. Breaking the block drops the lead. On the client, a Flywheel visual whose block is no longer there is removed, including shafts, cogs, and other Create mechanisms.

A lead tied to a fence is held by this mod's hitch, not by the vanilla fence knot. Sable moves the fence block into a ship and back out, and does not move the vanilla knot, which is why that knot used to drop the lead. The hitch remembers the fence block and stands at that block's current world position, so the lead length stays the real distance. If the fence vanishes for a moment during assembly, the hitch looks for that fence on the ship or back in the world, and it does not drop the lead while the block has been gone for less than about two seconds. While the lead is on a ship, vanilla does not yank the mob at six blocks or break the lead at ten: the ship is still getting up to speed, and the lead holds out to 32 blocks. While the mob is ridden or in cruise and the lead is taut, the pull is a mass-scaled impulse toward the mob. A horse at strength 140, with the lead out to about seven blocks, asks for about 0.4 blocks per tick, and that request is divided by the contraption's mass. A tied horse that is not being ridden and is not in cruise stands. A Create block that never held a lead is not touched when it breaks. A water wheel, large water wheel, or Aeronautics wheel mount on that moving contraption rolls with the ship's pose instead of staying frozen. The first time a lead spins a shaft or a cog, the player is given an advancement.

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
| `shaft_speed` | `1.0` | Multiplier on rpm from a mob's step. Several mobs on one block add together |
| `pull_multiplier` | `1.0` | Multiplier on the pull and on the weight a flying lead can hold. `0` stops the pull |

A line that cannot be parsed is skipped. A line with `//` is a comment.

## Build

The local `gradle build` was not run on the machine where this was written: decompiling Minecraft had already killed the process for lack of memory. GitHub Actions builds the jar on a push to `main` and puts it on the `minecraft-1.21.1-neoforge` release. The Nexus workflow then uploads those jars. This repository does not publish to Modrinth, CurseForge, or McnCDN.

## What has not been checked in game

1.0.9 was tested in a world by the owner: the knot was still offset, and mobs still could not pull an Aeronautics contraption upward. A phantom does not implement `FlyingAnimal`, so the lead ignored height. 1.0.10 puts the knot at the centre of the block and adds `pull_multiplier`. This copy was not launched into a world. Fatigue, potions, water, the mob cap, making the phantom sit, and running alongside Create: Towed are still only covered by the formula tests in `src/test`.
