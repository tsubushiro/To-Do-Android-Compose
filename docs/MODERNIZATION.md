# To-Do-Android-Compose モダナイゼーション実践ガイド

本ドキュメントは、レガシーな Android アプリ（`deepmehtait/To-Do-Android-Material`：Java / XML / 生 SQLite / 旧式 AlarmManager）を、**稼働状態と既存 DB 互換性を維持しながら段階的にモダンな Kotlin + Jetpack Compose アプリへ刷新した全プロセス**をまとめた実践ガイド・技術リファレンスです。

- 完成版アプリの画面・機能・例外処理・DB スキーマ仕様については、**[最終確定仕様書 (`docs/SPECIFICATION.md`)](SPECIFICATION.md)** を参照してください。

---

## 第1部：段階的リプレース戦略（Strangler Fig 実践ロードマップ）

### 1.1 なぜ「一括書き直し」ではなく段階的移行を選んだか
レガシーアプリをゼロから作り直す（Big Bang リプレイス）方式は、移行完了まで動作検証ができず、既存データの引き継ぎや仕様漏れのリスクが高くなります。本プロジェクトでは実務のモダナイゼーションを想定し、**Strangler Fig（絞め殺しのイチジク）パターン**を採用しました。

- **原則 1：各 Phase 終了時点で必ず「ビルド可能・テスト Green・動作可能」を維持する**
- **原則 2：依存の下層（ビルド基盤 → Domain/Data → Notification → UI）からボトムアップで構築する**
- **原則 3：既存 SQLite DB（`ToDoDb.db`）を引き継ぐ `MIGRATION_1_2` を実装・自動検証し、データ互換の勘所を実践する**

### 1.2 並行運用中のパッケージ＆ `namespace` 戦略
Phase 0〜3 の移行期間中は、旧パッケージと新パッケージを同一モジュール内に並置して安全に並行運用しました。

- `applicationId` は Phase 0 の時点で新 ID（`com.tsubushiro.todocompose`）へ確定。
- 一方、**`namespace` は旧 Java/XML が存在する Phase 3 まで旧値（`com.todo.deepmetha.todo`）を据え置き**、旧コードの `R` クラス参照を壊さずに共存させました。
- Phase 3 でランチャー Activity を新 `MainActivity` へ切り替え、Phase 4 で旧 Java / XML / 互換ライブラリを一掃したタイミングで `namespace` を `com.tsubushiro.todocompose` へ完全移行しました。

```mermaid
flowchart LR
    P0["Phase 0: ビルド基盤とCI構築 (Kotlin DSL / Version Catalog)"] --> P1["Phase 1: DomainとData層 + Room MIGRATION_1_2 + Hilt"]
    P1 --> P2["Phase 2: 通知刷新 (AlarmManager Exact+Fallback / Receivers)"]
    P2 --> P3["Phase 3: Compose UI + Single Activity切替 + ViewModelテスト"]
    P3 --> P4["Phase 4: 旧Java/XML完全撤去 + Namespace切替"]
    P4 --> P5["Phase 5: ktlint/detekt + R8難読化 + v2署名Release CD"]
```

### 1.3 Phase 別リプレース実績と完了基準（Definition of Done）

| Phase | テーマ | 主な実施内容 | 完了基準（DoD） |
| :---: | :--- | :--- | :--- |
| **0** | ビルド基盤・CI 整備 | Groovy → Kotlin DSL + `libs.versions.toml` 移行、`compileSdk/targetSdk 36`・`minSdk 30`・Kotlin 2.0.21・KSP 適用、GitHub Actions CI 導入 | 旧 Java アプリが新ビルド基盤で起動し、CI が Green |
| **1** | Domain / Data / Migration | Domain 層（Model / UseCase / IF）、Room v2（`AppDatabase`・`MIGRATION_1_2`）、Hilt モジュール、`ToDoApplication`、UseCase / Repository / Migration テスト | SQL インジェクション・Cursor リークを構造解消し、全 23 件のテストが Green |
| **2** | 通知基盤刷新 | `AlarmManagerReminderScheduler`・`NotificationHelper`・`ReminderReceiver`・`BootReceiver` 実装と Robolectric テスト 12 件追加 | 厳密/非厳密フォールバック・キャンセル・再起動復元がテストで証明済み |
| **3** | Compose UI & Single Activity | Material 3 テーマ、`MainActivity`（`SplashScreen API`）、`ToDoNavHost`（Type-Safe）、一覧・編集画面、ViewModel テスト 12 件、ランチャー切替 | 全機能（仕様補完含む）が新 UI で動作し、全 47 件のテストが Green |
| **4** | 旧コード撤去 & Cutover | 旧 Java 9 クラス・旧 XML・`appcompat`/`material`/`recyclerview` 等を削除、`namespace` を `com.tsubushiro.todocompose` へ切替 | レガシー参照ゼロ、クリーンビルド・テスト・Lint すべて Green |
| **5** | 品質仕上げ & 自動リリース | `ktlint`（+ `ktlint-compose`）・`detekt` 導入、R8/ProGuard 難読化・リソース縮小、v2 署名ガード、`release.yml`・`dependabot.yml` 整備、`v1.0.0` リリース | 静的解析 0 件、47 テスト Green、タグ Push で署名済み APK を自動配布 |

