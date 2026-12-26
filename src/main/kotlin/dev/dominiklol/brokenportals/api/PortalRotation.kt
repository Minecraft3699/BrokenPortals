package dev.dominiklol.brokenportals.api

import net.minecraft.world.phys.Vec3
import org.joml.Matrix3d
import org.joml.Vector3d

data class PortalRotation(val pitch: Float = 0f, val yaw: Float = 0f, val roll: Float = 0f) {
    internal fun matrix(orientation: PortalOrientation): Matrix3d {
        val right = orientation.right
        val top = orientation.top
        val front = orientation.front
        return Matrix3d().rotation(Math.toRadians(yaw.toDouble()),
            Vector3d(top.stepX.toDouble(), top.stepY.toDouble(), top.stepZ.toDouble()))
            .mul(Matrix3d().rotation(Math.toRadians(pitch.toDouble()),
                Vector3d(right.x.toDouble(), right.y.toDouble(), right.z.toDouble())))
            .mul(Matrix3d().rotation(Math.toRadians(roll.toDouble()),
                Vector3d(front.stepX.toDouble(), front.stepY.toDouble(), front.stepZ.toDouble())))
    }

    internal fun frame(orientation: PortalOrientation): PortalFrame {
        val m = matrix(orientation)
        fun axis(x: Double, y: Double, z: Double): Vec3 =
            m.transform(Vector3d(x, y, z)).let { Vec3(it.x, it.y, it.z) }
        return PortalFrame(axis(1.0, 0.0, 0.0), axis(0.0, 1.0, 0.0), axis(0.0, 0.0, 1.0))
    }
}

data class PortalFrame(val x: Vec3, val y: Vec3, val z: Vec3) {
    fun vector(v: Vec3): Vec3 = x.scale(v.x).add(y.scale(v.y)).add(z.scale(v.z))
    fun inverse(v: Vec3): Vec3 = Vec3(x.dot(v), y.dot(v), z.dot(v))
}
