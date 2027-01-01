package com.example.mishkat.ui.components.spotlight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.ui.components.LocalReducedMotion
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Cinema-grade Master Interactive Spotlight Tour overlay:
 * - 82% deep dark scrim with true rounded cutout matching target corner radius
 * - Morphing spring animation (dampingRatio = 0.82f, stiffness = 320f)
 * - 1.5.dp golden gradient border (#F59E0B -> #FDE68A -> #D97706) + breathing glow
 * - Smart floating glassmorphic card (24.dp radius, 1.dp 30%-alpha gold border, 16.dp shadow)
 * - Zero-overlap positioning (below/above target, 16.dp gap, clamped within screen bounds)
 * - Connected light pointer arrow toward target center
 * - 100% manual controls (التالي / ابدأ التصفح، السابق، تخطي)
 */
@Composable
fun SpotlightTourOverlay(
    controller: SpotlightTourController,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReducedMotion.current
    val step = controller.currentStep

    AnimatedVisibility(
        visible = controller.isActive && step != null,
        enter = fadeIn(tween(if (reduceMotion) 0 else 190, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(if (reduceMotion) 0 else 160, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        if (step == null) return@AnimatedVisibility
        val density = LocalDensity.current
        val registered = if (step.requiresTarget) {
            controller.targets[step.targetKey]?.takeIf {
                !it.rect.isEmpty && it.rect.width > 1f && it.rect.height > 1f
            }
        } else {
            null
        }
        val hasTarget = step.requiresTarget && registered != null

        // Safety net: if a conditional target wasn't filtered before entering the screen
        // and still has empty/missing bounds after layout settles, remove & skip it cleanly.
        LaunchedEffect(step.targetKey, step.requiresTarget, controller.scrollRequestToken, hasTarget) {
            if (step.requiresTarget && !hasTarget) {
                delay(320L)
                if (controller.currentStep?.targetKey == step.targetKey && !controller.hasValidTarget(step.targetKey)) {
                    controller.skipCurrentUnavailableStep()
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .testTag("spotlight_tour_overlay")
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            val containerW = with(density) { maxWidth.toPx() }
            val containerH = with(density) { maxHeight.toPx() }
            val padPx = with(density) { 6.dp.toPx() }
            val edgeClampPx = with(density) { 8.dp.toPx() }

            val rawLeft = (registered?.rect?.left ?: containerW * 0.12f) - padPx
            val rawTop = (registered?.rect?.top ?: containerH * 0.36f) - padPx
            val rawRight = (registered?.rect?.right ?: containerW * 0.88f) + padPx
            val rawBottom = (registered?.rect?.bottom ?: containerH * 0.48f) + padPx

            val targetLeft = rawLeft.coerceIn(edgeClampPx, (containerW - 36f).coerceAtLeast(edgeClampPx))
            val targetTop = rawTop.coerceIn(edgeClampPx, (containerH - 36f).coerceAtLeast(edgeClampPx))
            val targetWidth = (rawRight - targetLeft).coerceIn(28f, (containerW - targetLeft - edgeClampPx).coerceAtLeast(28f))
            val targetHeight = (rawBottom - targetTop).coerceIn(28f, (containerH - targetTop - edgeClampPx).coerceAtLeast(28f))
            val targetCornerPx = with(density) { (registered?.cornerRadiusDp ?: step.cornerRadiusDp).dp.toPx() }

            val morphSpring = if (reduceMotion) {
                spring<Float>(dampingRatio = 1f, stiffness = 5000f)
            } else {
                spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
            }

            val animLeft by animateFloatAsState(targetLeft, morphSpring, label = "sp_left")
            val animTop by animateFloatAsState(targetTop, morphSpring, label = "sp_top")
            val animWidth by animateFloatAsState(targetWidth, morphSpring, label = "sp_width")
            val animHeight by animateFloatAsState(targetHeight, morphSpring, label = "sp_height")
            val animCorner by animateFloatAsState(targetCornerPx, morphSpring, label = "sp_corner")

            val pulseTransition = rememberInfiniteTransition(label = "spotlight_breathing_glow")
            val pulse by if (reduceMotion) {
                remember { mutableFloatStateOf(0.55f) }
            } else {
                pulseTransition.animateFloat(
                    initialValue = 0.30f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1550, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "sp_pulse"
                )
            }

            val goldStart = Color(0xFFF59E0B)
            val goldMid = Color(0xFFFDE68A)
            val goldEnd = Color(0xFFD97706)
            val borderGradient = remember {
                Brush.linearGradient(listOf(goldStart, goldMid, goldEnd))
            }

            // 82% deep scrim + pixel-exact rounded cutout + 1.5dp gradient border + breathing glow
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                drawRect(color = Color(0xD1050908)) // ~82% deep obsidian dim
                if (hasTarget) {
                    val cr = CornerRadius(animCorner, animCorner)
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = Offset(animLeft, animTop),
                        size = Size(animWidth, animHeight),
                        cornerRadius = cr,
                        blendMode = BlendMode.Clear
                    )
                    // Soft breathing outer halo
                    val glowPad = with(density) { (3.dp + (pulse * 5f).dp).toPx() }
                    drawRoundRect(
                        color = goldStart.copy(alpha = 0.14f + pulse * 0.20f),
                        topLeft = Offset(animLeft - glowPad, animTop - glowPad),
                        size = Size(animWidth + glowPad * 2f, animHeight + glowPad * 2f),
                        cornerRadius = CornerRadius(animCorner + glowPad, animCorner + glowPad),
                        style = Stroke(width = with(density) { (3.dp + (pulse * 3f).dp).toPx() })
                    )
                    // Ultra-smooth 1.5.dp gold gradient frame
                    drawRoundRect(
                        brush = borderGradient,
                        topLeft = Offset(animLeft, animTop),
                        size = Size(animWidth, animHeight),
                        cornerRadius = cr,
                        style = Stroke(width = with(density) { 1.5.dp.toPx() })
                    )
                }
            }

            // Strict screen-bounds positioning with measured card height + Overlay Fallback for tall targets
            val horizontalMarginPx = with(density) { 16.dp.toPx() }
            val safetyGapPx = with(density) { 16.dp.toPx() }
            val pointerHeightPx = with(density) { 10.dp.toPx() }
            val minTopPx = with(density) { 16.dp.toPx() }
            val maxBottomMarginPx = with(density) { 24.dp.toPx() }
            val estimatedCardH = with(density) {
                (if (step.bullets.isNotEmpty()) 340.dp else 250.dp).toPx()
            }
            val maxSurfaceBudgetPx = (containerH - minTopPx - maxBottomMarginPx - pointerHeightPx)
                .coerceAtLeast(with(density) { 140.dp.toPx() })
            var measuredSurfaceHeightPx by remember(step.targetKey) { mutableFloatStateOf(0f) }
            val effectiveCardH = (if (measuredSurfaceHeightPx > 1f) measuredSurfaceHeightPx else estimatedCardH)
                .coerceAtMost(maxSurfaceBudgetPx)

            val spaceAboveTarget = (targetTop - minTopPx - safetyGapPx - pointerHeightPx).coerceAtLeast(0f)
            val spaceBelowTarget = (containerH - maxBottomMarginPx - (targetTop + targetHeight + safetyGapPx + pointerHeightPx)).coerceAtLeast(0f)

            val fitsBelow = !hasTarget || spaceBelowTarget >= effectiveCardH
            val fitsAbove = hasTarget && spaceAboveTarget >= effectiveCardH
            val isOverlayFallback = hasTarget && !fitsBelow && !fitsAbove
            val showBelow = !hasTarget || fitsBelow

            val maxTooltipSurfaceDp = with(density) { maxSurfaceBudgetPx.toDp() }
            val pointerTotalH = if (hasTarget && !isOverlayFallback) pointerHeightPx else 0f
            val strictMaxCardTopPx = (containerH - effectiveCardH - pointerTotalH - maxBottomMarginPx)
                .coerceAtLeast(minTopPx)

            val rawCardTopPx = when {
                !hasTarget -> ((containerH - effectiveCardH) / 2f)
                isOverlayFallback -> {
                    // Float cleanly inside bottom visible area (or top if substantially clearer above)
                    if (spaceAboveTarget > spaceBelowTarget * 1.4f && targetTop > containerH * 0.35f) {
                        minTopPx
                    } else {
                        strictMaxCardTopPx
                    }
                }
                showBelow -> animTop + animHeight + safetyGapPx
                else -> animTop - effectiveCardH - pointerHeightPx - safetyGapPx
            }

            val cardTopPx = rawCardTopPx.coerceIn(minTopPx, strictMaxCardTopPx)
            val showPointer = hasTarget && !isOverlayFallback && if (showBelow) {
                cardTopPx >= animTop + animHeight - 2f
            } else {
                cardTopPx + effectiveCardH + pointerHeightPx <= animTop + 2f
            }

            val arrowXNorm = if (hasTarget) {
                ((animLeft + animWidth / 2f - horizontalMarginPx) / (containerW - horizontalMarginPx * 2f).coerceAtLeast(1f))
                    .coerceIn(0.12f, 0.88f)
            } else {
                0.5f
            }

            val progressFraction by animateFloatAsState(
                targetValue = ((controller.currentIndex + 1).toFloat() / controller.totalSteps.toFloat()).coerceIn(0f, 1f),
                animationSpec = tween(if (reduceMotion) 0 else 200, easing = FastOutSlowInEasing),
                label = "sp_progress"
            )

            if (!step.requiresTarget) {
                // Step 01 Opening Welcome Modal Card (strictly centered, no background cutout frame)
                val welcomeBulletIcons = remember {
                    listOf(
                        Icons.AutoMirrored.Rounded.MenuBook,
                        Icons.Rounded.Verified,
                        Icons.Rounded.AutoAwesome
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xEE0B1410),
                        border = BorderStroke(1.dp, goldMid.copy(alpha = 0.42f)),
                        shadowElevation = 16.dp,
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth()
                            .heightIn(max = maxTooltipSurfaceDp)
                            .testTag("spotlight_tooltip_card")
                    ) {
                        Box(modifier = Modifier.testTag("spotlight_welcome_card")) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = goldStart.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, goldMid.copy(alpha = 0.30f))
                                ) {
                                    Text(
                                        text = step.sectionBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = goldMid,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%02d / %02d",
                                        controller.currentIndex + 1,
                                        controller.totalSteps
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.84f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(progressFraction)
                                        .clip(RoundedCornerShape(50))
                                        .background(borderGradient)
                                )
                            }

                            // Mishkat emblem inside a soft golden halo
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(
                                        brush = Brush.radialGradient(
                                            listOf(
                                                goldStart.copy(alpha = 0.30f + pulse * 0.10f),
                                                goldMid.copy(alpha = 0.12f),
                                                Color.Transparent
                                            )
                                        ),
                                        shape = CircleShape
                                    )
                                    .padding(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF102019),
                                    border = BorderStroke(1.dp, goldMid.copy(alpha = 0.45f)),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.mishkat_logo_foreground),
                                        contentDescription = "شعار مشكاة",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(5.dp)
                                    )
                                }
                            }

                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 20.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )

                            if (step.subtitle.isNotBlank()) {
                                Text(
                                    text = step.subtitle,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = goldMid.copy(alpha = 0.92f),
                                    textAlign = TextAlign.Center
                                )
                            }

                            HorizontalDivider(color = goldMid.copy(alpha = 0.16f))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                step.bullets.forEachIndexed { idx, bullet ->
                                    val bulletIcon = welcomeBulletIcons.getOrElse(idx) { Icons.Rounded.Verified }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = goldStart.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, goldMid.copy(alpha = 0.28f)),
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = bulletIcon,
                                                contentDescription = null,
                                                tint = goldMid,
                                                modifier = Modifier
                                                    .padding(5.dp)
                                                    .size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = bullet,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp
                                            ),
                                            color = Color.White.copy(alpha = 0.92f),
                                            softWrap = true
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            Button(
                                onClick = { controller.next() },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color(0xFF14110A)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .background(
                                        Brush.horizontalGradient(listOf(goldStart, goldMid, goldEnd)),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .testTag("spotlight_next_btn")
                            ) {
                                Text(
                                    text = "ابدأ الجولة التعريفية",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF14110A)
                                )
                            }

                            TextButton(
                                onClick = { controller.skip() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("spotlight_skip_btn")
                            ) {
                                Text(
                                    text = "تخطي الجولة",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        }
                    }
                }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .widthIn(max = 520.dp)
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, cardTopPx.roundToInt()) }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Connected light pointer when card is cleanly below target
                    if (showPointer && showBelow) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        ) {
                            val cx = size.width * arrowXNorm
                            val half = with(density) { 10.dp.toPx() }
                            val p = Path().apply {
                                moveTo(cx, 0f)
                                lineTo(cx - half, size.height)
                                lineTo(cx + half, size.height)
                                close()
                            }
                            drawPath(p, color = Color(0xEB0E1713))
                            drawLine(goldMid.copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx - half, size.height), strokeWidth = with(density) { 1.dp.toPx() })
                            drawLine(goldMid.copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx + half, size.height), strokeWidth = with(density) { 1.dp.toPx() })
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (isOverlayFallback) Color(0xF50A1310) else Color(0xEB0E1713),
                        border = BorderStroke(
                            if (isOverlayFallback) 1.25.dp else 1.dp,
                            goldMid.copy(alpha = if (isOverlayFallback) 0.48f else 0.30f)
                        ),
                        shadowElevation = if (isOverlayFallback) 24.dp else 16.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxTooltipSurfaceDp)
                            .onSizeChanged { size ->
                                val measuredH = size.height.toFloat()
                                if (measuredH > 1f && measuredSurfaceHeightPx != measuredH) {
                                    measuredSurfaceHeightPx = measuredH
                                }
                            }
                            .testTag("spotlight_tooltip_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Top row: Section badge + Western step counter (01 / 21) + Skip button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = goldStart.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, goldMid.copy(alpha = 0.30f))
                                ) {
                                    Text(
                                        text = step.sectionBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = goldMid,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%02d / %02d",
                                            controller.currentIndex + 1,
                                            controller.totalSteps
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.84f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    TextButton(
                                        onClick = { controller.skip() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("spotlight_skip_btn")
                                    ) {
                                        Text(
                                            text = "تخطي",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = goldMid.copy(alpha = 0.88f),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            // Thin animated gold progress bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(progressFraction)
                                        .clip(RoundedCornerShape(50))
                                        .background(borderGradient)
                                )
                            }

                            // Title + icon
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = goldStart.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, goldMid.copy(alpha = 0.30f))
                                ) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = goldMid,
                                        modifier = Modifier
                                            .padding(7.dp)
                                            .size(20.dp)
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.5.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    softWrap = true
                                )
                            }

                            // Full readable description (no ellipsis!)
                            if (step.description.isNotBlank()) {
                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 21.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.90f),
                                    softWrap = true
                                )
                            }

                            // Bulleted explanation (e.g., Step 19 action icons)
                            if (step.bullets.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    step.bullets.forEach { bullet ->
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 8.dp)
                                                    .size(5.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(goldMid)
                                            )
                                            Text(
                                                text = bullet,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 13.sp,
                                                    lineHeight = 19.sp
                                                ),
                                                color = Color.White.copy(alpha = 0.90f),
                                                softWrap = true
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            // Strictly manual navigation buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!controller.isFirstStep) {
                                    OutlinedButton(
                                        onClick = { controller.previous() },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White.copy(alpha = 0.06f),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(0.42f)
                                            .height(48.dp)
                                            .testTag("spotlight_prev_btn")
                                    ) {
                                        Text("السابق", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Button(
                                    onClick = { controller.next() },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        contentColor = Color(0xFF14110A)
                                    ),
                                    modifier = Modifier
                                        .weight(if (controller.isFirstStep) 1f else 0.58f)
                                        .height(48.dp)
                                        .background(
                                            Brush.horizontalGradient(listOf(goldStart, goldMid, goldEnd)),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .testTag("spotlight_next_btn")
                                ) {
                                    Text(
                                        text = if (controller.isLastStep) "ابدأ التصفح" else "التالي",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF14110A)
                                    )
                                }
                            }
                        }
                    }

                    // Connected light pointer when card is cleanly above target
                    if (showPointer && !showBelow) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        ) {
                            val cx = size.width * arrowXNorm
                            val half = with(density) { 10.dp.toPx() }
                            val p = Path().apply {
                                moveTo(cx, size.height)
                                lineTo(cx - half, 0f)
                                lineTo(cx + half, 0f)
                                close()
                            }
                            drawPath(p, color = Color(0xEB0E1713))
                            drawLine(goldMid.copy(alpha = 0.45f), Offset(cx, size.height), Offset(cx - half, 0f), strokeWidth = with(density) { 1.dp.toPx() })
                            drawLine(goldMid.copy(alpha = 0.45f), Offset(cx, size.height), Offset(cx + half, 0f), strokeWidth = with(density) { 1.dp.toPx() })
                        }
                    }
                }
            }
            }
        }
    }
}
