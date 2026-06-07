package com.rokid.strava.glasses

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

class DashboardCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var distance = 0f
    private var distanceUnit = "km"
    private var time = "--:--"
    private var paceOrSpeed = "--:--"
    private var paceOrSpeedUnit = ""
    private var isRunning = true
    private var isConnected = false

    // Strava branding orange and high contrast white/greys on pure black background
    private val colorStravaOrange = 0xFFFF5722.toInt()
    private val colorPureWhite = 0xFFFFFFFF.toInt()
    private val colorDimOrange = 0xFF551D00.toInt()
    private val colorMutedGray = 0xFF888888.toInt()
    private val colorDarkGray = 0xFF222222.toInt()

    private val paint = Paint().apply {
        isAntiAlias = true
    }

    private val rectF = RectF()

    fun updateMetrics(
        distance: Float,
        distanceUnit: String,
        time: String,
        paceOrSpeed: String,
        paceOrSpeedUnit: String,
        isRunning: Boolean,
        isConnected: Boolean
    ) {
        this.distance = distance
        this.distanceUnit = distanceUnit
        this.time = time
        this.paceOrSpeed = paceOrSpeed
        this.paceOrSpeedUnit = paceOrSpeedUnit
        this.isRunning = isRunning
        this.isConnected = isConnected
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val width = width.toFloat()
        val height = height.toFloat()
        
        val yCenter = height / 2.0f
        
        // Horizontal centers for Left, Middle, and Right segments (width 480)
        val xLeft = width * 0.25f
        val xMiddle = width * 0.50f
        val xRight = width * 0.75f

        // Draw pitch-black background for energy-saving & transparency
        canvas.drawColor(0xFF000000.toInt())

        // ------------------ HEADER / STATUS ------------------
        // Draw connection dot indicator
        paint.style = Paint.Style.FILL
        paint.color = if (isConnected) 0xFF00FF00.toInt() else 0xFFFF0000.toInt()
        canvas.drawCircle(35f, 40f, 6f, paint)

        // Draw CONNECTION status text
        paint.textSize = 14f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.LEFT
        paint.color = if (isConnected) colorPureWhite else colorMutedGray
        canvas.drawText(
            if (isConnected) "CONNECTED" else "WAITING FOR PHONE...",
            50f, 45f, paint
        )

        // Draw Activity Type Indicator on the right (RUN or RIDE)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = colorStravaOrange
        paint.textSize = 14f
        val activityTypeText = if (isRunning) "STRAVA RUN" else "STRAVA RIDE"
        canvas.drawText(activityTypeText, width - 35f, 45f, paint)

        // Draw a thin horizontal divider line below header
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = colorDarkGray
        canvas.drawLine(35f, 65f, width - 35f, 65f, paint)

        // ------------------ CENTER SECTION: Time/Duration ------------------
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        
        // Label: ELAPSED TIME
        paint.textSize = 11f
        paint.typeface = Typeface.DEFAULT
        paint.color = colorMutedGray
        canvas.drawText("ELAPSED TIME", xMiddle, yCenter - 75f, paint)

        // Large Digital Clock
        paint.textSize = 64f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.color = colorPureWhite
        canvas.drawText(time, xMiddle, yCenter - 15f, paint)

        // ------------------ BOTTOM SECTION: Splits (Distance & Pace) ------------------
        // Draw vertical divider between Distance (left) and Pace (right)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = colorDarkGray
        canvas.drawLine(xMiddle, yCenter + 25f, xMiddle, yCenter + 125f, paint)

        // Left split: DISTANCE
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        
        // Label: DISTANCE
        paint.textSize = 11f
        paint.typeface = Typeface.DEFAULT
        paint.color = colorMutedGray
        canvas.drawText("DISTANCE", xLeft, yCenter + 45f, paint)

        // Distance value (e.g. 5.42)
        paint.textSize = 36f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = colorStravaOrange
        val distText = String.format(java.util.Locale.US, "%.2f", distance)
        canvas.drawText(distText, xLeft, yCenter + 90f, paint)

        // Distance unit (e.g. km or mi)
        paint.textSize = 12f
        paint.typeface = Typeface.DEFAULT
        paint.color = colorPureWhite
        canvas.drawText(distanceUnit.uppercase(java.util.Locale.US), xLeft, yCenter + 115f, paint)

        // Right split: PACE or SPEED
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        
        // Label: PACE or SPEED
        paint.textSize = 11f
        paint.typeface = Typeface.DEFAULT
        paint.color = colorMutedGray
        val paceLabel = if (isRunning) "PACE" else "SPEED"
        canvas.drawText(paceLabel, xRight, yCenter + 45f, paint)

        // Pace value (e.g. 5:15 or 25.4)
        paint.textSize = 36f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = colorStravaOrange
        canvas.drawText(paceOrSpeed, xRight, yCenter + 90f, paint)

        // Pace unit (e.g. /km, /mi, km/h, mph)
        paint.textSize = 12f
        paint.typeface = Typeface.DEFAULT
        paint.color = colorPureWhite
        canvas.drawText(paceOrSpeedUnit, xRight, yCenter + 115f, paint)

        // ------------------ FOOTER / DECORATION ------------------
        // Bottom athletic styling bars
        paint.style = Paint.Style.FILL
        paint.color = colorDimOrange
        rectF.set(35f, height - 35f, width - 35f, height - 31f)
        canvas.drawRoundRect(rectF, 2f, 2f, paint)

        // Active highlight highlight bar
        paint.color = colorStravaOrange
        val barActiveWidth = if (isConnected) width - 70f else (width - 70f) * 0.2f
        rectF.set(35f, height - 35f, 35f + barActiveWidth, height - 31f)
        canvas.drawRoundRect(rectF, 2f, 2f, paint)
    }
}