---

## 第2部：モダナイズにおける 4 つの技術的観点（Why / ADR / 実装パターン）

### 2.1 OS 制約・セキュリティ仕様への適合（プラットフォーム準拠）

#### ① 旧コードの課題（根拠）
- **API 26+ バックグラウンド実行制限**：旧 `AlarmRecever` が `context.startService(NotificationService)` を呼んでおり、アプリがバックグラウンドにあると `IllegalStateException` でクラッシュする構造でした。さらに `NotificationService` は `stopSelf()` を呼ばず常駐リークしていました。
- **API 31+/33+ 権限モデル未対応**：`POST_NOTIFICATIONS`（Android 13+）や `SCHEDULE_EXACT_ALARM`（Android 12+/14+）のチェックがなく、通知が出ない・例外発生のリスクがありました。
- **API 31+ の `android:exported` 明示要件と不要権限**：オリジナル版は API 31 未満時代の設計のため `android:exported` が未指定（Android 12+ では明示が必須）であり、未使用の `SYSTEM_ALERT_WINDOW` / `WAKE_LOCK` パーミッションも残存していました。
- **端末再起動でアラーム消失**：リマインダー時刻が DB 未保存かつ `BOOT_COMPLETED` 非対応のため、再起動後に全リマインダーが消滅していました。

#### ② 設計判断（ADR：なぜ `AlarmManager` + `SCHEDULE_EXACT_ALARM` + フォールバックを選んだか）

| 候補方式 | 時刻精度 | OS 制約・Play ポリシー | 採否と理由 |
| :--- | :---: | :--- | :--- |
| `WorkManager` | 低〜中（Doze 中に遅延） | 権限不要・再起動復元が自動 | **不採用**。分単位の時刻指定リマインダーでは遅延が大きく、元の仕様体験を損なう。 |
| `USE_EXACT_ALARM` (API 33+) | 高 | **Google Play ポリシー上、目覚まし・カレンダー等の限定カテゴリ以外は審査リジェクト対象** | **不採用**。汎用 To-Do アプリで使うべきではない。 |
| 権限なし（`setAndAllowWhileIdle` のみ） | 低（Doze 中に大幅遅延） | 権限不要 | **不採用**。ユーザーが期待する通知時刻を保証できない。 |
| **`SCHEDULE_EXACT_ALARM` + `setExactAndAllowWhileIdle()` + フォールバック** | **高（未許可時も継続動作）** | **Play ポリシー準拠**（Android 14+ はユーザー任意許可のため事前チェック必須） | **採用**。元実装の `AlarmManager` 設計を現代の OS 制約へ正しく適合させる最適解。 |

