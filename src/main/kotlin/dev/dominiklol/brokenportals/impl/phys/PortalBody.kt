package dev.dominiklol.brokenportals.impl.phys

import dev.dominiklol.brokenportals.api.dsl.gravityBounds
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.thebrokenscript.brokencore.api.dsl.toGravityWorld

internal object PortalBody {
    private val worldUp = Vec3(0.0, 1.0, 0.0)

    fun eyeOffset(entity: Entity): Vec3 = entity.eyePosition.subtract(entity.position())

    fun crossOffset(entity: Entity): Vec3 =
        if (entity is Projectile) Vec3.ZERO else eyeOffset(entity)

    fun up(entity: Entity): Vec3 = entity.toGravityWorld(worldUp)

    fun bounds(entity: Entity, anchor: Vec3): AABB =
        entity.gravityBounds(entity.getDimensions(entity.pose).makeBoundingBox(anchor))
}
