package dev.dominiklol.brokenportals.api.dsl

import net.minecraft.world.entity.Entity
import net.minecraft.world.phys.AABB
import net.thebrokenscript.brokencore.impl.gravity.GravityCollision
import net.thebrokenscript.brokencore.impl.mixinterfaces.gravity_3d.EntityGravityExt
import org.joml.Quaterniondc
import kotlin.math.abs

internal val Entity.gravityFrame: Quaterniondc
    get() = (this as EntityGravityExt).`bc$getFrame`()

internal fun Entity.gravityBounds(box: AABB): AABB {
    val frame = gravityFrame
    if (abs(frame.x()) <= 1e-8 && abs(frame.z()) <= 1e-8) return box
    return GravityCollision.bodyFor(this, box, frame, 0.0).bounds
}
