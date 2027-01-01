package com.example.modelviewer

import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import android.view.ViewGroup
import com.google.android.filament.*
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.*
import java.nio.Buffer

/** One engine, one surface, one swap chain; each model gets its own viewport. */
class SceneRenderer(private val surface: SurfaceView, private val boxes: () -> ViewGroup) :
    Choreographer.FrameCallback {

    companion object {
        init { Filament.init(); Gltfio.init() }
        private const val RESOLUTION = 0.7f // fewer pixels for weak GPUs
    }

    private val engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val materials = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    private val light = EntityManager.get().create()
    private val ambient = IndirectLight.Builder()
        .irradiance(1, floatArrayOf(1f, 1f, 1f)).intensity(30_000f).build(engine)
    private val models = mutableListOf<Model>()
    private val background = Stage(engine, 0.01f)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private var dirtyFrames = 3
    private val srgb = SwapChain.isSRGBSwapChainSupported(engine)

    init {
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .direction(-0.4f, -0.7f, -0.6f).intensity(80_000f).build(engine, light)
        renderer.clearOptions = renderer.clearOptions.apply { clear = true }
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(s: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                val flags = if (srgb) uiHelper.swapChainFlags or SwapChainFlags.CONFIG_SRGB_COLORSPACE
                            else uiHelper.swapChainFlags
                swapChain = engine.createSwapChain(s, flags)
                invalidate()
            }
            override fun onDetachedFromSurface() {
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(width: Int, height: Int) = invalidate()
        }
        surface.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.width > 0) surface.holder.setFixedSize(
                (v.width * RESOLUTION).toInt(), (v.height * RESOLUTION).toInt())
        }
        uiHelper.attachTo(surface)
    }

    fun invalidate() { dirtyFrames = 3 }

    fun load(buffer: Buffer): Model? {
        val asset = assetLoader.createAsset(buffer) ?: return null
        val stage = Stage(engine, 0.12f, postProcess = !srgb)
        stage.scene.indirectLight = ambient
        stage.scene.addEntity(light)
        return Model(engine, assetLoader, asset, stage).also { models += it; invalidate() }
    }

    fun close(model: Model) {
        models -= model
        model.destroy()
        invalidate()
    }

    fun start() = Choreographer.getInstance().postFrameCallback(this)
    fun stop() = Choreographer.getInstance().removeFrameCallback(this)

    override fun doFrame(frameTimeNanos: Long) {
        start()
        models.forEach { if (it.updateLoading()) invalidate() }
        val chain = swapChain ?: return
        // Render on demand: an idle screen costs almost no GPU time.
        if (dirtyFrames == 0 || surface.width == 0 || !renderer.beginFrame(chain, frameTimeNanos)) return
        val size = surface.holder.surfaceFrame
        val sx = size.width() / surface.width.toFloat()
        val sy = size.height() / surface.height.toFloat()
        background.view.viewport = Viewport(0, 0, size.width(), size.height())
        renderer.render(background.view)
        val parent = boxes()
        for (i in 0 until parent.childCount) { // child order = z order
            val box = parent.getChildAt(i) as ModelBox
            if (box.width == 0) continue
            box.model.stage.view.viewport = Viewport(
                (box.x * sx).toInt(), ((surface.height - box.y - box.height) * sy).toInt(),
                (box.width * sx).toInt(), (box.height * sy).toInt())
            box.model.updateCamera(box.width.toFloat() / box.height)
            renderer.render(box.model.stage.view)
            box.invalidate() // labels follow the camera
        }
        renderer.endFrame()
        dirtyFrames--
    }

    fun destroy() {
        stop()
        models.toList().forEach { close(it) }
        uiHelper.detach()
        background.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        engine.destroyIndirectLight(ambient)
        engine.destroyEntity(light)
        EntityManager.get().destroy(light)
        engine.destroyRenderer(renderer)
        engine.destroy()
    }
}

/** View + scene + camera + flat background colour. */
class Stage(private val engine: Engine, grey: Float, postProcess: Boolean = false) {
    private val cameraEntity = EntityManager.get().create()
    val camera: Camera = engine.createCamera(cameraEntity)
    val scene: Scene = engine.createScene()
    private val sky = Skybox.Builder().color(grey, grey, grey, 1f).build(engine)
    val view: View = engine.createView()

    init {
        scene.skybox = sky
        view.scene = scene
        view.camera = camera
        view.setShadowingEnabled(false)
        view.isPostProcessingEnabled = postProcess
    }

    fun destroy() {
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroySkybox(sky)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
    }
}
