package dev.dominiklol.brokenportals.api

import net.minecraft.core.Direction
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.abs


data class PortalPlane @JvmOverloads constructor(val box: AABB, val axis: Direction.Axis, val frame: PortalFrame? = null) {
    val oriented: Boolean get() = frame != null
    val center: Vec3 = box.center

    val normal: Vec3 = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE).let {
        Vec3(it.stepX.toDouble(), it.stepY.toDouble(), it.stepZ.toDouble()).let { v -> frame?.vector(v) ?: v }
    }

    fun signedDistance(p: Vec3): Double =
        if (frame == null) p.get(axis) - center.get(axis) else p.subtract(center).dot(normal)

    /** True only when the entire world-space box lies on the specified side of this plane. */
    internal fun entirelyOnSide(bounds: AABB, side: Double, tolerance: Double = 0.0): Boolean {
        if (side == 0.0) return false
        val distance = signedDistance(bounds.center) * if (side > 0.0) 1.0 else -1.0
        val radius = (abs(normal.x) * bounds.xsize + abs(normal.y) * bounds.ysize +
            abs(normal.z) * bounds.zsize) * 0.5
        return distance - radius > tolerance
    }

    fun toLocal(p: Vec3): Vec3 = frame?.inverse(p.subtract(center))?.add(center) ?: p
    fun toWorld(p: Vec3): Vec3 = frame?.vector(p.subtract(center))?.add(center) ?: p

    fun basis(a: Direction.Axis): Vec3 {
        val d = Direction.fromAxisAndDirection(a, Direction.AxisDirection.POSITIVE)
        val v = Vec3(d.stepX.toDouble(), d.stepY.toDouble(), d.stepZ.toDouble())
        return frame?.vector(v) ?: v
    }

    val worldBox: AABB by lazy {
        if (frame == null) box else transformedBounds(box)
    }

    internal fun transformedBounds(b: AABB): AABB {
        val points = ArrayList<Vec3>(8)
        for (x in listOf(b.minX, b.maxX)) for (y in listOf(b.minY, b.maxY)) for (z in listOf(b.minZ, b.maxZ))
            points += toWorld(Vec3(x, y, z))
        return AABB(points.minOf { it.x }, points.minOf { it.y }, points.minOf { it.z },
            points.maxOf { it.x }, points.maxOf { it.y }, points.maxOf { it.z })
    }

    val hasArea: Boolean = Direction.Axis.entries.all { it == axis || box.max(it) > box.min(it) }

    fun containsLaterally(p: Vec3, margin: Double = 0.0): Boolean {
        val local = toLocal(p)
        return hasArea && Direction.Axis.entries.all { a ->
            a == axis || (local.get(a) >= box.min(a) - margin && local.get(a) <= box.max(a) + margin)
        }
    }

    fun closestOnPlane(p: Vec3): Vec3 {
        val local = toLocal(p)
        fun coordinate(a: Direction.Axis) = if (a == axis) center.get(a) else local.get(a).coerceIn(box.min(a), box.max(a))
        return toWorld(Vec3(coordinate(Direction.Axis.X), coordinate(Direction.Axis.Y), coordinate(Direction.Axis.Z)))
    }

    fun crossingFraction(from: Vec3, to: Vec3): Double? {
        val da = signedDistance(from)
        val db = signedDistance(to)
        if ((da >= 0.0) == (db >= 0.0)) return null
        val fraction = da / (da - db)
        return fraction.takeIf { containsLaterally(from.lerp(to, it)) }
    }

    fun crosses(from: Vec3, to: Vec3): Boolean = crossingFraction(from, to) != null

    fun entryFace(after: Vec3): Direction =
        normal.scale(if (signedDistance(after) >= 0.0) -1.0 else 1.0).let {
            Direction.getNearest(it.x.toFloat(), it.y.toFloat(), it.z.toFloat())
        }

    val corners: List<Vec3> by lazy {
        val c = center.get(axis)
        fun point(u: Double, v: Double): Vec3 = when (axis) {
            Direction.Axis.X -> Vec3(c, u, v)
            Direction.Axis.Y -> Vec3(u, c, v)
            Direction.Axis.Z -> Vec3(u, v, c)
        }
        val [ua, va] = when (axis) {
            Direction.Axis.X -> Direction.Axis.Y to Direction.Axis.Z
            Direction.Axis.Y -> Direction.Axis.X to Direction.Axis.Z
            Direction.Axis.Z -> Direction.Axis.X to Direction.Axis.Y
        }
        listOf(
            point(box.min(ua), box.min(va)),
            point(box.max(ua), box.min(va)),
            point(box.max(ua), box.max(va)),
            point(box.min(ua), box.max(va))
        ).map(::toWorld)
    }

    val quadBox: AABB by lazy {
        val c = center.get(axis)
        val local = when (axis) {
            Direction.Axis.X -> AABB(c - 0.01, box.minY, box.minZ, c + 0.01, box.maxY, box.maxZ)
            Direction.Axis.Y -> AABB(box.minX, c - 0.01, box.minZ, box.maxX, c + 0.01, box.maxZ)
            Direction.Axis.Z -> AABB(box.minX, box.minY, c - 0.01, box.maxX, box.maxY, c + 0.01)
        }
        if (frame == null) local else transformedBounds(local)
    }
}
