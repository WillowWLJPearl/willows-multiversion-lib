#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
javac --release 8 -d "$work" \
  src/main/java/dev/willow/multiversionlib/render/VolumetricShaders.java \
  src/main/java/dev/willow/multiversionlib/render/BloomShaders.java \
  src/main/java/dev/willow/multiversionlib/render/FogShaders.java \
  tests/render/dev/willow/multiversionlib/render/DumpVolumetricShaders.java
java -cp "$work" dev.willow.multiversionlib.render.DumpVolumetricShaders "$work"
glslangValidator -l "$work/legacy.vert" "$work/legacy.frag"
glslangValidator -l "$work/modern.vert" "$work/modern.frag"
glslangValidator -l "$work/legacy.vert" "$work/legacy-surface.frag"
glslangValidator -l "$work/modern.vert" "$work/modern-surface.frag"
glslangValidator -l "$work/legacy.vert" "$work/legacy-bloom.frag"
glslangValidator -l "$work/modern.vert" "$work/modern-bloom.frag"
glslangValidator -l "$work/legacy.vert" "$work/legacy-fog.frag"
glslangValidator -l "$work/modern.vert" "$work/modern-fog.frag"
