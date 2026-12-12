package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.ModernPackHooks;
import net.minecraft.server.packs.Pack;
import net.minecraft.server.packs.repository.UnopenedPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(UnopenedPack.class)
public abstract class ModernPackMixin{
    @Inject(method="open",at=@At("RETURN"),cancellable=true)
    private void wml$configurable(CallbackInfoReturnable<Pack> callback){
        callback.setReturnValue(ModernPackHooks.wrap(((UnopenedPack)(Object)this).getId(),callback.getReturnValue()));
    }
}
