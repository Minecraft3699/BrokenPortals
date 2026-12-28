package dev.dominiklol.brokenportals.impl.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import dev.dominiklol.brokenportals.impl.ClientMixin;
import dev.dominiklol.brokenportals.impl.client.compat.dh.DhPortalLods;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@ClientMixin
@Mixin(targets = {
    "com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram",
    "com.seibel.distanthorizons.common.render.openGl.terrain.GlDhTerrainShaderProgram_neoforge"
}, remap = false)
public abstract class DhTerrainJitterPortalMixin {
    @Shadow(remap = false) private int frameIndexMod8;

    @ModifyExpressionValue(
        method = "fillUniformData",
        slice = @Slice(from = @At(
            value = "FIELD",
            target = "Lcom/seibel/distanthorizons/core/config/Config$Client$Advanced$Graphics;enableAntiAliasing:Lcom/seibel/distanthorizons/core/config/types/ConfigEntry;",
            opcode = Opcodes.GETSTATIC)),
        at = @At(value = "INVOKE", target = "Ljava/lang/Boolean;booleanValue()Z", ordinal = 0)
    )
    private boolean bp$useMainJitter(boolean enabled) {
        return enabled && !DhPortalLods.isActive();
    }

    @WrapMethod(method = "fillUniformData")
    private void bp$preserveMainSequence(DhApiRenderParam renderParameters, Operation<Void> original) {
        if (!DhPortalLods.isActive()) {
            original.call(renderParameters);
            return;
        }

        int saved = frameIndexMod8;
        try {
            original.call(renderParameters);
        } finally {
            frameIndexMod8 = saved;
        }
    }
}
