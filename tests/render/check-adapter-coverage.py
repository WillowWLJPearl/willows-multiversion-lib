"""Require exactly one world callback adapter for every published WML target."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TARGETS = json.loads((ROOT / "wml/targets.json").read_text())
LOADERS = ("forge", "fabric", "quilt", "neoforge")
ADAPTERS = [
    "world_lighting_legacy_forge",
    "world_lighting_legacy_fabric",
    "world_lighting_forge_113_114",
    "world_lighting_114_yarn",
    "world_lighting_114_mojang",
    "world_lighting_forge116",
    "world_lighting_116",
    "world_lighting_mojang",
    "world_lighting_joml_119",
    "world_lighting_joml_1205",
    "world_lighting_joml_121",
    "world_lighting_joml_1212",
    "world_lighting_joml_1214",
    "world_lighting_gpu_gl_1215",
    "world_lighting_gpu_gl_1216",
    "world_lighting_gpu_gl_1219",
    "world_lighting_gpu_gl_12111",
    "world_lighting_gpu_gl_261",
    "world_lighting_gpu_gl_262",
    "world_lighting_renderpearl"
]

def ver(s):
    v = tuple(map(int, s.split(".")))
    return (v + (0, 0, 0))[:3]

def includes(spec, mc, loader):
    return (not spec.get("min") or ver(mc) >= ver(spec["min"])) and (
        not spec.get("max") or ver(mc) <= ver(spec["max"])) and (
        not spec.get("loaders") or loader in spec["loaders"])

def main():
    adapters = {}
    for name in ADAPTERS:
        root = ROOT / "features" / name
        spec = json.loads((root / "feature.json").read_text())
        if not any(root.rglob("*LightingMixin.java")) and not any(root.rglob("WorldLightingHooks.java")):
            raise SystemExit(f"{name}: no world callback source")
        adapters[name] = spec
    errors, count = [], 0
    for mc, target in TARGETS.items():
        for loader in LOADERS:
            if loader not in target:
                continue
            count += 1
            matches = [name for name, spec in adapters.items() if includes(spec, mc, loader)]
            if len(matches) != 1:
                errors.append(f"{loader} {mc}: {matches}")
    if errors:
        raise SystemExit("World lighting adapter coverage errors:\n" + "\n".join(errors))
    print(f"World lighting adapter source coverage: {count} target combinations; one adapter each")

if __name__ == "__main__":
    main()
