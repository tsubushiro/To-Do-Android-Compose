package com.tsubushiro.todocompose.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    val MIGRATION_1_2 =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `priority` TEXT NOT NULL DEFAULT 'NORMAL',
                        `is_completed` INTEGER NOT NULL DEFAULT 0,
                        `due_date_epoch_day` INTEGER,
                        `reminder_at_epoch_millis` INTEGER,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    INSERT INTO `tasks` (
                        `id`,
                        `title`,
                        `notes`,
                        `priority`,
                        `is_completed`,
                        `due_date_epoch_day`,
                        `reminder_at_epoch_millis`,
                        `created_at_epoch_millis`,
                        `updated_at_epoch_millis`
                    )
                    SELECT
                        `ToDoID`,
                        COALESCE(`ToDoTaskDetails`, ''),
                        COALESCE(`ToDoNotes`, ''),
                        CASE `ToDoTaskPrority`
                            WHEN 'High' THEN 'HIGH'
                            WHEN 'Low' THEN 'LOW'
                            ELSE 'NORMAL'
                        END,
                        CASE `ToDoTaskStatus`
                            WHEN 'Complete' THEN 1
                            ELSE 0
                        END,
                        NULL,
                        NULL,
                        CAST(strftime('%s', 'now') AS INTEGER) * 1000,
                        CAST(strftime('%s', 'now') AS INTEGER) * 1000
                    FROM `ToDoTask`
                    """.trimIndent(),
                )

                db.execSQL("DROP TABLE IF EXISTS `ToDoTask`")
            }
        }
}
