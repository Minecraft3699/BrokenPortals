package dev.dominiklol.brokenportals.impl.client.renderer

import com.mojang.blaze3d.systems.RenderSystem
import dev.dominiklol.brokenportals.impl.block.PortalMask
import dev.dominiklol.brokenportals.impl.client.gui.MaskCanvas
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30
import org.lwjgl.system.MemoryUtil

internal object PortalMaskTextures {
    private const val BUDGET = 16 * 1024 * 1024
    private const val MAX_ENTRIES = 256
    private const val ROW_BYTES = 512

    private class Entry(val id: Int, val bytes: Int)

    private val cache = LinkedHashMap<String, Entry>(16, 0.75f, true)
    private var used = 0

    fun texture(source: PortalMask.Custom): Int {
        cache[source.encoded]?.let { return it.id }

        val bits = when (source) {
            is PortalMask.Painted -> source.bits
            is PortalMask.Polygon -> MaskCanvas.polygon(source.vertices, source.size).bits
        }

        val rows = (source.size * source.size + ROW_BYTES * 8 - 1) / (ROW_BYTES * 8)
        val bytes = rows * ROW_BYTES

        while (used + bytes > BUDGET || cache.size >= MAX_ENTRIES) {
            val oldest = cache.entries.first()
            RenderSystem.deleteTexture(oldest.value.id)
            used -= oldest.value.bytes
            cache.remove(oldest.key)
        }

        val buffer = MemoryUtil.memCalloc(bytes)
        val id = GL11.glGenTextures()

        try {
            buffer.put(bits.toByteArray()).rewind()
            RenderSystem.bindTexture(id)

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST)
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST)
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, ROW_BYTES, rows, 0,
                GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, buffer)
        } catch (failure: Throwable) {
            RenderSystem.deleteTexture(id)
            throw failure
        } finally {
            MemoryUtil.memFree(buffer)
        }

        cache[source.encoded] = Entry(id, bytes)
        used += bytes

        return id
    }

    fun clear() {
        for (entry in cache.values) RenderSystem.deleteTexture(entry.id)
        cache.clear()
        used = 0
    }
}
