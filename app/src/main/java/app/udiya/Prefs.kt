package app.udiya

import android.content.Context
import app.udiya.core.TimeWindow

/** 이 폰의 역할: 아이 폰은 기록, 부모 폰은 보기만 */
enum class Role { NONE, KID, PARENT }

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("udiya", Context.MODE_PRIVATE)

    var role: Role
        get() = runCatching { Role.valueOf(sp.getString("role", "NONE")!!) }.getOrDefault(Role.NONE)
        set(v) = sp.edit().putString("role", v.name).apply()
    /** 분 단위, 설정 안 했으면 -1 */
    var startMin: Int
        get() = sp.getInt("start", -1)
        set(v) = sp.edit().putInt("start", v).apply()
    var endMin: Int
        get() = sp.getInt("end", -1)
        set(v) = sp.edit().putInt("end", v).apply()
    var connected: Boolean
        get() = sp.getBoolean("connected", false)
        set(v) = sp.edit().putBoolean("connected", v).apply()
    var email: String
        get() = sp.getString("email", "")!!
        set(v) = sp.edit().putString("email", v).apply()
    /** 아이 폰: 앱이 만든 시트 / 부모 폰: 공유받아 붙여 넣은 시트 */
    var sheetId: String
        get() = sp.getString("sheet", "")!!
        set(v) = sp.edit().putString("sheet", v).apply()
    var sheetTitle: String
        get() = sp.getString("sheetTitle", "")!!
        set(v) = sp.edit().putString("sheetTitle", v).apply()
    var parentEmail: String
        get() = sp.getString("parentEmail", "")!!
        set(v) = sp.edit().putString("parentEmail", v).apply()
    var sharedWith: String
        get() = sp.getString("sharedWith", "")!!
        set(v) = sp.edit().putString("sharedWith", v).apply()
    /** 백그라운드 업로드 중 다시 로그인(동의)이 필요해졌는지 */
    var needsReconnect: Boolean
        get() = sp.getBoolean("needsReconnect", false)
        set(v) = sp.edit().putBoolean("needsReconnect", v).apply()
    var lastUploadMs: Long
        get() = sp.getLong("lastUpload", 0)
        set(v) = sp.edit().putLong("lastUpload", v).apply()

    val window: TimeWindow?
        get() = if (startMin >= 0 && endMin >= 0) TimeWindow(startMin, endMin).takeIf { it.valid } else null

    val records: Boolean get() = role == Role.KID

    fun disconnect() {
        sp.edit().remove("connected").remove("email").remove("sheet").remove("sheetTitle").remove("sharedWith")
            .remove("needsReconnect").apply()
    }
}
