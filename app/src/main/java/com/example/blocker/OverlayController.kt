package com.example.blocker

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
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
 * - Includes "Go to Home" and "Open Phone" buttons alongside "I swear I prayed".
 */
class OverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val repository = SalahLockRepository(context.applicationContext)
    private val scope = CoroutineScope(Dispatchers.Main)

    private var overlayView: View? = null
    private var currentPending: PendingPrayerState? = null
    private var currentTheme: AppThemeOption? = null
    private var prayerNameView: TextView? = null
    private var promptView: TextView? = null
    private var confirmButton: Button? = null
    private var homeButton: Button? = null
    private var phoneButton: Button? = null

    fun show(pending: PendingPrayerState): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        val desiredTheme = repository.prefs.getThemeFast()
        mainHandler.post {
            if (overlayView != null && currentTheme == desiredTheme) {
                currentPending = pending
                bindTexts(pending)
                return@post
            }
            if (overlayView != null) {
                removeOverlayImmediate()
            }
            currentPending = pending
            currentTheme = desiredTheme
            val view = buildOverlayView(pending, desiredTheme)
            val params = buildWindowParams()
            try {
                windowManager.addView(view, params)
                overlayView = view
            } catch (_: Exception) {
                overlayView = null
            }
        }
        return true
    }

    fun hide() {
        mainHandler.post {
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
        prayerNameView = null
        promptView = null
        confirmButton = null
        homeButton = null
        phoneButton = null
    }

    fun isShowing(): Boolean = overlayView != null

    private fun goToHome() {
        removeOverlayImmediate()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        runCatching { context.startActivity(homeIntent) }
    }

    private fun openPhoneDialer() {
        removeOverlayImmediate()
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(dialIntent) }
    }

    private fun buildWindowParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        // Intentionally NO FLAG_SHOW_WHEN_LOCKED and NO FLAG_LAYOUT_NO_LIMITS so
        // incoming calls, lock screen, system bars, and gestures are never obstructed.
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun buildOverlayView(pending: PendingPrayerState, theme: AppThemeOption): View {
        val lang = repository.prefs.getLanguageFast()
        val localized = LocaleHelper.wrapContext(context, lang)
        val isRtl = LocaleHelper.isRtl(lang, context)
        val isArabic = LocaleHelper.isArabicScript(lang, context)
        val fontRes = if (isArabic) R.font.noto_sans_arabic else R.font.plus_jakarta_sans
        val typeface = runCatching { ResourcesCompat.getFont(localized, fontRes) }.getOrNull() ?: Typeface.DEFAULT

        val primaryColor = theme.primaryHex.toInt()
        val containerColor = theme.containerHex.toInt()
        val bgLight = Color.parseColor("#F7F8F7")
        val inkDark = Color.parseColor("#1A1E1C")

        val root = object : FrameLayout(localized) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                // Pressing Back hides the overlay and returns straight to Home; apps stay blocked.
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    goToHome()
                    return true
                }
                // Never swallow HOME or APP_SWITCH keys/gestures.
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            contentDescription = OVERLAY_TAG
            layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(bgLight)
            isFocusableInTouchMode = true
            requestFocus()
        }

        val content = LinearLayout(localized).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(48), dp(28), dp(48))
        }

        val prayerTv = TextView(localized).apply {
            textSize = 40f
            setTextColor(primaryColor)
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            letterSpacing = if (isArabic) 0f else -0.02f
        }
        prayerNameView = prayerTv

        val promptTv = TextView(localized).apply {
            textSize = 20f
            setTextColor(inkDark)
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.NORMAL)
            setLineSpacing(dp(6).toFloat(), 1.1f)
            setPadding(0, dp(16), 0, dp(40))
        }
        promptView = promptTv

        val confirmBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(primaryColor)
        }

        val btn = Button(localized).apply {
            isAllCaps = false
            textSize = 18f
            setTextColor(Color.WHITE)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = confirmBg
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
                        bindTexts(nextDue)
                        isEnabled = true
                    } else {
                        hide()
                    }
                }
            }
        }
        confirmButton = btn

        val secondaryRow = LinearLayout(localized).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }

        val makeSecondaryBg = {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(containerColor)
            }
        }

        val homeBtn = Button(localized).apply {
            isAllCaps = false
            textSize = 15f
            setTextColor(primaryColor)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = makeSecondaryBg()
            minHeight = dp(50)
            minimumHeight = dp(50)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { goToHome() }
        }
        homeButton = homeBtn

        val phoneBtn = Button(localized).apply {
            isAllCaps = false
            textSize = 15f
            setTextColor(primaryColor)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = makeSecondaryBg()
            minHeight = dp(50)
            minimumHeight = dp(50)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { openPhoneDialer() }
        }
        phoneButton = phoneBtn

        val halfParamsLeft = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        }
        val halfParamsRight = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        }
        secondaryRow.addView(homeBtn, halfParamsLeft)
        secondaryRow.addView(phoneBtn, halfParamsRight)

        content.addView(
            prayerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        content.addView(
            promptTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        content.addView(
            btn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        content.addView(
            secondaryRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )

        root.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ).apply {
                gravity = Gravity.CENTER
            },
        )

        bindTexts(pending)
        return root
    }

    private fun bindTexts(pending: PendingPrayerState) {
        val lang = repository.prefs.getLanguageFast()
        val localized = LocaleHelper.wrapContext(context, lang)
        prayerNameView?.text = localized.getString(pending.prayer.labelRes)
        promptView?.text = localized.getString(R.string.overlay_swear_prompt)
        confirmButton?.text = localized.getString(R.string.overlay_swear_button)
        homeButton?.text = localized.getString(R.string.overlay_go_home)
        phoneButton?.text = localized.getString(R.string.overlay_open_phone)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()

    companion object {
        const val OVERLAY_TAG = "salah_lock_overlay_window"
    }
}
