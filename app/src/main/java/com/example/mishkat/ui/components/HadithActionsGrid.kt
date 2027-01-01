package com.example.mishkat.ui.components

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.local.userdb.CollectionMutationResult
import com.example.mishkat.data.local.userdb.MemorizationStatus
import com.example.mishkat.data.local.userdb.addOrUpdateMemorization
import com.example.mishkat.data.local.userdb.removeMemorizationItem
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.util.HadithCopyHelper
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Unified compact pill-shaped Hadith action bar matching the Mishkat design spec:
 * Single shared container with 6 horizontal outline icons (no labels beside icons):
 *   1. نسخ الحديث — Copy (tap: full hadith with tashkeel; long-press + drag: «نسخ بالتشكيل» / «نسخ دون تشكيل»)
 *   2. مشاركة — Share
 *   3. المفضلة — Heart (independent favorite toggle, active filled red token)
 *   4. المجموعات الشخصية — Folder (tap: existing collections sheet; long-press + drag: real collections popup)
 *   5. إضافة للحفظ — Bookmark (independent memorization toggle, active filled emerald primary token)
 *   6. حفظ كصورة — Image Download
 */
@Composable
fun HadithActionsGrid(
    hadith: Hadith,
    collectionName: String,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extColors = LocalMishkatColors.current
    val prefs by viewModel.prefsFlow.collectAsState()
    val reducedMotion = LocalReducedMotion.current || prefs.reduceMotion

    val uid = hadith.uniqueId

    val isSaved by remember(uid) {
        viewModel.savedHadithsFlow.map { list -> list.any { it.id == uid } }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.savedHadithsFlow.value.any { it.id == uid })

    val isMemorizing by remember(uid) {
        viewModel.memorizationFlow.map { list -> list.any { it.hadithUid == uid } }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.memorizationFlow.value.any { it.hadithUid == uid })

    val personalCollections by viewModel.personalCollectionsFlow.collectAsState()
    val assignedCollectionIds by remember(uid) {
        viewModel.hadithCollectionsMapFlow.map { map -> map[uid].orEmpty().toSet() }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.hadithCollectionsMapFlow.value[uid].orEmpty().toSet())
    val gradeEntry by remember(uid) {
        viewModel.gradesMapFlow.map { it[uid] }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.gradesMapFlow.value[uid])

    var showQuickCollectionsSheet by rememberSaveable(uid) { mutableStateOf(false) }
    var showCreateCollectionDialog by rememberSaveable(uid) { mutableStateOf(false) }
    var createCollectionError by remember(uid) { mutableStateOf<String?>(null) }

    // 1-second copy checkmark confirmation
    var copyConfirmActive by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(copyConfirmActive) {
        if (copyConfirmActive) {
            delay(MishkatMotion.COPY_CHECK_HOLD_MS)
            copyConfirmActive = false
        }
    }

    // Light spring pop triggers for Favorite (heart) and Memorization (bookmark)
    var favoritePopToken by remember(uid) { mutableIntStateOf(0) }
    val favoritePopScale = remember(uid) { Animatable(1f) }
    LaunchedEffect(favoritePopToken) {
        if (favoritePopToken > 0 && !reducedMotion) {
            favoritePopScale.snapTo(1f)
            favoritePopScale.animateTo(1.26f, animationSpec = tween(durationMillis = 85))
            favoritePopScale.animateTo(1f, animationSpec = MishkatMotion.popSpring)
        } else {
            favoritePopScale.snapTo(1f)
        }
    }

    var memorizePopToken by remember(uid) { mutableIntStateOf(0) }
    val memorizePopScale = remember(uid) { Animatable(1f) }
    LaunchedEffect(memorizePopToken) {
        if (memorizePopToken > 0 && !reducedMotion) {
            memorizePopScale.snapTo(1f)
            memorizePopScale.animateTo(1.26f, animationSpec = tween(durationMillis = 85))
            memorizePopScale.animateTo(1f, animationSpec = MishkatMotion.popSpring)
        } else {
            memorizePopScale.snapTo(1f)
        }
    }

    val debouncedShare = rememberDebouncedAction(cooldownMs = 350L) {
        val fullBody = HadithCopyHelper.buildFullHadithCopyText(hadith)
        val baseSourceLine = buildString {
            if (collectionName.isNotBlank()) {
                append("\n\nالمصدر: ")
                append(collectionName)
                hadith.displayNumber?.let { append(" (حديث $it)") }
            }
        }
        val sourceLine = HadithCopyHelper.appendGradeToAttribution(
            baseAttribution = baseSourceLine,
            gradeEntry = gradeEntry,
            legacyGradeAr = hadith.cleanGrade
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "من مكتبة مِشكاة:\n\n$fullBody$sourceLine")
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
    }

    val debouncedOpenCardDialog = rememberDebouncedAction(cooldownMs = 300L) {
        viewModel.openCardDialog(hadith, collectionName)
    }

    val defaultIconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val activeIconBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Surface(
        shape = CircleShape,
        color = extColors.surfaceContainerLow,
        border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("hadith_actions_grid_$uid")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. نسخ الحديث — Copy (tap: full hadith with tashkeel; long-press + drag: options)
            InteractiveHadithCopyControl(
                contentDescription = "نسخ الحديث",
                gestureKey = uid,
                reduceMotion = reducedMotion,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .minimumInteractiveComponentSize()
                    .testTag("action_copy_$uid"),
                onCopy = { withTashkeel ->
                    val fullBody = HadithCopyHelper.buildFullHadithCopyText(hadith)
                    val baseAttribution = buildString {
                        if (collectionName.isNotBlank()) {
                            append("\n\n— ")
                            append(collectionName)
                            hadith.displayNumber?.let { append(" (#$it)") }
                        }
                    }
                    val attribution = HadithCopyHelper.appendGradeToAttribution(
                        baseAttribution = baseAttribution,
                        gradeEntry = gradeEntry,
                        legacyGradeAr = hadith.cleanGrade
                    )
                    HadithCopyHelper.copyHadithToClipboard(
                        context = context,
                        hadithBody = fullBody,
                        withTashkeel = withTashkeel,
                        attributionSuffix = attribution,
                        clipLabel = "Hadith"
                    )
                    viewModel.showMessage(HadithCopyHelper.copyMessage(withTashkeel))
                    copyConfirmActive = true
                }
            ) { isPressed, isMenuActive ->
                val copyTint = when {
                    copyConfirmActive || isMenuActive || isPressed -> MaterialTheme.colorScheme.primary
                    else -> defaultIconTint
                }
                val copyBg = when {
                    copyConfirmActive || isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    isPressed -> activeIconBg.copy(alpha = 0.7f)
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(copyBg),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = copyConfirmActive,
                        transitionSpec = {
                            if (reducedMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                (scaleIn(initialScale = 0.65f, animationSpec = MishkatMotion.standardTween(MishkatMotion.FAST_MS)) +
                                    fadeIn(MishkatMotion.standardTween(MishkatMotion.FAST_MS))) togetherWith
                                    (scaleOut(targetScale = 0.7f, animationSpec = MishkatMotion.standardTween(110)) +
                                        fadeOut(MishkatMotion.standardTween(110)))
                            }
                        },
                        label = "CopyCheckmarkTransition"
                    ) { isCopied ->
                        if (isCopied) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "تم نسخ الحديث",
                                tint = copyTint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag("action_copy_check_$uid")
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_lucide_copy),
                                contentDescription = "نسخ الحديث",
                                tint = copyTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 2. مشاركة — Share
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                MishkatTooltip(
                    text = "مشاركة الحديث",
                    modifier = Modifier.fillMaxSize()
                ) {
                    PillActionIconButton(
                        iconRes = R.drawable.ic_lucide_share_2,
                        contentDescription = "مشاركة",
                        tint = defaultIconTint,
                        reduceMotion = reducedMotion,
                        onClick = debouncedShare,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("action_share_$uid")
                    )
                }
            }

            // 3. المفضلة — Heart (independent from Memorization/Bookmark) with spring pop
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                MishkatTooltip(
                    text = if (isSaved) "إزالة من المفضلة" else "إضافة للمفضلة",
                    modifier = Modifier.fillMaxSize()
                ) {
                    PillActionIconButton(
                        iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                        contentDescription = if (isSaved) "إزالة من المفضلة" else "المفضلة",
                        tint = if (isSaved) extColors.favoriteActive else defaultIconTint,
                        popScale = favoritePopScale.value,
                        reduceMotion = reducedMotion,
                        onClick = {
                            favoritePopToken++
                            viewModel.toggleSaveHadith(hadith, collectionName)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("action_favorite_$uid")
                    )
                }
            }

            // 4. المجموعات الشخصية — Folder (tap: sheet; long-press + drag: real collections popup)
            val isInAnyCollection = assignedCollectionIds.isNotEmpty()
            InteractiveCollectionActionButton(
                hadithUid = uid,
                collections = personalCollections,
                assignedCollectionIds = assignedCollectionIds,
                reduceMotion = reducedMotion,
                labelText = "المجموعات الشخصية",
                showAllCollectionsInPopup = true,
                onSingleTapOpenSheet = { showQuickCollectionsSheet = true },
                onSwipeCreateNew = {
                    createCollectionError = null
                    showCreateCollectionDialog = true
                },
                onSwipeAddToCollection = { col ->
                    val res = viewModel.userDataRepo.addHadithToCollection(col.collectionId, uid)
                    if (res.added) {
                        viewModel.showMessage("أُضيف الحديث إلى «${col.name}»")
                    } else if (res.alreadyExists) {
                        viewModel.showMessage("الحديث موجود بالفعل في «${col.name}»")
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .minimumInteractiveComponentSize()
                    .testTag("action_collections_$uid"),
                customContent = { isPressed, isMenuActive ->
                    val folderTint = when {
                        isMenuActive || isInAnyCollection -> MaterialTheme.colorScheme.primary
                        isPressed -> MaterialTheme.colorScheme.onSurface
                        else -> defaultIconTint
                    }
                    PillActionIconVisual(
                        iconRes = if (isInAnyCollection) R.drawable.ic_lucide_folder_filled else R.drawable.ic_lucide_folder,
                        contentDescription = "المجموعات الشخصية",
                        tint = folderTint,
                        isPressed = isPressed,
                        isHighlighted = isMenuActive,
                        highlightBg = if (isMenuActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else activeIconBg,
                        reduceMotion = reducedMotion
                    )
                }
            )

            // 5. إضافة للحفظ — Bookmark (independent memorization toggle) with spring pop
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                MishkatTooltip(
                    text = if (isMemorizing) "إزالة من قائمة الحفظ" else "حفظ للمراجعة",
                    modifier = Modifier.fillMaxSize()
                ) {
                    PillActionIconButton(
                        iconRes = if (isMemorizing) R.drawable.ic_lucide_bookmark_filled else R.drawable.ic_lucide_bookmark,
                        contentDescription = if (isMemorizing) "إزالة من قائمة الحفظ" else "إضافة للحفظ",
                        tint = if (isMemorizing) MaterialTheme.colorScheme.primary else defaultIconTint,
                        popScale = memorizePopScale.value,
                        reduceMotion = reducedMotion,
                        onClick = {
                            memorizePopToken++
                            if (isMemorizing) {
                                viewModel.userDataRepo.removeMemorizationItem(uid)
                                viewModel.showMessage("أُزيل الحديث من قائمة الحفظ")
                            } else {
                                viewModel.userDataRepo.addOrUpdateMemorization(
                                    uid,
                                    collectionName,
                                    MemorizationStatus.IN_PROGRESS
                                )
                                viewModel.showMessage("أُضيف الحديث إلى قائمة الحفظ والمراجعة")
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("action_memorize_$uid")
                    )
                }
            }

            // 6. حفظ كصورة — Image Download
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                MishkatTooltip(
                    text = "تصميم وحفظ كصورة",
                    modifier = Modifier.fillMaxSize()
                ) {
                    PillActionIconButton(
                        iconRes = R.drawable.ic_lucide_image_down,
                        contentDescription = "حفظ كصورة",
                        tint = defaultIconTint,
                        reduceMotion = reducedMotion,
                        onClick = debouncedOpenCardDialog,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("action_image_$uid")
                    )
                }
            }
        }
    }

    if (showQuickCollectionsSheet) {
        QuickCollectionBottomSheet(
            hadithUid = uid,
            collections = personalCollections,
            assignedCollectionIds = assignedCollectionIds,
            onToggleCollection = { col, shouldAdd ->
                if (shouldAdd) {
                    val res = viewModel.userDataRepo.addHadithToCollection(col.collectionId, uid)
                    if (res.added) viewModel.showMessage("أُضيف إلى «${col.name}»")
                } else {
                    viewModel.userDataRepo.removeHadithFromCollection(col.collectionId, uid)
                    viewModel.showMessage("أُزيل من «${col.name}»")
                }
            },
            onCreateNewClicked = {
                createCollectionError = null
                showCreateCollectionDialog = true
            },
            onDismiss = { showQuickCollectionsSheet = false }
        )
    }

    if (showCreateCollectionDialog) {
        PersonalCollectionEditorDialog(
            title = "إنشاء مجموعة شخصية جديدة",
            confirmLabel = "إنشاء وإضافة الحديث",
            autoAddNote = "سيُضاف هذا الحديث تلقائياً إلى المجموعة الجديدة فور حفظها.",
            errorMessage = createCollectionError,
            onConfirm = { name, desc, iconKey, colorKey ->
                when (
                    val res = viewModel.userDataRepo.createPersonalCollection(
                        rawName = name,
                        description = desc,
                        iconKey = iconKey,
                        colorKey = colorKey,
                        autoAddHadithUid = uid
                    )
                ) {
                    is CollectionMutationResult.Success -> {
                        showCreateCollectionDialog = false
                        viewModel.showMessage("تم إنشاء «${res.collection.name}» وإضافة الحديث إليها")
                    }
                    is CollectionMutationResult.Error -> createCollectionError = res.messageAr
                }
            },
            onDismiss = { showCreateCollectionDialog = false }
        )
    }
}

@Composable
private fun PillActionIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    popScale: Float = 1f,
    reduceMotion: Boolean = false
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val highlightBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 22.dp, color = tint.copy(alpha = 0.2f)),
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                }
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        PillActionIconVisual(
            iconRes = iconRes,
            contentDescription = contentDescription,
            tint = tint,
            isPressed = isPressed,
            isHighlighted = false,
            highlightBg = highlightBg,
            popScale = popScale,
            reduceMotion = reduceMotion
        )
    }
}

@Composable
private fun PillActionIconVisual(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    isPressed: Boolean,
    isHighlighted: Boolean,
    highlightBg: Color,
    reduceMotion: Boolean,
    popScale: Float = 1f
) {
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
        label = "PillIconScale"
    )
    val finalScale = pressScale * popScale
    val animTint by animateColorAsState(
        targetValue = tint,
        animationSpec = MishkatMotion.standardTween(120),
        label = "PillIconTint"
    )
    val bg by animateColorAsState(
        targetValue = when {
            isHighlighted -> highlightBg
            isPressed -> highlightBg.copy(alpha = 0.7f)
            else -> Color.Transparent
        },
        animationSpec = MishkatMotion.standardTween(120),
        label = "PillIconBg"
    )

    Box(
        modifier = Modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = finalScale
                scaleY = finalScale
            }
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = animTint,
            modifier = Modifier.size(20.dp)
        )
    }
}
