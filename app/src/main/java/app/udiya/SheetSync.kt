package app.udiya

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.udiya.core.Fix
import app.udiya.core.SheetRows
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.ZoneId

/**
 * Google 시트 연동.
 * - 아이 폰: drive.file(이 앱이 만든 파일만) 권한으로 아이 드라이브에 시트를 만들고 5분마다 행을 추가, 부모 이메일에 읽기 공유.
 * - 부모 폰: spreadsheets.readonly 권한으로 공유받은 시트를 읽기만 한다.
 * 키·비밀값은 코드에 없다. Google Cloud의 Android OAuth 클라이언트(패키지 + 서명 SHA-1)로 앱이 식별된다.
 */
object SheetSync {
    private const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    private const val SHEETS_READ = "https://www.googleapis.com/auth/spreadsheets.readonly"
    const val TITLE = "어디야 위치기록"
    private const val TAB = "기록"
    private const val JSON = "application/json; charset=UTF-8"
    private val lock = Mutex()

    class HttpError(val code: Int, msg: String) : IOException(msg)

    sealed interface Auth {
        data class Token(val value: String) : Auth
        data class NeedsConsent(val intent: PendingIntent) : Auth
        data class Failed(val message: String) : Auth
    }

    private fun scopeFor(role: Role) = if (role == Role.PARENT) SHEETS_READ else DRIVE_FILE

