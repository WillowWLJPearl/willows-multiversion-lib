package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.ModernPackHooks;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pack.class)
public abstract class ModernPackMixin{
    @Inject(method="open",at=@At("RETURN"),cancellable=true)
    private void wml$configurable(CallbackInfoReturnable<PackResources> callback){
        callback.setReturnValue(ModernPackHooks.wrap(((Pack)(Object)this).getId(),callback.getReturnValue()));
    }
}
