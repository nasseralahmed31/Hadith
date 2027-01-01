package com.example.mishkat.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.spotlightTarget
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun MoreScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val planStats = viewModel.readingPlanFlow.collectAsState().value
    val manifest = viewModel.manifest
    val daily = viewModel.dailyHadith
    val extColors = LocalMishkatColors.current

    val todayKey = viewModel.extendedStorage.todayDateKey()
    val todayRead = planStats.effectiveTodayCount(todayKey)
    val goal = prefs.dailyGoalTarget.coerceAtLeast(1)
    val streak = viewModel.extendedStorage.getEffectiveStreak()
    val ratio = (todayRead.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

    val spotlight = com.example.mishkat.ui.components.spotlight.LocalSpotlightController.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("more_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = if (spotlight?.isActive == true) 180.dp else 24.dp)
    ) {
        item(key = "more_header", contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "المزيد",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "الاكتشاف، التخصيص، وإحصاءات مكتبة مِشكاة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Section 1: Discovery & Knowledge
        item(key = "more_discovery", contentType = "menu_section") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "الاكتشاف والمعرفة",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Surface(
                    color = extColors.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_book_open,
                            title = "وِردي الحديثي",
                            subtitle = "خطة قراءة يومية مع عداد الإنجاز والتقويم والتذكير",
                            modifier = Modifier.testTag("more_wird_btn"),
                            onClick = { viewModel.openWirdScreen("overview") }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_sun,
                            title = "حديث اليوم",
                            subtitle = daily?.second ?: "ورد مختار يتجدد يومياً",
                            modifier = Modifier.testTag("more_daily_hadith_btn"),
                            onClick = {
                                if (daily != null) {
                                    viewModel.openHadithDetail(daily.first, daily.second)
                                } else {
                                    viewModel.navigateToTab("home")
                                }
                            }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_shuffle,
                            title = "حديث عشوائي للتأمل",
                            subtitle = "استكشاف فوري من كامل المكتبة دون تكرار متتالٍ",
                            modifier = Modifier.testTag("more_random_btn"),
                            onClick = { viewModel.openRandomHadithScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_sparkles,
                            title = "الأحاديث القدسية",
                            subtitle = "تصفح الأحاديث القدسية المجموعة من المصنفات",
                            modifier = Modifier.testTag("more_qudsi_btn"),
                            onClick = { viewModel.openQudsiScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_library,
                            title = "فهرس الرواة والصحابة",
                            subtitle = "استعرض الأحاديث مرتّبة بحسب الصحابي أو الراوي",
                            modifier = Modifier.testTag("more_narrators_btn"),
                            onClick = { viewModel.openNarratorsScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_book_open,
                            title = "الموسوعة الموضوعية",
                            subtitle = "الأحاديث مبوبةً ضمن التصنيفات والموضوعات الفرعية",
                            modifier = Modifier.testTag("more_topics_btn"),
                            onClick = { viewModel.openEncyclopediaHub(1) }
                        )
                        manifest?.collections?.find { it.id == "hisn" }?.let { hisn ->
                            HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                            MoreMenuRow(
                                iconRes = R.drawable.ic_lucide_heart,
                                title = "حصن المسلم",
                                subtitle = "أذكار وأدعية من الكتاب والسنة (${hisn.hadithCount} ذكراً)",
                                modifier = Modifier.testTag("more_hisn_btn"),
                                onClick = { viewModel.openCollection(hisn) }
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Reading Progress & Settings
        item(key = "more_progress_settings", contentType = "menu_section") {
            Column(
                modifier = Modifier.spotlightTarget(SpotlightKeys.MORE_PROGRESS_SETTINGS, 18f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "التقدم والإعدادات",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                MishkatCard(
                    onClick = { viewModel.openWirdScreen("overview") },
                    reduceMotion = prefs.reduceMotion,
                    cornerRadius = 20.dp,
                    modifier = Modifier.testTag("more_reading_plan_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "خطة القراءة اليومية",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (todayRead >= goal) {
                                        "أتممت وردك اليوم ($todayRead / $goal)"
                                    } else {
                                        "قرأت $todayRead من $goal أحاديث اليوم"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "سلسلة $streak ${if (streak == 1) "يوم" else "أيام"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = extColors.surfaceContainer
                        )
                        Text(
                            text = "إجمالي المقروء: ${planStats.totalReadCount.toLocaleString()} نصاً · اضغط لتعديل الهدف",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = extColors.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_settings,
                            title = "الإعدادات والتخصيص",
                            subtitle = "المظهر، الخطوط، التشكيل، السند، والإشعارات اليومية",
                            modifier = Modifier.testTag("more_settings_btn"),
                            onClick = { viewModel.openSettingsScreen() }
                        )
                    }
                }
            }
        }

        // Section 2b: Local User Data Management
        item(key = "more_user_data", contentType = "menu_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "إدارة بياناتي",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Surface(
                    color = extColors.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_bookmark,
                            title = "المجموعات الشخصية",
                            subtitle = "تنظيم الأحاديث في مجموعات مخصصة ومثبتة",
                            modifier = Modifier.testTag("more_personal_collections_btn"),
                            onClick = { viewModel.openPersonalCollectionsScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_sliders,
                            title = "الوسوم والتصنيفات",
                            subtitle = "إدارة الوسوم الجاهزة والمخصصة وتصفية الأحاديث",
                            modifier = Modifier.testTag("more_tags_btn"),
                            onClick = { viewModel.openTagsScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_sparkles,
                            title = "الحفظ والمراجعة",
                            subtitle = "جدول مراجعة ذكي ومستوى إتقان الأحاديث",
                            modifier = Modifier.testTag("more_memorization_btn"),
                            onClick = { viewModel.openMemorizationScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_history,
                            title = "النسخ الاحتياطي والاستعادة",
                            subtitle = "تصدير واستيراد محلي آمن مع نسخ تلقائي",
                            modifier = Modifier.testTag("more_backup_btn"),
                            onClick = { viewModel.openBackupRestoreScreen() }
                        )
                        HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                        MoreMenuRow(
                            iconRes = R.drawable.ic_lucide_library,
                            title = "إدارة بيانات المستخدم",
                            subtitle = "ملخص قاعدة SQLite وفحص المعرفات المرتبطة",
                            modifier = Modifier.testTag("more_user_data_btn"),
                            onClick = { viewModel.openUserDataOverviewScreen() }
                        )
                    }
                }
            }
        }

        // Section 3: Compact Offline Library Info Footer
        item(key = "more_footer", contentType = "footer") {
            Surface(
                color = extColors.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.mishkat_logo_foreground),
                        contentDescription = "شعار مِشكاة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Text(
                        text = "مِشكاة · موسوعة الحديث النبوي",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(manifest?.totalHadiths ?: 47159).toLocaleString()} نصاً • ${manifest?.collections?.size ?: 18} مصنفاً • تعمل كاملةً دون إنترنت",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreMenuRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            painter = painterResource(id = R.drawable.ic_lucide_chevron_left),
            contentDescription = "فتح",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
