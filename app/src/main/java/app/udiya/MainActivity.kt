package app.udiya

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.udiya.core.Fix
import app.udiya.core.SheetRows
import app.udiya.core.TimeWindow
import app.udiya.ui.PathMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val Accent = Color(0xFF14A38B)
private val KidPink = Color(0xFFE8508B)
private val ParentBlue = Color(0xFF2F6FED)

@Composable
private fun roleColors(c: Color) = FilterChipDefaults.filterChipColors(
    labelColor = c, selectedContainerColor = c, selectedLabelColor = Color.White,
    disabledLabelColor = c.copy(alpha = 0.35f), disabledSelectedContainerColor = c.copy(alpha = 0.35f))

@Composable
private fun roleBorder(c: Color, enabled: Boolean, selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = enabled, selected = selected, borderColor = c, disabledBorderColor = c.copy(alpha = 0.3f), borderWidth = 1.5.dp)
private val LightColors = lightColorScheme(primary = Accent, secondary = Color(0xFF2F6FED), background = Color(0xFFF4F6F8),
    surface = Color.White)
private val DarkColors = darkColorScheme(primary = Color(0xFF3CC7AE), secondary = Color(0xFF7AA7FF),
    background = Color(0xFF101214), surface = Color(0xFF1B1E22))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Scheduler.apply(this)
    }
}

/** 화면에 돌아올 때마다 1씩 오른다(권한·상태 다시 읽기용) */
@Composable
private fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(if (Prefs(ctx).role == Role.NONE) 2 else 0) }
    val tick = rememberResumeTick()
    var kid by rememberSaveable { mutableIntStateOf(Prefs(ctx).selectedKid) }
    val pickKid: (Int) -> Unit = { kid = it; Prefs(ctx).selectedKid = it }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                listOf(Triple("홈", Icons.Filled.Home, 0), Triple("기록", Icons.Filled.DateRange, 1),
                    Triple("설정", Icons.Filled.Settings, 2)).forEach { (label, icon, i) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label) }, label = { Text(label) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(tick, kid, pickKid)
                1 -> HistoryScreen(tick, kid, pickKid)
                else -> SettingsScreen(tick)
            }
        }
    }
}

// ---------------- 홈: 오늘 경로 ----------------