    suspend fun authorize(ctx: Context, role: Role = Prefs(ctx).role): Auth = runCatching {
        val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(scopeFor(role)))).build()
        val r = Identity.getAuthorizationClient(ctx).authorize(req).await()
        val pi = r.pendingIntent
        when {
            r.hasResolution() && pi != null -> Auth.NeedsConsent(pi)
            r.accessToken != null -> Auth.Token(r.accessToken!!)
            else -> Auth.Failed("no token")
        }
    }.getOrElse { Auth.Failed(it.message ?: it.javaClass.simpleName) }

    fun tokenFrom(ctx: Context, data: Intent?): Result<String> = runCatching {
        Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(data).accessToken ?: error("no token")
    }

    /** 화면 없이 토큰(이미 동의한 경우만). 동의가 다시 필요하면 표시해 두고 null */
    private suspend fun silentToken(ctx: Context): String? = when (val a = authorize(ctx)) {
        is Auth.Token -> { Prefs(ctx).needsReconnect = false; a.value }
        is Auth.NeedsConsent -> { Prefs(ctx).needsReconnect = true; null }
        is Auth.Failed -> null
    }

    // ---------- 아이 폰 ----------

    /** 연동 직후(아이 폰): 이메일 확인, 시트 찾기/만들기, 부모 공유 */
    suspend fun connectKid(ctx: Context, token: String): Result<String> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                p.connected = true
                p.needsReconnect = false
                runCatching {
                    JSONObject(http(token, "GET", "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)"))
                        .getJSONObject("user").optString("emailAddress")
                }.getOrNull()?.takeIf { it.isNotBlank() }?.let { p.email = it }
                val id = ensureSheet(ctx, token)
                if (p.parentEmail.isNotBlank() && p.sharedWith != p.parentEmail) share(token, id, p.parentEmail, p)
                id
            }
        }
    }

    /** 부모 이메일에 시트 읽기 권한을 준다(구글이 부모에게 공유 메일을 보낸다) */
    suspend fun shareWithParent(ctx: Context, email: String): Result<Unit> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                p.parentEmail = email.trim()
                val token = silentToken(ctx) ?: error("Google 연동을 다시 해 주세요")
                share(token, ensureSheet(ctx, token), p.parentEmail, p)
            }
        }
    }

    /** 아이 폰: 아이 이름을 바꾸면 시트 제목도 "어디야 위치기록 (이름)"으로 바꾼다(부모 폰이 이름을 알 수 있게) */
    suspend fun renameKid(ctx: Context, name: String): Result<Unit> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                p.kidName = name
                if (!p.connected || p.sheetId.isEmpty()) return@runCatching
                val token = silentToken(ctx) ?: error("Google 연동을 다시 해 주세요")
                val title = SheetRows.titleFor(TITLE, name)
                http(token, "PATCH", "https://www.googleapis.com/drive/v3/files/${p.sheetId}?fields=id",
                    JSONObject().put("name", title).toString().toByteArray(), JSON)
                p.sheetTitle = title
            }
        }
    }

    private fun share(token: String, id: String, email: String, p: Prefs) {
        val body = JSONObject().put("type", "user").put("role", "reader").put("emailAddress", email).toString()
        http(token, "POST", "https://www.googleapis.com/drive/v3/files/$id/permissions?sendNotificationEmail=true&fields=id",
            body.toByteArray(), JSON)
        p.sharedWith = email
    }

    private fun ensureSheet(ctx: Context, token: String): String {
        val p = Prefs(ctx)
        if (p.sheetId.isNotEmpty()) return p.sheetId
        val q = enc("name contains '$TITLE' and mimeType='application/vnd.google-apps.spreadsheet' and trashed=false")
        val found = JSONObject(http(token, "GET", "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)&orderBy=createdTime&spaces=drive"))
            .getJSONArray("files")
        val title = SheetRows.titleFor(TITLE, p.kidName)
        val id = if (found.length() > 0) found.getJSONObject(0).getString("id") else createSheet(token, title)
        p.sheetId = id
        p.sheetTitle = title
        return id
    }

    private fun createSheet(token: String, title: String): String {
        val tab = JSONObject().put("properties", JSONObject().put("title", TAB)
            .put("gridProperties", JSONObject().put("frozenRowCount", 1)))
        val body = JSONObject()
            .put("properties", JSONObject().put("title", title).put("timeZone", ZoneId.systemDefault().id))
            .put("sheets", JSONArray().put(tab))
        val id = JSONObject(http(token, "POST", "https://sheets.googleapis.com/v4/spreadsheets?fields=spreadsheetId",
            body.toString().toByteArray(), JSON)).getString("spreadsheetId")
        append(token, id, listOf(SheetRows.HEADER))
        return id
    }

    private fun append(token: String, id: String, rows: List<List<Any>>) {
        val values = JSONArray()
        rows.forEach { values.put(JSONArray(it)) }
        val body = JSONObject().put("values", values).toString()
        http(token, "POST", "https://sheets.googleapis.com/v4/spreadsheets/$id/values/${enc("$TAB!A:E")}:append" +
            "?valueInputOption=RAW&insertDataOption=INSERT_ROWS", body.toByteArray(), JSON)
    }

    /** 폰에 쌓인 미업로드 위치를 시트에 올린다. 연동 안 했으면 0(폰에 계속 보관) */
    suspend fun uploadPending(ctx: Context): Result<Int> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                if (!p.connected || p.role != Role.KID) return@runCatching 0
                val store = PointStore.get(ctx)
                if (store.pendingCount() == 0L) return@runCatching 0
                val token = silentToken(ctx) ?: error("no token")
                val id = ensureSheet(ctx, token)
                val zone = ZoneId.systemDefault()
                var total = 0
                while (true) {
                    val batch = store.pending(500)
                    if (batch.isEmpty()) break
                    try {
                        append(token, id, batch.map { SheetRows.toRow(it, zone) })
                    } catch (e: HttpError) {
                        if (e.code == 404) p.sheetId = ""   // 시트를 지웠으면 다음에 새로 만든다
                        throw e
                    }
                    store.markUploaded(batch.map { it.ts })
                    total += batch.size
                }
                p.lastUploadMs = System.currentTimeMillis()
                total
            }
        }
    }

    // ---------- 부모 폰 ----------

    /** 부모 폰: slot(0·1)번 아이 칸에 붙여 넣은 시트를 확인하고 제목을 읽는다. 이름이 비어 있으면 제목에서 가져온다 */
    suspend fun linkSheet(ctx: Context, token: String?, slot: Int, sheetId: String): Result<String> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val t = token ?: silentToken(ctx) ?: error("Google 연동을 다시 해 주세요")
                val title = JSONObject(http(t, "GET", "https://sheets.googleapis.com/v4/spreadsheets/$sheetId?fields=properties.title"))
                    .getJSONObject("properties").optString("title")
                val p = Prefs(ctx)
                if (p.sheetIdOf(slot) != sheetId) PointStore.get(ctx).clearKid(slot)
                p.setSheetIdOf(slot, sheetId)
                p.setSheetTitleOf(slot, title)
                if (p.kidNameOf(slot).isBlank()) SheetRows.kidNameFromTitle(title)?.let { p.setKidNameOf(slot, it) }
                title
            }
        }
    }

    /** 부모 폰: 아이 칸 비우기 */
    fun unlinkSheet(ctx: Context, slot: Int) {
        val p = Prefs(ctx)
        p.setSheetIdOf(slot, "")
        p.setSheetTitleOf(slot, "")
        PointStore.get(ctx).clearKid(slot)
    }

    /** 부모 폰: 등록한 아이들의 시트를 모두 읽어 폰에 저장(이미 있는 점은 건너뜀). 새로 들어온 개수 */
    suspend fun pull(ctx: Context): Result<Int> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val p = Prefs(ctx)
                val slots = (0 until MAX_KIDS).filter { p.sheetIdOf(it).isNotEmpty() }
                if (!p.connected || p.role != Role.PARENT || slots.isEmpty()) return@runCatching 0
                val token = silentToken(ctx) ?: error(if (p.needsReconnect) "Google 연동을 다시 해 주세요" else "토큰 없음")
                val zone = ZoneId.systemDefault()
                var added = 0
                var firstError: Throwable? = null
                for (slot in slots) {
                    try {
                        val res = JSONObject(http(token, "GET", "https://sheets.googleapis.com/v4/spreadsheets/${p.sheetIdOf(slot)}/values/" +
                            "${enc("$TAB!A2:E")}?valueRenderOption=UNFORMATTED_VALUE"))
                        val arr = res.optJSONArray("values") ?: continue
                        val fixes = ArrayList<Fix>(arr.length())
                        for (i in 0 until arr.length()) {
                            val r = arr.optJSONArray(i) ?: continue
                            SheetRows.parse((0 until r.length()).map { r.opt(it) }, zone)?.let(fixes::add)
                        }
                        added += PointStore.get(ctx).insertAll(fixes, uploaded = true, kid = slot)
                    } catch (e: Exception) {
                        if (firstError == null) firstError = IOException("${p.kidLabel(slot)}: ${e.message}", e)
                    }
                }
                firstError?.let { throw it }
                added
            }
        }
    }

    fun sheetUrl(id: String) = "https://docs.google.com/spreadsheets/d/$id"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun http(token: String, method: String, url: String, body: ByteArray? = null, type: String? = null): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            // HttpURLConnection은 PATCH를 못 보내서 Google API의 메서드 덮어쓰기 헤더를 쓴다
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", type) }
        }
        try {
            body?.let { b -> c.outputStream.use { it.write(b) } }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw HttpError(code, "HTTP $code ${errorMessage(text)}")
            return text
        } finally { c.disconnect() }
    }

    private fun errorMessage(text: String): String =
        runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(160))
}
