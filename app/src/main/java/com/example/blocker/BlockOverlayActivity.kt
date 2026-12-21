package com.example.blocker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSoft
import com.example.ui.theme.SalahLockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen confirmation screen used both as:
 * 1) Fallback when Display Over Other Apps permission is temporarily unavailable
 * 2) Safe preview launched from Settings
 */
class BlockOverlayActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = PreferencesStore(newBase).getLanguageFast()
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        val previewPrayerKey = intent.getStringExtra(EXTRA_PREVIEW_PRAYER)
        val prefs = PreferencesStore(applicationContext)
        val repository = SalahLockRepository(applicationContext)
        val lang = prefs.getLanguageFast()
        val isRtl = LocaleHelper.isRtl(lang, this)
        val isArabic = LocaleHelper.isArabicScript(lang, this)

        // Prevent back press during real prayer lock
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isPreview) finish()
            }
        })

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
                SalahLockTheme(darkTheme = true, isArabicScript = isArabic) {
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
                                            finish()
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_IS_PREVIEW = "extra_is_preview"
        private const val EXTRA_PREVIEW_PRAYER = "extra_preview_prayer"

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
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ForestDeep),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_overlay_arch_1797811365084),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = prayerName,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color(0xFFF4F7F3),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.overlay_swear_prompt),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Normal,
                ),
                color = MintSoft,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(52.dp))

            Button(
                onClick = onConfirm,
                enabled = buttonEnabled,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintContainer,
                    contentColor = Color(0xFF11241B),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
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
        }
    }
}
