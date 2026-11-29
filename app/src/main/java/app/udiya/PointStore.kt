package app.udiya

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.udiya.core.Fix
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 폰에 저장하는 위치 기록. 시트에 아직 못 올린 점은 uploaded=0으로 남아 나중에 올라간다 */
class PointStore private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "points.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE points(ts INTEGER PRIMARY KEY, lat REAL NOT NULL, lon REAL NOT NULL, acc REAL NOT NULL, uploaded INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX idx_uploaded ON points(uploaded)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun insert(f: Fix, uploaded: Boolean): Boolean =
        writableDatabase.insertWithOnConflict("points", null, values(f, uploaded), SQLiteDatabase.CONFLICT_IGNORE) != -1L

    fun insertAll(list: List<Fix>, uploaded: Boolean): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            list.forEach { if (db.insertWithOnConflict("points", null, values(it, uploaded), SQLiteDatabase.CONFLICT_IGNORE) != -1L) n++ }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }

    fun pending(limit: Int = 500): List<Fix> = query("uploaded=0", emptyArray(), limit)

    fun pendingCount(): Long = DatabaseUtils.queryNumEntries(readableDatabase, "points", "uploaded=0")

    fun markUploaded(ts: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("uploaded", 1) }
            ts.forEach { db.update("points", cv, "ts=?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun last(): Fix? = readableDatabase.rawQuery("SELECT ts,lat,lon,acc FROM points ORDER BY ts DESC LIMIT 1", null).use { c ->
        if (c.moveToFirst()) Fix(c.getLong(0), c.getDouble(1), c.getDouble(2), c.getFloat(3)) else null
    }

    fun day(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Fix> {
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return query("ts>=? AND ts<?", arrayOf(from.toString(), to.toString()), null)
    }

    /** 그 달에 기록이 있는 날짜들(캘린더 점 표시용) */
    fun daysIn(month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Set<LocalDate> {
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = HashSet<LocalDate>()
        readableDatabase.rawQuery("SELECT ts FROM points WHERE ts>=? AND ts<?", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out += Instant.ofEpochMilli(c.getLong(0)).atZone(zone).toLocalDate()
        }
        return out
    }

    /** 부모 폰에서 시트를 바꾸면 이전 시트 데이터는 지운다 */
    fun clear() { writableDatabase.delete("points", null, null) }

    private fun query(where: String, args: Array<String>, limit: Int?): List<Fix> =
        readableDatabase.query("points", arrayOf("ts", "lat", "lon", "acc"), where, args, null, null, "ts ASC", limit?.toString()).use { c ->
            buildList { while (c.moveToNext()) add(Fix(c.getLong(0), c.getDouble(1), c.getDouble(2), c.getFloat(3))) }
        }

    private fun values(f: Fix, uploaded: Boolean) = ContentValues().apply {
        put("ts", f.ts); put("lat", f.lat); put("lon", f.lon); put("acc", f.acc.toDouble()); put("uploaded", if (uploaded) 1 else 0)
    }

    companion object {
        @Volatile private var inst: PointStore? = null
        fun get(ctx: Context): PointStore = inst ?: synchronized(this) {
            inst ?: PointStore(ctx.applicationContext).also { inst = it }
        }
    }
}
