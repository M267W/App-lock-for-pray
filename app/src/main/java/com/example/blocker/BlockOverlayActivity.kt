package com.example.blocker

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DailyPrayer
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.PreferencesStore
import com.example.data.SalahLockRepository
import com.example.service.PrayerMonitorService
import com.example.ui.theme.ArabicFontFamily
import com.example.ui.theme.LocalSalahThemeExtras
import com.example.ui.theme.SalahLockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen confirmation screen used both as:
 * 1) Fallback when Display Over Other Apps permission is temporarily unavailable
 * 2) Safe preview launched from Settings
 *
 * Pressing Back or "Go to Home" always returns to Home while keeping blocked apps
 * blocked until "I swear I prayed" is tapped. Phone/Dialer remains unblocked.
 */
class BlockOverlayActivity : ComponentActivity() {

    private var leavingToHome: Boolean = false
    private var isPreviewMode: Boolean = false
    private var backInvokedCallback: Any? = null

    override fun attachBaseContext(newBase: Context) {
        val lang = PreferencesStore(newBase).getLanguageFast()
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, lang))
    }

    override fun onResume() {
        super.onResume()
        if (!isPreviewMode) {
            isForeground = true
            // Once BlockOverlayActivity has drawn its frame on top of Home, seamlessly remove
            // the temporary OverlayController window with zero visual flash.
            window.decorView.post {
                if (isForeground) {
                    AppBlockerAccessibilityService.clearEvictionGrace()
                    OverlayController.getInstance(applicationContext).hide()
                }
            }
        }
    }

    override fun onPause() {
        if (!isPreviewMode) {
            isForeground = false
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (leavingToHome && !isFinishing) {
            finishWithoutTransition()
        }
    }

    override fun onDestroy() {
        if (!isPreviewMode) {
            isForeground = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = backInvokedCallback as? OnBackInvokedCallback
            if (cb != null) {
                runCatching { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb) }
                backInvokedCallback = null
            }
        }
        super.onDestroy()
    }

    private fun finishWithoutTransition() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        isPreviewMode = isPreview
        val previewPrayerKey = intent.getStringExtra(EXTRA_PREVIEW_PRAYER)
        val prefs = PreferencesStore(applicationContext)
        val repository = SalahLockRepository(applicationContext)
        val lang = prefs.getLanguageFast()
        val themeOption = prefs.getThemeFast()
        val isRtl = LocaleHelper.isRtl(lang, this)
        val isArabic = LocaleHelper.isArabicScript(lang, this)

        val goHomeAndFinish: () -> Unit = {
            if (isPreview) {
                finish()
            } else {
                AppBlockerAccessibilityService.clearEvictionGrace()
                OverlayController.getInstance(applicationContext).hide()
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching {
                    startActivity(homeIntent)
                    true
                }.getOrDefault(false)
                if (launched) {
                    leavingToHome = true
                } else {
                    finishWithoutTransition()
                }
            }
        }

        // Disable Back button and Back gesture completely on the blocking screen (preview can still exit).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isPreview) {
                    finish()
                }
                // Otherwise consume and do nothing — only "Go to Home" or "I swear I prayed" works.
            }
        })
        if (!isPreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback {
                // Consume predictive Back gesture completely and do nothing.
            }
            backInvokedCallback = cb
            runCatching {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                    cb,
                )
            }
        }

        val initialPending = if (isPreview) {
            PendingPrayerState(
                prayer = DailyPrayer.fromKey(previewPrayerKey ?: DailyPrayer.FAJR.key) ?: DailyPrayer.FAJR,
                dateKey = "preview",
                scheduledTimeMillis = System.currentTimeMillis(),
            )
        } else {
            prefs.getPendingPrayerFast()
        }

        if (initialPending == null && !isPreview) {
            finish()
            return
        }

        setContent {
            val scope = rememberCoroutineScope()
            var pending by remember { mutableStateOf(initialPending) }
            var busy by remember { mutableStateOf(false) }

            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                SalahLockTheme(themeOption = themeOption, isArabicScript = isArabic) {
                    val active = pending
                    if (active != null) {
                        BlockConfirmationContent(
                            prayerName = stringResource(active.prayer.labelRes),
                            buttonEnabled = !busy,
                            onConfirm = {
                                if (isPreview) {
                                    finish()
                                } else {
                                    busy = true
                                    scope.launch {
                                        val nextDue = withContext(Dispatchers.IO) {
                                            repository.confirmPrayer(active)
                                        }
                                        PrayerMonitorService.startOrRefresh(applicationContext)
                                        if (nextDue != null) {
                                            pending = nextDue
                                            busy = false
                                        } else {
                                            AppBlockerAccessibilityService.clearEvictionGrace()
                                            OverlayController.getInstance(applicationContext).hide()
                                            finishWithoutTransition()
                                        }
                                    }
                                }
                            },
                            onGoHome = goHomeAndFinish,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_IS_PREVIEW = "extra_is_preview"
        private const val EXTRA_PREVIEW_PRAYER = "extra_preview_prayer"

        @Volatile
        var isForeground: Boolean = false
            private set

        fun launchIntent(context: Context): Intent =
            Intent(context, BlockOverlayActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            }

        fun previewIntent(context: Context, prayer: DailyPrayer = DailyPrayer.FAJR): Intent =
            Intent(context, BlockOverlayActivity::class.java).apply {
                putExtra(EXTRA_IS_PREVIEW, true)
                putExtra(EXTRA_PREVIEW_PRAYER, prayer.key)
            }
    }
}

@Composable
fun BlockConfirmationContent(
    prayerName: String,
    buttonEnabled: Boolean,
    onConfirm: () -> Unit,
    onGoHome: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val extras = LocalSalahThemeExtras.current
    val goHomeAction: () -> Unit = onGoHome ?: {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(homeIntent) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant,
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val isArabicPrayerName = prayerName.any { ch ->
                    ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\u08A0'..'\u08FF'
                }
                Text(
                    text = prayerName,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = if (isArabicPrayerName) ArabicFontFamily else MaterialTheme.typography.displayLarge.fontFamily,
                        letterSpacing = if (isArabicPrayerName) 0.sp else MaterialTheme.typography.displayLarge.letterSpacing,
                    ),
                    color = extras.primaryDeep,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.overlay_swear_prompt),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Normal,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(34.dp))

                Button(
                    onClick = onConfirm,
                    enabled = buttonEnabled,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("confirm_prayer_swear_button"),
                ) {
                    Text(
                        text = stringResource(R.string.overlay_swear_button),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = goHomeAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = extras.primaryDeep,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("overlay_go_home_button"),
                ) {
                    Text(
                        text = stringResource(R.string.overlay_go_home),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
