package com.example.mishkat.ui.components

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.model.HadithType
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun MishkatCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    reduceMotion: Boolean = false,
    containerColor: Color = LocalMishkatColors.current.surfaceContainerLow,
    borderColor: Color = LocalMishkatColors.current.cardBorder,
    cornerRadius: Dp = 18.dp,
    elevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && !effectiveReduceMotion) 0.978f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 520f),
        label = "CardPressScale"
    )
    val effectiveBorder by animateColorAsState(
        targetValue = if (isPressed && onClick != null) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            borderColor
        },
        animationSpec = tween(durationMillis = 150),
        label = "CardBorderColor"
    )

    if (onClick != null) {
        OutlinedCard(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = RoundedCornerShape(cornerRadius),
            colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, effectiveBorder),
            elevation = CardDefaults.outlinedCardElevation(defaultElevation = elevation),
            content = content
        )
    } else {
        OutlinedCard(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(cornerRadius),
            colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, borderColor),
            elevation = CardDefaults.outlinedCardElevation(defaultElevation = elevation),
            content = content
        )
    }
}

/** Dedicated prophetic Matn container (`matn-surface`), with optional gold right-edge accent bar (for Qudsi). */
@Composable
fun MatnSurfaceBox(
    modifier: Modifier = Modifier,
    withBorder: Boolean = false,
    accentStartBar: Boolean = false,
    cornerRadius: Dp = 14.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val extColors = LocalMishkatColors.current
    Surface(
        color = extColors.matnSurface,
        shape = RoundedCornerShape(cornerRadius),
        border = if (withBorder) BorderStroke(1.dp, extColors.cardBorder) else null,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            if (accentStartBar) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.secondary)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/** Rounded-full pill search bar matching the Stitch / Mishkat design system. */
@Composable
fun MishkatRoundedSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusedBorder: Boolean = false,
    inputModifier: Modifier = Modifier
) {
    val extColors = LocalMishkatColors.current
    val borderCol = if (focusedBorder || query.isNotEmpty()) {
        MaterialTheme.colorScheme.primary
    } else {
        extColors.cardBorder
    }

    Surface(
        color = extColors.surfaceContainerLow,
        shape = CircleShape,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_search),
                contentDescription = null,
                tint = if (focusedBorder || query.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = inputModifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_x),
                        contentDescription = "مسح البحث",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Style 1: Icon button inside a rounded square or circle with >= 48.dp touch target and bouncy press feel */
@Composable
fun MishkatIconBoxButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    circular: Boolean = false,
    reduceMotion: Boolean = false,
    activeTint: Color = MaterialTheme.colorScheme.primary
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !effectiveReduceMotion) 0.87f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
        label = "IconBtnScale"
    )
    val extColors = LocalMishkatColors.current
    val shape = if (circular) CircleShape else RoundedCornerShape(13.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            else -> extColors.surfaceContainerLow
        },
        animationSpec = tween(durationMillis = 140),
        label = "IconBtnBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> extColors.cardBorder.copy(alpha = 0.8f)
        },
        animationSpec = tween(durationMillis = 140),
        label = "IconBtnBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected -> activeTint
            isPressed -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 120),
        label = "IconBtnTint"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = activeTint.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = bgColor,
            shape = shape,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = if (isPressed || selected) 0.dp else 1.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/** Style 2: Filled primary action button with tactile spring rebound and elevation drop */
@Composable
fun MishkatPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    reduceMotion: Boolean = false,
    pillShape: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !effectiveReduceMotion) 0.945f else 1f,
        animationSpec = spring(dampingRatio = 0.54f, stiffness = 500f),
        label = "BtnPressScale"
    )
    val shadowDp by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            isPressed -> 0.dp
            else -> 4.dp
        },
        animationSpec = tween(durationMillis = 120),
        label = "BtnShadow"
    )
    val shape = if (pillShape) CircleShape else RoundedCornerShape(15.dp)

    Button(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = shadowDp,
                shape = shape,
                ambientColor = containerColor.copy(alpha = 0.35f),
                spotColor = containerColor.copy(alpha = 0.35f)
            ),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Style 3: Outlined secondary action button with smooth surface & border press reaction */
