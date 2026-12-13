# To-Do-Android-Compose 最終確定仕様書（As-Built）

本ドキュメントは、モダナイゼーション完了後の **To-Do-Android-Compose**（`v1.0.0`）について、現行ソースコードを唯一の正（Single Source of Truth）として整理した最終確定仕様書です。

- 設計判断（ADR）・段階的リプレース手順・テスト実装手法・開発中のトラブルシューティングについては、**[モダナイゼーション実践ガイド (`docs/MODERNIZATION.md`)](MODERNIZATION.md)** を参照してください。

---

## 1. プロダクト概要・動作環境・システム構成

### 1.1 プロダクト概要
タスクの CRUD（作成・参照・更新・削除）、優先度管理、完了ステータス管理、完了期限日（Due Date）管理、および `AlarmManager` によるローカル通知リマインダー機能を備えたシングルユーザー・オフライン完結型の Android To-Do アプリケーションです。

### 1.2 動作環境・識別情報

| 項目 | 設定値 |
| :--- | :--- |
| **アプリ名（表示名）** | `To Do`（`res/values/strings.xml`） |
| **applicationId / namespace** | `com.tsubushiro.todocompose` |
| **versionName / versionCode** | `1.0.0` / `1` |
| **minSdk / targetSdk / compileSdk** | `30`（Android 11） / `36`（Android 16） / `36` |
| **データベース名 / バージョン** | `ToDoDb.db` / `version = 2`（`BuildConfig.DATABASE_VERSION = 2`） |
| **テーマ対応** | Material Design 3（Light / Dark 追従、Android 12+ では Dynamic Color 有効、Edge-to-Edge 有効） |
| **ネットワーク通信** | なし（完全ローカル動作） |

### 1.3 パッケージ構成とレイヤー責務

シングルモジュール内で **Clean Architecture + MVVM（UDF：単方向データフロー）** に基づく 4 レイヤー＋DI に分離しています。

```text
com.tsubushiro.todocompose/
├── ToDoApplication.kt          # @HiltAndroidApp。アプリ起動時に通知チャネルを事前登録
├── di/                         # Hilt モジュール群（Database / Repository / Time / Notification）
├── domain/                     # Android 非依存のビジネスロジック層
│   ├── model/                  # Task, Priority, ReminderScheduleResult
│   ├── repository/             # TaskRepository (interface)
│   ├── scheduler/              # ReminderScheduler (interface)
│   ├── time/                   # TimeProvider (interface)
│   └── usecase/                # 7 つの UseCase と TaskValidationException
├── data/                       # データ永続化・時刻取得の具象層
│   ├── local/                  # AppDatabase (v2), DatabaseMigrations, Converters, TaskEntity, TaskDao
│   ├── mapper/                 # TaskMapper (Entity <-> Domain Model)
│   ├── repository/             # TaskRepositoryImpl
│   └── time/                   # SystemTimeProvider
├── notification/               # 通知・アラーム制御層
│   ├── AlarmManagerReminderScheduler.kt
│   ├── NotificationHelper.kt
│   ├── ReminderReceiver.kt
│   └── BootReceiver.kt
└── ui/                         # Jetpack Compose UI 層
    ├── MainActivity.kt         # Single Activity + SplashScreen API + Edge-to-Edge
    ├── navigation/             # ToDoRoute (Type-Safe), ToDoNavHost
    ├── theme/                  # Color, Type, Theme
    ├── list/                   # TaskListScreen, TaskListViewModel, UiState, UiEvent
    └── editor/                 # TaskEditorScreen, TaskEditorViewModel, UiState, UiEvent
```

```mermaid
flowchart TD
    UI["UI Layer (Compose / ViewModel / Navigation)"] --> Domain["Domain Layer (UseCases / Models / Interfaces)"]
    Data["Data Layer (Room / DAO / Migration / SystemTimeProvider)"] --> Domain
    Notif["Notification Layer (AlarmManager / NotificationHelper / Receivers)"] --> Domain
    DI["DI Layer (Hilt Modules)"] -.-> UI
    DI -.-> Data
    DI -.-> Notif
```

