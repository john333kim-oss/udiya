package app.udiya

import android.content.Context
import app.udiya.core.TimeWindow

/** 이 폰의 역할: 아이 폰은 기록, 부모 폰은 보기만 */
enum class Role { NONE, KID, PARENT }

/** 부모 폰에서 관리하는 아이 수 */
const val MAX_KIDS = 2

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
    /**
     * 시트 칸. 아이 폰은 0번(자기 시트)만, 부모 폰은 0·1번(아이 최대 2명)을 쓴다.
     * 0번 키는 예전 버전("sheet", "sheetTitle")과 같아 업데이트해도 연결이 유지된다.
     */
    private fun k(base: String, i: Int) = if (i == 0) base else "$base$i"
    fun sheetIdOf(i: Int): String = sp.getString(k("sheet", i), "")!!
    fun setSheetIdOf(i: Int, v: String) = sp.edit().putString(k("sheet", i), v).apply()
    fun sheetTitleOf(i: Int): String = sp.getString(k("sheetTitle", i), "")!!
    fun setSheetTitleOf(i: Int, v: String) = sp.edit().putString(k("sheetTitle", i), v).apply()
    fun kidNameOf(i: Int): String = sp.getString(k("kidName", i), "")!!
    fun setKidNameOf(i: Int, v: String) = sp.edit().putString(k("kidName", i), v.trim()).apply()
    /** 버튼에 보일 아이 이름(정하지 않았으면 "아이 1", "아이 2") */
    fun kidLabel(i: Int): String = kidNameOf(i).ifBlank { "아이 ${i + 1}" }

    var sheetId: String
        get() = sheetIdOf(0)
        set(v) = setSheetIdOf(0, v)
    var sheetTitle: String
        get() = sheetTitleOf(0)
        set(v) = setSheetTitleOf(0, v)
    /** 아이 폰: 이 폰이 몇 번째 아이(0 또는 1)의 폰인지. 설정 화면의 위·아래 칸 구분용 */
    var kidSlot: Int
        get() = sp.getInt("kidSlot", 0).coerceIn(0, MAX_KIDS - 1)
        set(v) = sp.edit().putInt("kidSlot", v).apply()
    /** 아이 폰: 이 폰 아이의 이름(역할 버튼과 시트 제목에 표시) */
    var kidName: String
        get() = kidNameOf(kidSlot)
        set(v) = setKidNameOf(kidSlot, v)
    /** 부모 폰: 홈·기록에서 지금 보고 있는 아이(0 또는 1) */
    var selectedKid: Int
        get() = sp.getInt("selectedKid", 0).coerceIn(0, MAX_KIDS - 1)
        set(v) = sp.edit().putInt("selectedKid", v).apply()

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
        sp.edit().remove("connected").remove("email").remove("sheet").remove("sheetTitle").remove("sheet1")
            .remove("sheetTitle1").remove("sharedWith").remove("needsReconnect").apply()
    }
}
