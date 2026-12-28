package dev.dominiklol.brokenportals.impl.item

import dev.dominiklol.brokenportals.impl.block.PortalControllerBlockEntity
import dev.dominiklol.brokenportals.impl.client.gui.PortalMaskScreen
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState

class PortalMaskItem(properties: Properties) : Item(properties) {
    override fun useOn(context: UseOnContext): InteractionResult {
        val player = context.player ?: return InteractionResult.PASS

        if (!player.isCreative || context.hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS

        val portal = context.level.getBlockEntity(context.clickedPos) as? PortalControllerBlockEntity
            ?: return InteractionResult.PASS
        if (context.level.isClientSide) {
            if (portal.isInfinite) player.displayClientMessage(Component.literal("Masks require a finite portal"), true)
            else PortalMaskScreen.open(portal)
        }

        return InteractionResult.sidedSuccess(context.level.isClientSide)
    }

    override fun canAttackBlock(state: BlockState, level: Level, pos: BlockPos, player: Player) = false
}
