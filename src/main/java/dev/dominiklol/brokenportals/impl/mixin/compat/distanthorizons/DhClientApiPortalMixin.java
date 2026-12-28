package dev.dominiklol.brokenportals.impl.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.api.internal.rendering.DhRenderState;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import dev.dominiklol.brokenportals.api.client.surface.PortalClientApi;
import dev.dominiklol.brokenportals.impl.client.compat.dh.DhPortalCompat;
import dev.dominiklol.brokenportals.impl.client.compat.dh.DhPortalLods;
import dev.dominiklol.brokenportals.impl.client.compat.dh.IrisDh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientApi.class, remap = false)
public abstract class DhClientApiPortalMixin {

    @Inject(method = "renderLods", at = @At("HEAD"), cancellable = true)
    private void bp$lodsHead(CallbackInfo ci) {
        if (!PortalClientApi.isRenderingPortal()) {
            DhPortalLods.onMainLods();
            return;
        }
        if (IrisDh.inPortal()) {
            if (!IrisDh.allowed()) {
                IrisDh.clearDepth();
                ci.cancel();
            }
            return;
        }
        if (!DhPortalLods.beforePortalLods()) ci.cancel();
    }

    @Inject(method = "renderLods", at = @At("RETURN"))
    private void bp$lodsReturn(CallbackInfo ci) {
        if (PortalClientApi.isRenderingPortal()) DhPortalLods.afterPortalLods();
    }

    @Inject(method = "renderDeferredLodsForShaders", at = @At("HEAD"), cancellable = true)
    private void bp$deferredInPortals(CallbackInfo ci) {
        if (!PortalClientApi.isRenderingPortal()) return;
        if (IrisDh.inPortal() && IrisDh.allowed()) return;
        ci.cancel();
    }

    @Inject(method = "renderFadeOpaque", at = @At("HEAD"), cancellable = true)
    private void bp$skipInPortals(CallbackInfo ci) {
        if (PortalClientApi.isRenderingPortal()) ci.cancel();
    }

    @Inject(method = "renderFadeTransparent", at = @At("HEAD"), cancellable = true)
    private void bp$fadeTransparent(CallbackInfo ci) {
        if (PortalClientApi.isRenderingPortal() || DhPortalLods.skipMainFade()) ci.cancel();
    }

    @ModifyExpressionValue(
        method = "renderLodLayer",
        at = @At(value = "INVOKE", target = "Ljava/lang/System;currentTimeMillis()J")
    )
    private long bp$noSpeedSampleInPortals(long now) {
        return PortalClientApi.isRenderingPortal() ? Long.MIN_VALUE / 2 : now;
    }

    @WrapOperation(
        method = "renderLodLayer",
        at = @At(
            value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/RenderParam;update(Lcom/seibel/distanthorizons/api/enums/rendering/EDhApiRenderPass;Lcom/seibel/distanthorizons/core/api/internal/rendering/DhRenderState;)V"
        )
    )
    private void bp$plainLodProjection(RenderParam params, EDhApiRenderPass renderPass, DhRenderState renderState, Operation<Void> original) {
        if (!DhPortalLods.isActive()) {
            original.call(params, renderPass, renderState);
            if (!PortalClientApi.isRenderingPortal()) {
                DhPortalCompat.captureMain(params.dhProjectionMatrix, params.mcProjectionMatrix);
            }
            return;
        }
        DhMat4f oblique = renderState.mcProjectionMatrix;
        renderState.mcProjectionMatrix = DhPortalCompat.plainProjection();
        try {
            original.call(params, renderPass, renderState);
        } finally {
            renderState.mcProjectionMatrix = oblique;
        }
        params.mcProjectionMatrix.set(oblique);
        DhPortalCompat.capture(params.dhProjectionMatrix, oblique);
    }
}