---

## 2. 画面一覧・画面遷移仕様

### 2.1 画面・エントリーポイント一覧

| 識別子 / ルート | 画面名 | 役割 |
| :--- | :--- | :--- |
| `Theme.ToDoCompose.Splash` | スプラッシュ表示 | `MainActivity.onCreate()` の `installSplashScreen()` によりシステムスプラッシュを表示後、自動的に `Theme.ToDoCompose` へ切替 |
| `ToDoRoute.TaskList` | タスク一覧画面 | スタート画面。タスク一覧表示、完了切替、削除＆Undo、新規作成/編集への遷移 |
| `ToDoRoute.TaskEditor(taskId = null)` | タスク作成画面 | 新規タスクの作成（初期状態：優先度 `NORMAL`、未完了、期限日なし、リマインダー OFF） |
| `ToDoRoute.TaskEditor(taskId = Long)` | タスク編集画面 | 既存タスクの読み込み・更新・完了切替・リマインダー変更/解除 |
| システム設定画面（外部） | アラームとリマインダー設定 | Android 12+ で `SCHEDULE_EXACT_ALARM` 未許可時に `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` へ誘導 |

### 2.2 画面遷移図

```mermaid
flowchart LR
    Launcher["ランチャー / 通知タップ"] --> Main["MainActivity (SplashScreen)"]
    Main --> List["TaskListScreen (タスク一覧)"]
    List -->|"FAB タップ"| Create["TaskEditorScreen (新規作成: taskId=null)"]
    List -->|"カード / 編集アイコンタップ"| Edit["TaskEditorScreen (編集: taskId=Long)"]
    Create -->|"保存成功 / 戻る"| List
    Edit -->|"更新成功 / 戻る / TaskNotFound"| List
    Create -->|"厳密アラーム未許可バナー"| Settings["OS: アラームとリマインダー設定"]
    Edit -->|"厳密アラーム未許可バナー"| Settings
    List -->|"非厳密フォールバック通知 Snackbar '設定'"| Settings
```

### 2.3 画面間データ連携と通知タップ時の挙動
- **型安全ルート定義（`ToDoRoute`）**：`kotlinx.serialization` の `@Serializable` を用い、`TaskList`（`data object`）と `TaskEditor(val taskId: Long? = null)`（`data class`）で画面遷移パラメータを型安全に受け渡します。
- **編集画面から一覧画面への戻り値連携**：リマインダーが非厳密アラームへフォールバック登録された状態で保存完了した場合、`ToDoNavHost` が前画面（`TaskList`）の `SavedStateHandle`（キー `show_inexact_alarm_notice`）に `true` をセットして `popBackStack()` します。一覧画面側で案内 Snackbar を表示し、直後にフラグを `false` へ消費します。
- **通知タップ時の遷移**：`NotificationHelper` が `MainActivity` 向けの `PendingIntent`（`Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP`、Extra に `extra_task_id` を付与）を発行します。通知タップ時はアプリを起動（または既存タスクスタックの前面へ復帰）し、一覧画面を表示します（`setAutoCancel(true)` により通知は自動消去されます）。

---

## 3. 機能別詳細仕様（正常系・異常系・裏側の自動制御）

### 3.1 タスク一覧画面（`TaskListScreen` / `TaskListViewModel`）

#### 表示・並び順・リアクティブ更新
- Room DAO の `observeAllTasks()`（`Flow<List<TaskEntity>>`）を `SharingStarted.WhileSubscribed(5_000L)` で購読し、DB 変更が即座に一覧へ反映されます。
- **並び順**：`ORDER BY is_completed ASC, created_at_epoch_millis DESC`（未完了タスクを上位、完了済みタスクを下位に配置し、各グループ内では作成日時の新しい順）。
- **表示状態の分岐**：
  1. `isLoading == true`：画面中央に `CircularProgressIndicator` を表示。
  2. `tasks.isEmpty()`：空状態 UI（チェックアイコン +「タスクはまだありません」+ 追加案内文）を表示。
  3. タスク存在時：`LazyColumn`（`key = { it.id }`）でタスクカードを表示。