@Composable
fun MishkatSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    @DrawableRes trailingIconRes: Int? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    pillShape: Boolean = false,
    reduceMotion: Boolean = false
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !effectiveReduceMotion) 0.945f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "SecBtnScale"
    )
    val extColors = LocalMishkatColors.current
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            else -> extColors.surfaceContainerLow
        },
        animationSpec = tween(durationMillis = 140),
        label = "SecBtnBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.onSecondaryContainer
            isPressed -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 120),
        label = "SecBtnFg"
    )
    val borderCol by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> extColors.cardBorder
        },
        animationSpec = tween(durationMillis = 140),
        label = "SecBtnBorder"
    )

    OutlinedButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = if (pillShape) CircleShape else RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderCol),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bgColor,
            contentColor = fgColor,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        ),
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIconRes != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                painter = painterResource(id = trailingIconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Style 4: Clean text button with soft press scale and unified Lucide icon */
@Composable
fun MishkatTextIconButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    reduceMotion: Boolean = false,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !effectiveReduceMotion) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 540f),
        label = "TextBtnScale"
    )
    TextButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = CircleShape,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (iconRes != null) {
            Icon(painter = painterResource(id = iconRes), contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Style 5: Capsule filter / category chip button with bouncy press and animated selection elevation */
@Composable
fun MishkatCapsuleButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    reduceMotion: Boolean = false
) {
    val view = LocalView.current
    val effectiveReduceMotion = LocalReducedMotion.current || reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !effectiveReduceMotion) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f),
        label = "CapsuleScale"
    )
    val elevation by animateDpAsState(
        targetValue = when {
            isPressed -> 0.dp
            selected -> 2.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = 140),
        label = "CapsuleElev"
    )
    val extColors = LocalMishkatColors.current
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            else -> extColors.surfaceContainerLow
        },
        animationSpec = tween(durationMillis = 160),
        label = "CapsuleBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.onPrimary
            isPressed -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 140),
        label = "CapsuleFg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else -> extColors.cardBorder
        },
        animationSpec = tween(durationMillis = 160),
        label = "CapsuleBorder"
    )

    Surface(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        interactionSource = interactionSource,
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor,
        shadowElevation = elevation,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MishkatSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun MishkatGradeBadge(grade: String) {
    val ext = LocalMishkatColors.current
    val (bg, fg) = when {
        grade.contains("صحيح") -> ext.gradeSahihBg to ext.gradeSahihText
        grade.contains("حسن") -> ext.gradeHasanBg to ext.gradeHasanText
        else -> ext.gradeWeakBg to ext.gradeWeakText
    }
    Surface(
        color = bg,
        shape = CircleShape
    ) {
        Text(
            text = grade,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MishkatSkeletonCard(modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val alpha = if (reducedMotion) {
        0.55f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "SkeletonPulse")
        val animatedAlpha by infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "SkeletonAlpha"
        )
        animatedAlpha
    }
    val placeholderCol = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    MishkatCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(modifier = Modifier.width(120.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(placeholderCol))
                Box(modifier = Modifier.width(64.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(placeholderCol))
            }
            Box(modifier = Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(6.dp)).background(placeholderCol))
            Box(modifier = Modifier.fillMaxWidth(0.92f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(placeholderCol))
            Box(modifier = Modifier.fillMaxWidth(0.68f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(placeholderCol))
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.width(40.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(placeholderCol))
                Box(modifier = Modifier.width(40.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(placeholderCol))
                Box(modifier = Modifier.width(40.dp).height(40.dp).clip(RoundedCornerShape(10.dp)).background(placeholderCol))
            }
        }
    }
}

@Composable
fun MishkatEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val extColors = LocalMishkatColors.current
    Surface(
        color = extColors.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, extColors.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = extColors.surfaceContainer,
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                MishkatSecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    selected = true,
                    pillShape = true
                )
            }
        }
    }
}

@Composable
fun MishkatHadithTypeBadge(type: HadithType, modifier: Modifier = Modifier) {
    val ext = LocalMishkatColors.current
    val (bg, fg) = when (type) {
        HadithType.PROPHETIC -> ext.gradeSahihBg to ext.gradeSahihText
        HadithType.QUDSI -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        HadithType.ATHAR -> ext.gradeHasanBg to ext.gradeHasanText
        HadithType.DHIKR -> ext.surfaceContainer to MaterialTheme.colorScheme.primary
        HadithType.CHAPTER_HEADING -> ext.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = CircleShape,
        modifier = modifier
    ) {
        Text(
            text = type.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

/**
 * Reusable Material 3 long-press tooltip wrapper displaying an Arabic hint on icon buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MishkatTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tooltipState = rememberTooltipState()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        },
        state = tooltipState,
        modifier = modifier,
        content = content
    )
}