@Composable
private fun HomeScreen(tick: Int, kidSel: Int, onKid: (Int) -> Unit) {
    val ctx = LocalContext.current
    val parent = Prefs(ctx).role == Role.PARENT
    val kid = if (parent) kidSel else 0
    var points by remember { mutableStateOf<List<Fix>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick, reload, kid) {
        var n = 0
        while (true) {
            if (n % 5 == 0 && Prefs(ctx).role == Role.PARENT) {   // 부모 폰: 5분마다 시트에서 새 위치를 읽는다
                error = SheetSync.pull(ctx).exceptionOrNull()?.let { "시트 읽기 실패: ${it.message}" }
            }
            points = withContext(Dispatchers.IO) { PointStore.get(ctx).day(LocalDate.now(), kid) }
            n++
            delay(60_000)
        }
    }
    val today = LocalDate.now()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp   // 폴드 펼친 화면·가로 화면
        val info: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (parent) KidSelector(kid, tick, onKid)
                Text("오늘 경로", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(today.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREA)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                StatusLine(tick + points.size, kid)
                Text(summary(points, "오늘 기록이 아직 없습니다."), fontSize = 15.sp)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                TextButton(onClick = { reload++ }) { Text("새로고침") }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                info(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
                PathMap(points, MaterialTheme.colorScheme.secondary, Modifier.weight(1.6f).fillMaxHeight().padding(12.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                info(Modifier.fillMaxWidth())
                PathMap(points, MaterialTheme.colorScheme.secondary,
                    Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        }
    }
}

@Composable
private fun StatusLine(@Suppress("UNUSED_PARAMETER") key: Int, kid: Int) {
    val ctx = LocalContext.current
    val p = Prefs(ctx)
    val w = p.window
    val (text, color) = when {
        p.role == Role.NONE -> "설정 탭에서 이 폰의 역할을 정해 주세요" to MaterialTheme.colorScheme.error
        p.role == Role.PARENT -> (if (p.sheetIdOf(kid).isEmpty()) "보기 전용 · 설정에서 ${p.kidLabel(kid)}의 시트 링크를 넣어 주세요"
            else "보기 전용 · ${p.kidLabel(kid)}") to MaterialTheme.colorScheme.onSurfaceVariant
        w == null -> "기록 시간이 설정되지 않아 기록하지 않습니다" to MaterialTheme.colorScheme.error
        !Perms.location(ctx) -> "위치 권한이 없어 기록하지 못합니다" to MaterialTheme.colorScheme.error
        w.contains(LocalTime.now()) -> "● 기록 중 · ${TimeWindow.fmt(w.endMin)}까지" to Color(0xFF2EB872)
        else -> "대기 중 · ${w.nextStart(LocalDateTime.now())?.toLocalTime()?.let { TimeWindow.fmt(it.hour * 60 + it.minute) }}에 시작" to
            MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    if (p.role == Role.KID) {
        val pending = remember(key) { PointStore.get(ctx).pendingCount() }
        if (p.needsReconnect) Text("Google 연동이 풀렸습니다. 설정에서 다시 연동해 주세요", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        else if (!p.connected) Text("Google 미연동 · 폰에만 저장 중", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        else if (pending > 0) Text("시트에 올릴 위치 ${pending}개 대기 중", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}

private fun summary(points: List<Fix>, empty: String): String {
    if (points.isEmpty()) return empty
    val f = SimpleDateFormat("HH:mm", Locale.KOREA)
    return "위치 ${points.size}개 · ${f.format(Date(points.first().ts))} ~ ${f.format(Date(points.last().ts))}"
}

// ---------------- 기록: 캘린더 ----------------

@Composable
private fun HistoryScreen(tick: Int, kidSel: Int, onKid: (Int) -> Unit) {
    val ctx = LocalContext.current
    val parent = Prefs(ctx).role == Role.PARENT
    val kid = if (parent) kidSel else 0
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var days by remember { mutableStateOf<Set<LocalDate>>(emptySet()) }
    var points by remember { mutableStateOf<List<Fix>>(emptyList()) }
    var synced by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tick) {
        if (Prefs(ctx).role == Role.PARENT) {
            error = SheetSync.pull(ctx).exceptionOrNull()?.let { "시트 읽기 실패: ${it.message}" }
            synced++
        }
    }
    LaunchedEffect(month, synced, kid) { days = withContext(Dispatchers.IO) { PointStore.get(ctx).daysIn(month, kid) } }
    LaunchedEffect(selected, synced, kid) { points = withContext(Dispatchers.IO) { PointStore.get(ctx).day(selected, kid) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val side: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (parent) { KidSelector(kid, tick, onKid); Spacer(Modifier.height(8.dp)) }
                MonthCalendar(month, selected, days, onMonth = { month = it }, onPick = { selected = it })
                Spacer(Modifier.height(8.dp))
                Text(selected.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREA)), fontWeight = FontWeight.Bold)
                Text(summary(points, "이 날은 기록이 없습니다."), fontSize = 14.sp)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                side(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
                PathMap(points, MaterialTheme.colorScheme.secondary, Modifier.weight(1.3f).fillMaxHeight().padding(12.dp))
            }
        } else {
            // 좁은 화면: 캘린더 전체를 먼저 보이고, 지도 카드는 그 아래(스크롤)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                side(Modifier.fillMaxWidth())
                PathMap(points, MaterialTheme.colorScheme.secondary,
                    Modifier.fillMaxWidth().height(380.dp).padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        }
    }
}

/** 부모 폰: 아이 이름 버튼 2개(좌우). 누르면 그 아이의 경로를 보여 준다 */
@Composable
private fun KidSelector(kid: Int, tick: Int, onKid: (Int) -> Unit) {
    val ctx = LocalContext.current
    val p = remember { Prefs(ctx) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until MAX_KIDS) {
            val label = remember(tick) { p.kidLabel(i) }
            val linked = remember(tick) { p.sheetIdOf(i).isNotEmpty() }
            val sel = i == kid
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (sel) KidPink else MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, if (sel) KidPink else KidPink.copy(alpha = if (linked) 0.6f else 0.25f), RoundedCornerShape(12.dp))
                    .clickable { onKid(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (linked) label else "$label (미등록)", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    color = when { sel -> Color.White; linked -> KidPink; else -> KidPink.copy(alpha = 0.45f) })
            }
        }
    }
}

@Composable
private fun MonthCalendar(month: YearMonth, selected: LocalDate, marked: Set<LocalDate>,
                          onMonth: (YearMonth) -> Unit, onPick: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMonth(month.minusMonths(1)) }) { Text("‹", fontSize = 22.sp) }
            Text("${month.year}년 ${month.monthValue}월", Modifier.weight(1f), textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold, fontSize = 17.sp)
            TextButton(onClick = { onMonth(month.plusMonths(1)) }) { Text("›", fontSize = 22.sp) }
        }
        Row {
            listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp,
                    color = if (i == 0) Color(0xFFE5484D) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val offset = month.atDay(1).dayOfWeek.value % 7   // 일요일 = 0
        val len = month.lengthOfMonth()
        val rows = (offset + len + 6) / 7
        for (r in 0 until rows) {
            Row {
                for (c in 0 until 7) {
                    val day = r * 7 + c - offset + 1
                    Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..len) {
                            val d = month.atDay(day)
                            val isSel = d == selected
                            Column(
                                Modifier.size(38.dp).clip(CircleShape)
                                    .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { onPick(d) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("$day", fontSize = 14.sp,
                                    fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        isSel -> MaterialTheme.colorScheme.onPrimary
                                        d.isAfter(today) -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        else -> MaterialTheme.colorScheme.onSurface
                                    })
                                Box(Modifier.size(5.dp).clip(CircleShape).background(
                                    when {
                                        d !in marked -> Color.Transparent
                                        isSel -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.secondary
                                    }))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- 설정 ----------------

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        content()
    }
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SettingsScreen(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = remember { Prefs(ctx) }
    var refresh by remember { mutableIntStateOf(0) }
    val key = tick + refresh
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun changed() { Scheduler.apply(ctx); refresh++ }

    suspend fun afterToken(token: String) {
        if (p.role == Role.KID) {
            note = SheetSync.connectKid(ctx, token).fold(
                { "연동 완료. 아이 드라이브에 '${SheetSync.TITLE}' 시트를 준비했습니다." },
                { "시트 준비 실패: ${it.message}" })
            SheetSync.uploadPending(ctx)
        } else {
            p.connected = true
            p.needsReconnect = false
            note = "연동 완료. 아래에 공유받은 시트 링크를 붙여 넣어 주세요."
            for (i in 0 until MAX_KIDS) if (p.sheetIdOf(i).isNotEmpty()) SheetSync.linkSheet(ctx, token, i, p.sheetIdOf(i))
        }
        changed()
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        SheetSync.tokenFrom(ctx, res.data).fold(
            { t -> scope.launch { busy = true; afterToken(t); busy = false } },
            { note = "연동이 취소되었습니다" })
    }

    fun connect() = scope.launch {
        busy = true
        when (val a = SheetSync.authorize(ctx)) {
            is SheetSync.Auth.Token -> afterToken(a.value)
            is SheetSync.Auth.NeedsConsent -> consent.launch(IntentSenderRequest.Builder(a.intent.intentSender).build())
            is SheetSync.Auth.Failed -> note = "연동 실패: ${a.message}"
        }
        busy = false
    }

    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { changed() }
    val bgPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { changed() }
    val notiPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { changed() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("설정", fontSize = 24.sp, fontWeight = FontWeight.Bold)

        // 1) 맨 위: Google 연동
        Section("Google 연동") {
            val role = remember(key) { p.role }
            Hint("이 폰은 누구의 폰인가요?")
            // 한 폰은 한 역할만: 한쪽으로 Google 연동이 끝나면 다른 역할 버튼은 비활성화(연동 해제하면 다시 고를 수 있음)
            val locked = remember(key) { p.connected }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = role == Role.KID, enabled = !(locked && role != Role.KID), onClick = {
                    if (role != Role.KID) { p.disconnect(); p.role = Role.KID; changed() }
                }, label = { Text(remember(key) { p.kidName.takeIf { it.isNotBlank() }?.let { "$it 폰 (기록)" } ?: "아이 폰 (기록)" }, fontSize = 15.sp) }, modifier = Modifier.height(64.dp),
                    colors = roleColors(KidPink), border = roleBorder(KidPink, !(locked && role != Role.KID), role == Role.KID))
                FilterChip(selected = role == Role.PARENT, enabled = !(locked && role != Role.PARENT), onClick = {
                    if (role != Role.PARENT) { p.disconnect(); PointStore.get(ctx).clear(); p.role = Role.PARENT; changed() }
                }, label = { Text("부모 폰 (보기)", fontSize = 15.sp) }, modifier = Modifier.height(64.dp),
                    colors = roleColors(ParentBlue), border = roleBorder(ParentBlue, !(locked && role != Role.PARENT), role == Role.PARENT))
            }
            if (locked) Hint("다른 역할로 바꾸려면 아래 '연동 해제'를 먼저 누르세요.")
            if (role == Role.KID) KidName(p, key, busy) { name ->
                scope.launch {
                    busy = true
                    note = SheetSync.renameKid(ctx, name).fold({ "이름을 '${name.ifBlank { "아이" }}'(으)로 바꿨습니다" },
                        { "이름은 바꿨지만 시트 제목 변경 실패: ${it.message}" })
                    busy = false; refresh++
                }
            }
            if (role != Role.NONE) {
                val connected = remember(key) { p.connected && !p.needsReconnect }
                if (connected) {
                    Text("연동됨" + (p.email.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""), color = Color(0xFF2EB872))
                } else {
                    Button(onClick = { connect() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (p.needsReconnect) "Google 다시 연동" else "Google 연동")
                    }
                    Hint(if (role == Role.KID) "아이의 Google 계정을 고르세요. 앱이 아이 드라이브에 시트를 하나 만들고, 그 시트에만 접근합니다."
                        else "부모(John)의 Google 계정을 고르세요. 공유받은 시트를 읽기만 합니다.")
                }
                if (p.connected && role == Role.KID) KidShare(p, key, busy) { email ->
                    scope.launch {
                        busy = true
                        note = SheetSync.shareWithParent(ctx, email).fold({ "$email 에 공유했습니다. 부모 메일함의 공유 메일에서 시트 링크를 복사하세요." },
                            { "공유 실패: ${it.message} (시트 앱에서 직접 공유해도 됩니다)" })
                        busy = false; refresh++
                    }
                }
                if (p.connected && role == Role.PARENT) for (slot in 0 until MAX_KIDS) ParentLink(p, slot, key, busy,
                    onLink = { name, text ->
                        p.setKidNameOf(slot, name)
                        val id = SheetRows.sheetIdFrom(text)
                        if (text.isBlank()) { refresh++; note = "${p.kidLabel(slot)} 이름을 저장했습니다" }
                        else if (id == null) note = "시트 링크를 알아볼 수 없습니다"
                        else scope.launch {
                            busy = true
                            note = SheetSync.linkSheet(ctx, null, slot, id).fold({ t -> "${p.kidLabel(slot)}: '$t' 시트를 연결했습니다" },
                                { "시트를 열 수 없습니다: ${it.message}" })
                            SheetSync.pull(ctx)
                            busy = false; refresh++
                        }
                    },
                    onRemove = { SheetSync.unlinkSheet(ctx, slot); note = "${p.kidLabel(slot)} 시트 연결을 지웠습니다"; refresh++ })
                if (p.connected && role == Role.KID && p.sheetId.isNotEmpty()) {
                    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SheetSync.sheetUrl(p.sheetId)))) }) {
                        Text("시트 열기")
                    }
                }
                if (p.connected) TextButton(onClick = { p.disconnect(); changed() }) { Text("연동 해제") }
            }
            note?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
        }

        // 2) 기록 시간
        if (p.role != Role.PARENT) Section("기록 시간") {
            TimeRow("시작 시간", remember(key) { p.startMin }) { p.startMin = it; changed() }
            HorizontalDivider()
            TimeRow("종료 시간", remember(key) { p.endMin }) { p.endMin = it; changed() }
            val w = remember(key) { p.window }
            Hint(when {
                p.startMin < 0 || p.endMin < 0 -> "시작·종료 시간을 모두 정해야 기록을 시작합니다. 정하지 않으면 기록하지 않습니다."
                w == null -> "시작과 종료 시간이 같습니다. 다르게 정해 주세요."
                else -> "매일 ${TimeWindow.fmt(w.startMin)}~${TimeWindow.fmt(w.endMin)}에 5분마다 위치를 기록합니다."
            })
            if (p.startMin >= 0 || p.endMin >= 0) TextButton(onClick = { p.startMin = -1; p.endMin = -1; changed() }) {
                Text("시간 지우기 (기록 안 함)")
            }
        }

        // 3) 아이 폰 권한·배터리
        if (p.role == Role.KID) Section("아이 폰 준비") {
            val st = remember(key) {
                listOf(Perms.location(ctx), Perms.background(ctx), Perms.notifications(ctx), Perms.batteryExempt(ctx), Perms.exactAlarm(ctx))
            }
            PermRow("위치 권한 (정확한 위치)", st[0]) {
                locPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            PermRow("위치 '항상 허용'", st[1], enabled = st[0]) { bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
            if (Build.VERSION.SDK_INT >= 33) PermRow("알림 (기록 중 표시)", st[2]) { notiPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }
            PermRow("배터리 최적화 예외", st[3]) {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }
            }
            if (Build.VERSION.SDK_INT >= 31) PermRow("정확한 시작·종료 알람", st[4]) {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
            }
            HorizontalDivider()
            Text("삼성 폰 추가 설정", fontWeight = FontWeight.Medium)
            Hint("삼성 배터리 관리가 백그라운드 기록을 멈출 수 있습니다.\n" +
                "1. 설정 > 애플리케이션 > 어디야 > 배터리 > '제한 없음'\n" +
                "2. 설정 > 배터리 > 백그라운드 사용 한도 > '절전 예외 앱'에 어디야 추가\n" +
                "3. 같은 화면에서 '사용하지 않는 앱을 절전 상태로 전환' 끄기")
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            }) { Text("앱 정보 열기") }
            HorizontalDivider()
            Hint("기록 중에는 알림창에 '어디야: 위치 기록 중'이 항상 보입니다. 아이에게 기록한다는 것을 알려 주세요. " +
                "위치는 이 폰과 아이 계정의 시트, 공유한 부모 계정에서만 볼 수 있습니다.")
        }

        // 4) 맨 아래: 빌드 버전
        Spacer(Modifier.height(8.dp))
        Text("빌드 버전 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · build ${BuildConfig.BUILD_NO}",
            Modifier.fillMaxWidth(), textAlign = TextAlign.End, fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KidShare(p: Prefs, key: Int, busy: Boolean, onShare: (String) -> Unit) {
    var email by remember(key) { mutableStateOf(p.parentEmail) }
    val shared = remember(key) { p.sharedWith }
    HorizontalDivider()
    Text("부모에게 시트 공유", fontWeight = FontWeight.Medium)
    OutlinedTextField(value = email, onValueChange = { email = it }, singleLine = true, label = { Text("부모 Google 이메일") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
    Button(onClick = { onShare(email.trim()) }, enabled = !busy && email.contains("@")) {
        Text(if (shared.isNotEmpty() && shared == email.trim()) "다시 공유" else "공유")
    }
    if (shared.isNotEmpty()) Hint("공유됨: $shared (읽기 전용)")
}

/** 부모 폰: 아이 한 명 칸(이름 + 공유받은 시트 링크) */
@Composable
private fun ParentLink(p: Prefs, slot: Int, key: Int, busy: Boolean, onLink: (String, String) -> Unit, onRemove: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember(key) { mutableStateOf(p.kidNameOf(slot)) }
    val id = remember(key) { p.sheetIdOf(slot) }
    var text by remember(key) { mutableStateOf(id.takeIf { it.isNotEmpty() }?.let { SheetSync.sheetUrl(it) } ?: "") }
    HorizontalDivider()
    Text("아이 ${slot + 1}" + (p.kidNameOf(slot).takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
        fontWeight = FontWeight.Bold, color = KidPink)
    if (id.isNotEmpty()) Hint("연결됨: ${p.sheetTitleOf(slot)}")
    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("아이 이름 (홈 버튼에 표시)") },
        modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("공유받은 시트 링크") },
        modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { onLink(name, text) }, enabled = !busy) { Text("저장") }
        if (id.isNotEmpty()) {
            TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SheetSync.sheetUrl(id)))) }) { Text("시트 열기") }
            TextButton(onClick = onRemove) { Text("연결 지우기") }
        }
    }
    if (slot == 0) Hint("아이 폰에서 공유하면 Gmail로 '어디야 위치기록' 공유 메일이 옵니다. 메일의 시트를 열고 공유 > 링크 복사 후 여기에 붙여 넣으세요. 이름을 비워 두면 시트 제목의 이름을 씁니다.")
}

