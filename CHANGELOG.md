Please clear changelog after each release.
Put the changelog BELOW the dashes. ANYTHING ABOVE IS IGNORED.
-----------------
- First release, split out of Glowtone's pack settings.
- Added `min_format` and `max_format` to the `subpacks` section, and `SubPacksApi.registerPackFormat` for mods' own pack formats.
- Conditions can test registry entries, feature flags, and test types other mods add.
- Added `config/subpacks.json`, which can hide each settings button and screen.
- Data packs can now declare settings and subpacks, stored per world in `<world>/subpacks/` and copied into the `subpacks:<id>` command storage.
- Added a Data Packs button to World Options, and pack settings to Create World's data pack screen.
- Added a `datapacks` folder in the game folder, whose packs are offered to every world.
- Mods can add data pack test types with `SubPacksApi.registerDataTestType` or a provider's `registerDataTestTypes`.
