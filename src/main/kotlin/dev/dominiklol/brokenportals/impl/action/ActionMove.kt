package dev.dominiklol.brokenportals.impl.action

import io.wispforest.endec.Endec
import io.wispforest.endec.StructEndec
import io.wispforest.endec.impl.StructEndecBuilder

data class ActionMove(
    val doRoll: Boolean, val roll: Double,
    val doRight: Boolean, val right: Double,
    val doUp: Boolean, val up: Double,
    val doFront: Boolean, val front: Double,
    val relative: Boolean,
    val partner: Boolean,
    val continuous: Boolean,
    val single: Boolean,
    val doWidth: Boolean = false, val width: Double = 0.0,
    val doHeight: Boolean = false, val height: Double = 0.0,
    val doPitch: Boolean = false, val pitch: Double = 0.0,
    val doYaw: Boolean = false, val yaw: Double = 0.0,
) {
    private data class Options(
        val continuous: Boolean, val single: Boolean,
        val doWidth: Boolean, val width: Double,
        val doHeight: Boolean, val height: Double,
        val doPitch: Boolean, val pitch: Double,
        val doYaw: Boolean, val yaw: Double,
    ) {
        companion object {
            val ENDEC: StructEndec<Options> = StructEndecBuilder.of(
                Endec.BOOLEAN.fieldOf("continuous", Options::continuous),
                Endec.BOOLEAN.fieldOf("single", Options::single),
                Endec.BOOLEAN.fieldOf("doWidth", Options::doWidth),
                Endec.DOUBLE.fieldOf("width", Options::width),
                Endec.BOOLEAN.fieldOf("doHeight", Options::doHeight),
                Endec.DOUBLE.fieldOf("height", Options::height),
                Endec.BOOLEAN.fieldOf("doPitch", Options::doPitch),
                Endec.DOUBLE.fieldOf("pitch", Options::pitch),
                Endec.BOOLEAN.fieldOf("doYaw", Options::doYaw),
                Endec.DOUBLE.fieldOf("yaw", Options::yaw),
                ::Options
            )
        }
    }

    private val options get() = Options(continuous, single, doWidth, width, doHeight, height, doPitch, pitch, doYaw, yaw)

    companion object {
        val ENDEC: StructEndec<ActionMove> = StructEndecBuilder.of(
            Endec.BOOLEAN.fieldOf("doRoll", ActionMove::doRoll),
            Endec.DOUBLE.fieldOf("roll", ActionMove::roll),
            Endec.BOOLEAN.fieldOf("doRight", ActionMove::doRight),
            Endec.DOUBLE.fieldOf("right", ActionMove::right),
            Endec.BOOLEAN.fieldOf("doUp", ActionMove::doUp),
            Endec.DOUBLE.fieldOf("up", ActionMove::up),
            Endec.BOOLEAN.fieldOf("doFront", ActionMove::doFront),
            Endec.DOUBLE.fieldOf("front", ActionMove::front),
            Endec.BOOLEAN.fieldOf("relative", ActionMove::relative),
            Endec.BOOLEAN.fieldOf("partner", ActionMove::partner),
            Options.ENDEC.fieldOf("options", ActionMove::options)
        ) { doRoll, roll, doRight, right, doUp, up, doFront, front, relative, partner,
            (val continuous, val single, val doWidth, val width, val doHeight, val height, val doPitch, val pitch, val doYaw, val yaw) ->
            ActionMove(
                doRoll, roll, doRight, right, doUp, up, doFront, front, relative, partner,
                continuous, single, doWidth, width, doHeight, height, doPitch, pitch, doYaw, yaw
            )
        }
    }
}