/** 아이 폰: 역할 버튼과 시트 제목에 쓸 아이 이름 */
@Composable
private fun KidName(p: Prefs, key: Int, busy: Boolean, onSave: (String) -> Unit) {
    var name by remember(key) { mutableStateOf(p.kidName) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("아이 이름 (버튼에 표시)") },
            modifier = Modifier.weight(1f))
        Button(onClick = { onSave(name.trim()) }, enabled = !busy && name.trim() != p.kidName) { Text("저장") }
    }
}

@Composable
private fun PermRow(label: String, ok: Boolean, enabled: Boolean = true, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        if (ok) Text("✓ 완료", color = Color(0xFF2EB872), fontSize = 14.sp)
        else OutlinedButton(onClick = onFix, enabled = enabled) { Text("허용") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, minutes: Int, onSet: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Text(if (minutes >= 0) TimeWindow.fmt(minutes) else "설정 안 함", fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = if (minutes >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        val init = if (minutes >= 0) minutes else if (label.startsWith("시작")) 7 * 60 else 22 * 60
        val state = rememberTimePickerState(initialHour = init / 60, initialMinute = init % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onSet(state.hour * 60 + state.minute); open = false }) { Text("확인") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("취소") } },
            title = { Text(label) },
            text = { TimePicker(state = state) },
        )
    }
}
