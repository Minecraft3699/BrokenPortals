package dev.dominiklol.brokenportals.impl.phys

import net.minecraft.core.Direction
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.thebrokenscript.brokencore.api.collision.OBB
import org.joml.Vector3d
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal class PortalOrientedCollision(obb: OBB, private val aperture: AABB) : PortalCollisionObstacle {
    private class Projection(val axis: Vec3, val min: Double, val max: Double)

    private val bounds = obb.enclosingAabb()
    private val projections: List<Projection>

    init {
        val worldAxes = arrayOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0))
        val axes = worldAxes.map {
            val p = obb.toWorldSpace(Vector3d(it.x, it.y, it.z))
            Vec3(p.x(), p.y(), p.z())
        }
        val center = obb.center.let { Vec3(it.x(), it.y(), it.z()) }
        val half = doubleArrayOf(
            (obb.maxX - obb.minX) * 0.5,
            (obb.maxY - obb.minY) * 0.5,
            (obb.maxZ - obb.minZ) * 0.5,
        )
        projections = buildList {

            val candidates = buildList buildList1@{
                addAll(worldAxes.toList())
                addAll(axes)
                worldAxes.flatMapTo(this) { a -> axes.map { b -> a.cross(b) } }
            }

            for (candidate in candidates) {
                val length = candidate.lengthSqr()
                if (length < 1e-16) continue
                val axis = candidate.scale(1.0 / sqrt(length))
                if (any { abs(it.axis.dot(axis)) > 1.0 - 1e-12 }) continue
                val radius = axes.indices.sumOf { half[it] * abs(axis.dot(axes[it])) }
                val middle = center.dot(axis)
                add(Projection(axis, middle - radius, middle + radius))
            }
        }
    }

    private fun clipped(box: AABB): AABB? {
        if (!box.intersects(aperture)) return null
        return box.intersect(aperture)
    }

    private fun minimum(box: AABB, axis: Vec3): Double =
        axis.x * (if (axis.x >= 0.0) box.minX else box.maxX) +
            axis.y * (if (axis.y >= 0.0) box.minY else box.maxY) +
            axis.z * (if (axis.z >= 0.0) box.minZ else box.maxZ)

    private fun maximum(box: AABB, axis: Vec3): Double = -minimum(box, axis.scale(-1.0))

    override fun intersects(box: AABB): Boolean {
        val part = clipped(box) ?: return false
        if (!part.intersects(bounds)) return false
        return projections.all {
            maximum(part, it.axis) > it.min + EPS && minimum(part, it.axis) < it.max - EPS
        }
    }

    override fun occupancy(box: AABB): AABB? =
        if (intersects(box)) bounds.intersect(aperture).intersect(box) else null

    override fun limit(box: AABB, axis: Direction.Axis, distance: Double): Double {
        if (distance == 0.0 || intersects(box)) return distance

        val motion = when (axis) {
            Direction.Axis.X -> Vec3(distance, 0.0, 0.0)
            Direction.Axis.Y -> Vec3(0.0, distance, 0.0)
            Direction.Axis.Z -> Vec3(0.0, 0.0, distance)
        }

        val swept = clipped(box.expandTowards(motion)) ?: return distance
        if (!swept.intersects(bounds)) return distance

        val cuts = mutableListOf(0.0, 1.0)

        for (edge in listOf(aperture.min(axis), aperture.max(axis))) {
            for (face in listOf(box.min(axis), box.max(axis))) {
                val t = (edge - face) / distance
                if (t > 0.0 && t < 1.0) cuts.add(t)
            }
        }

        cuts.sort()

        for (i in 0 until cuts.lastIndex) {
            val start = cuts[i]
            val end = cuts[i + 1]
            if (end <= start) continue
            if (clipped(box.move(motion.scale((start + end) * 0.5))) == null) continue

            val a = box.move(motion.scale(start)).intersect(aperture)
            val b = box.move(motion.scale(end)).intersect(aperture)
            var lo = 0.0
            var hi = 1.0

            fun overlap(first: Double, last: Double): Boolean {
                if (first <= 0.0 && last <= 0.0) return false
                if (first <= 0.0) lo = max(lo, -first / (last - first))
                if (last <= 0.0) hi = min(hi, first / (first - last))
                return lo < hi
            }

            var hit = true

            for (p in projections) {
                if (!overlap(maximum(a, p.axis) - p.min - EPS, maximum(b, p.axis) - p.min - EPS) ||
                    !overlap(p.max - minimum(a, p.axis) - EPS, p.max - minimum(b, p.axis) - EPS)) {
                    hit = false
                    break
                }
            }

            if (hit) {
                val fraction = start + (end - start) * lo
                return distance * max(0.0, fraction - 2.0 * EPS / abs(distance))
            }
        }

        return distance
    }

    companion object {
        private const val EPS = 1e-7
    }
}
