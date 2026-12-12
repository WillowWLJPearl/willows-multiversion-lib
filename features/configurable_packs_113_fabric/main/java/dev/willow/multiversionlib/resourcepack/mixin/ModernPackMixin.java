package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.ModernPackHooks;
import net.minecraft.class_4454;
import net.minecraft.class_4465;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(class_4465.class)
public abstract class ModernPackMixin{
    @Inject(method="method_21364",at=@At("RETURN"),cancellable=true)
    private void wml$configurable(CallbackInfoReturnable<class_4454> callback){
        callback.setReturnValue(ModernPackHooks.wrap(((class_4465)(Object)this).method_21365(),callback.getReturnValue()));
    }
}
