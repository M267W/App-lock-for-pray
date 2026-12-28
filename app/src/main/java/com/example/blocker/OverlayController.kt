package com.example.blocker

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.AppLanguage
import com.example.data.AppThemeOption
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.SalahLockRepository
import com.example.service.PrayerMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Displays a calm, full-screen TYPE_APPLICATION_OVERLAY window ONLY while a blocked app
 * is in the foreground.
 *
 * - Back and Home always work and return the user to the home screen (keeping apps blocked).
 * - Never covers lock screen or incoming calls (no FLAG_SHOW_WHEN_LOCKED).
 * - Shows ONLY "I swear I prayed" and "Go to Home". Phone/Dialer remains unblocked.
 */
class OverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val repository = SalahLockRepository(context.applicationContext)
    private val scope = CoroutineScope(Dispatchers.Main)

    private val stateLock = Any()
    private var requestSeq: Long = 0L
    @Volatile
    private var visibleRequested: Boolean = false
    private var requestedPendingId: String? = null
    private var requestedTheme: AppThemeOption? = null
    private var requestedLang: AppLanguage? = null

    private var overlayView: View? = null
    private var currentPending: PendingPrayerState? = null
    private var currentTheme: AppThemeOption? = null
    private var currentLang: AppLanguage? = null
    private var prayerNameView: TextView? = null
    private var promptView: TextView? = null
    private var confirmButton: Button? = null
    private var homeButton: Button? = null

    fun show(pending: PendingPrayerState): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        val desiredTheme = repository.prefs.getThemeFast()
        val desiredLang = repository.prefs.getLanguageFast()
        val seq: Long
        synchronized(stateLock) {
            // Fast path: overlay is already showing (or queued) for the exact same state.
            if (visibleRequested &&
                requestedPendingId == pending.uniqueId &&
                requestedTheme == desiredTheme &&
                requestedLang == desiredLang
            ) {
                return true
            }
            seq = ++requestSeq
            visibleRequested = true
            requestedPendingId = pending.uniqueId
            requestedTheme = desiredTheme
            requestedLang = desiredLang
        }

        mainHandler.post {
            synchronized(stateLock) {
                if (seq != requestSeq) return@post
            }
            if (overlayView != null && currentTheme == desiredTheme && currentLang == desiredLang) {
                if (currentPending?.uniqueId != pending.uniqueId) {
                    currentPending = pending
                    bindTexts(pending, desiredLang)
                    confirmButton?.isEnabled = true
                }
                return@post
            }
            if (overlayView != null) {
                removeOverlayImmediate()
            }
            currentPending = pending
            currentTheme = desiredTheme
            currentLang = desiredLang
            val view = buildOverlayView(pending, desiredTheme, desiredLang)
            val params = buildWindowParams()
            try {
                windowManager.addView(view, params)
                overlayView = view
                view.requestFocus()
            } catch (_: Exception) {
                overlayView = null
                currentPending = null
                currentTheme = null
                currentLang = null
                synchronized(stateLock) {
                    if (seq == requestSeq) {
                        visibleRequested = false
                        requestedPendingId = null
                        requestedTheme = null
                        requestedLang = null
                    }
                }
            }
        }
        return true
    }

    fun hide() {
        val seq: Long
        synchronized(stateLock) {
            if (!visibleRequested && overlayView == null) return
            seq = ++requestSeq
            visibleRequested = false
            requestedPendingId = null
            requestedTheme = null
            requestedLang = null
        }
        mainHandler.post {
            synchronized(stateLock) {
                if (seq != requestSeq) return@post
            }
            removeOverlayImmediate()
        }
    }

    private fun removeOverlayImmediate() {
        val view = overlayView ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
        currentPending = null
        currentTheme = null
        currentLang = null
        prayerNameView = null
        promptView = null
        confirmButton = null
        homeButton = null
    }

    fun isShowing(): Boolean = visibleRequested || overlayView != null

    private fun goToHome() {
        // Clear eviction state, hide the overlay immediately, and send the user to the real Home screen.
        AppBlockerAccessibilityService.clearEvictionGrace()
        hide()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(homeIntent) }
    }

    private fun buildWindowParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.CENTER
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun buildOverlayView(
        pending: PendingPrayerState,
        theme: AppThemeOption,
        lang: AppLanguage,
    ): View {
        val localized = LocaleHelper.wrapContext(context, lang)
        val isRtl = LocaleHelper.isRtl(lang, context)
        val isArabic = LocaleHelper.isArabicScript(lang, context)
        val fontRes = if (isArabic) R.font.noto_sans_arabic else R.font.plus_jakarta_sans
        val typeface = runCatching { ResourcesCompat.getFont(localized, fontRes) }.getOrNull() ?: Typeface.DEFAULT

        val primaryColor = theme.primaryHex.toInt()
        val primaryMidColor = theme.primaryMidHex.toInt()
        val deepColor = theme.deepHex.toInt()
        val containerColor = theme.containerHex.toInt()
        val surfaceVariantColor = theme.surfaceVariantHex.toInt()
        val backgroundColor = theme.backgroundHex.toInt()
        val inkColor = theme.inkHex.toInt()
        val outlineColor = theme.outlineHex.toInt()

        val rootBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(containerColor, backgroundColor, surfaceVariantColor),
        )

        val root = object : FrameLayout(localized) {
            private var backCallback: OnBackInvokedCallback? = null

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                applyImmersiveSystemBars(this)
                updateEdgeGestureExclusions(this)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val dispatcher = findOnBackInvokedDispatcher() ?: return
                    // Disable Back gesture completely; only "Go to Home" or "I swear I prayed" exits.
                    val callback = OnBackInvokedCallback { /* consume and do nothing */ }
                    backCallback = callback
                    runCatching {
                        dispatcher.registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                            callback,
                        )
                    }
                }
                post { requestFocus() }
            }

            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                updateEdgeGestureExclusions(this)
            }

            override fun onDetachedFromWindow() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val callback = backCallback
                    if (callback != null) {
                        runCatching { findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback) }
                        backCallback = null
                    }
                }
                super.onDetachedFromWindow()
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                // Disable Back, Home, Recents, and all app/navigation/system shortcut keys reaching this overlay.
                // Only on-screen taps on "Go to Home" and "I swear I prayed" are allowed.
                if (event.isMetaPressed || event.isCtrlPressed || event.isAltPressed) {
                    return true
                }
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_HOME,
                    KeyEvent.KEYCODE_ESCAPE,
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_SEARCH,
                    KeyEvent.KEYCODE_APP_SWITCH,
                    KeyEvent.KEYCODE_ALL_APPS,
                    KeyEvent.KEYCODE_ASSIST,
                    KeyEvent.KEYCODE_VOICE_ASSIST,
                    KeyEvent.KEYCODE_SETTINGS,
                    KeyEvent.KEYCODE_NOTIFICATION,
                    KeyEvent.KEYCODE_EXPLORER,
                    KeyEvent.KEYCODE_ENVELOPE,
                    KeyEvent.KEYCODE_CAMERA,
                    KeyEvent.KEYCODE_CONTACTS,
                    KeyEvent.KEYCODE_CALENDAR,
                    KeyEvent.KEYCODE_CALCULATOR,
                    KeyEvent.KEYCODE_MUSIC,
                    KeyEvent.KEYCODE_BOOKMARK,
                    KeyEvent.KEYCODE_SYM,
                    KeyEvent.KEYCODE_TAB,
                    -> return true
                }
                return super.dispatchKeyEvent(event)
            }

            override fun onTouchEvent(event: MotionEvent?): Boolean {
                // Consume all background touches so nothing reaches the blocked app behind the overlay.
                return true
            }

            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (hasWindowFocus) {
                    applyImmersiveSystemBars(this)
                    updateEdgeGestureExclusions(this)
                    requestFocus()
                }
            }
        }.apply {
            contentDescription = OVERLAY_TAG
            layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = rootBg
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }

        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(theme.surfaceHex.toInt())
            setStroke(dp(1), outlineColor)
        }

        val card = LinearLayout(localized).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardBg
            elevation = dp(8).toFloat()
            setPadding(dp(26), dp(36), dp(26), dp(30))
        }

        val prayerTv = TextView(localized).apply {
            textSize = 38f
            setTextColor(deepColor)
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            letterSpacing = if (isArabic) 0f else -0.02f
        }
        prayerNameView = prayerTv

        val promptTv = TextView(localized).apply {
            textSize = 19f
            setTextColor(inkColor)
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.NORMAL)
            setLineSpacing(dp(6).toFloat(), 1.1f)
            setPadding(0, dp(14), 0, dp(32))
        }
        promptView = promptTv

        val confirmBg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(deepColor, primaryColor, primaryMidColor),
        ).apply {
            cornerRadius = dp(16).toFloat()
        }

        val btn = Button(localized).apply {
            isAllCaps = false
            textSize = 18f
            setTextColor(Color.WHITE)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = confirmBg
            elevation = dp(4).toFloat()
            minHeight = dp(58)
            minimumHeight = dp(58)
            setPadding(dp(24), dp(14), dp(24), dp(14))
            setOnClickListener {
                val active = currentPending ?: return@setOnClickListener
                isEnabled = false
                scope.launch {
                    val nextDue = withContext(Dispatchers.IO) {
                        repository.confirmPrayer(active)
                    }
                    PrayerMonitorService.startOrRefresh(context.applicationContext)
                    if (nextDue != null) {
                        currentPending = nextDue
                        synchronized(stateLock) {
                            if (visibleRequested) {
                                requestedPendingId = nextDue.uniqueId
                            }
                        }
                        bindTexts(nextDue, currentLang ?: repository.prefs.getLanguageFast())
                        isEnabled = true
                    } else {
                        AppBlockerAccessibilityService.clearEvictionGrace()
                        hide()
                    }
                }
            }
        }
        confirmButton = btn

        val homeBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(containerColor)
            setStroke(dp(1), outlineColor)
        }

        val homeBtn = Button(localized).apply {
            isAllCaps = false
            textSize = 16f
            setTextColor(deepColor)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = homeBg
            minHeight = dp(52)
            minimumHeight = dp(52)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setOnClickListener { goToHome() }
        }
        homeButton = homeBtn

        card.addView(
            prayerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            promptTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            btn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        card.addView(
            homeBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(14)
            },
        )

        root.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.CENTER
                leftMargin = dp(24)
                rightMargin = dp(24)
            },
        )

        bindTexts(pending, lang)
        return root
    }

    private fun bindTexts(pending: PendingPrayerState, lang: AppLanguage) {
        val localized = LocaleHelper.wrapContext(context, lang)
        prayerNameView?.text = localized.getString(pending.prayer.labelRes)
        promptView?.text = localized.getString(R.string.overlay_swear_prompt)
        confirmButton?.text = localized.getString(R.string.overlay_swear_button)
        homeButton?.text = localized.getString(R.string.overlay_go_home)
    }

    private fun applyImmersiveSystemBars(view: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                view.windowInsetsController?.apply {
                    systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsets.Type.systemBars())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            view.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        }
    }

    private fun updateEdgeGestureExclusions(view: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) return
            // Android allows up to 200dp of vertical exclusion per side edge to suppress Back swipes.
            val edgeWidth = dp(48).coerceAtMost(w / 4)
            val maxBand = dp(200).coerceAtMost(h)
            val top = ((h - maxBand) / 2).coerceAtLeast(0)
            val bottom = (top + maxBand).coerceAtMost(h)
            runCatching {
                view.systemGestureExclusionRects = listOf(
                    Rect(0, top, edgeWidth, bottom),
                    Rect((w - edgeWidth).coerceAtLeast(0), top, w, bottom),
                )
            }
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()

    companion object {
        const val OVERLAY_TAG = "salah_lock_overlay_window"

        @Volatile
        private var instance: OverlayController? = null

        fun getInstance(context: Context): OverlayController =
            instance ?: synchronized(this) {
                instance ?: OverlayController(context.applicationContext).also { instance = it }
            }
    }
}
