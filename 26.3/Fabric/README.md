# Snowy Weather 2

Snowy weather all over the world: in every biome of the Overworld (including biomes from other
mods) snow falls instead of rain and open water slowly freezes.

Everything is configurable — the thirteen settings live in `config/snowy_weather_2.json` and can
be changed from the mods list through [Mod Menu](https://modrinth.com/mod/modmenu) (optional):

- **Weather conditions** — snow layering amount, snow blocks, snow accumulation speed,
  temperature adjustment, thundersnow
- **Game mechanics** — snowy vegetation tint, snowy mob variants, snow slowdown,
  freezing of open water (on/off, speed, ice type)

Biome tags used by the mod:

- `snowy_weather_2:support_biome_in_snow` — biomes where the mod's rules are applied.
  Contains `#minecraft:is_overworld` by default; add modded biomes here if they are not part
  of that tag.
- `snowy_weather_2:exclude` — biomes where the mod does nothing at all.

## Development

Built for Minecraft 26.1.2 on Fabric (Loader 0.20.1, Java 25).

```sh
./gradlew build      # builds the jar into build/libs
./gradlew runClient  # starts a development client
```

## License

See the `LICENSE` file.
