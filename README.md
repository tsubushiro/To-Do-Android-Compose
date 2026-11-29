# To-Do-Android-Compose

![Status](https://shields.io/badge/Status-WorkInProgress-yellow)
![Platform](https://shields.io/badge/Platform-Android-3DDC84?logo=android)
![Language](https://shields.io/badge/Language-kotlin-7F52EE?logo=kotlin)
![UI](https://shields.io/badge/UI-JetpackCompose-4285F4?logo=jetpackcompose)
![License](https://shields.io/badge/Licence-MIT-lightgrey)

## Overview（概要）
本プロジェクトは、レガシーな Android アプリ（Java / XML / 生SQLite / AlarmManager）を、 **既存の仕様・ビジネスロジックを損なうことなく最新のモダンアーキテクチャ（Kotlin / Jetpack Compose / Room / Hilt / Coroutines & Flow）へ刷新（モダナイゼーション）** するリプレイスプロジェクトです。

---

## Credits / Original Project（出典・ライセンス）
This project is a modernized version of **[To-Do-Android-Material](https://github.com/deepmehtait/To-Do-Android-Material)** created by **Deep Mehta** (licensed under the MIT License), rebuilt from scratch using modern Android development practices.

* **Original Repository**: [deepmehtait/To-Do-Android-Material](https://github.com/deepmehtait/To-Do-Android-Material)
* **License**: MIT License（詳細は `LICENSE` ファイルを参照してください）

---

## Modernization Strategy（モダナイゼーション対応一覧）
レガシー実装が抱えていた「UIとロジックの密結合」「手動での画面・DB再読み込み」「古いOS APIへの依存」を解消するため、以下の技術刷新を行っています。

| 領域 | Before（Legacy Java / XML） | After（Modern Kotlin / Compose） | 刷新の目的・メリット |
| :--- | :--- | :--- | :--- |
| **言語・UI** | Java + XML Layouts | **Kotlin + Jetpack Compose (Material 3)** | 宣言的UIによる状態不整合の防止、コードの簡潔化、最新UIへの適合 |
| **状態管理** | Activity / `onSaveInstanceState` | **ViewModel + StateFlow (UDF)** | 画面回転などの構成変更に対する安全な状態保持と単方向データフローの実現 |
| **非同期処理** | `AsyncTask` / `Thread` + `Handler` | **Kotlin Coroutines / Flow** | メモリリーク防止、構造化された並行処理、DB変更のリアクティブ購読 |
| **データベース** | `SQLiteOpenHelper` (生SQL) | **Room + Flow** | コンパイル時のSQL構文検証、型安全なEntity設計、データ変更の自動通知 |
| **リスト表示** | `RecyclerView` / `ListView` + Adapter | **LazyColumn + Card** | Adapterクラスの廃止によるシンプルなリスト実装と描画最適化 |
| **画面遷移** | 複数Activity / Intent遷移 | **Single Activity + Navigation Compose** | 画面遷移の一元管理と、一貫性のあるナビゲーション構造 |
| **通知・定期処理** | `AlarmManager` + `BroadcastReceiver` | **WorkManager / 最新OS対応通知設計** | OSのバッテリー最適化や Android 13+ の通知権限（`POST_NOTIFICATIONS`）への準拠 |
| **依存性注入** | 手動インスタンス化 / Singleton直呼び出し | **Hilt (Dagger)** | クラス間の密結合解消と、Unit Test時のFake差し替えによるテスト容易性向上 |

---

## Architecture & Testing（設計・品質担保方針）
* **Single Module Clean Architecture**：シングルモジュール内で `ui` / `domain` / `data` レイヤーに責務を分離し、依存方向を単一化。
* **Testability（テスト容易性）**：ViewModel から Android フレームワーク（`Context` や `Toast` 等）や現在時刻取得を抽象化・DI注入することで、JVM上で高速に実行可能な Unit Test を構築。
* **CI / CD (GitHub Actions)**：Push / PR 時に `./gradlew testDebugUnitTest lintDebug` を自動実行し、ビルドとテストの健全性を継続的に担保。

---

## Features（移行対象機能）
元リポジトリの User Stories に基づき、以下の機能を実装します。

* [ ] タスクの作成・編集・削除（CRUD）
* [ ] 優先度（High / Normal / Low）の設定と表示
* [ ] 完了期限日（Due Date）の設定と表示
* [ ] タスクの完了ステータス管理
* [ ] 指定時間（分・時間・日単位）に基づくローカル通知リマインダー
* [ ] スクロール連動の UI アニメーション（FAB挙動など）

---

## Development Roadmap（開発ロードマップ）
- [x] **Phase 1: Project Setup** — 新規プロジェクト構築、パッケージ設計、`LICENSE` / `README.md` 整備
- [ ] **Phase 2: Legacy Code Analysis** — 既存Javaコードの仕様抽出・DBスキーマ・通知ロジックの解析
- [ ] **Phase 3: Data & Domain Layer** — Room Entity / DAO / Repository / UseCase の実装と Unit Test
- [ ] **Phase 4: Background & Notification** — リマインダー通知機能のモダン化実装
- [ ] **Phase 5: UI Layer (Jetpack Compose)** — Material 3 ベースの画面実装・アニメーション対応と ViewModel Test
- [ ] **Phase 6: CI & Release** — GitHub Actions による自動テスト・APKリリース構築

---

## Tech Stack（使用技術）
* **Language**: Kotlin
* **UI**: Jetpack Compose, Material Design 3
* **Architecture**: MVVM, Unidirectional Data Flow (UDF)
* **Async**: Kotlin Coroutines, Flow
* **DI**: Dagger Hilt
* **Database**: Room
* **Background**: WorkManager
* **Testing**: JUnit4, `kotlinx-coroutines-test`
* **CI/CD**: GitHub Actions
