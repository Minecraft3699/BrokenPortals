package dev.dominiklol.brokenportals.impl.phys

import dev.dominiklol.brokenportals.api.PortalPlane
import net.minecraft.core.Direction
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

internal interface PortalCollisionObstacle {
    fun intersects(box: AABB): Boolean
    fun occupancy(box: AABB): AABB?
    fun limit(box: AABB, axis: Direction.Axis, distance: Double): Double
}

internal data class PortalHalfSpace(val normal: Vec3, val point: Vec3) {
    fun distance(p: Vec3) = normal.dot(p.subtract(point))
    fun reverse() = PortalHalfSpace(normal.scale(-1.0), point)
}

internal class PortalConvexCollision private constructor(private val faces: List<List<Vec3>>) : PortalCollisionObstacle {
    private val vertices = faces.flatten()
    private val bounds = AABB(vertices.minOf { it.x }, vertices.minOf { it.y }, vertices.minOf { it.z },
        vertices.maxOf { it.x }, vertices.maxOf { it.y }, vertices.maxOf { it.z })

    private data class Projection(val axis: Vec3, val min: Double, val max: Double)

    private val projections = buildList<Projection> {
        fun addAxis(raw: Vec3) {
            if (raw.lengthSqr() < 1e-16) return
            val axis = raw.normalize()
            if (any { abs(it.axis.dot(axis)) > 1.0 - 1e-12 }) return
            add(Projection(axis, vertices.minOf { it.dot(axis) }, vertices.maxOf { it.dot(axis) }))
        }

        for (axis in AXES) addAxis(axis)

        for (face in faces) {

            for (i in face.indices) {
                val edge = face[(i + 1) % face.size].subtract(face[i])
                val next = face[(i + 2) % face.size].subtract(face[(i + 1) % face.size])

                addAxis(edge.cross(next))

                for (axis in AXES) addAxis(edge.cross(axis))
            }
        }
    }

    private fun radius(box: AABB, axis: Vec3) =
        (abs(axis.x) * box.xsize + abs(axis.y) * box.ysize + abs(axis.z) * box.zsize) * 0.5

    override fun intersects(box: AABB): Boolean {
        if (!bounds.intersects(box)) return false
        val center = box.center
        return projections.all {
            val r = radius(box, it.axis)
            val d = center.dot(it.axis)
            d + r > it.min + EPS && d - r < it.max - EPS
        }
    }

    override fun occupancy(box: AABB): AABB? = if (intersects(box)) bounds.intersect(box) else null

    override fun limit(box: AABB, axis: Direction.Axis, distance: Double): Double {
        if (distance == 0.0 || intersects(box)) return distance
        val travel = AXES[axis.ordinal].scale(distance)
        if (!bounds.intersects(box.expandTowards(travel))) return distance
        val center = box.center
        var enter = 0.0
        var leave = 1.0

        for ((val axis1 = axis, val min, val max) in projections) {
            val d = center.dot(axis1)
            val r = radius(box, axis1)
            val speed = travel.dot(axis1)
            val lo = min - r + EPS
            val hi = max + r - EPS

            if (abs(speed) < 1e-12) {
                if (d <= lo || d >= hi) return distance
                continue
            }

            val a = (lo - d) / speed
            val b = (hi - d) / speed

            enter = max(enter, min(a, b))
            leave = min(leave, max(a, b))

            if (enter >= leave) return distance
        }

        return distance * max(0.0, enter - 2.0 * EPS / abs(distance))
    }

    companion object {
        private const val EPS = 1e-7
        private val AXES = listOf(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), Vec3(0.0, 0.0, 1.0))