#### ③ 本プロジェクトでの実装パターン
- **`NotificationService` 廃止と直接通知**：[`ReminderReceiver.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/ReminderReceiver.kt) から直接 [`NotificationHelper.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/NotificationHelper.kt) を呼び出し、発火直前に `areNotificationsEnabled()` と `POST_NOTIFICATIONS` を二重ガード。
- **フォールバック結果のドメインモデル化**：[`AlarmManagerReminderScheduler.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/AlarmManagerReminderScheduler.kt) が `ReminderScheduleResult`（`ExactScheduled` / `InexactFallbackScheduled` / `NotScheduled`）を返し、非厳密フォールバック時は UI 側（[`ToDoNavHost.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/navigation/ToDoNavHost.kt) → [`TaskListScreen.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/list/TaskListScreen.kt)）で設定画面誘導 Snackbar を表示。
- **`ON_RESUME` での権限再評価**：[`TaskEditorScreen.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/editor/TaskEditorScreen.kt) で `LifecycleResumeEffect` を使い、OS 設定画面から戻った瞬間に厳密アラーム権限バナーの表示を即時更新。
- **端末再起動・権限変更時の復旧**：[`BootReceiver.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/BootReceiver.kt) が `BOOT_COMPLETED` と `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` を受信し、`goAsync()` + `CoroutineScope(SupervisorJob() + Dispatchers.IO)` で [`RescheduleAllRemindersUseCase.kt`](../app/src/main/java/com/tsubushiro/todocompose/domain/usecase/RescheduleAllRemindersUseCase.kt) を安全に実行（`finally` で `pendingResult?.finish()` を保証）。
- **最小権限化**：[`AndroidManifest.xml`](../app/src/main/AndroidManifest.xml) で `ReminderReceiver` を `android:exported="false"` へ制限し、未使用パーミッションを削除。

---

### 2.2 アーキテクチャ・フレームワークの刷新（How to Build）

#### ① 旧コードの課題（根拠）
- **God Activity & Fat Adapter**：`MainActivity` と `ToDoListAdapter` が UI 描画・入力検証・生 SQLite 呼び出し・アラーム登録をすべて直接実行しており、責務境界と単体テスト容易性がゼロでした。
- **メインスレッド同期 SQLite・SQL インジェクション・Cursor リーク**：`SqliteHelper` が文字列連結で `rawQuery` を実行していたため `'`（シングルクォート）入力でクラッシュし、返却された `Cursor` も閉じられていませんでした。
- **状態不整合バグ**：`ToDoListAdapter` が完了時の取り消し線フラグを未完了時に解除しないため、ViewHolder 再利用時に取り消し線が残留していました。

#### ② 設計判断（ADR）
- **シングルモジュール Clean Architecture + MVVM（UDF）**：アプリ規模（2 画面）に対してマルチモジュール化は過剰と判断し、シングルモジュール内で `ui` / `domain` / `data` / `notification` / `di` へ厳密にパッケージ分離。すべての依存を `domain`（Pure Kotlin）へ向ける構成を採用。
- **外部依存のインターフェース抽象化**：`TimeProvider`（現在時刻/日付/タイムゾーン）、`ReminderScheduler`（アラーム制御）、`TaskRepository`（永続化）を `domain` のインターフェースとして定義し、Hilt で具象クラスをバインド。
- **既存 DB 継承と `MIGRATION_1_2`**：新規 DB を作り直すのではなく、旧 `ToDoDb.db`（v1: `ToDoTask`）を Room v2（`tasks`）へマイグレーションする実装を敢えて選択し、タイポカラム（`ToDoTaskPrority`）や `NULL`/不正値の安全な吸収まで含めて検証。

#### ③ 本プロジェクトでの実装パターン
- **DB マイグレーション**：[`DatabaseMigrations.kt`](../app/src/main/java/com/tsubushiro/todocompose/data/local/DatabaseMigrations.kt) で `CREATE TABLE tasks` → `INSERT ... SELECT`（`COALESCE` / `CASE` 変換）→ `DROP TABLE ToDoTask` を実装し、[`DatabaseModule.kt`](../app/src/main/java/com/tsubushiro/todocompose/di/DatabaseModule.kt) で `.addMigrations(MIGRATION_1_2)` を登録。
- **リアクティブ一覧更新と UDF**：[`TaskDao.kt`](../app/src/main/java/com/tsubushiro/todocompose/data/local/dao/TaskDao.kt) が `Flow<List<TaskEntity>>` を公開し、[`TaskListViewModel.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/list/TaskListViewModel.kt) が `stateIn(SharingStarted.WhileSubscribed(5_000L))` で `StateFlow<TaskListUiState>` へ変換。単発イベント（Snackbar / 画面戻り）は `Channel(Channel.BUFFERED).receiveAsFlow()` で分離。
- **Type-Safe Navigation Compose**：[`ToDoRoute.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/navigation/ToDoRoute.kt) の `@Serializable` ルートと [`TaskEditorViewModel.kt`](../app/src/main/java/com/tsubushiro/todocompose/ui/editor/TaskEditorViewModel.kt) の `savedStateHandle.toRoute<ToDoRoute.TaskEditor>()` により、文字列パスや Bundle キーの手書きを排除。

---

### 2.3 テスタビリティの確保とテスト実装（Quality Assurance）

#### ① テスト戦略（JVM Unit Test 中心のピラミッド）
CI（GitHub Actions の Linux VM）上でエミュレータ起動なしに数秒〜十数秒で全回帰テストを回せるよう、**全 47 テストケースを `src/test`（JVM Unit Test）として構築**しました。モックフレームワーク（Mockito/MockK）に過度に依存せず、Domain 層は手書きの軽量 Fake で振る舞いを検証し、OS 依存部（Room / AlarmManager / NotificationManager / SavedStateHandle）にのみピンポイントで Robolectric を用いています。

#### ② レイヤー別テスト構成と実践パターン（全 13 クラス / 47 テストケース）

| レイヤー | テストクラス（件数） | 使用ツール・手法 | 検証している核心ポイント |
| :--- | :--- | :--- | :--- |
| **Domain (UseCase)** | `CreateTaskUseCaseTest` (4)<br>`UpdateTaskUseCaseTest` (7)<br>`ToggleTaskCompletionUseCaseTest` (2)<br>`DeleteTaskUseCaseTest` (1)<br>`TaskQueryUseCasesTest` (2)<br>`RescheduleAllRemindersUseCaseTest` (1) | JUnit 4 + `runTest` + 軽量 Fake（`FakeTaskRepository`, `FakeReminderScheduler`, `FakeTimeProvider`） | 2文字未満/過去リマインダー検証、未変更の過去リマインダー編集許容、完了/削除時のキャンセル、未完了復帰時の未来時刻のみ再登録、一括再スケジュール件数 |
| **Data (Repository / DB)** | `TaskRepositoryImplTest` (5)<br>`DatabaseMigrationTest` (1) | Robolectric + Room In-Memory DB / `MigrationTestHelper` | Entity⇔Domain 変換、CRUD・ソート順、**v1 `ToDoTask`（タイポカラム・NULL・不正優先度含む）→ `MIGRATION_1_2` → v2 `2.json` スキーマ一致＆データ変換検証** |
| **Notification** | `AlarmManagerReminderSchedulerTest` (6)<br>`ReminderReceiverTest` (3)<br>`BootReceiverTest` (3) | Robolectric（`ShadowAlarmManager` / `ShadowNotificationManager`） | 厳密アラーム登録（`WINDOW_EXACT`）、権限未許可時の非厳密フォールバック（`WINDOW_HEURISTIC`）、キャンセル、不正 Intent ガード、`BOOT_COMPLETED` / 権限変更 Action 判定 |
| **UI (ViewModel)** | `TaskListViewModelTest` (4)<br>`TaskEditorViewModelTest` (8) | `MainDispatcherRule` + Turbine + Fake（`TaskEditorViewModelTest` は Robolectric 併用） | 一覧の `StateFlow` 遷移、Undo 削除（完了済み/過去リマインダーの安全ガード）、編集モード読込、`TaskNotFound` 遷移、保存バリデーション・`InexactFallbackScheduled` 通知フラグ |

#### ③ テスト容易性を高めるために組み込んだ設計テクニック
1. **`@AndroidEntryPoint` Receiver のロジックメソッド分離**：[`ReminderReceiver.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/ReminderReceiver.kt) に `internal fun handleReceive(intent)`、[`BootReceiver.kt`](../app/src/main/java/com/tsubushiro/todocompose/notification/BootReceiver.kt) に `internal suspend fun handleAction(action)` を分離。テストでは Hilt 注入機構や `goAsync()` / `Dispatchers.IO` を介さず、依存を差し替えて同期的に検証できます。
2. **時刻依存の完全排除**：`System.currentTimeMillis()` / `LocalDate.now()` をコード中に直書きせず、すべて `TimeProvider` 経由に統一。[`FakeTimeProvider.kt`](../app/src/test/java/com/tsubushiro/todocompose/fake/FakeTimeProvider.kt) で時刻を固定・任意進行させることで、フレーク（時刻ずれ失敗）ゼロのテストを実現しています。
3. **`1.json` なしでの生 SQLite → Room Migration テスト**：旧 v1 は Room ではなく生 `SQLiteOpenHelper` だったため、[`DatabaseMigrationTest.kt`](../app/src/test/java/com/tsubushiro/todocompose/data/local/DatabaseMigrationTest.kt) では `FrameworkSQLiteOpenFactory` で旧 `ToDoTask` テーブルを直接構築してテストデータを投入し、`helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)` で Room 生成の `2.json` と完全一致を検証しています。

---

### 2.4 静的解析・R8 難読化・CI/CD パイプライン（DevOps）

#### ① 静的解析（`ktlint` + `ktlint-compose` / `detekt`）
- **`.editorconfig`**（[`.editorconfig`](../.editorconfig)）：行長上限 120、`@Composable` 関数の PascalCase 命名許可を設定。
- **`ktlint-compose`（`io.nlopez.compose.rules:ktlint:0.4.22`）**：Compose 特有のアンチパターン（`Modifier` 引数欠落、`LaunchedEffect` 内の直接ラムダ参照→`rememberUpdatedState` 強制、イベントコールバックの現在形命名）を機械的に検出。
- **`detekt`（`1.23.8` / [`config/detekt/detekt.yml`](../config/detekt/detekt.yml)）**：複雑度・長大メソッド・未使用メンバーを検出（`@Composable` / `@Preview` に対する誤検知ルールは適切に除外設定）。

#### ② R8 難読化・リソース縮小・署名ガード
- [`app/build.gradle.kts`](../app/build.gradle.kts) で `release` ビルドに `isMinifyEnabled = true` / `isShrinkResources = true` を設定。
- [`app/proguard-rules.pro`](../app/proguard-rules.pro) でリフレクション・シリアライザ経由のクラス（`ui.navigation.**` / `$$serializer`、`Priority` enum、Room、Coroutines）を明示保護。
- 署名設定は `local.properties`（ローカル用・Git 除外）と環境変数（CI 用）の両方から取得し、**Keystore ファイル存在＋3 シークレット非空の 4 条件を満たす場合のみ `signingConfig` を適用**するガードを実装（シークレットのない開発環境や Fork でも `assembleRelease` の難読化検証が可能）。

#### ③ GitHub Actions CI/CD & Dependabot
- **継続的インテグレーション（[`.github/workflows/android-ci.yml`](../.github/workflows/android-ci.yml)）**：
  - `master` / `feature/**` / `develop/**` への Push、PR、および `workflow_dispatch`（手動タイトル付き実行）で起動。
  - `concurrency` で同一ブランチの古い実行を自動キャンセルし、Robolectric の `~/.m2/repository` をキャッシュ。
  - `ktlintCheck detekt` → `testDebugUnitTest` → `lintDebug` → `assembleDebug` を順番に検証し、テスト/Lint レポート（および失敗時の静的解析レポート）を Artifact 出力。
- **自動リリース CD（[`.github/workflows/release.yml`](../.github/workflows/release.yml)）**：
  - `v*` タグ Push をトリガーに起動。最初に 4 つの Signing Secrets の存在を fail-fast 検証。
  - `ktlintCheck detekt testDebugUnitTest` 通過後、`KEYSTORE_BASE64` をデコードして署名付き `assembleRelease` を実行し、`softprops/action-gh-release@v2` でリリースノート自動生成＋`app-release.apk` を GitHub Release へ添付。
- **依存関係自動更新（[`.github/dependabot.yml`](../.github/dependabot.yml)）**：Gradle と GitHub Actions のバージョン更新を毎週月曜日に自動 PR 化。

---

## 第3部：実践で遭遇したハマりどころと解決策（Lessons Learned）

実際のモダナイゼーション作業で直面した技術トラブルと、その原因・解決策の記録です。

### 1. AGP 8.9.1 × Robolectric で `MigrationTestHelper` が `2.json` を見つけられない
- **症状**：`sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")` と設定したにもかかわらず、`testDebugUnitTest` 実行時に `FileNotFoundException: .../2.json` で失敗。
- **原因**：AGP 8.x の Robolectric リソースマージ仕様では `test` ソースセットの `assets` ではなく、対象バリアント（`debug`）の `assets` が参照される。
- **解決策**：[`app/build.gradle.kts`](../app/build.gradle.kts) で `getByName("debug").assets.srcDir("$projectDir/schemas")` に登録。`debug` バリアント限定のため、**Release APK へスキーマ JSON が混入する心配もありません**。

### 2. Robolectric テストで `@HiltAndroidApp`（`ToDoApplication`）が衝突する
- **症状**：Robolectric テスト起動時に Hilt テストランナー外で `ToDoApplication` がインスタンス化されエラーになる。
- **原因**：`AndroidManifest.xml` の `android:name=".ToDoApplication"` がそのまま読み込まれるため。
- **解決策**：Robolectric テストクラスに `@Config(sdk = [34], application = Application::class)` を付与し、テスト時は素の `Application` クラスで起動するように分離。

### 3. Robolectric 4.14.1 の `ShadowAlarmManager.ScheduledAlarm` に `isExact` プロパティが存在しない
- **症状**：厳密アラームか非厳密アラームかの検証で `scheduledAlarm.isExact` を参照しようとするとコンパイルエラー。
- **原因**：Robolectric 4.14.1 の `ScheduledAlarm` API は `windowLengthMs` で厳密性を表現している。
- **解決策**：`ShadowAlarmManager.peekNextScheduledAlarm()` に対して、厳密時は `windowLengthMs == ShadowAlarmManager.WINDOW_EXACT`、非厳密フォールバック時は `windowLengthMs == ShadowAlarmManager.WINDOW_HEURISTIC` をアサートする実装に変更。

### 4. GitHub Actions 上での Robolectric Maven Central 接続失敗
- **症状**：CI 実行中に Robolectric が Android SDK JAR を Maven Central からダウンロードする際、ネットワーク接続エラーで断続的に失敗。
- **解決策**：[`app/build.gradle.kts`](../app/build.gradle.kts) の `testOptions.unitTests.all` に Google の Maven Central ミラー（`https://maven-central.storage-download.googleapis.com/maven2/`）を指定し、あわせて GitHub Actions 側で `~/.m2/repository` をキャッシュ化。

### 5. `ktlint-gradle 12.1.2` × `ktlint-compose 0.4.22` の `NoClassDefFoundError`
- **症状**：`ktlintCheck` 実行時に `NoClassDefFoundError: com/pinterest/ktlint/rule/engine/core/api/RuleAutocorrectApproveHandler` でクラッシュ。
- **原因**：`ktlint-gradle 12.1.2` の既定 ktlint エンジンが `1.0.1` と古く、`ktlint-compose 0.4.22` が要求する新 API を持っていないため。
- **解決策**：[`gradle/libs.versions.toml`](../gradle/libs.versions.toml) に `ktlintEngine = "1.5.0"` を定義し、[`app/build.gradle.kts`](../app/build.gradle.kts) の `ktlint { version.set(libs.versions.ktlintEngine.get()) }` で明示指定して解消。

### 6. `minSdk = 30` の Release APK で `keytool -printcert -jarfile` が「署名付き JAR ではない」と出力する
- **症状**：署名済み `app-release.apk` を `keytool -printcert -jarfile` で確認すると「署名付きJARファイルではありません」と表示される。
- **原因**：`keytool` は古い **v1（JAR 署名 / `META-INF/*.RSA`）** しか検査できない一方、`minSdk = 30` の AGP ビルドは既定で v1 を無効化し **APK Signature Scheme v2** のみで署名するため。
- **解決策**：Android SDK `build-tools` の **`apksigner verify --verbose --print-certs app-release.apk`** を使用し、`Verifies` および `Verified using v2 scheme: true` を確認する手順へ統一。

### 7. `[skip ci]` を含むコミットにタグを打つと `release.yml` が起動しない
- **症状**：`git tag v1.0.0 && git push origin v1.0.0` を実行しても、`on: push: tags: ['v*']` の `release.yml` が 1 件も実行されない。
- **原因**：GitHub Actions はタグ push イベントであっても、対象 HEAD コミットのメッセージに `[skip ci]` が含まれているとワークフロー全体をスキップする仕様のため（注釈付きタグ `git tag -a` にしても同様）。
- **解決策**：リリース対象とする HEAD コミットには `[skip ci]` を含めない運用とし、新しいコミットを積んでからタグを打ち直すことで正常起動を確認。

