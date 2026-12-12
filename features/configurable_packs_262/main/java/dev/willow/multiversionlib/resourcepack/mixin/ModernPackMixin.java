package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.ModernPackHooks;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;

import java.util.stream.Stream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pack.class)
public abstract class ModernPackMixin{
    @Inject(method="open",at=@At("RETURN"),cancellable=true)
    private void wml$configurable(CallbackInfoReturnable<Object> callback){
        Object opened=callback.getReturnValue();
        if(opened instanceof PackResources resources) {
            callback.setReturnValue(ModernPackHooks.wrap(resources));
        } else if(opened instanceof Stream<?> stream) {
            callback.setReturnValue(stream.map(PackResources.class::cast).map(ModernPackHooks::wrap));
        }
    }
}
