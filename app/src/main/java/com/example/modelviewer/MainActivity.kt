package com.example.modelviewer

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.SurfaceView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import java.nio.ByteBuffer

class MainActivity : Activity() {
    private lateinit var renderer: SceneRenderer
    private lateinit var boxes: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val surface = SurfaceView(this)
        boxes = FrameLayout(this)
        renderer = SceneRenderer(surface) { boxes }
        val add = Button(this).apply { text = "Add model"; setOnClickListener { pickModel() } }
        setContentView(FrameLayout(this).apply {
            addView(surface)
            addView(boxes)
            addView(add, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        })
    }

    private fun pickModel() {
        val files = assets.list("models").orEmpty().filter { it.endsWith(".glb", true) }.sorted()
        if (files.isEmpty()) return toast("No .glb files in assets/models")
        AlertDialog.Builder(this).setTitle("Add model")
            .setItems(files.toTypedArray()) { _, i -> load(files[i]) }.show()
    }

    private fun load(name: String) {
        // File reading happens off the UI thread; Filament calls stay on it.
        Thread {
            val bytes = runCatching { assets.open("models/$name").use { it.readBytes() } }.getOrNull()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val buffer = bytes?.let { ByteBuffer.allocateDirect(it.size).put(it).apply { flip() } }
                val model = buffer?.let { renderer.load(it) } ?: return@runOnUiThread toast("Could not load $name")
                addBox(model)
            }
        }.start()
    }

    private fun addBox(model: Model) {
        val size = (boxes.width * 0.6f).toInt()
        val box = ModelBox(this, model, { renderer.invalidate() }) { closed ->
            boxes.removeView(closed)
            renderer.close(closed.model)
        }
        boxes.addView(box, FrameLayout.LayoutParams(size, size))
        val n = boxes.childCount - 1
        box.x = (n % 2) * (boxes.width - size).toFloat()
        box.y = (boxes.height * 0.1f + n * size * 0.3f).coerceAtMost((boxes.height - size).toFloat())
        renderer.invalidate()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onResume() { super.onResume(); renderer.start() }
    override fun onPause() { renderer.stop(); super.onPause() }
    override fun onDestroy() { renderer.destroy(); super.onDestroy() }
}
