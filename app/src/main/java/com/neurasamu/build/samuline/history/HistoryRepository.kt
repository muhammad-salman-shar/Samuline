package com.neurasamu.build.samuline.history

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.io.File

data class HistoryHit(val record: ExecutionRecord, val snippet: String? = null)

class HistoryRepository(context: Context) {
    private val db = HistoryDatabase(context)

    fun insert(record: ExecutionRecord) {
        val values = ContentValues().apply {
            put("id", record.id)
            put("command", record.command)
            put("work_dir", record.workDir)
            put("start_time", record.startTime)
            put("end_time", record.endTime)
            put("exit_code", record.exitCode)
            put("status", record.status.value)
            put("stdout_file", record.stdoutFile)
            put("stderr_file", record.stderrFile)
        }
        db.writableDatabase.insert("executions", null, values)
    }

    fun update(record: ExecutionRecord) {
        val values = ContentValues().apply {
            put("command", record.command)
            put("work_dir", record.workDir)
            put("start_time", record.startTime)
            put("end_time", record.endTime)
            put("exit_code", record.exitCode)
            put("status", record.status.value)
            put("stdout_file", record.stdoutFile)
            put("stderr_file", record.stderrFile)
        }
        db.writableDatabase.update("executions", values, "id = ?", arrayOf(record.id))
    }

    fun getById(id: String): ExecutionRecord? {
        db.readableDatabase.rawQuery(
            "SELECT * FROM executions WHERE id = ?", arrayOf(id)
        ).use { c ->
            if (c.moveToFirst()) return readRecord(c)
        }
        return null
    }

    fun getAll(): List<ExecutionRecord> {
        val list = mutableListOf<ExecutionRecord>()
        db.readableDatabase.rawQuery(
            "SELECT * FROM executions ORDER BY start_time DESC", null
        ).use { c ->
            while (c.moveToNext()) list.add(readRecord(c))
        }
        return list
    }

    fun deleteAll() {
        db.writableDatabase.delete("executions", null, null)
    }

    fun getLastWorkDir(): String? {
        db.readableDatabase.rawQuery(
            "SELECT work_dir FROM executions ORDER BY start_time DESC LIMIT 1", null
        ).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    fun search(query: String): List<HistoryHit> {
        val all = getAll()
        if (query.isBlank()) return all.map { HistoryHit(it, null) }
        val q = query.lowercase()
        val out = mutableListOf<HistoryHit>()
        for (rec in all) {
            if (rec.command.contains(q, true) ||
                rec.workDir.contains(q, true) ||
                rec.status.value.contains(q, true)
            ) {
                out.add(HistoryHit(rec, null))
                continue
            }
            val line = findFirstMatchingLine(rec.stdoutFile, q)
                ?: findFirstMatchingLine(rec.stderrFile, q)
            if (line != null) out.add(HistoryHit(rec, line))
        }
        return out
    }

    private fun findFirstMatchingLine(path: String, q: String): String? {
        return try {
            val f = File(path)
            if (!f.exists() || !f.isFile) return null
            f.bufferedReader().use { br ->
                var line: String?
                while (true) {
                    line = br.readLine() ?: break
                    if (line.contains(q, true)) return line.take(200)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun readRecord(c: Cursor): ExecutionRecord {
        val endIdx = c.getColumnIndexOrThrow("end_time")
        val exitIdx = c.getColumnIndexOrThrow("exit_code")
        return ExecutionRecord(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            command = c.getString(c.getColumnIndexOrThrow("command")),
            workDir = c.getString(c.getColumnIndexOrThrow("work_dir")),
            startTime = c.getLong(c.getColumnIndexOrThrow("start_time")),
            endTime = if (c.isNull(endIdx)) null else c.getLong(endIdx),
            exitCode = if (c.isNull(exitIdx)) null else c.getInt(exitIdx),
            status = ExecutionRecord.Status.from(c.getString(c.getColumnIndexOrThrow("status"))),
            stdoutFile = c.getString(c.getColumnIndexOrThrow("stdout_file")),
            stderrFile = c.getString(c.getColumnIndexOrThrow("stderr_file"))
        )
    }
}
