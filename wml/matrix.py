"""List available targets or generate a validated GitHub Actions matrix."""
import argparse
import json
from pathlib import Path

TARGETS = json.loads(Path(__file__).with_name("targets.json").read_text())
LOADERS = ("fabric", "forge", "neoforge", "quilt")
CHECKS = {
    "fabric": ("1.7.10", "1.8.9", "1.12.2", "1.13.2", "1.14.3", "1.14.4", "1.15.2", "1.16.5",
               "1.19.3", "1.20.5", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.10", "1.21.11",
               "26.1.2", "26.2", "26.4"),
    "forge": ("1.7.10", "1.8.9", "1.12.2", "1.13.2", "1.14.3", "1.14.4", "1.15.2", "1.16.5", "26.4"),
    "neoforge": ("1.20.1", "1.20.4", "1.21.1", "1.21.2", "1.21.5", "26.4"),
    "quilt": ("1.19.2", "26.4"),
}


def metadata(loader, mc):
    if loader in ("fabric", "quilt"):
        return loader + ".mod.json"
    if loader == "forge":
        return "mcmod.info" if int(TARGETS[mc]["forge"].split(".")[0]) < 25 else "META-INF/mods.toml"
    if mc in ("1.20.1", "1.20.2", "1.20.3", "1.20.4"):
        return "META-INF/mods.toml"
    return "META-INF/neoforge.mods.toml"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mc", choices=TARGETS)
    parser.add_argument("--loader", choices=LOADERS)
    parser.add_argument("--ci", action="store_true")
    args = parser.parse_args()
    rows = []
    for mc, target in TARGETS.items():
        if args.mc and args.mc != mc:
            continue
        for loader in LOADERS:
            if loader not in target or args.loader and args.loader != loader:
                continue
            if args.ci and not args.mc and mc not in CHECKS[loader]:
                continue
            rows.append(dict(loader=loader, mc=mc, metadata=metadata(loader, mc)))
    if not rows:
        parser.error("No published target configured for that combination")
    if args.ci:
        print(json.dumps({"include": rows}, separators=(",", ":")))
    else:
        for row in rows:
            mc, loader = row["mc"], row["loader"]
            print(f"{mc:10} {loader:10} {TARGETS[mc][loader]:24} Java {TARGETS[mc]['java']}")


if __name__ == "__main__":
    main()
