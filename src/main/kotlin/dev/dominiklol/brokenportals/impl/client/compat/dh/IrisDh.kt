package dev.dominiklol.brokenportals.impl.client.compat.dh

import net.thebrokenscript.brokencore.api.platform.PlatformUtil

object IrisDh {
    interface Impl {
        fun inPortal(): Boolean
        fun allowed(): Boolean
        fun clearDepth()
    }

    private object Absent : Impl {
        override fun inPortal() = false
        override fun allowed() = false
        override fun clearDepth() {}
    }

    private var impl: Impl = Absent

    fun init() {
        if (impl !== Absent) return
        if (!PlatformUtil.isModLoadedEarly("iris") || !PlatformUtil.isModLoadedEarly("distanthorizons")) return
        impl = IrisDhPortalLods.also { it.register() }
    }

    @JvmStatic fun inPortal(): Boolean = impl.inPortal()
    @JvmStatic fun allowed(): Boolean = impl.allowed()
    @JvmStatic fun clearDepth() = impl.clearDepth()
}