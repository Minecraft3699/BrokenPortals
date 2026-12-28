package dev.dominiklol.brokenportals.impl.client.gui

import dev.dominiklol.brokenportals.impl.block.PortalMask
import dev.dominiklol.brokenportals.impl.block.PortalMask.Point
import java.util.Arrays
import java.util.BitSet
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

internal class MaskCanvas(val size: Int, val bits: BitSet = BitSet(size * size)) {
    fun resized(target: Int): MaskCanvas {
        val result = MaskCanvas(target)
        val index = IntArray(target) { ((it + 0.5) * size / target).toInt() }

        result.generate { x, y -> bits[index[y] * size + index[x]] }

        return result
    }

    fun generate(open: (Int, Int) -> Boolean) {
        for (y in 0 until size) for (x in 0 until size) bits.set(y * size + x, open(x, y))
    }

    fun stroke(from: Int, to: Int, open: Boolean) {
        val x = from % size
        val y = from / size

        val dx = to % size - x
        val dy = to / size - y

        val steps = max(abs(dx), abs(dy)).coerceAtLeast(1)

        for (i in 0..steps) {
            val t = i.toDouble() / steps

            val row = y + (dy * t).roundToInt()

            bits.set(row * size + x + (dx * t).roundToInt(), open)
        }
    }

    fun flood(start: Int, open: Boolean) {
        if (bits[start] == open) return
        val queue = IntArray(size * size)

        var head = 0
        var tail = 0

        fun visit(i: Int) {
            if (bits[i] == open) return
            bits.set(i, open)
            queue[tail++] = i
        }

        visit(start)

        while (head < tail) {
            val i = queue[head++]
            if (i % size != 0) visit(i - 1)
            if (i % size != size - 1) visit(i + 1)
            if (i >= size) visit(i - size)
            if (i + size < queue.size) visit(i + size)
        }
    }

    companion object {
        fun polygon(points: List<Point>, size: Int): MaskCanvas {
            val result = MaskCanvas(size)
            if (points.size < 3) return result
            val crossings = DoubleArray(points.size)
            val scale = size.toDouble() / PortalMask.POINT_SIZE

            for (row in 0 until size) {
                val y = (row + 0.5) / scale
                var count = 0
                var a = points.last()

                for (b in points) {

                    if ((a.y > y) != (b.y > y)) {
                        val x = a.x + (y - a.y) * (b.x - a.x) / (b.y - a.y)
                        crossings[count++] = x * scale
                    }

                    a = b
                }

                Arrays.sort(crossings, 0, count)

                for (i in 0 until count step 2) {
                    val left = ceil(crossings[i] - 0.5).toInt().coerceIn(0, size)
                    val right = ceil(crossings[i + 1] - 0.5).toInt().coerceIn(0, size)
                    result.bits.set(row * size + left, row * size + right)
                }
            }
            return result
        }
    }
}
