package com.example.mishkat.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.ui.theme.LocalReadingFontFamily
import com.example.mishkat.ui.theme.readingFontFamilyForKey
import com.example.mishkat.ui.theme.readingFontLabel
import com.example.mishkat.ui.theme.readingFontSubtitle

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    val readingFont = LocalReadingFontFamily.current
    var adminTapCount by remember { mutableIntStateOf(0) }
    var lastAdminTapMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        // Contextual Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "رجوع",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                onClick = { viewModel.currentTab = viewModel.previousTab.takeIf { it != "settings" } ?: "home" }
            )
            Text(
                text = "الإعدادات",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }

        HorizontalDivider(color = extColors.cardBorder)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // 1. Appearance & Dark Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "المظهر والوضع الليلي",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            color = extColors.surfaceContainer,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    "light" to "فاتح",
                                    "dark" to "داكن",
                                    "system" to "تلقائي"
                                ).forEach { (key, label) ->
                                    val selected = prefs.themeMode == key
                                    Surface(
                                        onClick = { viewModel.setTheme(key) },
                                        color = if (selected) extColors.surfaceBright else extColors.surfaceContainer,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("theme_chip_$key")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تباين مريح للقراءة الليلية", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "ألوان أهدأ للعين مع تباعد أسطر أوسع",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.comfortableReadingMode,
                                onCheckedChange = { viewModel.setComfortableReadingMode(it) }
                            )
                        }

                        HorizontalDivider(color = extColors.cardBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تقليل الحركة والأنيميشن", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "تقليل التأثيرات الحركية عند الانتقال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.reduceMotion,
                                onCheckedChange = { viewModel.setReduceMotion(it) }
                            )
                        }
                    }
                }
            }

            // 2. Font Size & Reading
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "حجم خط الأحاديث والقراءة",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("حجم نص الحديث", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "${prefs.readingFontSize.toInt()} نقطة",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Slider(
                                value = prefs.readingFontSize,
                                onValueChange = { viewModel.setReadingFontSize(it) },
                                valueRange = 14f..26f,
                                steps = 11
                            )

                            // Live Preview
                            val sample = "عَنْ أَبِي هُرَيْرَةَ رَضِيَ اللَّهُ عَنْهُ، قَالَ: قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: «مَنْ كَانَ يُؤْمِنُ بِاللَّهِ وَالْيَوْمِ الآخِرِ فَلْيَقُلْ خَيْرًا أَوْ لِيَصْمُتْ»."
                            val previewAnnotated = remember(
                                prefs.highlightMatnEnabled,
                                prefs.showTashkeel,
                                extColors.matnHighlightBg,
                                extColors.isnadText
                            ) {
                                HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
                                    fullText = sample,
                                    matnHighlightBg = extColors.matnHighlightBg,
                                    isnadColor = extColors.isnadText,
                                    highlightMatn = prefs.highlightMatnEnabled,
                                    showTashkeel = prefs.showTashkeel
                                )
                            }
                            MatnSurfaceBox(cornerRadius = 12.dp, contentPadding = PaddingValues(14.dp)) {
                                Text(
                                    text = previewAnnotated,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = readingFont,
                                        fontSize = prefs.readingFontSize.sp,
                                        lineHeight = (prefs.readingFontSize * (prefs.readingLineSpacing + if (prefs.comfortableReadingMode) 0.15f else 0f)).sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = extColors.onMatnSurface
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "نوع الخط العربي",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "خط القاهرة أو المراعي يُطبَّق على الواجهة والأحاديث، وأميري ونسخ لنصوص الأحاديث.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val fontRows = listOf(
                                listOf("cairo", "almarai"),
                                listOf("amiri", "naskh")
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                fontRows.forEach { rowKeys ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowKeys.forEach { key ->
                                            val isSelected = prefs.readingFontFamily == key
                                            val sampleFamily = readingFontFamilyForKey(key)
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                                                } else {
                                                    extColors.surfaceContainer
                                                },
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.6.dp else 0.8.dp,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        extColors.cardBorder
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { viewModel.setReadingFontFamily(key) }
                                                    .testTag("font_chip_$key")
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "أبجد",
                                                            fontFamily = sampleFamily,
                                                            fontSize = 20.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isSelected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            }
                                                        )
                                                        if (isSelected) {
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(18.dp)
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Text(
                                                                        text = "✓",
                                                                        fontSize = 11.sp,
                                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = readingFontLabel(key),
                                                        fontFamily = sampleFamily,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = readingFontSubtitle(key),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("تباعد الأسطر", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = String.format("%.2f×", prefs.readingLineSpacing),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = prefs.readingLineSpacing,
                                onValueChange = { viewModel.setReadingLineSpacing(it) },
                                valueRange = 1.45f..2.25f,
                                steps = 7
                            )
                        }

                        HorizontalDivider(color = extColors.cardBorder)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تظليل المتن النبوي", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "تمييز كلام النبي ﷺ عن الإسناد",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.highlightMatnEnabled,
                                onCheckedChange = { viewModel.setHighlightMatnEnabled(it) },
                                modifier = Modifier.testTag("highlight_matn_switch")
                            )
                        }

                        HorizontalDivider(color = extColors.cardBorder)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("عرض التشكيل الكامل", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "إظهار الحركات أثناء القراءة",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.showTashkeel,
                                onCheckedChange = { viewModel.setShowTashkeel(it) },
                                modifier = Modifier.testTag("show_tashkeel_switch")
                            )
                        }

                        HorizontalDivider(color = extColors.cardBorder)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("إظهار الإسناد وسلسلة الرواة", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "إخفاء الإسناد للتركيز على المتن فقط",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.showIsnad,
                                onCheckedChange = { viewModel.setShowIsnad(it) },
                                modifier = Modifier.testTag("show_isnad_switch")
                            )
                        }
                    }
                }
            }

            // 2.5 Reading Plan Daily Goal
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "خطة القراءة اليومية",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "الهدف اليومي: ${prefs.dailyGoalTarget} أحاديث يومياً",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 5, 10, 15, 20).forEach { goal ->
                                MishkatCapsuleButton(
                                    label = "$goal أحاديث",
                                    selected = prefs.dailyGoalTarget == goal,
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.testTag("goal_chip_$goal"),
                                    onClick = { viewModel.setDailyGoalTarget(goal) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Flexible Multi-Schedule Notifications
            SettingsRemindersSection(viewModel)

            // 3.5 Local-First User Data & Backup
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "بيانات المستخدم والنسخ الاحتياطي",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { viewModel.openBackupRestoreScreen() }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_backup_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "تصدير واستيراد محلي آمن ونسخ تلقائي دون إنترنت",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("فتح", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider(color = extColors.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { viewModel.openUserDataOverviewScreen() }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_user_data_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("إدارة بيانات المستخدم", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "المجموعات، الوسوم، الحفظ، وسلامة المعرفات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("فتح", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider(color = extColors.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clickable { viewModel.replaySpotlightTour() }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_replay_tour_row"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Explore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "إعادة الجولة التعريفية",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "استعراض الشرح التفاعلي لأقسام وأدوات التطبيق من البداية",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("بدء", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // 4. App Info
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "معلومات التطبيق",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("قاعدة البيانات المحلية", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "مفعّلة دون إنترنت (47,159 نصاً)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = extColors.cardBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("المصدر المعتمد", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "open-hadith-data v1.1.0",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = extColors.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_version_row")
                                .clickable {
                                    val now = System.currentTimeMillis()
                                    adminTapCount = if (now - lastAdminTapMs < 2500L) adminTapCount + 1 else 1
                                    lastAdminTapMs = now
                                    if (adminTapCount >= 7) {
                                        adminTapCount = 0
                                        viewModel.openAuditCenterScreen()
                                    }
                                }
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الإصدار", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = BuildConfig.VERSION_NAME,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
