package dev.willow.multiversionlib.render.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** The plugin patches the actual world-to-hand boundary in historical renderers. */
@Pseudo
@Mixin(targets={"net.minecraft.class_524","net.minecraft.class_4218","net.minecraft.client.render.GameRenderer"},remap=false)
abstract class LegacyLightingMixin {}
