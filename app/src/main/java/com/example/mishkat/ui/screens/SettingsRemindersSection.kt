package com.example.mishkat.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.local.NotificationScheduleRecord
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRemindersSection(viewModel: MainViewModel) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val schedules = viewModel.scheduleFlow.collectAsState().value
    val extColors = LocalMishkatColors.current
    var showAddDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.testNotification()
        } else {
            viewModel.showMessage("لم تُمنح صلاحية الإشعارات")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "التذكيرات والإشعارات المرنة",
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
                        Text("التذكير اليومي الأساسي", style = MaterialTheme.typography.bodyLarge)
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
                            6 to "06:00 ص",
                            8 to "08:00 ص",
                            13 to "01:00 م",
                            18 to "06:00 م",
                            21 to "09:00 م"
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

                HorizontalDivider(color = extColors.cardBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تذكيرات مخصّصة إضافية", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "أضف أوقاتاً مخصّصة لمصنف أو موضوع أو قدسي",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    MishkatSecondaryButton(
                        text = "إضافة تذكير",
                        iconRes = R.drawable.ic_lucide_bell,
                        selected = true,
                        pillShape = true,
                        reduceMotion = prefs.reduceMotion,
                        modifier = Modifier.testTag("add_reminder_btn"),
                        onClick = { showAddDialog = true }
                    )
                }

                if (schedules.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        schedules.forEach { rec ->
                            ReminderRowCard(
                                record = rec,
                                viewModel = viewModel,
                                onToggle = { viewModel.toggleReminder(rec, it) },
                                onTest = { viewModel.testReminder(rec) },
                                onDelete = { viewModel.deleteReminder(rec) }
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

    if (showAddDialog) {
        AddReminderDialog(
            viewModel = viewModel,
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun ReminderRowCard(
    record: NotificationScheduleRecord,
    viewModel: MainViewModel,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit
) {
    val extColors = LocalMishkatColors.current
    val modeLabel = when (record.mode) {
        "qudsi" -> "أحاديث قدسية"
        "collection" -> viewModel.manifest?.collections?.find { it.id == record.targetValue }?.displayName ?: "مصنف محدد"
        "topic" -> viewModel.topicsList.find { it.id == record.targetValue }?.title ?: "موضوع محدد"
        else -> "عشوائي من المكتبة"
    }

    Surface(
        color = extColors.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.timeStr,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_bell,
                    contentDescription = "اختبار التذكير",
                    circular = true,
                    onClick = onTest
                )
                MishkatIconBoxButton(
                    iconRes = R.drawable.ic_lucide_trash_2,
                    contentDescription = "حذف التذكير",
                    circular = true,
                    onClick = onDelete
                )
                Switch(
                    checked = record.enabled,
                    onCheckedChange = onToggle
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddReminderDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val prefs = viewModel.prefsFlow.collectAsState().value
    val collections = viewModel.manifest?.collections.orEmpty()
    val topics = viewModel.topicsList.take(20)
    val timeState = rememberTimePickerState(
        initialHour = 9,
        initialMinute = 0,
        is24Hour = true
    )

    var selectedMode by remember { mutableStateOf("random") }
    var selectedTarget by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "إضافة تذكير مخصّص",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimeInput(state = timeState)
                }

                Text(
                    text = "نوع المحتوى:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "random" to "عشوائي",
                        "qudsi" to "قدسي",
                        "collection" to "مصنف",
                        "topic" to "موضوع"
                    ).forEach { (key, label) ->
                        MishkatCapsuleButton(
                            label = label,
                            selected = selectedMode == key,
                            reduceMotion = prefs.reduceMotion,
                            onClick = {
                                selectedMode = key
                                selectedTarget = when (key) {
                                    "collection" -> collections.firstOrNull()?.id.orEmpty()
                                    "topic" -> topics.firstOrNull()?.id.orEmpty()
                                    else -> ""
                                }
                            }
                        )
                    }
                }

                if (selectedMode == "collection" && collections.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        collections.forEach { col ->
                            MishkatCapsuleButton(
                                label = col.displayName,
                                selected = selectedTarget == col.id,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { selectedTarget = col.id }
                            )
                        }
                    }
                }

                if (selectedMode == "topic" && topics.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        topics.forEach { t ->
                            MishkatCapsuleButton(
                                label = t.title,
                                selected = selectedTarget == t.id,
                                reduceMotion = prefs.reduceMotion,
                                onClick = { selectedTarget = t.id }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.addOrUpdateReminder(
                        hour = timeState.hour,
                        minute = timeState.minute,
                        mode = selectedMode,
                        targetValue = selectedTarget
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_add_reminder_btn")
            ) {
                Text("حفظ التذكير")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
