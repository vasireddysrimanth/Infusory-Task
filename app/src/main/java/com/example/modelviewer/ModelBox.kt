package com.example.modelviewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.Build
import android.view.*
import android.widget.*
import kotlin.math.hypot

/** Draggable container: buttons, labels and gestures. The 3D is drawn behind it. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class ModelBox(
    context: Context,
    val model: Model,
    private val changed: () -> Unit,
    onClose: (ModelBox) -> Unit
) : FrameLayout(context) {
    private var interacting = false
    private var showLabels = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11 * dp }
    private val anchor = FloatArray(2)

    init {
        setWillNotDraw(false)
        val bar = LinearLayout(context)
        fun button(title: String, action: (Button) -> Unit) = Button(context).apply {
            text = title; textSize = 11f; isAllCaps = false; minWidth = 0; minimumWidth = 0
            setOnClickListener { action(this) }
            bar.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
        }
        button("Interact") {
            interacting = !interacting
            it.text = if (interacting) "Done" else "Interact"
            changed(); invalidate()
        }
        button("Labels") { showLabels = !showLabels; invalidate() }
        button("Close") { onClose(this) }
        addView(bar, LayoutParams(-1, -2, Gravity.BOTTOM))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val two = e.pointerCount >= 2
        val span = if (two) hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) else 0f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                bringToFront()
                lastX = e.rawX; lastY = e.rawY
                changed()
            }
            MotionEvent.ACTION_POINTER_DOWN -> lastSpan = span
            // After a pinch, wait for all fingers to lift so the box never jumps.
            MotionEvent.ACTION_POINTER_UP -> { lastSpan = -1f }
            MotionEvent.ACTION_MOVE -> {
                if (two && lastSpan > 0f && span > 0f) pinch(span / lastSpan)
                else if (!two && lastSpan == 0f) drag(e.rawX - lastX, e.rawY - lastY)
                if (two && lastSpan > 0f) lastSpan = span
                lastX = e.rawX; lastY = e.rawY
                changed()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> lastSpan = 0f
        }
        return true
    }

    private fun drag(dx: Float, dy: Float) {
        if (interacting) {
            model.yaw += dx * 0.4f / dp
            model.pitch = (model.pitch + dy * 0.4f / dp).coerceIn(-89f, 89f)
        } else moveTo(x + dx, y + dy, width, height)
    }

    private fun pinch(factor: Float) {
        if (interacting) {
            model.fov = (model.fov / factor).coerceIn(10f, 70f)
        } else {
            val parent = parent as View
            val size = (layoutParams.width * factor).toInt()
                .coerceIn((160 * dp).toInt(), minOf(parent.width, parent.height))
            val shift = (layoutParams.width - size) / 2f
            moveTo(x + shift, y + shift, size, size)
            layoutParams = layoutParams.apply { width = size; height = size }
        }
    }

    private fun moveTo(nx: Float, ny: Float, w: Int, h: Int) {
        val parent = parent as View
        x = nx.coerceIn(0f, maxOf(0f, (parent.width - w).toFloat()))
        y = ny.coerceIn(0f, maxOf(0f, (parent.height - h).toFloat()))
    }

    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(c, l, t, r, b)
        changed()
    }

    /** Hide the parts of this box that are covered by boxes above it. */
    @Suppress("DEPRECATION")
    override fun draw(canvas: Canvas) {
        val group = parent as ViewGroup
        canvas.save()
        for (i in group.indexOfChild(this) + 1 until group.childCount) {
            val o = group.getChildAt(i)
            val left = o.x - x
            val top = o.y - y
            if (Build.VERSION.SDK_INT >= 26) canvas.clipOutRect(left, top, left + o.width, top + o.height)
            else canvas.clipRect(left, top, left + o.width, top + o.height, Region.Op.DIFFERENCE)
        }
        super.draw(canvas)
        canvas.restore()
    }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.STROKE
        paint.color = if (interacting) Color.CYAN else Color.GRAY
        canvas.drawRect(0f, 0f, width - 1f, height - 1f, paint)
        if (!showLabels) return
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        val points = model.labels.mapNotNull {
            if (model.project(it.entity, width, height, anchor)) Triple(it.text, anchor[0], anchor[1]) else null
        }.sortedBy { it.third }
        val nextY = floatArrayOf(14 * dp, 14 * dp) // left and right columns, no overlap
        for ((text, px, py) in points) {
            val side = if (px < width / 2) 0 else 1
            val textWidth = paint.measureText(text)
            val tx = if (side == 0) 4 * dp else width - textWidth - 4 * dp
            val ty = maxOf(py - 16 * dp, nextY[side])
            nextY[side] = ty + 14 * dp
            canvas.drawLine(px, py, if (side == 0) tx + textWidth else tx, ty, paint)
            canvas.drawCircle(px, py, 2 * dp, paint)
            canvas.drawText(text, tx, ty, paint)
        }
    }
}
