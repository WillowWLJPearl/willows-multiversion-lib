package dev.willow.multiversionlib.resourcepack.mixin;
import dev.willow.multiversionlib.resourcepack.PackClientSmoke116;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Minecraft.class)
public abstract class PackClientSmokeMixin {
    @Inject(method="tick",at=@At("TAIL"),require=0)
    private void wml$packSmoke(CallbackInfo ci){PackClientSmoke116.tick((Minecraft)(Object)this);}
}
