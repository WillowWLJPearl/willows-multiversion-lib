package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.ModernPackHooks;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourcePackContainer.class)
public abstract class ModernPackMixin{
    @Inject(method="createResourcePack",at=@At("RETURN"),cancellable=true)
    private void wml$configurable(CallbackInfoReturnable<ResourcePack> callback){
        callback.setReturnValue(ModernPackHooks.wrap(((ResourcePackContainer)(Object)this).getName(),callback.getReturnValue()));
    }
}