        fun boxFaces(box: AABB, map: (Vec3) -> Vec3 = { it }): List<List<Vec3>> {
            val p = arrayOf(
                Vec3(box.minX, box.minY, box.minZ), Vec3(box.maxX, box.minY, box.minZ),
                Vec3(box.maxX, box.maxY, box.minZ), Vec3(box.minX, box.maxY, box.minZ),
                Vec3(box.minX, box.minY, box.maxZ), Vec3(box.maxX, box.minY, box.maxZ),
                Vec3(box.maxX, box.maxY, box.maxZ), Vec3(box.minX, box.maxY, box.maxZ),
            ).map(map)

            return listOf(listOf(0, 1, 2, 3), listOf(4, 7, 6, 5), listOf(0, 4, 5, 1),
                listOf(3, 2, 6, 7), listOf(0, 3, 7, 4), listOf(1, 5, 6, 2)).map { f -> f.map { p[it] } }
        }

        fun fromFaces(faces: List<List<Vec3>>): PortalConvexCollision? {
            if (faces.size < 4) return null

            val vertices = faces.flatten()
            val origin = vertices.first()
            val a = vertices.maxBy { it.distanceToSqr(origin) }.subtract(origin)

            if (a.lengthSqr() < EPS * EPS) return null

            val n = vertices.map { a.cross(it.subtract(origin)) }.maxBy { it.lengthSqr() }

            if (n.lengthSqr() < EPS * EPS) return null

            val normal = n.normalize()

            if (vertices.none { abs(normal.dot(it.subtract(origin))) > EPS }) return null

            return PortalConvexCollision(faces)
        }

        fun clip(faces: List<List<Vec3>>, cut: PortalHalfSpace): List<List<Vec3>> {
            val boundary = ArrayList<Vec3>()
            val clipped = ArrayList<List<Vec3>>()

            for (face in faces) {
                val poly = ArrayList<Vec3>()

                for (i in face.indices) {
                    val a = face[i]
                    val b = face[(i + 1) % face.size]
                    val da = cut.distance(a)
                    val db = cut.distance(b)

                    if (da <= EPS) poly.add(a)

                    if ((da <= EPS) != (db <= EPS)) {
                        val hit = a.lerp(b, (da / (da - db)).coerceIn(0.0, 1.0))
                        poly.add(hit)
                        if (boundary.none { it.distanceToSqr(hit) < EPS * EPS }) boundary.add(hit)
                    }
                }

                if (poly.size >= 3) clipped.add(poly)
            }

            if (boundary.size >= 3) {
                val center = boundary.fold(Vec3.ZERO) { a, b -> a.add(b) }.scale(1.0 / boundary.size)
                val u = cut.normal.cross(if (abs(cut.normal.x) < 0.9) AXES[0] else AXES[1]).normalize()
                val v = cut.normal.cross(u)
                clipped.add(boundary.sortedBy { val d = it.subtract(center); atan2(d.dot(v), d.dot(u)) })
            }

            return clipped
        }

        fun opening(plane: PortalPlane, entry: Int): List<PortalHalfSpace> = buildList {
            add(PortalHalfSpace(plane.normal.scale(entry.toDouble()), plane.center))

            for (axis in Direction.Axis.entries) {
                if (axis == plane.axis) continue
                val basis = plane.basis(axis)
                val c = plane.center.get(axis)
                add(PortalHalfSpace(basis, plane.center.add(basis.scale(plane.box.max(axis) - c))))
                add(PortalHalfSpace(basis.scale(-1.0), plane.center.add(basis.scale(plane.box.min(axis) - c))))
            }
        }

        fun volume(plane: PortalPlane, box: AABB): List<PortalHalfSpace> = buildList {
            for (axis in Direction.Axis.entries) {
                val basis = plane.basis(axis)
                val c = plane.center.get(axis)
                add(PortalHalfSpace(basis, plane.center.add(basis.scale(box.max(axis) - c))))
                add(PortalHalfSpace(basis.scale(-1.0), plane.center.add(basis.scale(box.min(axis) - c))))
            }
        }

        fun subtract(faces: List<List<Vec3>>, cuts: List<PortalHalfSpace>): List<PortalConvexCollision> {
            var inside = faces
            val outside = ArrayList<PortalConvexCollision>()

            for (cut in cuts) {
                fromFaces(clip(inside, cut.reverse()))?.let(outside::add)
                inside = clip(inside, cut)
                if (inside.isEmpty()) break
            }

            return outside
        }
    }
}
