/*
 * Portions derived from IPSable (ipl.sable.natives.IplRapierNatives),
 * Copyright the IPSable authors, licensed under the Apache License 2.0. Modified for BrokenPortals.
 */
package dev.dominiklol.brokenportals.impl.compat.sable.natives

import kotlin.concurrent.Volatile

object PortalRapierNatives {
    @Volatile
    var isAvailable: Boolean = false
        private set

    var mountedTransit = false
        private set

    private external fun mountedTransitVersion(): Int

    fun markAvailable() {
        mountedTransit = try {
            mountedTransitVersion() == 1
        } catch (_: UnsatisfiedLinkError) {
            false
        }
        isAvailable = true
    }

    const val CLIP_STRIDE: Int = 16

    external fun setClipRegions(sceneHandle: Long, bodyId: Int, regions: DoubleArray)

    external fun createPortalRim(
        sceneHandle: Long,
        holeWidth: Double,
        holeHeight: Double,
        width: Double,
        halfThickness: Double
    ): Int

    external fun setPortalRimTransform(
        sceneHandle: Long,
        rimId: Int,
        x: Double,
        y: Double,
        z: Double,
        qx: Double,
        qy: Double,
        qz: Double,
        qw: Double
    )

    external fun removePortalRim(sceneHandle: Long, rimId: Int)

    external fun connectedSableBodyIds(sceneHandle: Long, bodyId: Int, sableOnly: Boolean): IntArray

    external fun setRopePortalPrefix(
        sceneHandle: Long, ropeId: Long, end: Boolean, has: Boolean,
        px: Double, py: Double, pz: Double, qx: Double, qy: Double, qz: Double, qw: Double
    )

    external fun ropesAttachedToSableBody(sceneHandle: Long, bodyId: Int): LongArray

    external fun remapRope(
        sceneHandle: Long, ropeId: Long, dx: Double, dy: Double, dz: Double,
        qx: Double, qy: Double, qz: Double, qw: Double, destSceneHandle: Long
    )

    external fun overstretchedRopes(sceneHandle: Long, threshold: Double): LongArray

    external fun setRopeClipRegions(sceneHandle: Long, ropeId: Long, regions: DoubleArray)

    external fun createImageCollider(
        sceneHandle: Long, bodyId: Int,
        dx: Double, dy: Double, dz: Double, qx: Double, qy: Double, qz: Double, qw: Double
    ): Long

    external fun setRimHost(sceneHandle: Long, rimId: Int, hostId: Int): Boolean

    external fun updateImageTransform(
        sceneHandle: Long, bodyId: Int, imageHandle: Long,
        dx: Double, dy: Double, dz: Double, qx: Double, qy: Double, qz: Double, qw: Double,
        px: Double, py: Double, pz: Double,
        vx: Double, vy: Double, vz: Double, wx: Double, wy: Double, wz: Double,
    ): Boolean

    external fun removeImageCollider(sceneHandle: Long, bodyId: Int, imageHandle: Long)

    external fun setImageClipRegions(sceneHandle: Long, bodyId: Int, imageHandle: Long, regions: DoubleArray)

    external fun callbackChart(): Int

    external fun sceneChart(sceneHandle: Long): Int
}
