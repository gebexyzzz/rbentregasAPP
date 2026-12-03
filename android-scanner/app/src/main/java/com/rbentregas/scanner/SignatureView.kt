package com.rbentregas.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View

class SignatureView(context: Context) : View(context) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; strokeWidth = 5f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    var hasSignature = false
        private set

    init { setBackgroundColor(Color.WHITE); minimumHeight = 190 }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 190)
    }
    override fun onDraw(canvas: Canvas) { super.onDraw(canvas); canvas.drawPath(path, paint) }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { path.moveTo(event.x, event.y); return true }
            MotionEvent.ACTION_MOVE -> { path.lineTo(event.x, event.y); hasSignature = true; invalidate(); return true }
            MotionEvent.ACTION_UP -> { path.lineTo(event.x, event.y); hasSignature = true; invalidate(); return true }
        }
        return true
    }
    fun clear() { path.reset(); hasSignature = false; invalidate() }
    fun snapshot(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap); canvas.drawColor(Color.WHITE); canvas.drawPath(path, paint)
    }
}