#### タスクカードの表示仕様
各カードは以下の要素を表示します（カード全体タップまたは編集アイコンタップで編集画面へ遷移）：
- **優先度インジケータ**：左端に 12dp のカラー円（`HIGH`: `#E53935`、`NORMAL`: `#0288D1`、`LOW`: `#2E7D32`）。
- **完了チェックボックス**：現在の `isCompleted` を反映。
- **タイトル・メモ**：最大 2 行・省略記号付き。メモが空文字/空白のみの場合はメモ行を非表示。完了済みタスクはタイトルに取り消し線を付与し、タイトル・メモともに透明度 `0.5f` で表示。
- **完了期限日バッジ（設定時のみ）**：`yyyy/MM/dd` 形式で表示。**未完了 かつ `dueDate < today` の場合は期限超過**と判定し、`errorContainer` / `onErrorContainer` で強調表示。
- **リマインダーバッジ（設定時のみ）**：端末のタイムゾーン（`ZoneId.systemDefault()`）で `MM/dd HH:mm` 形式表示。
- **編集アイコン・削除アイコン**：右端に配置。

#### スクロール連動 FAB
- `LazyListState` の `firstVisibleItemIndex` と `firstVisibleItemScrollOffset` を監視し、**リスト最上部にある場合または上方向スクロール中のみ**右下の FAB を表示（`fadeIn() + scaleIn()` / `fadeOut() + scaleOut()`）。下方向スクロール時は自動で非表示にします。

#### 完了ステータス切替（`ToggleTaskCompletionUseCase`）
- **正常系（完了にする）**：DB の `is_completed = true` および `updated_at_epoch_millis = now` を更新し、**当該タスクのアラームをキャンセル**します。
- **正常系（未完了に戻す）**：DB を未完了に更新したうえでタスクを再取得し、**`reminderAtEpochMillis != null` かつ `reminderAtEpochMillis > now`（未来時刻）である場合のみアラームを再登録**します。過去時刻または未設定の場合は再登録しません。
- **異常系**：未完了に戻した際にタスクがすでに存在しない場合は安全に処理を終了します。

#### タスク削除と Undo 復元（`DeleteTaskUseCase` / `TaskListViewModel`）
- **削除操作**：確認ダイアログは出さず、対象タスクを `recentlyDeletedTask` に一時退避 → アラームをキャンセル → DB から削除し、Snackbar（「`「{タイトル}」を削除しました`」、アクション「`元に戻す`」、`SnackbarDuration.Short`）を表示します。
- **Undo 操作（「元に戻す」タップ時）**：
  - `recentlyDeletedTask` が `null` の場合は何もしません（二重実行ガードとして即座に `null` 化）。
  - `CreateTaskUseCase` 経由で新規 ID として再登録します。
  - **裏側の自動制御（安全ガード）**：
    - 削除前に**完了済みだったタスク**を復元する場合、不要なアラーム発火を防ぐためリマインダーは `null` で作成し、作成成功後に `ToggleTaskCompletionUseCase(newId, true)` で完了状態を復元します。
    - 削除前に**未完了だったタスク**でも、削除から Undo までの間にリマインダー時刻が過去になっていた場合（`reminderAt <= now`）はリマインダーを `null` にして復元失敗を防ぎます。

#### 非厳密アラームフォールバック案内 Snackbar
- 編集・作成画面から `showInexactAlarmNotice == true` で戻った場合、Snackbar（「`省電力時は通知が少し遅れる場合があります（正確なアラーム未許可）`」、アクション「`設定`」、`SnackbarDuration.Long`）を表示します。
- 「設定」タップ時、Android 12（API 31）以上であれば `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`（自アプリパッケージ指定、`runCatching` で安全起動）を開きます。

---

### 3.2 タスク作成・編集画面（`TaskEditorScreen` / `TaskEditorViewModel`）

