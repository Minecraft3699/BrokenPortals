package dev.dominiklol.brokenportals.impl.client.renderer

import dev.dominiklol.brokenportals.impl.block.PortalMaskAxes
import dev.dominiklol.brokenportals.impl.block.PortalControllerBlockEntity
import dev.dominiklol.brokenportals.impl.block.PortalMask
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Vector4f

internal class PortalMaskProjection private constructor(val source: PortalMask, val inverse: FloatArray) {
    companion object {
        fun of(view: PortalRenderer.View, job: PortalRenderer.Job) =
            of(job.a, view.pos, view.view, view.projection)

        fun of(
            portal: PortalControllerBlockEntity?, eye: Vec3,
            view: Matrix4f, projection: Matrix4f
        ): PortalMaskProjection? {
            val mask = portal?.apertureMask ?: return null
            if (portal.isInfinite) return null

            val plane = portal.portalPlane
            val axes = PortalMaskAxes(portal, plane)
            val across = axes.across
            val down = axes.down
            val origin = plane.center.subtract(eye).subtract(across.add(down).scale(0.5))

            val pv = Matrix4f(projection).mul(view)

            fun clip(v: Vec3, w: Float) = pv.transform(Vector4f(v.x.toFloat(), v.y.toFloat(), v.z.toFloat(), w))

            val u = clip(across, 0f)
            val v = clip(down, 0f)
            val o = clip(origin, 1f)

            val matrix = Matrix3f(u.x, u.y, u.w, v.x, v.y, v.w, o.x, o.y, o.w)

            val inverse = FloatArray(9)

            if (matrix.determinant() != 0f) matrix.invert().get(inverse)

            return PortalMaskProjection(mask, inverse)
        }
    }
}
