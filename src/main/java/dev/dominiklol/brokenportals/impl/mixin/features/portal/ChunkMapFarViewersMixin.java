package dev.dominiklol.brokenportals.impl.mixin.features.portal;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dominiklol.brokenportals.impl.crossdim.SeamlessDimServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import dev.dominiklol.brokenportals.impl.far.FarChunkSender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(ChunkMap.class)
public abstract class ChunkMapFarViewersMixin {
    @Shadow @Final ServerLevel level;

    @WrapWithCondition(
        method = "markChunkPendingToSend(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/chunk/LevelChunk;)V",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/PlayerChunkSender;markChunkPendingToSend(Lnet/minecraft/world/level/chunk/LevelChunk;)V")
    )
    private static boolean bp$skipHeldChunk(PlayerChunkSender sender, LevelChunk chunk, @Local(argsOnly = true) ServerPlayer player) {
        return SeamlessDimServer.shouldSend(player, chunk.getPos());
    }

    @Inject(method = "getPlayers", at = @At("RETURN"), cancellable = true)
    private void bp$addFarViewers(ChunkPos pos, boolean boundaryOnly, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        if (boundaryOnly) return;
        List<ServerPlayer> extra = FarChunkSender.farViewers(this.level, pos);
        if (extra.isEmpty()) return;
        List<ServerPlayer> out = new ArrayList<>(cir.getReturnValue());
        for (ServerPlayer p : extra) if (!out.contains(p)) out.add(p);
        cir.setReturnValue(out);
    }
}
