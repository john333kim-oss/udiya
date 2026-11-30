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

/**
 * 폰에 저장하는 위치 기록. kid = 아이 번호(아이 폰은 항상 0, 부모 폰은 0·1).
 * 시트에 아직 못 올린 점(아이 폰)은 uploaded=0으로 남아 나중에 올라간다.
 */
class PointStore private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "points.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) = create(db)

    private fun create(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE points(kid INTEGER NOT NULL DEFAULT 0, ts INTEGER NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, " +
            "acc REAL NOT NULL, uploaded INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(kid, ts))")
        db.execSQL("CREATE INDEX idx_uploaded ON points(uploaded)")
    }

    /** v1(아이 1명) → v2(아이 번호 추가): 기존 기록은 0번 아이로 옮긴다 */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE points RENAME TO points_v1")
            db.execSQL("DROP INDEX IF EXISTS idx_uploaded")
            create(db)
            db.execSQL("INSERT INTO points(kid,ts,lat,lon,acc,uploaded) SELECT 0,ts,lat,lon,acc,uploaded FROM points_v1")
            db.execSQL("DROP TABLE points_v1")
        }
    }

    fun insert(f: Fix, uploaded: Boolean, kid: Int = 0): Boolean =
        writableDatabase.insertWithOnConflict("points", null, values(f, uploaded, kid), SQLiteDatabase.CONFLICT_IGNORE) != -1L

    fun insertAll(list: List<Fix>, uploaded: Boolean, kid: Int = 0): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            list.forEach { if (db.insertWithOnConflict("points", null, values(it, uploaded, kid), SQLiteDatabase.CONFLICT_IGNORE) != -1L) n++ }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }

    /** 아이 폰: 아직 시트에 못 올린 점 */
    fun pending(limit: Int = 500): List<Fix> = query("kid=0 AND uploaded=0", emptyArray(), limit)

    fun pendingCount(): Long = DatabaseUtils.queryNumEntries(readableDatabase, "points", "kid=0 AND uploaded=0")

    fun markUploaded(ts: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("uploaded", 1) }
            ts.forEach { db.update("points", cv, "kid=0 AND ts=?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun last(kid: Int = 0): Fix? =
        readableDatabase.rawQuery("SELECT ts,lat,lon,acc FROM points WHERE kid=? ORDER BY ts DESC LIMIT 1", arrayOf(kid.toString())).use { c ->
            if (c.moveToFirst()) Fix(c.getLong(0), c.getDouble(1), c.getDouble(2), c.getFloat(3)) else null
        }

    fun day(date: LocalDate, kid: Int = 0, zone: ZoneId = ZoneId.systemDefault()): List<Fix> {
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return query("kid=? AND ts>=? AND ts<?", arrayOf(kid.toString(), from.toString(), to.toString()), null)
    }

    /** 그 달에 기록이 있는 날짜들(캘린더 점 표시용) */
    fun daysIn(month: YearMonth, kid: Int = 0, zone: ZoneId = ZoneId.systemDefault()): Set<LocalDate> {
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = HashSet<LocalDate>()
        readableDatabase.rawQuery("SELECT ts FROM points WHERE kid=? AND ts>=? AND ts<?",
            arrayOf(kid.toString(), from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out += Instant.ofEpochMilli(c.getLong(0)).atZone(zone).toLocalDate()
        }
        return out
    }

    fun clear() { writableDatabase.delete("points", null, null) }

    /** 부모 폰에서 아이 칸의 시트를 바꾸거나 지우면 그 아이의 이전 기록을 지운다 */
    fun clearKid(kid: Int) { writableDatabase.delete("points", "kid=?", arrayOf(kid.toString())) }

    private fun query(where: String, args: Array<String>, limit: Int?): List<Fix> =
        readableDatabase.query("points", arrayOf("ts", "lat", "lon", "acc"), where, args, null, null, "ts ASC", limit?.toString()).use { c ->
            buildList { while (c.moveToNext()) add(Fix(c.getLong(0), c.getDouble(1), c.getDouble(2), c.getFloat(3))) }
        }

    private fun values(f: Fix, uploaded: Boolean, kid: Int) = ContentValues().apply {
        put("kid", kid); put("ts", f.ts); put("lat", f.lat); put("lon", f.lon); put("acc", f.acc.toDouble())
        put("uploaded", if (uploaded) 1 else 0)
    }

    companion object {
        @Volatile private var inst: PointStore? = null
        fun get(ctx: Context): PointStore = inst ?: synchronized(this) {
            inst ?: PointStore(ctx.applicationContext).also { inst = it }
        }
    }
}
