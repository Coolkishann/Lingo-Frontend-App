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
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.lingofloat.app.MainActivity
import com.lingofloat.app.R
import com.lingofloat.app.data.ImproveResult
import com.lingofloat.app.data.LingoApiClient
import com.lingofloat.app.data.LingoPreferences
import com.lingofloat.app.data.WritingStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: LingoPreferences
    private val apiClient = LingoApiClient()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var activeRequestJob: Job? = null

    private var currentOriginalText: String = ""
    private var currentImprovedText: String = ""
    private var canReplaceDirectly: Boolean = false
    private var selectedStyle: WritingStyle = WritingStyle.IMPROVE

    // Panel UI references
    private var originalTextView: TextView? = null
    private var useClipboardBtn: TextView? = null
    private var resultTextView: TextView? = null
    private var resultContainer: LinearLayout? = null
    private var loadingBar: ProgressBar? = null
    private var replaceBtn: Button? = null
    private var copyBtn: Button? = null
    private var regenerateBtn: Button? = null
    private val styleChipViews = mutableMapOf<WritingStyle, TextView>()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = LingoPreferences(this)
        selectedStyle = prefs.defaultStyle

        createNotificationChannel()
        startForegroundCompat()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        showFloatingBubble()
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
        activeRequestJob?.cancel()
        serviceScope.cancel()
        removePanel()
        removeBubble()
        _isRunning.value = false
        super.onDestroy()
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
            .setContentText("Tap the floating button anytime to improve English")
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .setOngoing(true)
            .build()
    }

    private fun showFloatingBubble() {
        if (bubbleView != null) return

        val sizePx = dp(52)
        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#4F46E5"))
                setStroke(dp(1), Color.parseColor("#818CF8"))
            }
            elevation = dp(8).toFloat()
            val icon = ImageView(context).apply {
                setImageResource(R.drawable.ic_sparkle)
                setPadding(dp(13), dp(13), dp(13), dp(13))
            }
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
                    if (moved) {
                        prefs.bubbleX = params.x
                        prefs.bubbleY = params.y
                    } else {
                        onBubbleTapped()
                    }
                    true
                }

                else -> false
            }
        }

        bubbleView = container
        bubbleParams = params
        windowManager.addView(container, params)
    }

    private fun removeBubble() {
        bubbleView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleView = null
        bubbleParams = null
    }

    private fun onBubbleTapped() {
        if (panelView != null) {
            removePanel()
            return
        }

        selectedStyle = prefs.defaultStyle
        val accessibility = LingoAccessibilityService.instance
        val activeInput = accessibility?.readActiveInputText()

        if (activeInput?.isProtected == true) {
            Toast.makeText(this, "Password fields are protected and ignored.", Toast.LENGTH_SHORT).show()
            return
        }

        currentOriginalText = activeInput?.text?.trim().orEmpty()
        canReplaceDirectly = activeInput?.canReplace == true && currentOriginalText.isNotEmpty()
        currentImprovedText = ""

        showPanel()

        if (currentOriginalText.isNotEmpty()) {
            triggerImprove()
        } else {
            showEmptyInputState()
        }
    }

    private fun showPanel() {
        if (panelView != null) return

        val screenWidth = resources.displayMetrics.widthPixels
        val panelWidth = minOf((screenWidth * 0.92f).toInt(), dp(380))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E2E8F0"))
            }
            elevation = dp(14).toFloat()
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(this).apply {
            text = "LingoFloat"
            setTextColor(Color.parseColor("#1E1B4B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(10), dp(4), dp(6), dp(4))
            setOnClickListener { removePanel() }
        }
        header.addView(titleView)
        header.addView(closeBtn)
        card.addView(header)

        // Original text box
        val originalContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBox("#F8FAFC", "#E2E8F0", 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        val origLabel = TextView(this).apply {
            text = "ORIGINAL"
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
        }
        originalTextView = TextView(this).apply {
            text = currentOriginalText.ifEmpty { "No text detected in active field." }
            setTextColor(Color.parseColor("#334155"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        }
        useClipboardBtn = TextView(this).apply {
            text = "Use Clipboard Text"
            setTextColor(Color.parseColor("#4F46E5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, 0)
            visibility = if (currentOriginalText.isEmpty()) View.VISIBLE else View.GONE
            setOnClickListener { loadFromClipboardAndImprove() }
        }
        originalContainer.addView(origLabel)
        originalContainer.addView(originalTextView)
        originalContainer.addView(useClipboardBtn)
        card.addView(originalContainer)

        // Style selector chips
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        styleChipViews.clear()
        WritingStyle.entries.forEach { style ->
            val chip = TextView(this).apply {
                text = style.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    selectedStyle = style
                    updateChipSelection()
                    if (currentOriginalText.isNotEmpty()) {
                        triggerImprove()
                    }
                }
            }
            styleChipViews[style] = chip
            chipRow.addView(chip)
        }
        updateChipSelection()
        chipScroll.addView(chipRow)
        card.addView(chipScroll)

        // Result box
        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundedBox("#EEF2FF", "#C7D2FE", 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        val resultLabel = TextView(this).apply {
            text = "IMPROVED ENGLISH"
            setTextColor(Color.parseColor("#4338CA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
        }
        loadingBar = ProgressBar(this, null, android.R.attr.progressBarStyleSmall).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val resultScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        resultTextView = TextView(this).apply {
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 6
        }
        resultScroll.addView(resultTextView)
        resultContainer?.addView(resultLabel)
        resultContainer?.addView(loadingBar)
        resultContainer?.addView(resultScroll)
        card.addView(resultContainer)

        // Action buttons
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }

        regenerateBtn = createActionButton("Retry", isPrimary = false) {
            if (currentOriginalText.isNotEmpty()) {
                triggerImprove()
            } else {
                loadFromClipboardAndImprove()
            }
        }
        copyBtn = createActionButton("Copy", isPrimary = false) {
            if (currentImprovedText.isNotEmpty()) {
                copyToClipboard(currentImprovedText)
                Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        }
        replaceBtn = createActionButton("Replace", isPrimary = true) {
            onReplaceClicked()
        }

        actionsRow.addView(regenerateBtn)
        actionsRow.addView(copyBtn)
        actionsRow.addView(replaceBtn)
        card.addView(actionsRow)

        val panelParams = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
        }

        panelView = card
        windowManager.addView(card, panelParams)
    }

    private fun removePanel() {
        activeRequestJob?.cancel()
        panelView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        panelView = null
        styleChipViews.clear()
    }

    private fun createActionButton(
        label: String,
        isPrimary: Boolean,
        onClick: () -> Unit
    ): Button {
        return Button(this, null, 0).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            if (isPrimary) {
                setTextColor(Color.WHITE)
                background = roundedBox("#4F46E5", "#4F46E5", 10)
            } else {
                setTextColor(Color.parseColor("#334155"))
                background = roundedBox("#F1F5F9", "#CBD5E1", 10)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun updateChipSelection() {
        styleChipViews.forEach { (style, view) ->
            val selected = style == selectedStyle
            view.setTextColor(
                if (selected) Color.WHITE else Color.parseColor("#3730A3")
            )
            view.background = roundedBox(
                fillHex = if (selected) "#4F46E5" else "#EEF2FF",
                strokeHex = if (selected) "#4F46E5" else "#C7D2FE",
                radiusDp = 20
            )
        }
    }

    private fun loadFromClipboardAndImprove() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        if (clipText.isEmpty()) {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            return
        }
        currentOriginalText = clipText
        canReplaceDirectly = false
        originalTextView?.text = currentOriginalText
        useClipboardBtn?.visibility = View.GONE
        triggerImprove()
    }

    private fun showEmptyInputState() {
        loadingBar?.visibility = View.GONE
        resultContainer?.background = roundedBox("#F8FAFC", "#E2E8F0", 12)
        resultTextView?.setTextColor(Color.parseColor("#64748B"))
        resultTextView?.text = if (LingoAccessibilityService.instance == null) {
            "Accessibility service is off. Enable it in LingoFloat or tap 'Use Clipboard Text' above."
        } else {
            "Tap inside a text box with text first, or tap 'Use Clipboard Text' above."
        }
        setActionButtonsEnabled(hasResult = false)
    }

    private fun triggerImprove() {
        activeRequestJob?.cancel()
        currentImprovedText = ""
        loadingBar?.visibility = View.VISIBLE
        resultContainer?.background = roundedBox("#EEF2FF", "#C7D2FE", 12)
        resultTextView?.setTextColor(Color.parseColor("#475569"))
        resultTextView?.text = "Improving with AI..."
        setActionButtonsEnabled(hasResult = false)

        activeRequestJob = serviceScope.launch {
            val result = apiClient.improveText(
                baseUrl = prefs.backendUrl,
                text = currentOriginalText,
                style = selectedStyle
            )
            loadingBar?.visibility = View.GONE

            when (result) {
                is ImproveResult.Success -> {
                    currentImprovedText = result.improvedText
                    resultContainer?.background = roundedBox("#F0FDF4", "#BBF7D0", 12)
                    resultTextView?.setTextColor(Color.parseColor("#0F172A"))
                    resultTextView?.text = currentImprovedText
                    setActionButtonsEnabled(hasResult = true)
                }

                is ImproveResult.Error -> {
                    currentImprovedText = ""
                    resultContainer?.background = roundedBox("#FEF2F2", "#FECACA", 12)
                    resultTextView?.setTextColor(Color.parseColor("#B91C1C"))
                    resultTextView?.text = result.message
                    setActionButtonsEnabled(hasResult = false)
                }
            }
        }
    }

    private fun setActionButtonsEnabled(hasResult: Boolean) {
        copyBtn?.isEnabled = hasResult
        copyBtn?.alpha = if (hasResult) 1f else 0.45f
        replaceBtn?.isEnabled = hasResult
        replaceBtn?.alpha = if (hasResult) 1f else 0.45f
    }

    private fun onReplaceClicked() {
        if (currentImprovedText.isEmpty()) return

        val replaced = if (canReplaceDirectly) {
            LingoAccessibilityService.instance?.replaceActiveInputText(currentImprovedText) == true
        } else {
            false
        }

        if (replaced) {
            Toast.makeText(this, "Text replaced", Toast.LENGTH_SHORT).show()
            removePanel()
        } else {
            copyToClipboard(currentImprovedText)
            Toast.makeText(
                this,
                "Direct replace unavailable — copied to clipboard for Gboard paste",
                Toast.LENGTH_LONG
            ).show()
            removePanel()
        }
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
