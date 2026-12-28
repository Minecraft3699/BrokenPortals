package dev.dominiklol.brokenportals.impl.client.compat.dh

import com.seibel.distanthorizons.api.DhApi
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam
import dev.dominiklol.brokenportals.impl.client.compat.iris.IrisPortalFrames
import dev.dominiklol.brokenportals.impl.client.renderer.PortalClip
import dev.dominiklol.brokenportals.impl.client.renderer.PortalRenderer
import net.irisshaders.iris.Iris
import net.irisshaders.iris.pipeline.IrisRenderingPipeline
import net.irisshaders.iris.uniforms.CapturedRenderingState
import org.lwjgl.opengl.GL11C
import org.lwjgl.opengl.GL44C

internal object IrisDhPortalLods : IrisDh.Impl {
    private val farDepth = floatArrayOf(1f)

    fun register() {
        DhApi.events.bind(DhApiBeforeRenderPassEvent::class.java, object : DhApiBeforeRenderPassEvent() {
            override fun beforeRender(event: DhApiEventParam<DhApiRenderParam>) {
                if (IrisPortalFrames.isInFrame() && PortalClip.isActive()) PortalClip.onProgramUnbound()
            }
        })
    }

    override fun inPortal(): Boolean = IrisPortalFrames.isInFrame()

    override fun allowed(): Boolean = PortalRenderer.portalLods &&
        IrisPortalFrames.currentDepth() == 1 &&
        CapturedRenderingState.INSTANCE.gbufferModelView.determinant3x3() > 0f

    override fun clearDepth() {
        val main = DhApi.Delayed.renderProxy.dhDepthTextureGlId
        if (main.success) clear(main.payload)

        val pipeline = Iris.getPipelineManager().pipelineNullable as? IrisRenderingPipeline ?: return
        clear(pipeline.dhCompat.depthTexNoTranslucent)
    }

    private fun clear(texture: Int) {
        if (texture > 0) GL44C.glClearTexImage(texture, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, farDepth)
    }
}