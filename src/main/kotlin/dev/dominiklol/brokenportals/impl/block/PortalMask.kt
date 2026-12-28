package dev.dominiklol.brokenportals.impl.block

import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.BitSet

internal sealed interface PortalMask {
    fun openAt(u: Double, v: Double): Boolean {
        fun pixel(value: Double, size: Int) = (value * size).toInt().coerceIn(0, size - 1)
        return when (this) {
            is Painted -> bits[pixel(v, size) * size + pixel(u, size)]
            is Polygon -> contains(pixel(u, size) + 0.5, pixel(v, size) + 0.5)
            is Image -> {
                val map = pixels ?: return false
                map.bits[pixel(v, map.height) * map.width + pixel(u, map.width)]
            }
        }
    }

    class Image(val id: ResourceLocation) : PortalMask {
        val pixels by lazy { readImage(id) }
    }

    class Bitmap(val width: Int, val height: Int, val bits: BitSet)

    sealed class Custom(val encoded: String, val size: Int) : PortalMask

    class Painted(resolution: Int, val bits: BitSet) : Custom(
        "b:$resolution:" + Base64.getEncoder().encodeToString(bits.toByteArray()), resolution
    ) {
        init {
            require(resolution in 1..MAX_PAINT && bits.length() <= resolution * resolution)
        }
    }

    data class Point(val x: Int, val y: Int)

    class Polygon(val vertices: List<Point>) : Custom(
        "p:" + Base64.getEncoder().encodeToString(pack(vertices)), POINT_SIZE
    ) {
        fun contains(x: Double, y: Double): Boolean {
            var inside = false
            var a = vertices.last()

            for (b in vertices) {
                if ((a.y > y) != (b.y > y)) {
                    val edge = a.x + (y - a.y) * (b.x - a.x) / (b.y - a.y)
                    if (x < edge) inside = !inside
                }

                a = b
            }

            return inside
        }
    }

    companion object {
        const val MAX_PAINT = 256
        const val POINT_SIZE = 4096
        const val MAX_VERTICES = 128
        const val REMOVE = "remove"

        private fun readImage(id: ResourceLocation): Bitmap? {
            val path = "assets/${id.namespace}/${id.path}"

            val type = PortalMask::class.java

            val stream = type.getResourceAsStream("/$path") ?: type.classLoader.getResourceAsStream(path)
                ?: return null

            return try {
                stream.use { input ->
                    MemoryCacheImageInputStream(input).use { data ->
                        val reader = ImageIO.getImageReadersByFormatName("png").next()
                        try {
                            reader.input = data

                            val width = reader.getWidth(0)
                            val height = reader.getHeight(0)

                            if (width !in 1..8192 || height !in 1..8192 || width * height > 16777216) return null

                            val image = reader.read(0)
                            val bits = BitSet(width * height)

                            for (y in 0 until height) for (x in 0 until width) {
                                val color = image.getRGB(x, y)
                                val red = color ushr 16 and 255
                                val green = color ushr 8 and 255
                                val blue = color and 255

                                if (color ushr 24 >= 128 && 299 * red + 587 * green + 114 * blue >= 127500) {
                                    bits.set(y * width + x)
                                }
                            }

                            Bitmap(width, height, bits)
                        } finally {
                            reader.dispose()
                        }
                    }
                }
            } catch (_: java.io.IOException) {
                null
            }
        }

        private fun pack(points: List<Point>): ByteArray {
            require(points.size in 3..MAX_VERTICES)
            val bytes = ByteBuffer.allocate(points.size * 4)
            for ((val x, val y) in points) {
                require(x in 0..POINT_SIZE && y in 0..POINT_SIZE)
                bytes.putShort(x.toShort()).putShort(y.toShort())
            }
            return bytes.array()
        }

        fun decode(value: String): Custom? {
            if (value.length !in 4..11000) return null
            return try {
                when {

                    value.startsWith("b:") -> {
                        val end = value.indexOf(':', 2)
                        if (end !in 3..5) return null
                        val size = value.substring(2, end).toIntOrNull() ?: return null
                        val data = Base64.getDecoder().decode(value.substring(end + 1))
                        Painted(size, BitSet.valueOf(data))
                    }

                    value.startsWith("p:") -> {
                        val bytes = ByteBuffer.wrap(Base64.getDecoder().decode(value.substring(2)))
                        if (bytes.remaining() % 4 != 0 || bytes.remaining() !in 12..MAX_VERTICES * 4) return null
                        val points = List(bytes.remaining() / 4) { Point(bytes.short.toInt(), bytes.short.toInt()) }
                        if (points.distinct().size < 3) return null
                        Polygon(points)
                    }

                    else -> null
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        fun save(tag: CompoundTag, mask: PortalMask?) {
            tag.remove("maskImage")
            tag.remove("maskRows")
            tag.remove("maskData")

            when (mask) {
                is Image -> tag.putString("maskImage", mask.id.toString())
                is Custom -> tag.putString("maskData", mask.encoded)
                null -> Unit
            }
        }

        fun load(tag: CompoundTag): PortalMask? {
            decode(tag.getString("maskData"))?.let { return it }

            val rows = tag.getIntArray("maskRows")

            if (rows.size == 32) {
                val bits = BitSet(1024)

                for (y in rows.indices) for (x in 0 until 32) {
                    if (rows[y] and (1 shl x) != 0) bits.set(y * 32 + x)
                }

                return Painted(32, bits)
            }

            val id = ResourceLocation.tryParse(tag.getString("maskImage")) ?: return null

            return if (id.path.endsWith(".png")) Image(id) else null
        }
    }
}
