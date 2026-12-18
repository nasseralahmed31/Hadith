package com.example.mishkat.ui.screens.wird

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.mishkat.data.local.WirdConfig
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.components.*
import com.example.mishkat.ui.theme.LocalMishkatColors
import com.example.mishkat.util.NotificationHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WirdSettingsView(viewModel: MainViewModel) {
    val context = LocalContext.current
    val prefs = viewModel.prefsFlow.collectAsState().value
    val existing = viewModel.wirdConfigFlow.collectAsState().value
    val collections = viewModel.manifest?.collections.orEmpty()
    val books = viewModel.wirdAvailableBooks
    val extColors = LocalMishkatColors.current

    var target by remember(existing) { mutableStateOf(existing.dailyTarget) }
    var customInput by remember(existing) {
        mutableStateOf(if (existing.dailyTarget !in listOf(5, 10, 15, 20, 30)) existing.dailyTarget.toString() else "")
    }
    var sourceMode by remember(existing) { mutableStateOf(existing.sourceMode) }
    var selectedColId by remember(existing) { mutableStateOf(existing.sourceCollectionId) }
    var selectedColName by remember(existing) { mutableStateOf(existing.sourceCollectionName) }
    var selectedBookKey by remember(existing) { mutableStateOf(existing.sourceBookKey) }
    var selectedBookName by remember(existing) { mutableStateOf(existing.sourceBookName) }
    var reminderEnabled by remember(existing) { mutableStateOf(existing.reminderEnabled) }
    val timeState = rememberTimePickerState(
        initialHour = existing.reminderHour,
        initialMinute = existing.reminderMinute,
        is24Hour = true
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            reminderEnabled = true
            viewModel.showMessage("تم السماح بإشعارات تذكير الورد")
        } else {
            reminderEnabled = false
            viewModel.showMessage("لم تُمنح صلاحية الإشعارات، لا يمكن تفعيل التذكير")
        }
    }

    LaunchedEffect(sourceMode, selectedColId) {
        if (sourceMode == "book" && !selectedColId.isNullOrBlank()) {
            viewModel.loadBooksForWirdCollection(selectedColId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wird_settings_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MishkatIconBoxButton(
                iconRes = R.drawable.ic_lucide_arrow_right,
                contentDescription = "العودة",
                circular = true,
                reduceMotion = prefs.reduceMotion,
                onClick = { viewModel.wirdSubScreen = "overview" }
            )
            Column {
                Text(
                    text = "إعداد الورد اليومي",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "الهدف، المصدر، والتذكير اليومي المدمج",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = extColors.cardBorder)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Daily Target Count
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "عدد الأحاديث اليومية",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "الهدف الحالي: $target حديثاً يومياً",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 10, 15, 20, 30).forEach { preset ->
                                MishkatCapsuleButton(
                                    label = "$preset حديثاً",
                                    selected = target == preset && customInput.isBlank(),
                                    reduceMotion = prefs.reduceMotion,
                                    modifier = Modifier.testTag("wird_target_preset_$preset"),
                                    onClick = {
                                        target = preset
                                        customInput = ""
                                    }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                customInput = digits
                                digits.toIntOrNull()?.let { n ->
                                    if (n in 1..200) target = n
                                }
                            },
                            label = { Text("عدد مخصص (من 1 إلى 200)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wird_custom_target_input")
                        )
                    }
                }
            }

            // 2. Source Selection (All / Collection / Book)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "مصدر أحاديث الورد",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                MishkatCard(reduceMotion = prefs.reduceMotion, cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val modeItems = listOf(
                            "all" to "الكل",
                            "collection" to "مصنف محدد",
                            "book" to "كتاب محدد"
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modeItems.forEachIndexed { idx, (key, label) ->
                                SegmentedButton(
                                    selected = sourceMode == key,
                                    onClick = {
                                        sourceMode = key
                                        if (key != "all" && selectedColId.isNullOrBlank()) {
                                            collections.firstOrNull()?.let {
                                                selectedColId = it.id
                                                selectedColName = it.displayName
                                            }
                                        }
                                        if (key != "book") {
                                            selectedBookKey = null
                                            selectedBookName = null
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modeItems.size),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("wird_source_mode_$key")
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }

                        if (sourceMode == "collection" || sourceMode == "book") {
                            Text(
                                text = "اختر المصنف:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                collections.forEach { col ->
                                    MishkatCapsuleButton(
                                        label = col.displayName,
                                        selected = selectedColId == col.id,
                                        reduceMotion = prefs.reduceMotion,
                                        onClick = {
                                            selectedColId = col.id
                                            selectedColName = col.displayName
                                            selectedBookKey = null
                                            selectedBookName = null
                                        }
                                    )
                                }
                            }
                        }

                        if (sourceMode == "book") {
                            Text(
                                text = "اختر الكتاب:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            when {
                                viewModel.isLoadingWirdBooks -> {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                books.isEmpty() -> {
                                    Text(
                                        text = "اختر مصنفاً لعرض كتبه.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                else -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        books.forEach { (bKey, bName) ->
                                            MishkatCapsuleButton(
                                                label = bName,
                                                selected = selectedBookKey == bKey,
                                                reduceMotion = prefs.reduceMotion,
                                                onClick = {
                                                    selectedBookKey = bKey
                                                    selectedBookName = bName
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Integrated Daily Reminder Settings
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "إشعار التذكير اليومي بالورد",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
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
                                Text(
                                    text = "تفعيل تذكير «وِردك الحديثي»",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "لن يُرسل الإشعار إذا أتممت هدفك اليومي",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        reminderEnabled = enable
                                    }
                                },
                                modifier = Modifier.testTag("wird_reminder_switch")
                            )
                        }

                        if (reminderEnabled) {
                            HorizontalDivider(color = extColors.cardBorder)
                            Text(
                                text = "حدد وقت التذكير (بالتوقيت المحلي للهاتف):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TimeInput(state = timeState)
                            }
                            MishkatSecondaryButton(
                                text = "تجربة إشعار الورد الآن",
                                iconRes = R.drawable.ic_lucide_bell,
                                pillShape = true,
                                reduceMotion = prefs.reduceMotion,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wird_test_reminder_btn"),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.testWirdReminderNotification()
                                    }
                                }
                            )
                        }

                        if (!prefs.notificationsEnabled && reminderEnabled) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ملاحظة: الإشعارات العامة للتطبيق معطّلة حالياً من الإعدادات، وسيُحترم ذلك الإعداد.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        HorizontalDivider(color = extColors.cardBorder)
        Surface(color = extColors.surfaceBright) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                MishkatPrimaryButton(
                    text = "حفظ إعدادات الورد",
                    pillShape = true,
                    reduceMotion = prefs.reduceMotion,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wird_save_settings_btn"),
                    onClick = {
                        val safeTarget = target.coerceIn(1, 200)
                        val finalMode = when {
                            sourceMode == "book" && (selectedColId.isNullOrBlank() || selectedBookKey.isNullOrBlank()) -> {
                                if (!selectedColId.isNullOrBlank()) "collection" else "all"
                            }
                            sourceMode == "collection" && selectedColId.isNullOrBlank() -> "all"
                            else -> sourceMode
                        }
                        viewModel.saveWirdConfig(
                            WirdConfig(
                                dailyTarget = safeTarget,
                                sourceMode = finalMode,
                                sourceCollectionId = if (finalMode == "all") null else selectedColId,
                                sourceCollectionName = if (finalMode == "all") null else selectedColName,
                                sourceBookKey = if (finalMode == "book") selectedBookKey else null,
                                sourceBookName = if (finalMode == "book") selectedBookName else null,
                                reminderEnabled = reminderEnabled,
                                reminderHour = timeState.hour,
                                reminderMinute = timeState.minute
                            )
                        )
                        viewModel.wirdSubScreen = "overview"
                    }
                )
            }
        }
    }
}