#### 初期化とモード切替
- `SavedStateHandle.toRoute<ToDoRoute.TaskEditor>()` から `taskId` を取得します。
- **`taskId == null`（新規作成モード）**：タイトル「`新しいタスク`」、ボタン「`保存する`」、完了スイッチ非表示、即座に入力可能。
- **`taskId != null`（編集モード）**：タイトル「`タスクを編集`」、ボタン「`更新する`」、完了スイッチ表示。`GetTaskByIdUseCase` 完了までローディング表示。
- **異常系（対象タスク未存在）**：編集対象 ID が DB に存在しない場合、`ShowErrorMessage("対象のタスクが見つかりませんでした")` と `NavigateBack()` を送出し、自動的に一覧画面へ戻ります。

#### 入力項目と操作仕様

| 項目 | UI コンポーネント | 制約・挙動 |
| :--- | :--- | :--- |
| **タスク名（必須）** | `OutlinedTextField`（1行） | 保存時に前後空白を `trim()` し、**2 文字未満はバリデーションエラー**。入力変更時にエラー表示を自動クリア。 |
| **メモ（任意）** | `OutlinedTextField`（3–5行） | 保存時に前後空白を `trim()`。未入力可。 |
| **優先度** | `SingleChoiceSegmentedButtonRow` | `高 (High)` / `通常 (Normal)` / `低 (Low)` の 3 択（初期値 `NORMAL`）。 |
| **完了ステータス** | `Switch`（編集モード時のみ） | 完了済みフラグの ON/OFF。 |
| **完了期限日（Due Date）** | `OutlinedButton` + `DatePickerDialog` + クリアボタン | 任意の日付を選択・クリア可能。Material 3 `DatePicker` の UTC ミリ秒を `LocalDate` へ変換して保持。 |
| **リマインダー通知** | `Switch` + 相対時間 `FilterChip` + 日付/時刻ピッカー | ON 切替時に未設定なら**現在時刻の 1 時間後**を仮セット（既存値がある場合は維持）。OFF 切替時は `null` クリア。相対プリセットは **10分後 / 1時間後 / 24時間後**。日付変更時は時刻を維持（未設定時は `09:00`）、時刻変更時は日付を維持（未設定時は当日）、24時間表記 `TimePicker` を使用。 |

#### 権限ハンドリング（画面側の自動制御）
- **通知権限（Android 13 / API 33+）**：リマインダースイッチを ON にしたタイミングで `POST_NOTIFICATIONS` の付与状態を確認し、未許可なら実行時権限ダイアログを起動します。拒否された場合は Snackbar（「`通知権限が許可されていないため、リマインダー通知は表示されません`」）を表示します（設定自体はブロックしません）。
- **厳密アラーム権限（Android 12 / API 31+）**：
  - 初期表示時および `LifecycleResumeEffect`（`ON_RESUME`）で `AlarmManager.canScheduleExactAlarms()` を再評価します（設定画面から戻った際の表示更新を保証）。
  - リマインダー ON かつ未許可の場合、設定画面への誘導ボタン（「`※ 通知時刻を厳密にするには「アラームとリマインダー」を許可してください`」）を表示します。

#### 保存・更新処理とバリデーション（`CreateTaskUseCase` / `UpdateTaskUseCase`）
- **二重送信防止**：`isSaving == true` の間は保存ボタンを無効化し、`onSaveClick()` 先頭でもガードします。
- **バリデーション・エラーハンドリング一覧**：

| 条件・例外 | 発生タイミング | 画面の振る舞い・結果 |
| :--- | :--- | :--- |
| `TitleTooShort`（`trim()` 後 2 文字未満） | 作成・更新時 | タイトル欄の下にインラインエラー「`タイトルは2文字以上で入力してください`」を表示。保存中断。 |
| `ReminderInPast`（`reminderAt <= now`） | 作成時、または更新時（**未完了 かつ リマインダー時刻が新規設定・変更された場合のみ**） | リマインダー欄にエラー「`リマインダーは現在より未来の日時を指定してください`」を表示。保存中断。 |
| `TaskNotFound` | 更新時（DB に対象レコードが存在しない） | Snackbar「`対象のタスクが見つかりませんでした`」表示後、一覧画面へ自動遷移。 |
| その他の予期しない例外 | 作成・更新時 | Snackbar「`保存に失敗しました`」を表示（`CancellationException` は握りつぶさず再スロー）。 |

