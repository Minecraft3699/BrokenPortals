package dev.dominiklol.brokenportals.impl.block

import dev.dominiklol.brokenportals.api.PortalPlane
import net.minecraft.core.Direction
import net.minecraft.world.phys.Vec3

internal class PortalMaskAxes(portal: PortalControllerBlockEntity, plane: PortalPlane) {
    val across: Vec3
    val down: Vec3

    init {
        (val top1 = top, val mirrored) = portal.orientation
        val top = top1.takeUnless { it.axis == plane.axis }
            ?: if (plane.axis == Direction.Axis.Y) Direction.NORTH else Direction.UP
        val right = top.normal.cross(portal.planeForward.normal)
        val uAxis = when {
            right.x != 0 -> Direction.Axis.X
            right.y != 0 -> Direction.Axis.Y
            else -> Direction.Axis.Z
        }

        fun span(axis: Direction.Axis) = plane.box.max(axis) - plane.box.min(axis)
        val sign = if (mirrored) -1.0 else 1.0
        across = plane.basis(uAxis).scale((right.x + right.y + right.z) * sign * span(uAxis))
        down = plane.basis(top.axis).scale(-top.axisDirection.step * span(top.axis))
    }
}

internal fun PortalControllerBlockEntity.maskOpenAt(point: Vec3, plane: PortalPlane = portalPlane): Boolean {
    val mask = apertureMask ?: return true
    if (isInfinite) return true
    if (!plane.hasArea) return false

    val axes = PortalMaskAxes(this, plane)
    val offset = point.subtract(plane.center)

    fun coordinate(axis: Vec3) = 0.5 + offset.dot(axis) / axis.lengthSqr()

    val u = coordinate(axes.across)
    val v = coordinate(axes.down)

    if (u !in 0.0..1.0 || v !in 0.0..1.0) return false

    return mask.openAt(u, v)
}

internal class EyeCrossing(val plane: PortalPlane, val point: Vec3, val travel: Vec3) {
    companion object {
        fun find(plane: PortalPlane, from: Vec3, to: Vec3): EyeCrossing? {
            val t = plane.crossingFraction(from, to) ?: return null
            return EyeCrossing(plane, from.lerp(to, t), to.subtract(from))
        }
    }
}
