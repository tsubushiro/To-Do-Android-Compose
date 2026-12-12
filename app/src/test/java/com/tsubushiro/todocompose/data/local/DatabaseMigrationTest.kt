package com.tsubushiro.todocompose.data.local

import android.app.Application
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.tsubushiro.todocompose.domain.model.Priority
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
// @HiltAndroidApp (ToDoApplication) との衝突を避けるためプレーンな Application を指定
@Config(sdk = [34], application = Application::class)
class DatabaseMigrationTest {
    companion object {
        private const val TEST_DB = "migration-test.db"
    }

    @get:Rule
    val helper: MigrationTestHelper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase::class.java,
        )

    @Test
    @Throws(IOException::class)
    fun migrate1To2_preservesLegacyDataAndConvertsTypesCorrectly() =
        runTest {
            // 1. 旧 SqliteHelper（version 1）と全く同じスキーマで DB を作成し、テストデータを投入
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            seedLegacyV1Database(context)

            // 2. MIGRATION_1_2 を実行し、Room の 2.json スキーマと完全一致するか自動検証
            helper
                .runMigrationsAndValidate(
                    TEST_DB,
                    2,
                    true,
                    DatabaseMigrations.MIGRATION_1_2,
                ).close()

            // 3. 実際の Room AppDatabase（v2）として開き、DAO 経由でデータが正しく変換されているか検証
            val migratedDb =
                Room
                    .databaseBuilder(
                        context,
                        AppDatabase::class.java,
                        TEST_DB,
                    ).addMigrations(DatabaseMigrations.MIGRATION_1_2)
                    .allowMainThreadQueries()
                    .setQueryExecutor(Runnable::run)
                    .setTransactionExecutor(Runnable::run)
                    .build()

            try {
                val tasks = migratedDb.taskDao().observeAllTasks().first()
                assertEquals(4, tasks.size)

                val task1 = tasks.first { it.id == 1L }
                assertEquals("牛乳を買う", task1.title)
                assertEquals("スーパーで特売", task1.notes)
                assertEquals(Priority.HIGH, task1.priority)
                assertFalse(task1.isCompleted)
                assertNull(task1.dueDate)
                assertNull(task1.reminderAtEpochMillis)
                assertTrue(task1.createdAtEpochMillis > 0L)

                val task2 = tasks.first { it.id == 2L }
                assertEquals("書類提出", task2.title)
                assertEquals(Priority.LOW, task2.priority)
                assertTrue(task2.isCompleted)

                val task3 = tasks.first { it.id == 3L }
                assertEquals("レガシーデータ", task3.title)
                assertEquals("", task3.notes)
                assertEquals(Priority.NORMAL, task3.priority)
                assertFalse(task3.isCompleted)

                val task4 = tasks.first { it.id == 4L }
                assertEquals("O'Reillyの本を読む", task4.title)
                assertEquals("It's a note", task4.notes)
                assertEquals(Priority.NORMAL, task4.priority)
                assertFalse(task4.isCompleted)
            } finally {
                migratedDb.close()
            }
        }

    private fun seedLegacyV1Database(context: android.content.Context) {
        context.deleteDatabase(TEST_DB)

        val sqliteDb =
            FrameworkSQLiteOpenHelperFactory()
                .create(
                    SupportSQLiteOpenHelper.Configuration
                        .builder(context)
                        .name(TEST_DB)
                        .callback(
                            object : SupportSQLiteOpenHelper.Callback(1) {
                                override fun onCreate(db: SupportSQLiteDatabase) {
                                    db.execSQL(
                                        """
                                        CREATE TABLE IF NOT EXISTS ToDoTask (
                                            ToDoID INTEGER PRIMARY KEY AUTOINCREMENT,
                                            ToDoTaskDetails TEXT,
                                            ToDoTaskPrority TEXT,
                                            ToDoTaskStatus TEXT,
                                            ToDoNotes TEXT
                                        )
                                        """.trimIndent(),
                                    )
                                }

                                override fun onUpgrade(
                                    db: SupportSQLiteDatabase,
                                    oldVersion: Int,
                                    newVersion: Int,
                                ) = Unit
                            },
                        ).build(),
                ).writableDatabase

        sqliteDb.use { db ->
            db.execSQL(
                """
                INSERT INTO ToDoTask (ToDoID, ToDoTaskDetails, ToDoTaskPrority, ToDoTaskStatus, ToDoNotes)
                VALUES (1, '牛乳を買う', 'High', 'Incomplete', 'スーパーで特売')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO ToDoTask (ToDoID, ToDoTaskDetails, ToDoTaskPrority, ToDoTaskStatus, ToDoNotes)
                VALUES (2, '書類提出', 'Low', 'Complete', '')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO ToDoTask (ToDoID, ToDoTaskDetails, ToDoTaskPrority, ToDoTaskStatus, ToDoNotes)
                VALUES (3, 'レガシーデータ', 'UnknownValue', NULL, NULL)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO ToDoTask (ToDoID, ToDoTaskDetails, ToDoTaskPrority, ToDoTaskStatus, ToDoNotes)
                VALUES (4, 'O''Reillyの本を読む', 'Normal', 'Incomplete', 'It''s a note')
                """.trimIndent(),
            )
        }
    }
}