- **更新時の裏側制御（重要なエッジケース仕様）**：
  - すでに通知済みの過去リマインダーを持つタスクの「タイトルやメモだけ」を編集して保存できるよう、**リマインダー時刻が未変更の場合、または完了済みとして更新する場合は `ReminderInPast` チェックをスキップ**します。
  - DB 更新後、「完了済み」「リマインダー解除（`null`）」「リマインダー時刻が過去（`<= now`）」のいずれかに該当する場合は既存アラームを必ず `cancel(taskId)` し、それ以外（未完了 かつ 未来時刻）の場合のみ `schedule(updatedTask)` で上書き登録します。

---

### 3.3 リマインダー通知・バックグラウンド制御（Notification 層）

#### 通知チャネル仕様（`NotificationHelper`）
`ToDoApplication.onCreate()` でアプリ起動時に毎回登録（冪等）します：

| 項目 | 設定値 |
| :--- | :--- |
| **Channel ID** | `todo_reminder_channel` |
| **Channel Name** | `To-Do Reminders` |
| **Importance** | `NotificationManager.IMPORTANCE_HIGH` |
| **LED / バイブレーション** | LED 有効、バイブ有効（パターン：`[0, 400, 200, 400]` ms） |

#### アラームスケジュール仕様（`AlarmManagerReminderScheduler`）
- **登録前ガード**：
  - `task.id <= 0L` → 何もせず `NotScheduled` を返却。
  - `task.isCompleted || task.reminderAtEpochMillis == null` → `cancel(task.id)` を実行して `NotScheduled` を返却。
- **PendingIntent の一意性**：
  - `requestCode = (taskId xor (taskId ushr 32)).toInt()`（64bit `Long` を 32bit へ衝突少なく畳み込み）。
  - 登録時フラグ：`FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`（同一タスク編集時は確実に上書き）。
  - キャンセル時フラグ：`FLAG_NO_CREATE or FLAG_IMMUTABLE`（存在する場合のみ `alarmManager.cancel()` + `pendingIntent.cancel()`）。
- **厳密アラーム判定とフォールバック**：
  1. Android 11（API 30）または `alarmManager.canScheduleExactAlarms() == true` の場合、`runCatching` 内で `setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)` を実行。成功時は `ExactScheduled` を返却。
  2. 権限未許可または `SecurityException` 等で失敗した場合は、`setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)` へフォールバックし、`InexactFallbackScheduled` を返却（アプリクラッシュを防止）。

#### 通知発火仕様（`ReminderReceiver` / `NotificationHelper`）
- `ReminderReceiver` は `ACTION_SHOW_REMINDER`（`com.tsubushiro.todocompose.action.SHOW_REMINDER`）を受信し、バックグラウンド Service を起動せず **Receiver 内で直接 `NotificationHelper.showTaskReminder()` を呼び出します**。
- **不正 Intent ガード**：
  - Action 不一致、`taskId <= 0L`、または `title.isBlank()` の場合は無視して終了。
  - `priority` 文字列が不正/欠落している場合は `Priority.NORMAL` へフォールバック。
- **通知権限ガード（発火直前）**：
  - `NotificationManagerCompat.from(context).areNotificationsEnabled()` が `false` の場合は発行をスキップ。
  - Android 13（API 33）以上で `POST_NOTIFICATIONS` 未許可の場合も発行をスキップ。
