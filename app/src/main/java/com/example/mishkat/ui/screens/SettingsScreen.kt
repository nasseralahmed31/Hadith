package com.example.mishkat.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val extColors = LocalMishkatColors.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.testNotification()
        } else {
            viewModel.showMessage("لم تُمنح صلاحية الإشعارات")
        }
    }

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
                                        fontSize = prefs.readingFontSize.sp,
                                        lineHeight = (prefs.readingFontSize * if (prefs.comfortableReadingMode) 1.9f else 1.75f).sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = extColors.onMatnSurface
                                )
                            }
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
                    }
                }
            }

            // 3. Notifications
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "الإشعارات",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تنبيه حديث اليوم", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = String.format("إشعار يومي هادئ الساعة %02d:%02d", prefs.notificationHour, prefs.notificationMinute),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.notificationsEnabled,
                                onCheckedChange = { viewModel.toggleNotifications(it) },
                                modifier = Modifier.testTag("notifications_switch")
                            )
                        }

                        if (prefs.notificationsEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    6 to "06:00 صباحاً",
                                    8 to "08:00 صباحاً",
                                    13 to "01:00 ظهراً",
                                    18 to "06:00 مساءً",
                                    21 to "09:00 مساءً"
                                ).forEach { (hour, label) ->
                                    MishkatCapsuleButton(
                                        label = label,
                                        selected = prefs.notificationHour == hour,
                                        iconRes = R.drawable.ic_lucide_bell,
                                        reduceMotion = prefs.reduceMotion,
                                        onClick = { viewModel.updateNotificationTime(hour, 0) }
                                    )
                                }
                            }
                        }

                        MishkatPrimaryButton(
                            text = "اختبار الإشعار الفوري الآن",
                            iconRes = R.drawable.ic_lucide_bell,
                            pillShape = true,
                            reduceMotion = prefs.reduceMotion,
                            modifier = Modifier.fillMaxWidth().testTag("test_notification_btn"),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.testNotification()
                                }
                            }
                        )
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
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الإصدار", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "1.0.0",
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
