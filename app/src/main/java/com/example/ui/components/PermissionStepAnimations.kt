package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private const val LOOP_DURATION_MS = 4000

/**
 * Compact looping vector guide showing: App info -> tap three dots (⋮) -> tap menu item.
 * Purely visual (no text) so it works identically across all supported languages and RTL.
 */
@Composable
fun RestrictedSettingsTapAnimation(
    modifier: Modifier = Modifier,
) {
    val progress = rememberLoopProgress("restricted_tap_loop")
    val palette = rememberAnimationPalette()

    Canvas(
        modifier = modifier
            .width(88.dp)
            .height(126.dp),
    ) {
        val phone = drawPhoneFrame(palette)
        val innerX = phone.left + phone.width * 0.09f
        val innerW = phone.width * 0.82f
        val barY = phone.top + phone.height * 0.14f

        // App info header bar
        drawRoundRect(
            color = palette.primaryContainer,
            topLeft = Offset(phone.left + 2.dp.toPx(), phone.top + phone.height * 0.10f),
            size = Size(phone.width - 4.dp.toPx(), phone.height * 0.16f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        drawRoundRect(
            color = palette.mutedBar,
            topLeft = Offset(innerX, barY + phone.height * 0.025f),
            size = Size(innerW * 0.48f, phone.height * 0.036f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )

        // Three vertical dots (⋮) in top corner
        val dotsX = phone.left + phone.width * 0.83f
        val dotsCenterY = barY + phone.height * 0.043f
        val dotsActive = phase(progress, 0.16f, 0.48f) > 0f
        val dotColor = lerp(palette.onMuted, palette.primary, phase(progress, 0.12f, 0.30f))
        if (dotsActive) {
            drawCircle(
                color = palette.primary.copy(alpha = 0.18f),
                radius = phone.width * 0.11f,
                center = Offset(dotsX, dotsCenterY),
            )
        }
        val dotSpacing = phone.height * 0.024f
        val dotRadius = phone.width * 0.020f
        for (i in -1..1) {
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(dotsX, dotsCenterY + i * dotSpacing),
            )
        }

        // App icon & skeleton rows behind menu
        val iconCenterY = phone.top + phone.height * 0.36f
        drawRoundRect(
            color = palette.primary.copy(alpha = 0.85f),
            topLeft = Offset(phone.left + phone.width * 0.36f, iconCenterY - phone.width * 0.13f),
            size = Size(phone.width * 0.28f, phone.width * 0.28f),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
        )
        drawSkeletonRow(innerX, phone.top + phone.height * 0.56f, innerW, phone.height * 0.10f, palette.mutedRow, palette.mutedBar)
        drawSkeletonRow(innerX, phone.top + phone.height * 0.70f, innerW, phone.height * 0.10f, palette.mutedRow, palette.mutedBar)
        drawSkeletonRow(innerX, phone.top + phone.height * 0.84f, innerW * 0.72f, phone.height * 0.07f, palette.mutedRow, palette.mutedBar)

        // Popup menu emerging from three dots
        val menuAlpha = segmentEase(progress, 0.30f, 0.44f, 0.90f, 0.98f)
        val menuItemTarget = Offset(phone.left + phone.width * 0.62f, phone.top + phone.height * 0.415f)
        if (menuAlpha > 0.01f) {
            val menuW = phone.width * 0.66f
            val menuH = phone.height * 0.25f
            val menuLeft = phone.left + phone.width * 0.26f
            val menuTop = phone.top + phone.height * 0.23f + (1f - menuAlpha) * (-6.dp.toPx())
            drawRoundRect(
                color = palette.surface.copy(alpha = menuAlpha),
                topLeft = Offset(menuLeft, menuTop),
                size = Size(menuW, menuH),
                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
            )
            drawRoundRect(
                color = palette.outline.copy(alpha = menuAlpha),
                topLeft = Offset(menuLeft, menuTop),
                size = Size(menuW, menuH),
                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
            // First muted menu line
            drawRoundRect(
                color = palette.mutedBar.copy(alpha = menuAlpha * 0.65f),
                topLeft = Offset(menuLeft + menuW * 0.10f, menuTop + menuH * 0.22f),
                size = Size(menuW * 0.60f, menuH * 0.14f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            // Highlighted "Allow restricted settings" item
            val highlight = segmentEase(progress, 0.60f, 0.72f, 0.90f, 0.98f)
            drawRoundRect(
                color = palette.primaryContainer.copy(alpha = menuAlpha * (0.65f + 0.35f * highlight)),
                topLeft = Offset(menuLeft + menuW * 0.06f, menuTop + menuH * 0.50f),
                size = Size(menuW * 0.88f, menuH * 0.38f),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
            drawRoundRect(
                color = lerp(palette.primary.copy(alpha = 0.7f), palette.primary, highlight).copy(alpha = menuAlpha),
                topLeft = Offset(menuLeft + menuW * 0.13f, menuTop + menuH * 0.63f),
                size = Size(menuW * 0.56f, menuH * 0.13f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
            // Check badge after tapping menu item
            val checkScale = segmentEase(progress, 0.68f, 0.78f, 0.90f, 0.98f)
            if (checkScale > 0.01f) {
                val cx = menuLeft + menuW * 0.82f
                val cy = menuTop + menuH * 0.69f
                drawCheckBadge(Offset(cx, cy), phone.width * 0.075f * checkScale, palette.primary, Color.White)
            }
        }

        // Animated tap dot + ripple moving: three dots -> menu item
        val dotsPos = Offset(dotsX, dotsCenterY)
        val cursorPos = when {
            progress < 0.34f -> dotsPos
            progress < 0.58f -> lerpOffset(dotsPos, menuItemTarget, smoothStep((progress - 0.34f) / 0.24f))
            else -> menuItemTarget
        }
        val cursorAlpha = segmentEase(progress, 0.04f, 0.12f, 0.86f, 0.95f)
        val tap1 = rippleProgress(progress, 0.18f, 0.34f)
        val tap2 = rippleProgress(progress, 0.64f, 0.82f)
        drawTapPointer(cursorPos, cursorAlpha, maxOf(tap1, tap2), palette.primary)
    }
}

/**
 * Compact looping vector guide showing: tap Salah Lock row -> flip Accessibility switch ON.
 */
@Composable
fun AccessibilityTapAnimation(
    modifier: Modifier = Modifier,
) {
    val progress = rememberLoopProgress("accessibility_tap_loop")
    val palette = rememberAnimationPalette()

    Canvas(
        modifier = modifier
            .width(88.dp)
            .height(126.dp),
    ) {
        val phone = drawPhoneFrame(palette)
        val innerX = phone.left + phone.width * 0.10f
        val innerW = phone.width * 0.80f

        // Transition between list screen (0..0.38) and toggle detail screen (0.38..1.0)
        val detailSlide = smoothStep(((progress - 0.34f) / 0.14f).coerceIn(0f, 1f))
        val fadeOutReset = 1f - smoothStep(((progress - 0.90f) / 0.09f).coerceIn(0f, 1f))
        val screenAlpha = if (progress >= 0.90f) fadeOutReset else 1f

        val rowTarget = Offset(phone.left + phone.width * 0.55f, phone.top + phone.height * 0.49f)
        val switchCenter = Offset(phone.left + phone.width * 0.72f, phone.top + phone.height * 0.48f)

        clipRect(phone.left + 2.dp.toPx(), phone.top + 8.dp.toPx(), phone.right - 2.dp.toPx(), phone.bottom - 2.dp.toPx()) {
            // List screen (slides left as detail slides in)
            val listOffset = -detailSlide * phone.width
            if (detailSlide < 0.99f) {
                drawRoundRect(
                    color = palette.primaryContainer.copy(alpha = screenAlpha),
                    topLeft = Offset(phone.left + 2.dp.toPx() + listOffset, phone.top + phone.height * 0.10f),
                    size = Size(phone.width - 4.dp.toPx(), phone.height * 0.13f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.mutedBar.copy(alpha = screenAlpha),
                    topLeft = Offset(innerX + listOffset, phone.top + phone.height * 0.15f),
                    size = Size(innerW * 0.58f, phone.height * 0.036f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
                drawSkeletonRow(innerX + listOffset, phone.top + phone.height * 0.28f, innerW, phone.height * 0.11f, palette.mutedRow.copy(alpha = screenAlpha), palette.mutedBar.copy(alpha = screenAlpha))
                // Highlighted target row (Salah Lock)
                val rowGlow = smoothStep(((progress - 0.10f) / 0.14f).coerceIn(0f, 1f))
                drawRoundRect(
                    color = palette.primaryContainer.copy(alpha = (0.75f + 0.25f * rowGlow) * screenAlpha),
                    topLeft = Offset(innerX + listOffset, phone.top + phone.height * 0.43f),
                    size = Size(innerW, phone.height * 0.13f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.primary.copy(alpha = rowGlow * 0.8f * screenAlpha),
                    topLeft = Offset(innerX + listOffset, phone.top + phone.height * 0.43f),
                    size = Size(innerW, phone.height * 0.13f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = palette.primary.copy(alpha = screenAlpha),
                    radius = phone.width * 0.055f,
                    center = Offset(innerX + listOffset + phone.width * 0.10f, phone.top + phone.height * 0.495f),
                )
                drawRoundRect(
                    color = palette.primary.copy(alpha = 0.85f * screenAlpha),
                    topLeft = Offset(innerX + listOffset + phone.width * 0.20f, phone.top + phone.height * 0.478f),
                    size = Size(innerW * 0.46f, phone.height * 0.036f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
                drawSkeletonRow(innerX + listOffset, phone.top + phone.height * 0.60f, innerW, phone.height * 0.11f, palette.mutedRow.copy(alpha = screenAlpha), palette.mutedBar.copy(alpha = screenAlpha))
                drawSkeletonRow(innerX + listOffset, phone.top + phone.height * 0.75f, innerW, phone.height * 0.11f, palette.mutedRow.copy(alpha = screenAlpha), palette.mutedBar.copy(alpha = screenAlpha))
            }

            // Detail toggle screen (slides in from right)
            if (detailSlide > 0.01f) {
                val detOffset = (1f - detailSlide) * phone.width
                drawRoundRect(
                    color = palette.primaryContainer.copy(alpha = screenAlpha),
                    topLeft = Offset(phone.left + 2.dp.toPx() + detOffset, phone.top + phone.height * 0.10f),
                    size = Size(phone.width - 4.dp.toPx(), phone.height * 0.13f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.primary.copy(alpha = 0.8f * screenAlpha),
                    topLeft = Offset(innerX + detOffset, phone.top + phone.height * 0.15f),
                    size = Size(innerW * 0.48f, phone.height * 0.036f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )

                // Toggle card row
                val cardTop = phone.top + phone.height * 0.38f
                val cardH = phone.height * 0.20f
                val toggleOn = smoothStep(((progress - 0.60f) / 0.14f).coerceIn(0f, 1f))
                drawRoundRect(
                    color = lerp(palette.mutedRow, palette.primaryContainer, toggleOn).copy(alpha = screenAlpha),
                    topLeft = Offset(innerX + detOffset, cardTop),
                    size = Size(innerW, cardH),
                    cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.mutedBar.copy(alpha = screenAlpha),
                    topLeft = Offset(innerX + detOffset + innerW * 0.08f, cardTop + cardH * 0.40f),
                    size = Size(innerW * 0.34f, phone.height * 0.036f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
                drawToggleSwitch(
                    center = Offset(switchCenter.x + detOffset, switchCenter.y),
                    width = phone.width * 0.34f,
                    height = phone.height * 0.095f,
                    fraction = toggleOn,
                    palette = palette,
                    alpha = screenAlpha,
                )

                // Confirmation badge below toggle
                drawSkeletonRow(innerX + detOffset, phone.top + phone.height * 0.66f, innerW, phone.height * 0.09f, palette.mutedRow.copy(alpha = screenAlpha), palette.mutedBar.copy(alpha = screenAlpha))
                val checkScale = segmentEase(progress, 0.70f, 0.80f, 0.90f, 0.98f)
                if (checkScale > 0.01f) {
                    drawCheckBadge(
                        center = Offset(phone.left + phone.width * 0.50f + detOffset, phone.top + phone.height * 0.835f),
                        radius = phone.width * 0.10f * checkScale,
                        fill = palette.primary,
                        checkColor = Color.White,
                    )
                }
            }
        }

        val cursorPos = when {
            progress < 0.34f -> rowTarget
            progress < 0.56f -> lerpOffset(rowTarget, switchCenter, smoothStep((progress - 0.34f) / 0.22f))
            else -> switchCenter
        }
        val cursorAlpha = segmentEase(progress, 0.04f, 0.12f, 0.86f, 0.95f)
        val tap1 = rippleProgress(progress, 0.16f, 0.32f)
        val tap2 = rippleProgress(progress, 0.58f, 0.76f)
        drawTapPointer(cursorPos, cursorAlpha, maxOf(tap1, tap2), palette.primary)
    }
}

/**
 * Compact looping vector guide showing: flip Display over other apps switch ON -> overlay card rises.
 */
@Composable
fun OverlayTapAnimation(
    modifier: Modifier = Modifier,
) {
    val progress = rememberLoopProgress("overlay_tap_loop")
    val palette = rememberAnimationPalette()

    Canvas(
        modifier = modifier
            .width(88.dp)
            .height(126.dp),
    ) {
        val phone = drawPhoneFrame(palette)
        val innerX = phone.left + phone.width * 0.10f
        val innerW = phone.width * 0.80f

        // Header bar
        drawRoundRect(
            color = palette.primaryContainer,
            topLeft = Offset(phone.left + 2.dp.toPx(), phone.top + phone.height * 0.10f),
            size = Size(phone.width - 4.dp.toPx(), phone.height * 0.13f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        drawRoundRect(
            color = palette.mutedBar,
            topLeft = Offset(innerX, phone.top + phone.height * 0.15f),
            size = Size(innerW * 0.56f, phone.height * 0.036f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )

        // Toggle row
        val toggleOn = segmentEase(progress, 0.36f, 0.50f, 0.90f, 0.98f)
        val switchCenter = Offset(phone.left + phone.width * 0.70f, phone.top + phone.height * 0.365f)
        drawRoundRect(
            color = lerp(palette.mutedRow, palette.primaryContainer, toggleOn),
            topLeft = Offset(innerX, phone.top + phone.height * 0.28f),
            size = Size(innerW, phone.height * 0.17f),
            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
        )
        drawRoundRect(
            color = palette.mutedBar,
            topLeft = Offset(innerX + innerW * 0.08f, phone.top + phone.height * 0.35f),
            size = Size(innerW * 0.34f, phone.height * 0.036f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        drawToggleSwitch(
            center = switchCenter,
            width = phone.width * 0.34f,
            height = phone.height * 0.095f,
            fraction = toggleOn,
            palette = palette,
            alpha = 1f,
        )

        // Mini preview of blocked app behind + overlay card rising on top
        val previewTop = phone.top + phone.height * 0.52f
        val previewH = phone.height * 0.39f
        drawRoundRect(
            color = palette.mutedRow,
            topLeft = Offset(innerX, previewTop),
            size = Size(innerW, previewH),
            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
        )
        // Dim background bars representing an underlying app
        drawRoundRect(
            color = palette.mutedBar.copy(alpha = 0.55f),
            topLeft = Offset(innerX + innerW * 0.10f, previewTop + previewH * 0.20f),
            size = Size(innerW * 0.45f, previewH * 0.10f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        drawRoundRect(
            color = palette.mutedBar.copy(alpha = 0.38f),
            topLeft = Offset(innerX + innerW * 0.10f, previewTop + previewH * 0.38f),
            size = Size(innerW * 0.78f, previewH * 0.42f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )

        // Rising overlay card when switch turns ON
        val overlayRise = segmentEase(progress, 0.52f, 0.68f, 0.90f, 0.98f)
        if (overlayRise > 0.01f) {
            val ovMargin = innerW * 0.08f
            val ovTop = previewTop + previewH * 0.12f + (1f - overlayRise) * (previewH * 0.30f)
            val ovH = previewH * 0.76f
            drawRoundRect(
                color = palette.primaryContainer.copy(alpha = overlayRise),
                topLeft = Offset(innerX + ovMargin, ovTop),
                size = Size(innerW - ovMargin * 2f, ovH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
            drawRoundRect(
                color = palette.primary.copy(alpha = overlayRise),
                topLeft = Offset(innerX + ovMargin, ovTop),
                size = Size(innerW - ovMargin * 2f, ovH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCheckBadge(
                center = Offset(innerX + innerW * 0.50f, ovTop + ovH * 0.50f),
                radius = phone.width * 0.095f * overlayRise,
                fill = palette.primary,
                checkColor = Color.White,
            )
        }

        val cursorAlpha = segmentEase(progress, 0.08f, 0.18f, 0.64f, 0.76f)
        val tap = rippleProgress(progress, 0.32f, 0.50f)
        drawTapPointer(switchCenter, cursorAlpha, tap, palette.primary)
    }
}

private data class AnimationPalette(
    val primary: Color,
    val primaryContainer: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val mutedRow: Color,
    val mutedBar: Color,
    val onMuted: Color,
)

private data class PhoneBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

@Composable
private fun rememberAnimationPalette(): AnimationPalette {
    val scheme = MaterialTheme.colorScheme
    return AnimationPalette(
        primary = scheme.primary,
        primaryContainer = scheme.primaryContainer,
        surface = scheme.surface,
        surfaceVariant = scheme.surfaceVariant,
        outline = scheme.outline,
        mutedRow = scheme.surfaceVariant.copy(alpha = 0.85f),
        mutedBar = scheme.outline.copy(alpha = 0.9f),
        onMuted = scheme.onSurfaceVariant,
    )
}

@Composable
private fun rememberLoopProgress(label: String): Float {
    val transition = rememberInfiniteTransition(label = label)
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = LOOP_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "${label}_progress",
    )
    return progress
}

private fun DrawScope.drawPhoneFrame(palette: AnimationPalette): PhoneBounds {
    val pad = 3.dp.toPx()
    val w = size.width - pad * 2f
    val h = size.height - pad * 2f
    val cr = 13.dp.toPx()

    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(pad, pad),
        size = Size(w, h),
        cornerRadius = CornerRadius(cr, cr),
    )
    drawRoundRect(
        color = palette.outline,
        topLeft = Offset(pad, pad),
        size = Size(w, h),
        cornerRadius = CornerRadius(cr, cr),
        style = Stroke(width = 2.dp.toPx()),
    )
    // Tiny speaker notch
    val notchW = w * 0.28f
    drawRoundRect(
        color = palette.mutedBar,
        topLeft = Offset(pad + (w - notchW) / 2f, pad + h * 0.032f),
        size = Size(notchW, 2.5.dp.toPx()),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
    )
    return PhoneBounds(left = pad, top = pad, width = w, height = h)
}

private fun DrawScope.drawSkeletonRow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    rowColor: Color,
    barColor: Color,
) {
    drawRoundRect(
        color = rowColor,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
    )
    drawRoundRect(
        color = barColor,
        topLeft = Offset(left + width * 0.10f, top + height * 0.36f),
        size = Size(width * 0.52f, height * 0.28f),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
    )
}

private fun DrawScope.drawToggleSwitch(
    center: Offset,
    width: Float,
    height: Float,
    fraction: Float,
    palette: AnimationPalette,
    alpha: Float,
) {
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    val trackColor = lerp(palette.mutedBar, palette.primary, fraction).copy(alpha = alpha)
    drawRoundRect(
        color = trackColor,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2f, height / 2f),
    )
    val thumbPad = height * 0.14f
    val thumbRadius = (height - thumbPad * 2f) / 2f
    val minX = left + thumbPad + thumbRadius
    val maxX = left + width - thumbPad - thumbRadius
    val thumbX = minX + (maxX - minX) * fraction
    drawCircle(
        color = Color.White.copy(alpha = alpha),
        radius = thumbRadius,
        center = Offset(thumbX, center.y),
    )
}

private fun DrawScope.drawCheckBadge(
    center: Offset,
    radius: Float,
    fill: Color,
    checkColor: Color,
) {
    drawCircle(color = fill, radius = radius, center = center)
    val path = Path().apply {
        moveTo(center.x - radius * 0.42f, center.y + radius * 0.02f)
        lineTo(center.x - radius * 0.10f, center.y + radius * 0.34f)
        lineTo(center.x + radius * 0.45f, center.y - radius * 0.30f)
    }
    drawPath(
        path = path,
        color = checkColor,
        style = Stroke(
            width = (radius * 0.28f).coerceAtLeast(1.4.dp.toPx()),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun DrawScope.drawTapPointer(
    center: Offset,
    alpha: Float,
    ripple: Float,
    color: Color,
) {
    if (alpha <= 0.01f) return
    if (ripple > 0.01f && ripple < 1f) {
        val ringRadius = 6.dp.toPx() + 12.dp.toPx() * ripple
        drawCircle(
            color = color.copy(alpha = (1f - ripple) * 0.55f * alpha),
            radius = ringRadius,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
    val dotScale = if (ripple in 0.01f..0.4f) 0.78f else 1f
    drawCircle(
        color = color.copy(alpha = 0.28f * alpha),
        radius = 8.dp.toPx() * dotScale,
        center = center,
    )
    drawCircle(
        color = color.copy(alpha = 0.92f * alpha),
        radius = 4.2.dp.toPx() * dotScale,
        center = center,
    )
}

private fun phase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun segmentEase(
    progress: Float,
    fadeInStart: Float,
    fadeInEnd: Float,
    fadeOutStart: Float,
    fadeOutEnd: Float,
): Float = when {
    progress < fadeInStart -> 0f
    progress < fadeInEnd -> smoothStep((progress - fadeInStart) / (fadeInEnd - fadeInStart))
    progress < fadeOutStart -> 1f
    progress < fadeOutEnd -> 1f - smoothStep((progress - fadeOutStart) / (fadeOutEnd - fadeOutStart))
    else -> 0f
}

private fun rippleProgress(progress: Float, start: Float, end: Float): Float =
    if (progress in start..end) (progress - start) / (end - start) else 0f

private fun lerpOffset(start: Offset, end: Offset, fraction: Float): Offset =
    Offset(
        x = start.x + (end.x - start.x) * fraction,
        y = start.y + (end.y - start.y) * fraction,
    )
