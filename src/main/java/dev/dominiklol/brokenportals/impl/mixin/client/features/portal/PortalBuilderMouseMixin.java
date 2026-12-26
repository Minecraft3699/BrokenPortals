package dev.dominiklol.brokenportals.impl.mixin.client.features.portal;

import dev.dominiklol.brokenportals.impl.client.handling.PortalBuilderClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class PortalBuilderMouseMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void bp$scrollGrabbedPlane(long windowPointer, double xOffset, double yOffset, CallbackInfo ci) {
        if (windowPointer == Minecraft.getInstance().getWindow().getWindow()
            && PortalBuilderClient.scrollGrabbedPlane(yOffset)) {
            ci.cancel();
        }
    }
}
