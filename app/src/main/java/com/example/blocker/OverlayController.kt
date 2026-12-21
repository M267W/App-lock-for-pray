package com.example.blocker

import android.content.Context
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.SalahLockRepository
import com.example.service.PrayerMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Displays a calm, full-screen TYPE_APPLICATION_OVERLAY window directly over blocked apps.
 * Shows ONLY:
 * - Prayer name
 * - "Swear that you prayed"
 * - One button: "I swear I prayed"
 */
class OverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val repository = SalahLockRepository(context.applicationContext)
    private val scope = CoroutineScope(Dispatchers.Main)

    private var overlayView: View? = null
    private var currentPending: PendingPrayerState? = null
    private var prayerNameView: TextView? = null
    private var promptView: TextView? = null
    private var confirmButton: Button? = null

    fun show(pending: PendingPrayerState): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        mainHandler.post {
            if (overlayView != null) {
                currentPending = pending
                bindTexts(pending)
                return@post
            }
            currentPending = pending
            val view = buildOverlayView(pending)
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
            val view = overlayView ?: return@post
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
                runCatching { windowManager.removeView(view) }
            }
            overlayView = null
            currentPending = null
            prayerNameView = null
            promptView = null
            confirmButton = null
        }
    }

    fun isShowing(): Boolean = overlayView != null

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
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun buildOverlayView(pending: PendingPrayerState): View {
        val lang = repository.prefs.getLanguageFast()
        val localized = LocaleHelper.wrapContext(context, lang)
        val isRtl = LocaleHelper.isRtl(lang, context)
        val isArabic = LocaleHelper.isArabicScript(lang, context)
        val fontRes = if (isArabic) R.font.noto_sans_arabic else R.font.plus_jakarta_sans
        val typeface = runCatching { ResourcesCompat.getFont(localized, fontRes) }.getOrNull() ?: Typeface.DEFAULT

        val root = object : FrameLayout(localized) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                // Prevent dismissing via Back button until user confirms they prayed
                if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_APP_SWITCH) {
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(Color.parseColor("#132A1F"))
            isFocusableInTouchMode = true
            requestFocus()
        }

        val bgImage = ImageView(localized).apply {
            setImageResource(R.drawable.img_overlay_arch_1797811365084)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        root.addView(
            bgImage,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        )

        val content = LinearLayout(localized).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val hPad = dp(32)
            val vPad = dp(48)
            setPadding(hPad, vPad, hPad, vPad)
        }

        val prayerTv = TextView(localized).apply {
            textSize = 40f
            setTextColor(Color.parseColor("#F4F7F3"))
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            letterSpacing = if (isArabic) 0f else -0.02f
        }
        prayerNameView = prayerTv

        val promptTv = TextView(localized).apply {
            textSize = 20f
            setTextColor(Color.parseColor("#B7E4C7"))
            gravity = Gravity.CENTER
            this.typeface = Typeface.create(typeface, Typeface.NORMAL)
            setLineSpacing(dp(6).toFloat(), 1.1f)
            setPadding(0, dp(20), 0, dp(48))
        }
        promptView = promptTv

        val buttonBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.parseColor("#D8F3DC"))
        }

        val btn = Button(localized).apply {
            isAllCaps = false
            textSize = 18f
            setTextColor(Color.parseColor("#11241B"))
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            background = buttonBg
            minHeight = dp(60)
            minimumHeight = dp(60)
            val padH = dp(28)
            val padV = dp(16)
            setPadding(padH, padV, padH, padV)
            elevation = dp(4).toFloat()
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

        content.addView(
            prayerTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        )
        content.addView(
            promptTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        )
        content.addView(
            btn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        )

        root.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ).apply {
                gravity = Gravity.CENTER
            }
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
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()
}