- **通知表示内容**：
  - アイコン：`R.drawable.ic_notification`
  - タイトル：タスクタイトル / 本文：`Priority: {HIGH|NORMAL|LOW}` / サブテキスト：`To-Do Reminder`
  - 優先度：`PRIORITY_HIGH` / カテゴリ：`CATEGORY_REMINDER` / `AutoCancel = true`
  - LED カラー：`HIGH` = 赤、`NORMAL` = 青、`LOW` = 緑（3000ms 間隔）
  - 通知 ID：`taskId.toRequestCode()`

#### 端末再起動・権限変更時の自動再登録（`BootReceiver` / `RescheduleAllRemindersUseCase`）
- **受信対象 Action**：
  - `android.intent.action.BOOT_COMPLETED`（端末再起動で OS が破棄したアラームを復元）
  - `android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`（ユーザーが設定で厳密アラーム権限を付与・変更した際に全アラームを厳密/非厳密で再スケジュール）
- **非同期実行とライフサイクル保護**：
  - 対象外の Action は即座にリターン。
  - 対象 Action の場合は `goAsync()` を取得したうえで `CoroutineScope(SupervisorJob() + Dispatchers.IO)` で `RescheduleAllRemindersUseCase()` を実行し、`finally` ブロックで必ず `pendingResult?.finish()` を呼び出します。
- **再登録対象条件**：DB から取得した未完了・リマインダーありタスクのうち、`!isCompleted && reminderAtEpochMillis != null && reminderAtEpochMillis > now` を満たす未来のタスクのみを全件再登録します。

---

## 4. データ永続化・マイグレーション仕様

### 4.1 データベース定義（`AppDatabase` / `TaskEntity`）
- **DB 名**：`ToDoDb.db`（旧アプリと同一名を維持）
- **Room Version**：`2`（`exportSchema = true`、スキーマ定義は `app/schemas/com.tsubushiro.todocompose.data.local.AppDatabase/2.json` として管理）

#### `tasks` テーブルスキーマ

| カラム名 | SQLite 型 | Kotlin 型 | 制約 / デフォルト | 説明 |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | `Long` | `PRIMARY KEY AUTOINCREMENT NOT NULL` | タスク ID |
| `title` | `TEXT` | `String` | `NOT NULL` | タスクタイトル（`trim` 済み・2文字以上） |
| `notes` | `TEXT` | `String` | `NOT NULL DEFAULT ''` | メモ |
| `priority` | `TEXT` | `Priority` | `NOT NULL DEFAULT 'NORMAL'` | `HIGH` / `NORMAL` / `LOW`（`Converters` で不正値は `NORMAL` へフォールバック） |
| `is_completed` | `INTEGER` | `Boolean` | `NOT NULL DEFAULT 0` | 完了フラグ（`0`: 未完了 / `1`: 完了） |
| `due_date_epoch_day` | `INTEGER` | `LocalDate?` | `NULL` 可 | 完了期限日（UTC Epoch Day） |
| `reminder_at_epoch_millis` | `INTEGER` | `Long?` | `NULL` 可 | リマインダー発火時刻（Epoch ms） |
| `created_at_epoch_millis` | `INTEGER` | `Long` | `NOT NULL` | 作成日時（Epoch ms） |
| `updated_at_epoch_millis` | `INTEGER` | `Long` | `NOT NULL` | 最終更新日時（Epoch ms） |

### 4.2 旧 SQLite（v1）からのマイグレーション仕様（`MIGRATION_1_2`）
旧 `SqliteHelper` が作成した v1 テーブル `ToDoTask` から Room v2 テーブル `tasks` へ、以下のルールで非破壊移行し、最後に `DROP TABLE IF EXISTS ToDoTask` を実行します。

| 旧カラム（`ToDoTask`） | 新カラム（`tasks`） | 変換ルール |
| :--- | :--- | :--- |
| `ToDoID` | `id` | そのまま引き継ぎ |
| `ToDoTaskDetails` | `title` | `COALESCE(ToDoTaskDetails, '')` |
| `ToDoNotes` | `notes` | `COALESCE(ToDoNotes, '')` |
| `ToDoTaskPrority`（旧タイポ） | `priority` | `'High' -> 'HIGH'` / `'Low' -> 'LOW'` / その他・NULL -> `'NORMAL'` |
| `ToDoTaskStatus` | `is_completed` | `'Complete' -> 1` / その他・NULL -> `0` |
| （存在しない） | `due_date_epoch_day` | `NULL` |
| （存在しない） | `reminder_at_epoch_millis` | `NULL` |
| （存在しない） | `created_at_epoch_millis` / `updated_at_epoch_millis` | `CAST(strftime('%s', 'now') AS INTEGER) * 1000` |

