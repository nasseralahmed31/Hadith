package com.example.mishkat.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.MishkatCapsuleButton
import com.example.mishkat.ui.components.MishkatCard
import com.example.mishkat.ui.components.MishkatPrimaryButton
import com.example.mishkat.ui.components.MishkatSectionHeader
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
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MishkatSectionHeader(
            title = "الإعدادات والمظهر والقراءة",
            subtitle = "تخصيص الوضع الليلي، خط القراءة Cairo، وإشعارات رفيق السنة"
        )

        // 1. Theme Setting Card
        MishkatCard(reduceMotion = prefs.reduceMotion) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("مظهر التطبيق (الوضع الليلي)", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "اختر المظهر المناسب للعينين مع تكيّف تلقائي للبطاقات وتظليل المتن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        "system" to "تلقائي",
                        "light" to "فاتح",
                        "dark" to "داكن"
                    )
                    modes.forEach { (modeKey, modeTitle) ->
                        MishkatCapsuleButton(
                            label = modeTitle,
                            selected = prefs.themeMode == modeKey,
                            reduceMotion = prefs.reduceMotion,
                            onClick = { viewModel.setTheme(modeKey) },
                            modifier = Modifier.testTag("theme_chip_$modeKey")
                        )
                    }
                }
            }
        }

        // 2. Reading & Typography Preferences Card
        MishkatCard(reduceMotion = prefs.reduceMotion) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("الخط والقراءة (Cairo)", style = MaterialTheme.typography.titleMedium)
                }

                Text(
                    text = "حجم نص الحديث: ${prefs.readingFontSize.toInt()}sp",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Slider(
                    value = prefs.readingFontSize,
                    onValueChange = { viewModel.setReadingFontSize(it) },
                    valueRange = 14f..26f,
                    steps = 11
                )

                // Live Preview with Matn Highlighting
                val sample = "عَنْ أَبِي هُرَيْرَةَ رَضِيَ اللَّهُ عَنْهُ، قَالَ: قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: «مَنْ كَانَ يُؤْمِنُ بِاللَّهِ وَالْيَوْمِ الآخِرِ فَلْيَقُلْ خَيْرًا أَوْ لِيَصْمُتْ»."
                val previewAnnotated = remember(extColors.matnHighlightBg) {
                    HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
                        fullText = sample,
                        matnHighlightBg = extColors.matnHighlightBg,
                        isnadColor = extColors.isnadText
                    )
                }
                Text(
                    text = previewAnnotated,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = prefs.readingFontSize.sp,
                        lineHeight = (prefs.readingFontSize * if (prefs.comfortableReadingMode) 1.9f else 1.72f).sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("وضع القراءة المريح", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "تباعد أسطر أوسع وخلفية أهدأ للعين",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.comfortableReadingMode,
                        onCheckedChange = { viewModel.setComfortableReadingMode(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تقليل الحركة والأنيميشن", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "تقليل التأثيرات الحركية عند الانتقال والضغط",
                            style = MaterialTheme.typography.bodySmall,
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

        // 3. Notifications Card (WorkManager + Daily Time + Permission Test)
        MishkatCard(reduceMotion = prefs.reduceMotion) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("رفيق السنة (إشعار حديث اليوم)", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "إشعار يومي مجدول بحديث صحيح، وعند الضغط عليه تُفتح صفحة الحديث المستقلة مباشرة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تفعيل الجدولة اليومية", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = prefs.notificationsEnabled,
                        onCheckedChange = { viewModel.toggleNotifications(it) },
                        modifier = Modifier.testTag("notifications_switch")
                    )
                }

                if (prefs.notificationsEnabled) {
                    Text("موعد الإشعار اليومي:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                                iconRes = com.example.R.drawable.ic_lucide_bell,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { viewModel.updateNotificationTime(hour, 0) }
                            )
                        }
                    }
                }

                MishkatPrimaryButton(
                    text = "اختبار الإشعار الفوري الآن",
                    iconRes = com.example.R.drawable.ic_lucide_bell,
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

        // 4. Data Integrity & Source Card
        MishkatCard(reduceMotion = prefs.reduceMotion) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("مِشكاة | موسوعة الحديث النبوي", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = "المصدر المعتمد: Jaguar16/open-hadith-data (الإصدار v1.1.0)",
                    style = MaterialTheme.typography.labelMedium,
                    color = extColors.warmGoldAccent
                )
                Text(
                    text = "القاعدة المحلية: 46,891 حديثاً نبوياً عبر 17 مصنفاً (منها الأربعون القدسية) + 268 ذكراً ودعاءً من حصن المسلم بإجمالي 47,159 نصاً تعمل دون إنترنت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}
