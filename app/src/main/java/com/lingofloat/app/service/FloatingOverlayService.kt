package com.lingofloat.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.lingofloat.app.MainActivity
import com.lingofloat.app.R
import com.lingofloat.app.data.ImproveResult
import com.lingofloat.app.data.LingoApiClient
import com.lingofloat.app.data.LingoPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: LingoPreferences
    private val apiClient = LingoApiClient()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var bubbleView: FrameLayout? = null
    private var bubbleIconView: ImageView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var activeRequestJob: Job? = null

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        applyBubbleAppearance()
    }

    private var currentOriginalText: String = ""
    private var canReplaceDirectly: Boolean = false

    // Minimal pill UI references
    private var pillCard: LinearLayout? = null
    private var loadingBar: ProgressBar? = null
    private var statusTextView: TextView? = null
    private var retryBtn: Button? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = LingoPreferences(this)

        createNotificationChannel()
        startForegroundCompat()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        if (!LingoAccessibilityService.isConnected.value) {
            Toast.makeText(
                this,
                "Enable LingoFloat Accessibility service so the icon appears in input boxes",
                Toast.LENGTH_LONG
            ).show()
        }

        createFloatingBubble()
        prefs.registerListener(prefChangeListener)
        observeInputVisibility()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        prefs.unregisterListener(prefChangeListener)
        activeRequestJob?.cancel()
        serviceScope.cancel()
        removePanel()
        removeBubble()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun observeInputVisibility() {
        serviceScope.launch {
            LingoAccessibilityService.isInputActive.collectLatest { isActive ->
                updateBubbleVisibility(isActive)
            }
        }
    }

    private fun updateBubbleVisibility(inputActive: Boolean) {
        val shouldShow = inputActive && panelView == null
        bubbleView?.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "LingoFloat Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the floating writing assistant active"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sparkle)
            .setContentTitle("LingoFloat is active")
            .setContentText("Floating button appears when an input box is open")
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .setOngoing(true)
            .build()
    }

    private fun createFloatingBubble() {
        if (bubbleView != null) return

        val sizePx = dp(prefs.bubbleSize.dpValue)
        val idleAlpha = prefs.bubbleOpacity.alphaValue
        val iconPadding = (sizePx * 0.25f).toInt()
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_sparkle)
            setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
        }
        val container = FrameLayout(this).apply {
            alpha = idleAlpha
            visibility = if (LingoAccessibilityService.isInputActive.value) View.VISIBLE else View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#4F46E5"))
                setStroke(dp(1), Color.parseColor("#A5B4FC"))
            }
            elevation = dp(6).toFloat()
            addView(icon, FrameLayout.LayoutParams(sizePx, sizePx))
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.bubbleX
            y = prefs.bubbleY
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var startRawX = 0f
        var startRawY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    startRawX = event.rawX
                    startRawY = event.rawY
                    moved = false
                    container.alpha = ACTIVE_BUBBLE_ALPHA
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startRawX).toInt()
                    val dy = (event.rawY - startRawY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                    }
                    if (moved) {
                        params.x = (startX + dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(dp(24))
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    container.alpha = prefs.bubbleOpacity.alphaValue
                    if (moved) {
                        prefs.bubbleX = params.x
                        prefs.bubbleY = params.y
                    } else {
                        onBubbleTapped()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    container.alpha = prefs.bubbleOpacity.alphaValue
                    false
                }

                else -> false
            }
        }

        bubbleView = container
        bubbleIconView = icon
        bubbleParams = params
        windowManager.addView(container, params)
    }

    private fun applyBubbleAppearance() {
        val container = bubbleView ?: return
        val params = bubbleParams ?: return
        val sizePx = dp(prefs.bubbleSize.dpValue)
        val iconPadding = (sizePx * 0.25f).toInt()

        container.alpha = prefs.bubbleOpacity.alphaValue
        bubbleIconView?.let { icon ->
            icon.setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
            icon.layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
        }
        params.width = sizePx
        params.height = sizePx
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun removeBubble() {
        bubbleView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleView = null
        bubbleIconView = null
        bubbleParams = null
    }

    private fun onBubbleTapped() {
        if (panelView != null) {
            removePanel()
            return
        }

        val accessibility = LingoAccessibilityService.instance
        if (accessibility == null) {
            Toast.makeText(this, "Enable LingoFloat Accessibility service", Toast.LENGTH_SHORT).show()
            return
        }

        val activeInput = accessibility.readActiveInputText()
        if (activeInput.isProtected) {
            Toast.makeText(this, "Password fields are ignored.", Toast.LENGTH_SHORT).show()
            return
        }

        val text = activeInput.text.trim()
        if (text.isEmpty()) {
            Toast.makeText(this, "Type something in the input box first.", Toast.LENGTH_SHORT).show()
            return
        }

        currentOriginalText = text
        canReplaceDirectly = activeInput.canReplace

        showMinimalStatusPill()
        triggerImproveAndReplace()
    }

    private fun showMinimalStatusPill() {
        if (panelView != null) return

        bubbleView?.visibility = View.GONE

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(10), dp(10))
            background = roundedBox("#FAF9F5", "#E6DFD8", 24)
            elevation = dp(10).toFloat()
        }

        loadingBar = ProgressBar(this, null, android.R.attr.progressBarStyleSmall).apply {
            visibility = View.VISIBLE
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(10)
            }
        }

        statusTextView = TextView(this).apply {
            text = "Improving..."
            setTextColor(Color.parseColor("#1E293B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginEnd = dp(8)
            }
        }

        retryBtn = Button(this, null, 0).apply {
            text = "Retry"
            isAllCaps = false
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = roundedBox("#4F46E5", "#4F46E5", 16)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { triggerImproveAndReplace() }
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { removePanel() }
        }

        card.addView(loadingBar)
        card.addView(statusTextView)
        card.addView(retryBtn)
        card.addView(closeBtn)

        val screenWidth = resources.displayMetrics.widthPixels
        val pillWidth = minOf((screenWidth * 0.88f).toInt(), dp(340))

        val panelParams = WindowManager.LayoutParams(
            pillWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(68)
        }

        pillCard = card
        panelView = card
        windowManager.addView(card, panelParams)
    }

    private fun removePanel() {
        activeRequestJob?.cancel()
        panelView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        panelView = null
        pillCard = null
        loadingBar = null
        statusTextView = null
        retryBtn = null
        updateBubbleVisibility(LingoAccessibilityService.isInputActive.value)
    }

    private fun triggerImproveAndReplace() {
        activeRequestJob?.cancel()
        showLoadingState()

        val style = prefs.defaultStyle

        activeRequestJob = serviceScope.launch {
            val result = apiClient.improveText(
                baseUrl = prefs.backendUrl,
                text = currentOriginalText,
                style = style
            )

            when (result) {
                is ImproveResult.Success -> {
                    val wordCount = currentOriginalText
                        .split(Regex("\\s+"))
                        .count { it.isNotBlank() }
                    prefs.recordImprovement(wordCount)

                    val replaced = canReplaceDirectly &&
                        LingoAccessibilityService.instance?.replaceActiveInputText(result.improvedText) == true

                    if (!replaced) {
                        copyToClipboard(result.improvedText)
                        Toast.makeText(
                            this@FloatingOverlayService,
                            "Copied — paste in input box",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    removePanel()
                }

                is ImproveResult.Error -> {
                    showErrorState(result.message)
                }
            }
        }
    }

    private fun showLoadingState() {
        pillCard?.background = roundedBox("#FAF9F5", "#E6DFD8", 24)
        loadingBar?.visibility = View.VISIBLE
        statusTextView?.setTextColor(Color.parseColor("#141413"))
        statusTextView?.text = "Improving..."
        retryBtn?.visibility = View.GONE
    }

    private fun showErrorState(message: String) {
        pillCard?.background = roundedBox("#FEF2F2", "#FECACA", 24)
        loadingBar?.visibility = View.GONE
        statusTextView?.setTextColor(Color.parseColor("#C64545"))
        statusTextView?.text = message
        retryBtn?.visibility = View.VISIBLE
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("LingoFloat", text))
    }

    private fun roundedBox(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    companion object {
        private const val CHANNEL_ID = "lingofloat_overlay"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.lingofloat.app.ACTION_STOP"
        private const val ACTIVE_BUBBLE_ALPHA = 0.90f

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}
