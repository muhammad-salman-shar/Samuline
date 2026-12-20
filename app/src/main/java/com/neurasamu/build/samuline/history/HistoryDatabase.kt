package com.neurasamu.build.samuline.history

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class HistoryDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "samuline_history.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE executions (" +
                "id TEXT PRIMARY KEY," +
                "command TEXT NOT NULL," +
                "work_dir TEXT NOT NULL," +
                "start_time INTEGER NOT NULL," +
                "end_time INTEGER," +
                "exit_code INTEGER," +
                "status TEXT NOT NULL," +
                "stdout_file TEXT NOT NULL," +
                "stderr_file TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_start_time ON executions(start_time DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldV: Int, newV: Int) {
        // No migrations yet
    }
}
