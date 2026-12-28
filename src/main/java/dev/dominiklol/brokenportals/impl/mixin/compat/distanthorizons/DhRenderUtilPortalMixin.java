package dev.dominiklol.brokenportals.impl.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.seibel.distanthorizons.core.util.RenderUtil;
import dev.dominiklol.brokenportals.impl.client.compat.dh.DhPortalLods;
import dev.dominiklol.brokenportals.impl.client.compat.dh.IrisDh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RenderUtil.class, remap = false)
public abstract class DhRenderUtilPortalMixin {

    @ModifyReturnValue(method = "getNearClipPlaneInBlocks", at = @At("RETURN"))
    private static float bp$portalClip(float blocks) {
        return DhPortalLods.isActive() || IrisDh.inPortal() ? blocks * DhPortalLods.clipScale : blocks;
    }
}