---

## 5. 権限・セキュリティ・リリースビルド仕様

### 5.1 AndroidManifest 権限・コンポーネント公開範囲

| 権限 / コンポーネント | 設定 | 用途・方針 |
| :--- | :--- | :--- |
| `POST_NOTIFICATIONS` | 宣言＋実行時リクエスト | Android 13+ の通知表示権限（リマインダー ON 操作時にリクエスト） |
| `SCHEDULE_EXACT_ALARM` | 宣言＋事前チェック＋フォールバック | Android 12+ の正確なアラーム登録（未許可でもクラッシュせず非厳密動作） |
| `RECEIVE_BOOT_COMPLETED` | 宣言 | 端末再起動時のリマインダー自動再登録 |
| `VIBRATE` | 宣言 | 通知チャネルのバイブレーション制御 |
| `MainActivity` | `exported="true"` | ランチャー起動エントリーポイント |
| `ReminderReceiver` | `exported="false"` | 外部アプリからの不正ブロードキャスト起動を防止 |
| `BootReceiver` | `exported="true"` | OS システムブロードキャスト（`BOOT_COMPLETED` / 厳密アラーム権限変更）受信のため公開 |

### 5.2 Release ビルド（難読化・署名）仕様
- **難読化・リソース縮小**：`release` ビルドタイプで `isMinifyEnabled = true`、`isShrinkResources = true` を有効化。
- **ProGuard / R8 保護対象（`app/proguard-rules.pro`）**：
  - `com.tsubushiro.todocompose.ui.navigation.**` および `$$serializer`（Type-Safe Navigation の `kotlinx.serialization` クラス保護）
  - `com.tsubushiro.todocompose.domain.model.Priority`（Room `Converters`・`ReminderReceiver` で `Priority.valueOf()` を使用するため enum メンバー保護）
  - `RoomDatabase` サブクラスおよび Coroutines 内部クラス
