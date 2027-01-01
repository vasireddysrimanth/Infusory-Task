package com.example.modelviewer

import android.opengl.Matrix
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.gltfio.*
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.sqrt

class Label(val entity: Int, val text: String)

class Model(
    private val engine: Engine,
    private val loader: AssetLoader,
    private val asset: FilamentAsset,
    val stage: Stage
) {
    var yaw = 30f
    var pitch = 15f
    var fov = 35f
    var aspect = 1f
    private val resources = ResourceLoader(engine)
    private var loading = true

    val labels: List<Label> = asset.entities.toList().mapNotNull { e ->
        val text = runCatching { JSONObject(asset.getExtras(e) ?: "").optString("prop") }.getOrNull()
        if (text.isNullOrBlank()) null else Label(e, text)
    }

    init { resources.asyncBeginLoad(asset) }

    /** Decodes textures a little per frame. Returns true while still loading. */
    fun updateLoading(): Boolean {
        if (!loading) return false
        resources.asyncUpdateLoad()
        if (resources.asyncGetLoadProgress() >= 1f) {
            loading = false
            stage.scene.addEntities(asset.entities)
            asset.releaseSourceData()
            stage.view.scene = stage.scene
        }
        return true
    }

    fun updateCamera(aspectRatio: Float) {
        aspect = aspectRatio
        stage.camera.setProjection(fov.toDouble(), aspect.toDouble(), 0.1, 20.0, Camera.Fov.VERTICAL)
        stage.camera.lookAt(0.0, 0.0, DISTANCE.toDouble(), 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)

        // Centre the model, fit it in a unit sphere, then apply the user's rotation.
        val box = asset.boundingBox
        val c = box.center
        val h = box.halfExtent
        val s = 1f / max(sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2]), 0.0001f)
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.rotateM(m, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f)
        Matrix.scaleM(m, 0, s, s, s)
        Matrix.translateM(m, 0, -c[0], -c[1], -c[2])
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(asset.root), m)
    }

    private val view = FloatArray(16).also { Matrix.setLookAtM(it, 0, 0f, 0f, DISTANCE, 0f, 0f, 0f, 0f, 1f, 0f) }
    private val projection = FloatArray(16)
    private val viewProjection = FloatArray(16)
    private val world = FloatArray(16)
    private val point = FloatArray(4)
    private val clip = FloatArray(4)

    /** Projects a node to pixel coordinates; false if behind the camera. */
    fun project(entity: Int, width: Int, height: Int, out: FloatArray): Boolean {
        Matrix.perspectiveM(projection, 0, fov, aspect, 0.1f, 20f)
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)
        val tm = engine.transformManager
        tm.getWorldTransform(tm.getInstance(entity), world)
        for (i in 0..3) point[i] = world[12 + i]
        Matrix.multiplyMV(clip, 0, viewProjection, 0, point, 0)
        if (clip[3] <= 0f) return false
        out[0] = (clip[0] / clip[3] + 1f) / 2f * width
        out[1] = (1f - clip[1] / clip[3]) / 2f * height
        return true
    }

    fun destroy() {
        if (loading) resources.asyncCancelLoad()
        resources.destroy()
        stage.scene.removeEntities(asset.entities)
        loader.destroyAsset(asset)
        stage.destroy()
    }

    private companion object { const val DISTANCE = 3.5f }
}
