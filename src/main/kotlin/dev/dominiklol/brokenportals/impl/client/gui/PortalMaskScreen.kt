package dev.dominiklol.brokenportals.impl.client.gui

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.math.Axis
import dev.dominiklol.brokenportals.impl.block.PortalControllerBlockEntity
import dev.dominiklol.brokenportals.impl.block.PortalMask
import dev.dominiklol.brokenportals.impl.block.PortalMask.Point
import dev.dominiklol.brokenportals.impl.network.PortalMaskEdit
import dev.dominiklol.brokenportals.impl.registry.BPPackets
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.thebrokenscript.brokencore.api.network.PacketSender
import java.util.BitSet
import kotlin.math.*

internal class PortalMaskScreen private constructor(
    private val pos: Long, private val dimension: String, private val original: PortalMask?
) : Screen(Component.literal("Portal mask")) {
    private enum class Mode { CHOOSE, POINTS, PAINT }
    private var mode = Mode.CHOOSE
    private val points = (original as? PortalMask.Polygon)?.vertices?.toMutableList() ?: mutableListOf()
    private var closed = points.isNotEmpty()
    private var moving = -1
    private var preview: MaskCanvas? = null
    private var canvas: MaskCanvas? = null
    private var fillTool = false
    private var paintEdited = false
    private var last = -1
    private lateinit var resolution: EditBox
    private var notice = ""
    private var side = 0
    private var left = 0
    private var top = 0
    private var zoom = 1.0
    private var panX = 0.0
    private var panY = 0.0
    private val extent get() = side * zoom

    override fun init() {
        side = min(width - 124, height - 58).coerceAtLeast(32)
        left = (width - side - 108) / 2
        top = (height - side) / 2
        val x = left + side + 8
        fun button(label: String, bx: Int, by: Int, w: Int = 100, action: () -> Unit) {
            addRenderableWidget(Button.builder(Component.literal(label)) { action() }.bounds(bx, by, w, 18).build())
        }
        if (mode == Mode.CHOOSE) {
            val center = width / 2
            val y = height / 2
            button("Point based", center - 104, y - 10) { select(Mode.POINTS) }
            button("Paint based", center + 4, y - 10) { select(Mode.PAINT) }
            button("Copy", center - 104, y + 12) { copyMask() }
            button("Paste", center + 4, y + 12) { pasteMask() }
            button("Remove mask", center - 104, y + 40) { send(PortalMask.REMOVE) }
            button("Cancel", center + 4, y + 40) { onClose() }
            return
        }

        val y = height / 2 - 90
        if (mode == Mode.PAINT) {
            val paint = requireNotNull(canvas)
            resolution = EditBox(font, x + 1, y + 12, 42, 16, Component.literal("Resolution"))
            resolution.setMaxLength(3)
            resolution.setFilter { text -> text.all { it in '0'..'9' } }
            resolution.value = paint.size.toString()
            addRenderableWidget(resolution)
            button("Resize", x + 47, y + 11, 53) { resizePaint() }
            button(if (fillTool) "Pen" else "✓ Pen", x, y + 32, 49) { changeTool(false) }
            button(if (fillTool) "✓ Fill" else "Fill", x + 51, y + 32, 49) { changeTool(true) }
            button("Ellipse", x, y + 53, 49) { preset { u, v -> u * u + v * v <= 1 } }
            button("Arch", x + 51, y + 53, 49) { preset { u, v -> v >= 0 || u * u + v * v <= 1 } }
            button("Diamond", x, y + 74) { preset { u, v -> abs(u) + abs(v) <= 1 } }
            button("Invert", x, y + 95, 49) {
                paint.bits.flip(0, paint.size * paint.size)
                paintEdited = true
            }
            button("Clear", x + 51, y + 95, 49) {
                paint.bits.clear()
                paintEdited = true
            }
        } else {
            button("Connect", x, y + 48) { connect() }
            button("Undo point", x, y + 70) {
                if (points.isNotEmpty()) points.removeAt(points.lastIndex)
                closed = false
                invalidatePreview()
            }
            button("Clear", x, y + 92) {
                points.clear()
                closed = false
                invalidatePreview()
            }
        }
        button("Copy", x, y + 116, 49) { copyMask() }
        button("Paste", x + 51, y + 116, 49) { pasteMask() }
        button("Flip X", x, y + 137, 49) { flip(horizontal = true) }
        button("Flip Y", x + 51, y + 137, 49) { flip(horizontal = false) }
        button("Apply", x, y + 158, 49) { applyMask() }
        button("Back", x + 51, y + 158, 49) { select(Mode.CHOOSE) }
        clampPan()
    }

    private fun copyMask() {
        val snapshot = when (mode) {
            Mode.CHOOSE -> when (original) {
                is PortalMask.Custom -> original
                is PortalMask.Image -> {
                    val paint = initialCanvas() ?: return
                    PortalMask.Painted(paint.size, paint.bits)
                }
                null -> {
                    notice = "This portal has no saved mask"
                    return
                }
            }
            Mode.POINTS -> polygonMask() ?: return
            Mode.PAINT -> {
                if (!resizePaint()) return
                val paint = requireNotNull(canvas)
                PortalMask.Painted(paint.size, paint.bits)
            }
        }
        clipboard = snapshot.encoded
        notice = when (snapshot) {
            is PortalMask.Polygon -> "Copied ${snapshot.vertices.size} points"
            is PortalMask.Painted -> "Copied ${snapshot.size} × ${snapshot.size} pixels"
        }
    }

    private fun pasteMask() {
        when (val mask = clipboard?.let { PortalMask.decode(it) }) {
            null -> {
                notice = "Copy a mask first"
                return
            }
            is PortalMask.Polygon -> {
                points.clear()
                points.addAll(mask.vertices)
                closed = true
                invalidatePreview()
                select(Mode.POINTS)
            }
            is PortalMask.Painted -> {
                canvas = MaskCanvas(mask.size, mask.bits)
                paintEdited = true
                select(Mode.PAINT)
            }
        }
        notice = "Pasted · Apply to save"
    }

    private fun flip(horizontal: Boolean) {
        if (mode == Mode.POINTS) {
            moving = -1
            points.replaceAll { (val x, val y) ->
                if (horizontal) Point(PortalMask.POINT_SIZE - x, y)
                else Point(x, PortalMask.POINT_SIZE - y)
            }
            invalidatePreview()
        } else {
            if (!resizePaint()) return
            val paint = requireNotNull(canvas)
            val source = paint.bits.clone() as BitSet
            val n = paint.size
            paint.generate { x, y ->
                if (horizontal) source[y * n + (n - 1 - x)]
                else source[(n - 1 - y) * n + x]
            }
            last = -1
            paintEdited = true
        }
        if (horizontal) panX = extent - side - panX else panY = extent - side - panY
        clampPan()
    }

    private fun select(next: Mode) {
        notice = ""
        if (next == Mode.PAINT && canvas == null) {
            canvas = initialCanvas() ?: MaskCanvas(64).also { it.bits.set(0, it.size * it.size) }
        }
        mode = next
        zoom = 1.0
        panX = 0.0
        panY = 0.0
        moving = -1
        last = -1
        rebuildWidgets()
    }

    private fun initialCanvas(): MaskCanvas? {
        val mask = original
        if (mask is PortalMask.Painted) return MaskCanvas(mask.size, mask.bits.clone() as BitSet)
        if (mask is PortalMask.Polygon) return MaskCanvas.polygon(mask.vertices, PortalMask.MAX_PAINT)
        if (mask is PortalMask.Image) {
            try {
                Minecraft.getInstance().resourceManager.open(mask.id).use { stream ->
                    NativeImage.read(stream).use { image ->
                        val size = max(image.width, image.height).coerceIn(1, PortalMask.MAX_PAINT)
                        val paint = MaskCanvas(size)
                        paint.generate { x, y ->
                            val pixel = image.getPixelRGBA(
                                ((x + 0.5) * image.width / size).toInt(),
                                ((y + 0.5) * image.height / size).toInt()
                            )
                            val red = pixel and 255
                            val green = (pixel ushr 8) and 255
                            val blue = (pixel ushr 16) and 255
                            (pixel ushr 24) >= 128 && 299 * red + 587 * green + 114 * blue >= 127500
                        }
                        return paint
                    }
                }
            } catch (_: java.io.IOException) {
                notice = "PNG unavailable"
                return null
            }
        }
        return MaskCanvas(64).also { it.bits.set(0, it.size * it.size) }
    }

    private fun resizePaint(): Boolean {
        val n = resolution.value.toIntOrNull()
        if (n == null || n !in 1..PortalMask.MAX_PAINT) {
            notice = "Enter a resolution from 1 to 256"
            return false
        }
        notice = ""
        val current = requireNotNull(canvas)
        if (n != current.size) {
            paintEdited = true
            canvas = current.resized(n)
            last = -1
            rebuildWidgets()
        }
        return true
    }

    private fun changeTool(fill: Boolean) {
        if (!resizePaint()) return
        fillTool = fill
        rebuildWidgets()
    }

    private fun preset(shape: (Double, Double) -> Boolean) {
        if (!resizePaint()) return
        val paint = requireNotNull(canvas)
        paintEdited = true
        paint.generate { x, y -> shape((2.0 * x + 1) / paint.size - 1, (2.0 * y + 1) / paint.size - 1) }
    }

    private fun connect(): Boolean {
        if (points.distinct().size < 3) {
            notice = "Place at least three different points"
            return false
        }
        closed = true
        invalidatePreview()
        return true
    }

    private fun polygonMask(): PortalMask.Polygon? {
        if (!connect()) return null
        if (MaskCanvas.polygon(points, PortalMask.POINT_SIZE).bits.isEmpty) {
            notice = "The outline needs an area"
            return null
        }
        return PortalMask.Polygon(points.toList())
    }

    private fun applyMask() {
        if (mode == Mode.POINTS) {
            val mask = polygonMask() ?: return
            send(mask.encoded)
        } else if (resizePaint()) {
            val paint = requireNotNull(canvas)
            if (paintEdited) send(PortalMask.Painted(paint.size, paint.bits).encoded) else onClose()
        }
    }

    private fun send(payload: String) {
        PacketSender.sendToServer(BPPackets.PORTAL_MASK_PACKET.of(PortalMaskEdit(pos, dimension, payload)))
        onClose()
    }

    private fun invalidatePreview() {
        notice = ""
        preview = null
    }

    private fun containsPixel(x: Double, y: Double) =
        x >= left && y >= top && x < left + side && y < top + side

    private fun clampPan() {
        panX = panX.coerceIn(0.0, extent - side)
        panY = panY.coerceIn(0.0, extent - side)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (mode == Mode.CHOOSE || !containsPixel(mouseX, mouseY)) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        val before = zoom
        zoom = (zoom * 1.5.pow(scrollY)).coerceIn(1.0, 32.0)
        panX += (mouseX - left + panX) * (zoom / before - 1)
        panY += (mouseY - top + panY) * (zoom / before - 1)
        clampPan()
        last = -1
        return true
    }

    private fun u(x: Double) = ((x - left + panX) / extent).coerceIn(0.0, 1.0)
    private fun v(y: Double) = ((y - top + panY) / extent).coerceIn(0.0, 1.0)
    private fun previousPoint(index: Int): Point? = when {
        index > 0 -> points[index - 1]
        closed -> points.lastOrNull()
        else -> null
    }

    private fun point(x: Double, y: Double, index: Int): Point {
        val n = PortalMask.POINT_SIZE
        val ctrl = hasControlDown()
        val previous = if (ctrl) previousPoint(index) else null
        fun coordinate(value: Double, prior: Int?): Int {
            val raw = value * n
            if (ctrl) {
                val center = n / 2
                val target = if (prior != null && abs(raw - prior) < abs(raw - center)) prior else center
                if (abs(raw - target) * extent <= SNAP_RADIUS * n) return target
            }
            return when {
                value * extent < 1 -> 0
                (1 - value) * extent <= 1 -> n
                else -> raw.roundToInt()
            }
        }
        return Point(coordinate(u(x), previous?.x), coordinate(v(y), previous?.y))
    }

    private fun sx(p: Point) = left + extent * p.x / PortalMask.POINT_SIZE - panX
    private fun sy(p: Point) = top + extent * p.y / PortalMask.POINT_SIZE - panY

    private fun nearbyPoint(x: Double, y: Double): Int? {
        fun distance(i: Int) = hypot(sx(points[i]) - x, sy(points[i]) - y)
        return points.indices.minByOrNull { distance(it) }?.takeIf { distance(it) <= 4.0 }
    }

    private fun insertionIndex(x: Double, y: Double): Int {
        if (!closed) return points.size
        return points.indices.minBy { i ->
            val a = points[i]
            val b = points[(i + 1) % points.size]
            val dx = sx(b) - sx(a)
            val dy = sy(b) - sy(a)
            val t = ((x - sx(a)) * dx + (y - sy(a)) * dy) / max(1e-12, dx * dx + dy * dy)
            hypot(x - sx(a) - t.coerceIn(0.0, 1.0) * dx, y - sy(a) - t.coerceIn(0.0, 1.0) * dy)
        } + 1
    }

    private fun pointClick(x: Double, y: Double, button: Int) {
        val near = nearbyPoint(x, y)
        if (button == 1) {
            if (near != null) points.removeAt(near)
            if (points.size < 3) closed = false
        } else if (near != null) {
            if (!closed && near == 0 && points.size >= 3) {
                connect()
                return
            }
            moving = near
        } else if (points.size == PortalMask.MAX_VERTICES) {
            notice = "Maximum of 128 points reached"
            return
        } else {
            val index = insertionIndex(x, y)
            val candidate = point(x, y, index)
            val next = points.getOrNull(index) ?: if (closed) points.firstOrNull() else null
            if (candidate == previousPoint(index) || candidate == next) return
            points.add(index, candidate)
            moving = index
        }
        invalidatePreview()
    }

    private fun paintAt(x: Double, y: Double, button: Int) {
        val paint = requireNotNull(canvas)
        val ix = (u(x) * paint.size).toInt().coerceAtMost(paint.size - 1)
        val iy = (v(y) * paint.size).toInt().coerceAtMost(paint.size - 1)
        val i = iy * paint.size + ix
        paintEdited = true
        if (fillTool) paint.flood(i, button == 0)
        else paint.stroke(if (last < 0) i else last, i, button == 0)
        last = i
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        moving = -1
        last = -1

        if (mode == Mode.CHOOSE || !containsPixel(mouseX, mouseY) || button !in 0..2)
            return super.mouseClicked(mouseX, mouseY, button)

        focused = null

        if (button == 2) return true

        if (mode == Mode.POINTS) pointClick(mouseX, mouseY, button)
        else if (resizePaint()) paintAt(mouseX, mouseY, button)

        return true
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button == 0) moving = -1
        return super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (mode == Mode.CHOOSE) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)

        if (button == 2) {
            panX -= dragX
            panY -= dragY
            clampPan()
            return true
        }

        if (mode == Mode.POINTS && moving >= 0 && button == 0) {
            points[moving] = point(mouseX, mouseY, moving)
            invalidatePreview()
            return true
        }

        if (mode == Mode.PAINT && last >= 0 && !fillTool && button in 0..1) {
            if (containsPixel(mouseX, mouseY)) paintAt(mouseX, mouseY, button) else last = -1
            return true
        }

        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(g, mouseX, mouseY, partialTick)

        if (mode == Mode.CHOOSE) {
            g.drawCenteredString(font, title, width / 2, height / 2 - 34, 0xFFFFFF)
            if (notice.isNotEmpty()) g.drawCenteredString(font, notice, width / 2, height / 2 + 66, 0xCDB7FF)
            return
        }

        val pointsMode = mode == Mode.POINTS
        val panelX = left + side + 8

        val header = if (pointsMode) "Point mask" else "Paint mask"

        g.drawString(font, header, left, top - 15, 0xFFFFFF)
        g.drawString(font, "${(zoom * 100).roundToInt()}%", left + side - 35, top - 15, 0xB6D7FF)

        if (pointsMode) {
            g.drawString(font, "${points.size} / 128 points", panelX, height / 2 - 84, 0xFFFFFF)
            g.drawString(font, if (closed) "Closed" else "Click first to close", panelX, height / 2 - 70, 0xCDB7FF)
        } else g.drawString(font, "Resolution 1–256", panelX, height / 2 - 90, 0xFFFFFF)

        g.fill(left, top, left + side, top + side, 0xFF15131D.toInt())
        g.enableScissor(left, top, left + side, top + side)

        try {
            if (pointsMode) {
                if (closed) {
                    val raster = preview ?: MaskCanvas.polygon(points, 1024).also { preview = it }
                    drawBits(g, raster)
                }

                if (hasControlDown() && (moving >= 0 || containsPixel(mouseX.toDouble(), mouseY.toDouble()))) {
                    drawSnapGuides(g, mouseX.toDouble(), mouseY.toDouble())
                }

                drawPoints(g)
            } else drawBits(g, requireNotNull(canvas))
        } finally {
            g.disableScissor()
        }

        val hint = when {
            pointsMode -> "Left add/drag · Right remove · Ctrl snap"
            fillTool -> "Left fill open · Right fill masked"
            else -> "Left open · Right mask"
        }
        g.drawString(font, notice.ifEmpty { hint }, left, top + side + 5, 0xFFFFFF)
        g.drawString(font, "Scroll to zoom · Middle drag to pan", left, top + side + 16, 0xCDB7FF)
    }

    private fun drawBits(g: GuiGraphics, grid: MaskCanvas) {
        val scale = extent / grid.size

        val x0 = left - panX
        val y0 = top - panY

        val first = floor(panY / scale).toInt().coerceAtLeast(0)
        val end = ceil((panY + side) / scale).toInt().coerceAtMost(grid.size)

        for (row in first until end) {
            val y = (y0 + row * scale).roundToInt()
            val bottom = (y0 + (row + 1) * scale).roundToInt()

            if (y == bottom) continue

            val start = row * grid.size
            val limit = start + grid.size
            var bit = grid.bits.nextSetBit(start)

            while (bit in start until limit) {
                val stop = min(grid.bits.nextClearBit(bit), limit)
                val x = (x0 + (bit - start) * scale).roundToInt()
                val right = (x0 + (stop - start) * scale).roundToInt()

                if (x != right) g.fill(x, y, right, bottom, 0xFFF3F5FF.toInt())

                bit = if (stop == limit) -1 else grid.bits.nextSetBit(stop)
            }
        }
    }

    private fun drawSnapGuides(g: GuiGraphics, x: Double, y: Double) {
        val index = if (moving >= 0) moving else nearbyPoint(x, y) ?: insertionIndex(x, y)
        (val x1 = x, val y1 = y) = point(x, y, index)
        fun guides(anchor: Point, color: Int) {
            val px = sx(anchor).roundToInt()
            val py = sy(anchor).roundToInt()
            val active = 0xFFFFB648.toInt()
            g.fill(px, top, px + 1, top + side, if (x1 == anchor.x) active else color)
            g.fill(left, py, left + side, py + 1, if (y1 == anchor.y) active else color)
        }
        guides(CENTER, 0xAA4285EF.toInt())
        previousPoint(index)?.let { guides(it, 0xAA1DB19B.toInt()) }
    }

    private fun drawPoints(g: GuiGraphics) {
        val color = 0xFFB151ED.toInt()
        for (i in points.indices) {
            val p = points[i]
            val x = sx(p).roundToInt()
            val y = sy(p).roundToInt()
            if (closed || i > 0) {
                val prev = points[if (i == 0) points.lastIndex else i - 1]
                val dx = sx(prev) - x
                val dy = sy(prev) - y
                val pose = g.pose()
                pose.pushPose()
                pose.translate(x.toDouble(), y.toDouble(), 0.0)
                pose.mulPose(Axis.ZP.rotation(atan2(dy, dx).toFloat()))
                g.fill(0, 0, hypot(dx, dy).roundToInt(), 1, color)
                pose.popPose()
            }
            g.fill(x - 2, y - 2, x + 3, y + 3, if (i == 0) 0xFF22CFBD.toInt() else color)
        }
    }

    companion object {
        private const val SNAP_RADIUS = 5.0
        private val CENTER = Point(PortalMask.POINT_SIZE / 2, PortalMask.POINT_SIZE / 2)

        private var clipboard: String? = null

        fun open(portal: PortalControllerBlockEntity) {
            val dim = portal.level?.dimension()?.location() ?: return
            Minecraft.getInstance().setScreen(PortalMaskScreen(portal.blockPos.asLong(), dim.toString(), portal.apertureMask))
        }
    }
}
