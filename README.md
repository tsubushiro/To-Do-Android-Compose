# To-Do-Android-Compose

[![Android CI](https://github.com/tsubushiro/To-Do-Android-Compose/actions/workflows/android-ci.yml/badge.svg)](https://github.com/tsubushiro/To-Do-Android-Compose/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/tsubushiro/To-Do-Android-Compose?label=Release&color=blue)](https://github.com/tsubushiro/To-Do-Android-Compose/releases)
![Platform](https://img.shields.io/badge/Android-minSdk%2030%20%7C%20targetSdk%2036-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.0.21-7F52EE?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20(Material%203)-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-lightgrey)

## Overview（概要）

レガシーな Android アプリ（Java / XML / 生 SQLite / 旧式 AlarmManager）を、**稼働状態と既存 DB 互換性を維持しながら段階的に刷新（Strangler Fig パターン）**し、最新のモダン Android アーキテクチャ（Kotlin / Jetpack Compose / Room / Hilt / Coroutines & Flow / Android 12–16 OS 制約対応）へモダナイズしたリプレイスプロジェクトです。

単なる書き直しではなく、実務のマイグレーションを想定し **既存 SQLite（`ToDoDb.db` v1）から Room（v2）への非破壊スキーマ移行（`MIGRATION_1_2`）と自動検証テスト**、**Android 12+/13+ の通知・厳密アラーム制約への準拠**、**47 件の JVM Unit Test と静的解析・署名付き APK 自動リリース CI/CD** まで一貫して整備しています。

---

## Demo（動作デモ）

| タスク作成・完了・削除＆Undo | リマインダー設定・通知発火＆タップ起動 |
| :---: | :---: |
| <img src="docs/images/demo_task_crud.gif" width="280" alt="タスク作成・完了・削除＆Undoのデモ" /> | <img src="docs/images/demo_reminder_notification.gif" width="280" alt="リマインダー設定・通知発火＆タップ起動のデモ" /> |

> Release APK は [GitHub Releases](https://github.com/tsubushiro/To-Do-Android-Compose/releases) からダウンロードできます（R8 難読化・リソース縮小・APK Signature Scheme v2 署名済み）。

---

## Documentation（詳細ドキュメント）

本リポジトリは「**README（概要ショーケース）＋ 詳細ドキュメント 2 層**」で構成しています。

| ドキュメント | 役割・主な内容 |
| :--- | :--- |
| **[最終確定仕様書 (`docs/SPECIFICATION.md`)](docs/SPECIFICATION.md)** | 完成版アプリ（As-Built）の画面遷移・正常系/異常系仕様・裏側の自動制御・DB/マイグレーション・権限仕様・オリジナル版からの機能差分 |
| **[モダナイゼーション実践ガイド (`docs/MODERNIZATION.md`)](docs/MODERNIZATION.md)** | 段階的リプレース戦略（Phase 0–5）、OS 制約・設計判断（ADR）・レイヤー別テスト手法・CI/CD・実作業で遭遇したハマりどころと解決策 |

---

## Modernization Strategy（モダナイゼーション対応一覧）

| 領域 | Before（Legacy Java / XML） | After（Modern Kotlin / Compose） | 刷新の目的・成果 |
| :--- | :--- | :--- | :--- |
| **言語・UI** | Java + XML Layouts | **Kotlin 2.0 + Jetpack Compose (Material 3)** | 宣言的 UI による状態不整合の解消とモダンなデザイン刷新 |
| **状態管理** | Activity / `RecyclerView.Adapter` にロジック混在 | **ViewModel + StateFlow / SharedFlow (UDF)** | 構成変更への安全な状態保持と単方向データフローの確立 |
| **非同期処理** | メインスレッド同期 SQLite / `Handler` | **Kotlin Coroutines / Flow** | メインスレッドブロック解消、DB 変更のリアクティブ購読 |
| **データベース** | `SQLiteOpenHelper`（生 SQL・手動リロード） | **Room + Flow + `MIGRATION_1_2`** | 型安全な SQL 検証と既存 `ToDoDb.db` からの非破壊移行（自動テスト検証済み） |
| **画面遷移** | 複数 Activity + `Intent` 遷移 | **Single Activity + Type-Safe Navigation Compose** | `kotlinx.serialization` による型安全ルート遷移と `SplashScreen API` 対応 |
| **通知・リマインダー** | 旧式 `AlarmManager` + `NotificationService`（権限制約なし） | **AlarmManager (Exact Alarm + Fallback) & `NotificationChannel`** | `SCHEDULE_EXACT_ALARM` 判定・非厳密フォールバック、Android 13+ `POST_NOTIFICATIONS` 対応、`BootReceiver` 再登録 |
| **依存性注入** | 手動インスタンス化 / Singleton 直呼び出し | **Dagger Hilt** | 外部依存（`TimeProvider` / `ReminderScheduler`）の抽象化による高テスタビリティ |
| **テスト・品質** | 手動確認のみ（自動テスト 0 件・静的解析なし） | **JVM Unit Test 47 件 + `ktlint` / `detekt`** | Fake / Turbine / Robolectric / `MigrationTestHelper` による高速な回帰検証 |
| **ビルド・リリース** | Groovy Gradle / 未難読化 | **Kotlin DSL + Version Catalog / R8 / GitHub Actions** | PR・Push 時の自動 CI、タグ Push による署名付き Release APK 自動配布、Dependabot |

---

## Architecture（アーキテクチャ）

シングルモジュール内で `ui` / `domain` / `data` / `notification` / `di` に責務を分離し、すべての依存を `domain` へ向ける Clean Architecture + MVVM（UDF）を採用しています。

```mermaid
flowchart LR
    UI["UI Layer: Compose / ViewModel / Navigation"] --> Domain["Domain Layer: Model / UseCase / Interfaces"]
    Data["Data Layer: Room / DAO / Migration / Repo Impl"] --> Domain
    Notification["Notification Layer: AlarmManager / Receivers"] --> Domain
    DI["DI (Hilt): App & Layer Modules"] -.-> UI
    DI -.-> Data
    DI -.-> Notification
```

---

## Features（実装機能）

元リポジトリの User Stories をすべて移行したうえで、実運用で不足していた仕様（期限日・リマインダー管理・Undo・OS 権限制御）を補完しています。

- [x] タスクの作成・編集・削除（CRUD）および削除時の Undo Snackbar
- [x] 優先度（High / Normal / Low）の設定とカラー表示
- [x] 完了期限日（Due Date）の設定・表示・期限超過の強調表示（仕様補完）
- [x] タスク完了ステータス管理（完了時のリマインダー自動キャンセル含む）
- [x] ローカル通知リマインダー（永続化・編集・キャンセル・端末再起動/権限変更時の自動再登録・通知タップによるアプリ起動）
- [x] Android 12+ `SCHEDULE_EXACT_ALARM` 権限チェック＆非厳密フォールバック案内、Android 13+ `POST_NOTIFICATIONS` 実行時権限対応
- [x] スクロール連動の FAB 表示アニメーション

---

## Tech Stack（使用技術）

- **Language / Build**: Kotlin 2.0.21, Gradle Kotlin DSL, Version Catalog, KSP, R8 / ProGuard
- **UI / Navigation**: Jetpack Compose (BOM `2024.09.00`), Material Design 3, Navigation Compose (Type-Safe Routes), `SplashScreen API`
- **Architecture / Async**: MVVM, Clean Architecture, UDF, Kotlin Coroutines, Flow
- **DI**: Dagger Hilt (`2.57.1`)
- **Database**: Room (`2.6.1`, Schema Export & `MIGRATION_1_2`)
- **Notification & Alarm**: `AlarmManager` (Exact Alarm & Fallback), `NotificationCompat`, `BroadcastReceiver` (`ReminderReceiver` / `BootReceiver`)
- **Testing**: JUnit 4, `kotlinx-coroutines-test`, Turbine, Robolectric (`4.14.1`), `androidx.room:room-testing`
- **Static Analysis & CI/CD**: `ktlint` (+ `ktlint-compose`), `detekt`, GitHub Actions (`android-ci.yml` / `release.yml`), Dependabot

---

## Development Roadmap（完了実績）

- [x] **Phase 0: Analysis & Build Foundation** — 現行 Java コード解析、移行指針策定、Gradle Kotlin DSL / Version Catalog / CI 構築
- [x] **Phase 1: Domain, Data & Migration** — Domain 層、Room v2 + `MIGRATION_1_2`、Hilt DI、UseCase / Repository / Migration Unit Test
- [x] **Phase 2: Notification Overhaul** — `AlarmManager`（Exact + Fallback）・`NotificationHelper`・`ReminderReceiver`・`BootReceiver` 刷新と Robolectric Test
- [x] **Phase 3: Compose UI & Navigation** — Material 3 画面群、Type-Safe Navigation、Single Activity 切替、ViewModel Test
- [x] **Phase 4: Legacy Cleanup & Cutover** — 旧 Java / XML / 互換ライブラリ完全撤去、Namespace 切替（`com.tsubushiro.todocompose`）
- [x] **Phase 5: Quality, Release & Docs** — `ktlint` / `detekt`、R8 難読化、v2 署名付き Release APK 自動配布（`v1.0.0`）、仕様書・実践ガイド整備

---

## Build & Verification（ビルド・検証）

- **環境要件**: JDK 21 / Android SDK (`compileSdk 36`)

```bash
# 静的解析・全単体テスト（47件）・Lint・Debug ビルドを一括検証
./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug

# Release ビルド（R8 難読化・リソース縮小）
./gradlew assembleRelease
```

---

## Credits & License（出典・ライセンス）

This project is a modernized version of **[To-Do-Android-Material](https://github.com/deepmehtait/To-Do-Android-Material)** created by **Deep Mehta** (MIT License), migrated incrementally to modern Android architecture while preserving SQLite database compatibility.

- **Original Repository**: [deepmehtait/To-Do-Android-Material](https://github.com/deepmehtait/To-Do-Android-Material)
- **License**: MIT License（詳細は [LICENSE](LICENSE) を参照してください）
