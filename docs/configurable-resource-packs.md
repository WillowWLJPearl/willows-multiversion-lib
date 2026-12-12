# Configurable resource packs

Opt in by adding the following top-level section to a normal pack.mcmeta (retain the original pack section):

```json
{
  "pack": { "pack_format": 1, "description": "Example" },
  "wml_configurable": {
    "version": 1,
    "categories": [
      {
        "id": "items",
        "label": "Item textures",
        "resources": ["assets/minecraft/textures/items/*"],
        "children": [
          {
            "id": "eggs",
            "label": "Spawn eggs",
            "resources": ["assets/minecraft/textures/items/egg*"]
          }
        ]
      },
      {
        "id": "sounds",
        "label": "Sounds",
        "resources": ["assets/minecraft/sounds/*"],
        "json_entries": { "assets/minecraft/sounds.json": ["*"] },
        "children": [
          {
            "id": "baby_sounds",
            "label": "Baby sounds",
            "json_entries": { "assets/minecraft/sounds.json": ["wgo.entity.baby_*"] }
          }
        ]
      }
    ]
  }
}
```

Category IDs must be unique. Categories default to on unless `"default": false` is set. Resource patterns are matched against the complete pack-relative asset path; `*` matches zero or more characters (including slash), and `?` one character. Deeper matching categories take precedence; equal-depth conflicts use declaration order. JSON entry rules match top-level keys, allowing sound entries to be independently disabled even when they share one file. Unmatched resources and keys are preserved.

A parent has its own enabled state, separate from its children. Turning it off hides everything in that subtree; turning it on enables all descendants. A disabled child does not affect its siblings or the parent's remaining resources. Ordinary packs without the section behave normally.

The Forge 1.7.10 client adapter adds a gear to the upper-right of a configurable pack's icon on hover. Click to open its nested settings screen; Done saves locally and reloads a currently active pack, Cancel discards unsaved changes. Settings are stored per pack filename under `config/wml-resourcepacks/`; the original pack archive is not rewritten. Supports local folder and ZIP packs. Server-provided and native built-in packs are not currently hooked. Other Minecraft versions/loaders need their own adapter.

Run `./gradlew packConfigurationTest` for the loader-independent regression test. The GUI integration still needs game testing.
