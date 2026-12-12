package com.tsubushiro.todocompose.ui.editor

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tsubushiro.todocompose.domain.model.Priority
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    onNavigateBack: (showInexactAlarmNotice: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TaskEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)

    var showDueDatePicker by remember { mutableStateOf(false) }
    var showReminderDatePicker by remember { mutableStateOf(false) }
    var showReminderTimePicker by remember { mutableStateOf(false) }
    var hasExactAlarmPermission by remember { mutableStateOf(canScheduleExactAlarms(context)) }

    // 設定画面から戻った際（ON_RESUME）に厳密アラーム権限状態を再評価する
    LifecycleResumeEffect(context) {
        hasExactAlarmPermission = canScheduleExactAlarms(context)
        onPauseOrDispose {}
    }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            if (!isGranted) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("通知権限が許可されていないため、リマインダー通知は表示されません")
                }
            }
        }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.uiEvent.collect { event ->
            when (event) {
                is TaskEditorUiEvent.NavigateBack -> currentOnNavigateBack(event.showInexactAlarmNotice)
                is TaskEditorUiEvent.ShowErrorMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(if (uiState.isEditMode) "タスクを編集" else "新しいタスク")
                },
                navigationIcon = {
                    IconButton(onClick = { onNavigateBack(false) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "戻る",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. タイトル入力
            OutlinedTextField(
                value = uiState.title,
                onValueChange = viewModel::onTitleChanged,
                label = { Text("タスク名 *") },
                placeholder = { Text("2文字以上で入力") },
                isError = uiState.titleError != null,
                supportingText =
                    uiState.titleError?.let { errorMsg ->
                        { Text(text = errorMsg) }
                    },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // 2. メモ入力
            OutlinedTextField(
                value = uiState.notes,
                onValueChange = viewModel::onNotesChanged,
                label = { Text("メモ") },
                placeholder = { Text("補足事項（任意）") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            // 3. 優先度選択
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "優先度",
                    style = MaterialTheme.typography.titleSmall,
                )
                val priorities =
                    listOf(
                        Priority.HIGH to "高 (High)",
                        Priority.NORMAL to "通常 (Normal)",
                        Priority.LOW to "低 (Low)",
                    )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    priorities.forEachIndexed { index, (priority, label) ->
                        SegmentedButton(
                            selected = uiState.priority == priority,
                            onClick = { viewModel.onPriorityChanged(priority) },
                            shape =
                                SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = priorities.size,
                                ),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            // 4. 完了ステータス（編集モード時のみ表示）
            if (uiState.isEditMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "完了済みとしてマーク",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Switch(
                        checked = uiState.isCompleted,
                        onCheckedChange = viewModel::onCompletedChanged,
                    )
                }
            }

            HorizontalDivider()

            // 5. 完了期限日（Due Date）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "完了期限日",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy/MM/dd") }
                    OutlinedButton(onClick = { showDueDatePicker = true }) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = uiState.dueDate?.format(dateFormatter) ?: "期限日を選択",
                        )
                    }
                    if (uiState.dueDate != null) {
                        IconButton(onClick = { viewModel.onDueDateSelected(null) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "期限日をクリア",
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // 6. リマインダー通知設定
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "リマインダー通知",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Switch(
                        checked = uiState.reminderAtEpochMillis != null,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                requestNotificationPermissionIfNeeded(context, notificationPermissionLauncher)
                            }
                            viewModel.onReminderToggled(enabled)
                        },
                    )
                }

                uiState.reminderAtEpochMillis?.let { reminderMillis ->
                    val zone = remember { ZoneId.systemDefault() }
                    val zonedDateTime =
                        remember(reminderMillis) {
                            Instant.ofEpochMilli(reminderMillis).atZone(zone)
                        }
                    val dateText = zonedDateTime.format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
                    val timeText = zonedDateTime.format(DateTimeFormatter.ofPattern("HH:mm"))

                    // クイック相対時間プリセット（旧 Minutes / Hours / Days 操作のモダン代替）
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.onReminderRelativeAdded(10 * 60 * 1000L) },
                            label = { Text("10分後") },
                        )
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.onReminderRelativeAdded(60 * 60 * 1000L) },
                            label = { Text("1時間後") },
                        )
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.onReminderRelativeAdded(24 * 60 * 60 * 1000L) },
                            label = { Text("24時間後") },
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { showReminderDatePicker = true }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(dateText)
                        }
                        OutlinedButton(onClick = { showReminderTimePicker = true }) {
                            Icon(Icons.Default.AccessTime, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(timeText)
                        }
                    }

                    if (!hasExactAlarmPermission) {
                        TextButton(onClick = { openExactAlarmSettings(context) }) {
                            Text(
                                text = "※ 通知時刻を厳密にするには「アラームとリマインダー」を許可してください",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                uiState.reminderError?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 7. 保存ボタン
            Button(
                onClick = viewModel::onSaveClick,
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.isEditMode) "更新する" else "保存する")
            }
        }
    }

    // Due Date 用 DatePickerDialog
    if (showDueDatePicker) {
        val initialMillis =
            uiState.dueDate
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        val selectedDate =
                            selectedMillis?.let {
                                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            }
                        viewModel.onDueDateSelected(selectedDate)
                        showDueDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) {
                    Text("キャンセル")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Reminder 日付用 DatePickerDialog
    if (showReminderDatePicker) {
        val zone = remember { ZoneId.systemDefault() }
        val initialDate =
            uiState.reminderAtEpochMillis?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
            } ?: LocalDate.now()
        val initialMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showReminderDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val pickedDate =
                                Instant
                                    .ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                            viewModel.onReminderDateSelected(pickedDate)
                        }
                        showReminderDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDatePicker = false }) {
                    Text("キャンセル")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Reminder 時刻用 TimePickerDialog
    if (showReminderTimePicker) {
        val zone = remember { ZoneId.systemDefault() }
        val currentTime =
            uiState.reminderAtEpochMillis?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalTime()
            } ?: java.time.LocalTime.of(9, 0)

        val timePickerState =
            rememberTimePickerState(
                initialHour = currentTime.hour,
                initialMinute = currentTime.minute,
                is24Hour = true,
            )

        AlertDialog(
            onDismissRequest = { showReminderTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onReminderTimeSelected(
                            hour = timePickerState.hour,
                            minute = timePickerState.minute,
                        )
                        showReminderTimePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderTimePicker = false }) {
                    Text("キャンセル")
                }
            },
            text = {
                TimePicker(state = timePickerState)
            },
        )
    }
}

private fun requestNotificationPermissionIfNeeded(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<String>,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun canScheduleExactAlarms(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent =
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", context.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        runCatching { context.startActivity(intent) }
    }
}
