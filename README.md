# DelicaCraft

The Mitsubishi Delica of the 90s and early 2000s (modelled on the Space Gear 4WD), in Minecraft.

Minecraft **26.4** · Fabric Loader **0.20.1** · [Fabric API](https://modrinth.com/mod/fabric-api) · Java **25**

## Playing

Craft the **Delica** (see below), take it from the creative inventory (Tools & Utilities) or run
`/give @s delicacraft:delica`, then use it on the ground. A new one has an empty tank.

| Action | Key |
| --- | --- |
| Get in | Right-click the vehicle |
| Accelerate / reverse | W / S |
| Steer | A / D (the Delica has to be rolling) |
| Handbrake, to drift | Space |
| Sprint (20 m/s instead of 10 m/s) | Hold Ctrl |
| Get out | Shift |
| Open the luggage (27 slots) and the NOS slot, only while aboard | E |
| Fire NOS (driver) | N |
| Headlights (driver) | H |

* Six seats in three rows of two. The front right seat drives (right-hand drive).
* You get the free seat closest to where you stand when boarding, and keep it until you get out.
* One block is only a bump. Two or three blocks are a slow, lurching crawl: keep holding the
  throttle or the Delica slides back.
* It drives like a car: it keeps its momentum, and only the tyres' grip makes it follow the
  steering. On ice that grip is small, and the handbrake takes most of it from the rear wheels.
* The wheels turn at ground speed and each has its own long-travel suspension.
* The vehicle pitches up and down on climbs and drops, rolls with uneven ground, and its body
  leans in corners, squats, dives and bounces. This is visual: collision boxes stay level.
* Punch it until it breaks to get the item back. The luggage, the NOS potion, the fuel and the
  distance driven on the current half tank stay inside it, ready for when you place it again.
  Fitted snow chains stay on too. Only the remaining NOS time is lost. Like shulker boxes, neither
  shulker boxes nor other Delicas can go in the luggage.

## Fuel

A newly placed Delica is empty. Use a fuel bucket on it to fill up; you get the empty bucket back.
The tank holds ten tanks (20 halves), shown where the hunger bar is while you are aboard, and half a
tank lasts 200 blocks. With an empty tank you can only roll to a halt. Creative drivers use none.

| Bucket | Tanks | How to make it |
| --- | --- | --- |
| Biofuel | 0.5 | Crafting table: 4 beetroots, 4 sugar canes, 1 bucket |
| Gasoline | 2 | Crafting table: 4 dried kelp blocks, 4 coal or charcoal, 1 bucket, giving **crude oil**; then refine that in a blast furnace (30 s) |

## Building a Delica

| Item | Recipe |
| --- | --- |
| Rubber | Smelt a slime ball in a furnace |
| Wheel | An iron ingot with 4 rubber around it in a plus |
| Axle | Iron ingot, copper ingot, iron ingot in a line (across or down) |
| Engine | A blast furnace with 4 iron ingots around it in a plus |
| Delica | As below |

|  |  |  |
| :---: | :---: | :---: |
| Wheel | Axle | Wheel |
| Iron ingot | Engine | Iron ingot |
| Wheel | Axle | Wheel |

One Delica takes 16 slime balls, 2 copper ingots and, counting the blast furnace, 19 iron ingots.

## Damage and repair

* Attacks on anyone aboard, whether blows, shots or blasts, hit the vehicle instead. Drowning, fire,
  starvation and the like still hurt.
* It has 100 hearts and each hit takes its full damage, as with a mob. Its condition is shown on
  its inventory screen and when you repair it.
* Repair it with iron ingots: each one gives back a fifth, so five take it from a wreck to new.
* Past 50% damage the exhaust smokes, and past 75% the bonnet does too.
* At 100% it is destroyed and drops the luggage, NOS potion and snow chains.
* Punching an empty Delica still picks it up, damage and all.

## NOS

Brew it in a brewing stand, put a potion in the NOS slot of the vehicle's inventory and press N while
driving. The empty bottle comes back to you.

| Potion | Brew | Boost |
| --- | --- | --- |
| NOS Potion | Water bottle + blaze powder | +100% speed for 15 s |
| NOS Potion II | NOS Potion + redstone dust | +200% speed for 15 s |
| NOS Potion + | NOS Potion + glowstone dust | +100% speed for 60 s |

Water bottle + blaze powder no longer makes a Mundane Potion. Drinking NOS does nothing.

## Snow

Without chains the Delica is slower and looser on snow (layers and blocks), and once it stops there
it cannot get going again: the wheels just spin. Chains on **all four** wheels give full traction.

* Craft a snow chain from 5 iron chains in an X shape. You need four.
* Away from snow and ice, any fitted chain halves your speed, so take them off again.
* Fit them by right-clicking each wheel with a chain.
* Take one off by right-clicking the chained wheel, with an empty hand or with chains.

## Paint

Right-click the Delica with any dye to paint its bodywork; each use takes one dye. The trim,
glass, lamps and interior keep their colours. Another dye paints over it, and white dye brings
back the original white. The colour stays when the vehicle is broken and placed again.

## Number plate

The plate on the back bumper is blank. Name a name tag in an anvil, then right-click the
Delica with it: the name is written on the plate, in capitals, up to ten characters. The tag is
used up, and another tag replaces the text. The plate stays when the vehicle is broken and
placed again.

## Headlights

The driver switches the headlights with **H**. The lamps and tail lights glow, and the road
ahead is lit, which matters at night. The game has no moving lights, so the Delica keeps a few
invisible light blocks in the empty air ahead of it (never in place of a real block, and short
of any wall). They move with the vehicle and are removed when the lights go out, the vehicle
breaks, or it is loaded again. They do not use fuel.

## Key bindings

The keys above can be changed. From the Delica's inventory (**E** while aboard) press
*Controls...*, or type `/delicacraft keys`: click a key, then press the new one (Escape
unbinds it). The same bindings are also in the game's Controls screen, under "DelicaCraft".

## Engine sound

The engine is a four-cylinder turbodiesel with a three-speed automatic. It idles as soon
as somebody is at the wheel and there is fuel. Without sprinting it stays in first gear;
sprinting takes it up through second and third, and it changes down again as you slow.
From outside it is loud and carries a few dozen blocks; from any seat inside it is quieter
and muffled. Its volume follows the game's "Friendly Creatures" slider.

## Building

```sh
./gradlew build      # jar in build/libs, also runs the in-game tests
./gradlew runClient  # start a development client
```

The model and its textures are generated: edit `tools/generate_model.py`, then run
`python tools/generate_model.py` (needs [Pillow](https://pypi.org/project/pillow/)).

The engine sounds are synthesized: edit `tools/generate_sounds.py`, then run
`python tools/generate_sounds.py` (needs [numpy](https://numpy.org/) and
[ffmpeg](https://ffmpeg.org/)).

## Disclaimer

A fan project, not affiliated with or endorsed by Mitsubishi Motors or Mojang.

## License

[AGPL-3.0](LICENSE)
