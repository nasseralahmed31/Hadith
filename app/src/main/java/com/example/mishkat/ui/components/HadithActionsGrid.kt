package com.example.mishkat.ui.components

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * Unified 3x2 Hadith actions component used across EVERY hadith card in Mishkat:
 *   Row 1: «نسخ الحديث» | «مشاركة»
 *   Row 2: «المفضلة»    | «المجموعات الشخصية»
 *   Row 3: «إضافة للحفظ» | «حفظ كصورة»
 *
 * - Normal tap on «نسخ الحديث» copies the full hadith (isnad + matn) WITH tashkeel.
 * - Long press on «نسخ الحديث» opens a menu with «نسخ الحديث بالتشكيل» and «نسخ الحديث دون تشكيل»
 *   without executing normal copy first.
 * - «المفضلة» and «إضافة للحفظ» are strictly separate features with independent data/state.
 * - Personal collections bottom sheet & create dialog are hosted locally here so every screen
 *   gets full working functionality with zero duplicated boilerplate.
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

    val memItem by remember(uid) {
        viewModel.memorizationFlow.map { list -> list.firstOrNull { it.hadithUid == uid } }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.memorizationFlow.value.firstOrNull { it.hadithUid == uid })

    val personalCollections by viewModel.personalCollectionsFlow.collectAsState()
    val assignedCollectionIds by remember(uid) {
        viewModel.hadithCollectionsMapFlow.map { map -> map[uid].orEmpty().toSet() }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.hadithCollectionsMapFlow.value[uid].orEmpty().toSet())

    var showQuickCollectionsSheet by rememberSaveable(uid) { mutableStateOf(false) }
    var showCreateCollectionDialog by rememberSaveable(uid) { mutableStateOf(false) }
    var createCollectionError by remember(uid) { mutableStateOf<String?>(null) }

    val debouncedShare = rememberDebouncedAction(cooldownMs = 350L) {
        val fullBody = HadithCopyHelper.buildFullHadithCopyText(hadith)
        val sourceLine = buildString {
            if (collectionName.isNotBlank()) {
                append("\n\nالمصدر: ")
                append(collectionName)
                hadith.displayNumber?.let { append(" (حديث $it)") }
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "من مكتبة مِشكاة:\n\n$fullBody$sourceLine")
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الحديث"))
    }

    val debouncedOpenCardDialog = rememberDebouncedAction(cooldownMs = 300L) {
        viewModel.openCardDialog(hadith, collectionName)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hadith_actions_grid_$uid"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: نسخ الحديث | مشاركة
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InteractiveHadithCopyControl(
                contentDescription = "نسخ الحديث",
                reduceMotion = reducedMotion,
                modifier = Modifier
                    .weight(1f)
                    .testTag("action_copy_$uid"),
                onCopy = { withTashkeel ->
                    val fullBody = HadithCopyHelper.buildFullHadithCopyText(hadith)
                    val attribution = buildString {
                        if (collectionName.isNotBlank()) {
                            append("\n\n— ")
                            append(collectionName)
                            hadith.displayNumber?.let { append(" (#$it)") }
                        }
                    }
                    HadithCopyHelper.copyHadithToClipboard(
                        context = context,
                        hadithBody = fullBody,
                        withTashkeel = withTashkeel,
                        attributionSuffix = attribution,
                        clipLabel = "Hadith"
                    )
                    viewModel.showMessage(HadithCopyHelper.copyMessage(withTashkeel))
                }
            ) { isPressed, isMenuActive ->
                val scale by animateFloatAsState(
                    targetValue = if (isPressed && !reducedMotion) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                    label = "UnifiedCopyScale"
                )
                val bgColor by animateColorAsState(
                    targetValue = when {
                        isMenuActive -> MaterialTheme.colorScheme.secondaryContainer
                        isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        else -> extColors.surfaceContainerLow
                    },
                    animationSpec = tween(durationMillis = 140),
                    label = "UnifiedCopyBg"
                )
                val fgColor by animateColorAsState(
                    targetValue = when {
                        isMenuActive -> MaterialTheme.colorScheme.onSecondaryContainer
                        isPressed -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    animationSpec = tween(durationMillis = 120),
                    label = "UnifiedCopyFg"
                )
                val borderCol by animateColorAsState(
                    targetValue = when {
                        isMenuActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        else -> extColors.cardBorder
                    },
                    animationSpec = tween(durationMillis = 140),
                    label = "UnifiedCopyBorder"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    contentColor = fgColor,
                    border = BorderStroke(1.dp, borderCol),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_copy),
                            contentDescription = null,
                            tint = fgColor,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "نسخ الحديث",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            UnifiedActionButton(
                label = "مشاركة",
                iconRes = R.drawable.ic_lucide_share_2,
                accessibilityLabel = "مشاركة الحديث",
                reduceMotion = reducedMotion,
                onClick = debouncedShare,
                modifier = Modifier
                    .weight(1f)
                    .testTag("action_share_$uid")
            )
        }

        // Row 2: المفضلة | المجموعات الشخصية
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnifiedActionButton(
                label = "المفضلة",
                iconRes = if (isSaved) R.drawable.ic_lucide_heart_filled else R.drawable.ic_lucide_heart,
                accessibilityLabel = if (isSaved) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                active = isSaved,
                activeContainerColor = extColors.warmGoldAccent.copy(alpha = 0.14f),
                activeContentColor = extColors.warmGoldAccent,
                activeBorderColor = extColors.warmGoldAccent.copy(alpha = 0.55f),
                reduceMotion = reducedMotion,
                onClick = { viewModel.toggleSaveHadith(hadith, collectionName) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("action_favorite_$uid")
            )

            InteractiveCollectionActionButton(
                hadithUid = uid,
                collections = personalCollections,
                assignedCollectionIds = assignedCollectionIds,
                reduceMotion = reducedMotion,
                labelText = "المجموعات الشخصية",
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
                    .testTag("action_collections_$uid")
            )
        }

        // Row 3: إضافة للحفظ | حفظ كصورة
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isMemorizing = memItem != null
            UnifiedActionVectorButton(
                label = if (isMemorizing) memItem!!.status.labelAr else "إضافة للحفظ",
                accessibilityLabel = if (isMemorizing) "إزالة من قائمة الحفظ" else "إضافة للحفظ",
                active = isMemorizing,
                reduceMotion = reducedMotion,
                onClick = {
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
                    .weight(1f)
                    .testTag("action_memorize_$uid")
            )

            UnifiedActionButton(
                label = "حفظ كصورة",
                iconRes = R.drawable.ic_lucide_image,
                accessibilityLabel = "حفظ الحديث كصورة",
                reduceMotion = reducedMotion,
                onClick = debouncedOpenCardDialog,
                modifier = Modifier
                    .weight(1f)
                    .testTag("action_image_$uid")
            )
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
private fun UnifiedActionButton(
    label: String,
    iconRes: Int,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeContainerColor: Color? = null,
    activeContentColor: Color? = null,
    activeBorderColor: Color? = null,
    reduceMotion: Boolean = false
) {
    val view = LocalView.current
    val extColors = LocalMishkatColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "UnifiedActScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            active -> activeContainerColor ?: MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            else -> extColors.surfaceContainerLow
        },
        animationSpec = tween(140),
        label = "UnifiedActBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            active -> activeContentColor ?: MaterialTheme.colorScheme.onPrimaryContainer
            isPressed -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(120),
        label = "UnifiedActFg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            active -> activeBorderColor ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else -> extColors.cardBorder
        },
        animationSpec = tween(140),
        label = "UnifiedActBorder"
    )

    Surface(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        contentColor = fgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { contentDescription = accessibilityLabel }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnifiedActionVectorButton(
    label: String,
    accessibilityLabel: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false
) {
    val view = LocalView.current
    val extColors = LocalMishkatColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "UnifiedVecScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.secondaryContainer
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            else -> extColors.surfaceContainerLow
        },
        animationSpec = tween(140),
        label = "UnifiedVecBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.onSecondaryContainer
            isPressed -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(120),
        label = "UnifiedVecFg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.secondary
            isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else -> extColors.cardBorder
        },
        animationSpec = tween(140),
        label = "UnifiedVecBorder"
    )

    Surface(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        contentColor = fgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { contentDescription = accessibilityLabel }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Psychology,
                contentDescription = null,
                tint = if (active) fgColor else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
