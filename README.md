# DelicaCraft

The Mitsubishi Delica of the 90s and early 2000s (modelled on the Space Gear 4WD), in Minecraft.

Minecraft **26.4** · Fabric Loader **0.20.1** · [Fabric API](https://modrinth.com/mod/fabric-api) · Java **25**

## Playing

There is no crafting recipe yet. Take the **Delica** from the creative inventory (Tools & Utilities),
or run `/give @s delicacraft:delica`, then use it on the ground.

| Action | Key |
| --- | --- |
| Get in | Right-click the vehicle |
| Accelerate / reverse | W / S |
| Turn | A / D |
| Sprint (20 m/s instead of 10 m/s) | Hold Ctrl |
| Get out | Shift |

* Six seats in three rows of two. The front right seat drives (right-hand drive).
* You get the free seat closest to where you stand when boarding, and keep it until you get out.
* Drive against a wall up to three blocks high and the Delica climbs it.
* The vehicle pitches up and down on climbs and drops, rolls with uneven ground, and its body
  leans in corners, squats, dives and bounces. This is visual: collision boxes stay level.
* Punch it until it breaks to get the item back.

## Building

```sh
./gradlew build      # jar in build/libs, also runs the in-game tests
./gradlew runClient  # start a development client
```

The model and its textures are generated: edit `tools/generate_model.py`, then run
`python tools/generate_model.py` (needs [Pillow](https://pypi.org/project/pillow/)).

## Disclaimer

A fan project, not affiliated with or endorsed by Mitsubishi Motors or Mojang.

## License

[AGPL-3.0](LICENSE)
