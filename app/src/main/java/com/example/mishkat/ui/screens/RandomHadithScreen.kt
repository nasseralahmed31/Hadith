package com.example.mishkat.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.HadithLargeStyle
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.util.HadithCopyHelper

@Composable
fun RandomHadithScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val randomPair = viewModel.randomHadith
    val savedList = viewModel.savedHadithsFlow.collectAsState().value
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("random_hadith_screen"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "رجوع",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                onClick = { viewModel.currentTab = viewModel.previousTab.takeIf { it != "random" } ?: "home" }
            )
            Text(
                text = "حديث للتأمل",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.size(48.dp))
        }

        // Centered Large Contemplation Card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (randomPair == null) {
                MishkatSkeletonCard()
            } else {
                AnimatedContent(
                    targetState = randomPair,
                    transitionSpec = {
                        if (prefs.reduceMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn() togetherWith fadeOut()
                        }
                    },
                    label = "RandomScreenSwap"
                ) { (hadith, collectionName) ->
                    val isSaved = savedList.any { it.id == hadith.uniqueId }
                    val resolvedIsnad = hadith.resolvedIsnad
                    val resolvedMatn = hadith.resolvedMatn
                    val hasSeparated = hadith.hasSeparateIsnadAndMatn && resolvedMatn != null
                    val matnSourceText = if (hasSeparated) resolvedMatn!! else (resolvedMatn ?: "")

                    val highlightedMatn = remember(
                        hadith.uniqueId,
                        matnSourceText,
                        resolvedIsnad,
                        resolvedMatn,
                        prefs.highlightMatnEnabled,
                        prefs.showTashkeel,
                        extColors.matnHighlightBg,
                        extColors.isnadText
                    ) {
                        HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
                            fullText = matnSourceText,
                            isnadAr = if (hasSeparated) null else resolvedIsnad,
                            matnAr = resolvedMatn,
                            matnHighlightBg = extColors.matnHighlightBg,
                            isnadColor = extColors.isnadText,
                            highlightMatn = prefs.highlightMatnEnabled && !hadith.hasMissingMatn,
                            showTashkeel = prefs.showTashkeel
                        )
                    }

                    MishkatCard(
                        cornerRadius = 24.dp,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.mishkatSharedHadithBounds(
                            hadithUid = hadith.uniqueId,
                            reducedMotion = LocalReducedMotion.current || prefs.reduceMotion,
                            sourceKey = SharedHadithSource.RANDOM_SCREEN,
                            cornerRadius = 24.dp
                        ),
                        onClick = {
                            viewModel.openHadithDetail(
                                hadith = hadith,
                                collectionName = collectionName,
                                sharedSourceKey = SharedHadithSource.RANDOM_SCREEN
                            )
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(collectionName)
                                        hadith.displayNumber?.let { append(" • حديث $it") }
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MishkatHadithTypeBadge(type = hadith.hadithType)
                                    hadith.cleanGrade?.let { MishkatGradeBadge(grade = it) }
                                }
                            }

                            if (prefs.showIsnad) {
                                val narratorOrIsnad = resolvedIsnad ?: hadith.cleanNarrator?.let { "عن $it" }
                                narratorOrIsnad?.let { line ->
                                    val displayLine = if (prefs.showTashkeel) line else com.example.mishkat.data.search.ArabicNormalizer.stripTashkeelForDisplay(line)
                                    Text(
                                        text = displayLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readingFont),
                                        color = extColors.isnadText
                                    )
                                }
                            }

                            val fs = (prefs.readingFontSize + 1f).coerceIn(16f, 26f)
                            MatnSurfaceBox(
                                withBorder = true,
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(20.dp)
                            ) {
                                if (hadith.hasMissingMatn) {
                                    Text(
                                        text = "المتن النبوي غير متوفر في المصدر لهذا السجل.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    Text(
                                        text = highlightedMatn,
                                        style = HadithLargeStyle.copy(
                                            fontFamily = readingFont,
                                            fontSize = fs.sp,
                                            lineHeight = (fs * prefs.readingLineSpacing).sp
                                        ),
                                        color = extColors.onMatnSurface
                                    )
                                }
                            }

                            HorizontalDivider(color = extColors.cardBorder)

                            Text(
                                text = hadith.bookNameAr ?: collectionName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )

                            HadithActionsGrid(
                                hadith = hadith,
                                collectionName = collectionName,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }

        // Primary Fetch Another Hadith Footer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            MishkatSecondaryButton(
                text = if (viewModel.isLoadingRandomHadith) "جارٍ الاختيار..." else "حديث آخر",
                iconRes = R.drawable.ic_lucide_shuffle,
                selected = true,
                pillShape = true,
                enabled = !viewModel.isLoadingRandomHadith,
                reduceMotion = prefs.reduceMotion,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("random_another_btn"),
                onClick = { viewModel.pickNextRandomHadith() }
            )
        }
    }
}
