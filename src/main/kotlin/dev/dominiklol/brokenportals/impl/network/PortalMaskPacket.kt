package dev.dominiklol.brokenportals.impl.network

import dev.dominiklol.brokenportals.impl.PortalsMod
import dev.dominiklol.brokenportals.impl.block.PortalMask
import dev.dominiklol.brokenportals.impl.editor.PortalEditorServer
import dev.dominiklol.brokenportals.impl.registry.BPItems
import io.wispforest.endec.Endec
import io.wispforest.endec.StructEndec
import io.wispforest.endec.impl.StructEndecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerPlayer
import net.thebrokenscript.brokencore.api.network.EndecPacket
import net.thebrokenscript.brokencore.api.network.PacketHandlerContext

data class PortalMaskEdit(val pos: Long, val dimension: String, val pixels: String) {
    companion object {
        val ENDEC: StructEndec<PortalMaskEdit> = StructEndecBuilder.of(
            Endec.LONG.fieldOf("pos", PortalMaskEdit::pos),
            Endec.STRING.fieldOf("dimension", PortalMaskEdit::dimension),
            Endec.STRING.fieldOf("pixels", PortalMaskEdit::pixels),
            ::PortalMaskEdit
        )
    }
}

class PortalMaskPacket : EndecPacket<PortalMaskPacket, PortalMaskEdit>(PortalMaskEdit.ENDEC) {
    override val id = PortalsMod.id("portal_mask")

    override fun handle(data: PortalMaskEdit, cx: PacketHandlerContext) {
        if (!cx.isServerbound) return
        cx.enqueueWork {
            val player = cx.player as? ServerPlayer ?: return@enqueueWork

            if (!player.mainHandItem.`is`(BPItems.MASK_TOOL)) return@enqueueWork

            if (player.level().dimension().location().toString() != data.dimension) return@enqueueWork

            val portal = PortalEditorServer.editable(player, BlockPos.of(data.pos)) ?: return@enqueueWork

            if (portal.isInfinite) return@enqueueWork

            portal.apertureMask = if (data.pixels == PortalMask.REMOVE) null
                else PortalMask.decode(data.pixels) ?: return@enqueueWork

            portal.markChanged()
        }
    }
}
