package dev.dominiklol.brokenportals.impl.builder

import io.wispforest.endec.Endec
import io.wispforest.endec.StructEndec
import io.wispforest.endec.impl.StructEndecBuilder

data class PortalBuilderModeRequest(
    val mode: Int,
    val grabDistance: Double = -1.0,
    val grabSnap: Int = 0,
) {
    companion object {
        const val CLEAR_SELECTION = -1
        const val GRAB_PLANE_CLICK = -2

        val ENDEC: StructEndec<PortalBuilderModeRequest> = StructEndecBuilder.of(
            Endec.VAR_INT.fieldOf("mode", PortalBuilderModeRequest::mode),
            Endec.DOUBLE.fieldOf("grabDistance", PortalBuilderModeRequest::grabDistance),
            Endec.VAR_INT.fieldOf("grabSnap", PortalBuilderModeRequest::grabSnap),
            ::PortalBuilderModeRequest
        )
    }
}
