package dev.dominiklol.brokenportals.impl.mixin.compat.distanthorizons;

import dev.dominiklol.brokenportals.impl.ClientMixin;
import dev.dominiklol.brokenportals.impl.client.compat.dh.DhPortalLods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientMixin
@Mixin(targets = {
    "com.seibel.distanthorizons.common.render.openGl.postProcessing.antialiasing.GlDhTaaRenderer",
    "com.seibel.distanthorizons.common.render.openGl.postProcessing.antialiasing.GlDhTaaRenderer_neoforge"
}, remap = false)
public abstract class DhLodRendererPortalMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void bp$keepMainHistory(CallbackInfo ci) {
        if (DhPortalLods.isActive()) ci.cancel();
    }
}