- **署名設定**：`local.properties` または環境変数から 4 項目（`KEYSTORE_FILE` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`）がすべて揃い、かつ Keystore ファイルが存在する場合のみ `signingConfigs.release` を適用（未設定環境でも未署名 Release ビルドの検証が可能）。`minSdk = 30` により APK Signature Scheme v2 で署名。

---

## 6. オリジナル版からの機能差分リスト

オリジナル版（`deepmehtait/To-Do-Android-Material` / `com.todo.deepmetha.todo`）と本アプリ（`com.tsubushiro.todocompose`）の機能・振る舞いレベルの差分一覧です。

### 6.1 デスコープ（オミット・廃止）項目

| 項目 | オリジナル版の仕様 | 本アプリでの扱い・理由 |
| :--- | :--- | :--- |
| **プルダウン手動更新（`SwipeRefreshLayout`）** | 画面を下に引っ張って DB 全件を再読み込み | **廃止**。Room + `Flow` によるリアクティブ購読へ移行したため、手動リロードが構造的に不要。 |
| **専用スプラッシュ画面 Activity（`SplashActivity`）** | 独立 Activity でスプラッシュ表示後に `MainActivity` へ遷移 | **廃止**。Android 12+ 標準の `SplashScreen API`（`installSplashScreen()`）へ統合し Single Activity 化。 |
| **ダイアログ形式での作成・編集（`custom_dailog.xml`）** | 一覧画面上にモーダルダイアログを表示して入力 | **廃止（画面遷移へ変更）**。期限日・リマインダー等の入力項目増加に伴い、見通しと操作性に優れた専用編集画面（`TaskEditorScreen`）へ刷新。 |
| **削除時の `Toast("Deleted")`・0件時の `Toast("No Tasks")`** | 短い Toast のみ表示 | **廃止**。それぞれ Undo 付き Snackbar、および専用の空状態（Empty State）UI へ置換。 |
| **バックグラウンド通知サービス（`NotificationService`）** | `BroadcastReceiver` から `startService()` で起動し通知発行 | **廃止**。Android 8+（API 26+）のバックグラウンド実行制限によるクラッシュ要因のため、Receiver から直接通知発行へ変更。 |
| **不要パーミッション（`SYSTEM_ALERT_WINDOW` / `WAKE_LOCK`）** | Manifest に宣言されていたが実コード未使用 | **削除**。最小権限の原則に基づき不要権限を排除。 |
| **旧サポート対象 OS（API 23–29）** | `minSdk 23`（Android 6.0）以上 | **切り上げ（`minSdk 30` / Android 11+）**。モダン API（`java.time` / `NotificationChannel` 等）を前提化しターゲット基準を統一。 |

### 6.2 エンハンス（仕様補完・追加・バグ修正）項目

| カテゴリ | 項目 | 内容・目的 |
| :--- | :--- | :--- |
| **仕様補完（機能追加）** | **完了期限日（Due Date）** | 元 README に記載されつつ未実装だった期限日を DB・編集画面（DatePicker・クリア機能）・一覧カード（期限超過の赤強調表示）へ実装。 |
| **仕様補完（機能追加）** | **リマインダーの永続化とフル管理** | DB に `reminder_at_epoch_millis` を保存し、一覧への日時バッジ表示・編集時の時刻変更/解除・完了/削除時の自動キャンセル・相対時間プリセット（10分/1時間/24時間後）と日時ピッカー併用を実現。 |
| **仕様補完（OS 連携）** | **端末再起動・権限変更時の自動再登録** | `BootReceiver` + `RescheduleAllRemindersUseCase` により、端末再起動後や厳密アラーム権限変更後に未来のリマインダーを全件自動復旧。 |
| **OS 制約準拠** | **Android 12+/13+ 権限ガード＆フォールバック** | `POST_NOTIFICATIONS` 実行時リクエスト、`SCHEDULE_EXACT_ALARM` 判定・`ON_RESUME` 再評価・非厳密フォールバック（`setAndAllowWhileIdle`）と設定画面誘導を実装。 |
| **UX 改善** | **削除時 Undo Snackbar** | 誤削除から即座に復元可能に（完了済み・過去リマインダーの安全ガード付き）。 |
| **UX 改善** | **一覧カードからのワンタップ完了切替** | 編集画面を開かずに一覧上のチェックボックスで完了状態を切替可能（連動してアラーム停止/未来時刻のみ再登録）。 |
| **UX 改善** | **空状態（Empty State）UI・Dark/Dynamic Theme** | タスク 0 件時の専用案内 UI、Material 3 のダークテーマおよび Android 12+ Dynamic Color、Edge-to-Edge に対応。 |
| **バグ修正** | **SQL インジェクション・Cursor リーク根絶** | 生 SQL 文字列連結による `'` 入力クラッシュ脆弱性と `Cursor` 未クローズを Room DAO 化で構造的に解消。 |
| **バグ修正** | **25日以上リマインダーの `int` オーバーフロー修正** | ミリ秒計算を `Long` / `java.time` ベースへ刷新し、長期リマインダー設定時の桁あふれを解消。 |
| **バグ修正** | **取り消し線残留・編集タイトル固定・WindowLeak 解消** | Compose 宣言的 UI と専用画面化により、完了解除時の取り消し線残留、編集時の `"Add New Task"` 固定表記、`dialog.hide()` による WindowLeak をすべて解消。 |
| **データ互換** | **旧 DB（`ToDoDb.db`）からの自動移行** | `MIGRATION_1_2` により旧 `ToDoTask` テーブルの既存データを新 `tasks` テーブルへ自動変換（不正値・NULL のフォールバック含む）。 |

