# Erratum

Minecraft says `Not a number: "bad"`. Which file should you open? Erratum adds the source data pack, JSON file and field path to Minecraft Java Edition’s data pack errors when that information is available. It keeps the original Codec message in the log.

## Find the broken field

Search `logs/latest.log` for `[Erratum]` after a failed load or reload. For example, you might see this line:

```text
[Erratum] pack=file/demo.zip file=data/demo/rules/example.json | [Erratum] $.items[1].count expected integer, got "bad" | Not a number: "bad"
```

Open `data/demo/rules/example.json` in `demo.zip`. The path `$.items[1].count` points to `count` in the **second** item, because array indexes start at zero.

```json
{ "items": [{ "count": 1 }, { "count": "bad" }] }
```

If you meant two items, change `"count": "bad"` to `"count": 2` and reload the pack. Erratum leaves your files untouched.

`<missing>` means the field is absent. `null` means the field is present and explicitly set to null. If the exact field is unclear, the path may stop at a parent or at `$`, the root of the file.

## Installation

Put one Erratum JAR in the `mods` folder of the client or server where you want diagnostics. The same file works across all supported loaders.

- **Minecraft 1.20.1** — Fabric or Forge
- **Minecraft 1.21–1.21.11 and 26.1–26.4.1** — Fabric or NeoForge

**Fabric** requires Fabric Loader 0.20 or newer. **NeoForge** also requires [Preloading Tricks](https://modrinth.com/mod/preloading-tricks) 4.0.1 or newer in the same `mods` folder. Forge needs no extra dependency.
