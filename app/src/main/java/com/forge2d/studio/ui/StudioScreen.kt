package com.forge2d.studio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectStore
import kotlinx.coroutines.launch

/** 编辑器里的页面。引擎渲染视图常驻，切页面不重建 GL 上下文。 */
enum class StudioPage(val label: String, val glyph: String) {
    SCENE("场景", "▣"),
    CODE("代码", "⌘"),
    ANIM("动画", "◔"),
    TILES("瓦片地图", "▦"),
    FILES("文件", "▤"),
    PACKAGE("打包", "⬢"),
    CONSOLE("控制台", "›_")
}

@Composable
fun StudioScreen(state: EditorState, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var page by remember { mutableStateOf(StudioPage.SCENE) }
    var openPath by remember { mutableStateOf<String?>(null) }
    var fileRev by remember { mutableStateOf(0) }
    var newFile by remember { mutableStateOf(false) }
    var showDoc by remember { mutableStateOf(false) }

    val files = remember(fileRev, page, state.activeScene) {
        ProjectStore.listFiles(ctx, state.projectId)
    }

    fun open(file: String) {
        openPath = file
        page = StudioPage.CODE
        scope.launch { drawer.close() }
    }

    BackHandler(enabled = page != StudioPage.SCENE) {
        when (page) {
            StudioPage.TILES -> {
                state.tileMode = false
                page = StudioPage.SCENE
            }
            else -> page = StudioPage.SCENE
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        scrimColor = Color(0x33000000),
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(292.dp).fillMaxHeight(),
                drawerContainerColor = Forge.panel,
                drawerShape = RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
            ) {
                DrawerBody(
                    state = state,
                    files = files,
                    page = page,
                    openPath = openPath,
                    onPick = { page = it; scope.launch { drawer.close() } },
                    onFile = { open(it) },
                    onNewFile = { newFile = true; scope.launch { drawer.close() } },
                    onDoc = { showDoc = true }
                )
            }
        }
    ) {
        Column(Modifier.fillMaxSize().background(Forge.bg)) {
            StudioTopBar(
                state = state,
                page = page,
                onMenu = { scope.launch { if (drawer.isClosed) drawer.open() else drawer.close() } },
                onSave = { state.saveToDisk(); state.status = "SAVED" },
                onHome = onExit,
                onPage = { page = it }
            )
            Box(Modifier.weight(1f)) {
                SceneSurface(state, page)

                when (page) {
                    StudioPage.SCENE -> SceneOverlay(
                        state = state,
                        onTiles = {
                            state.enterTileMode()
                            page = StudioPage.TILES
                        },
                        onCode = {
                            openPath = "scripts/player.fgs"
                            page = StudioPage.CODE
                        },
                        onAnim = { page = StudioPage.ANIM }
                    )
                    StudioPage.TILES -> TilesPage(state) { page = StudioPage.SCENE }
                    StudioPage.CODE -> CodePage(
                        state = state,
                        path = openPath ?: "scripts/player.fgs",
                        files = files.map { it.path },
                        onPick = { openPath = it },
                        onBack = { page = StudioPage.SCENE },
                        onSaved = { fileRev++ }
                    )
                    StudioPage.ANIM -> AnimPage(state, onBack = { page = StudioPage.SCENE })
                    StudioPage.FILES -> FilesPage(
                        state = state,
                        files = files,
                        onOpen = { open(it) },
                        onChanged = { fileRev++ },
                        onBack = { page = StudioPage.SCENE }
                    )
                    StudioPage.PACKAGE -> PackagePage(state, onBack = { page = StudioPage.SCENE })
                    StudioPage.CONSOLE -> ConsolePage(state, onBack = { page = StudioPage.SCENE })
                }
            }
            StatusStrip(state, page)
        }
    }

    if (newFile) {
        NewFileDialog(
            onDismiss = { newFile = false },
            onCreate = { path ->
                ProjectStore.createFile(ctx, state.projectId, path)
                state.appendLog("[file] created $path")
                newFile = false
                fileRev++
                open(path)
            }
        )
    }
    if (showDoc) {
        DocSheet(onDismiss = { showDoc = false })
    }
}

/* ------------------------------------------------------------------ */
/* top bar                                                             */
/* ------------------------------------------------------------------ */
@Composable
private fun StudioTopBar(
    state: EditorState,
    page: StudioPage,
    onMenu: () -> Unit,
    onSave: () -> Unit,
    onHome: () -> Unit,
    onPage: (StudioPage) -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Forge.panel)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(Forge.r6).clickable { onMenu() },
                contentAlignment = Alignment.Center
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(width = 16.dp, height = 1.6.dp).background(Forge.text, Forge.r2))
                    Box(Modifier.size(width = 16.dp, height = 1.6.dp).background(Forge.text, Forge.r2))
                    Box(Modifier.size(width = 10.dp, height = 1.6.dp).background(Forge.accent, Forge.r2))
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        state.projectName, color = Forge.text, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    if (state.dirty) {
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(5.dp).clip(RoundedCornerShape(100)).background(Forge.amber))
                    }
                }
                Text(
                    page.label + " · " + state.activeScene,
                    color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BarChip(if (state.playing) "■ 停止" else "▶ 运行", if (state.playing) Forge.danger else Forge.accent) {
                    if (state.playing) state.stop() else state.play()
                }
                BarChip("保存", Forge.textDim) { onSave() }
                BarChip("工程", Forge.textDim) { onHome() }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudioPage.entries.forEach { p ->
                val on = p == page
                Box(
                    Modifier.clip(Forge.r4)
                        .background(if (on) Forge.accentSoft else Color.Transparent)
                        .border(1.dp, if (on) Forge.accent.copy(alpha = 0.4f) else Color.Transparent, Forge.r4)
                        .clickable { onPage(p) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        p.glyph + " " + p.label,
                        color = if (on) Forge.accentDim else Forge.textDim,
                        fontSize = 10.sp, fontFamily = Forge.mono,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Hairline()
    }
}

@Composable
fun BarChip(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(Forge.r4)
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.28f), Forge.r4)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Forge.mono)
    }
}

/* ------------------------------------------------------------------ */
/* status strip                                                        */
/* ------------------------------------------------------------------ */
@Composable
private fun StatusStrip(state: EditorState, page: StudioPage) {
    val s = state.stats
    Row(
        Modifier.fillMaxWidth().background(Forge.bgDeep).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${s[0].toInt()} FPS",
            color = if (s[0] > 50f) Forge.accent else Forge.warn,
            fontSize = 9.sp, fontFamily = Forge.mono
        )
        Text(" · ${s[1].toInt()} 节点 · ${s[2].toInt()} 绘制 · ${state.status}",
            color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
        Spacer(Modifier.weight(1f))
        Text(page.label, color = Forge.textFaint, fontSize = 9.sp, fontFamily = Forge.mono)
    }
}

/* ------------------------------------------------------------------ */
/* drawer                                                              */
/* ------------------------------------------------------------------ */
@Composable
private fun DrawerBody(
    state: EditorState,
    files: List<ProjectStore.ProjFile>,
    page: StudioPage,
    openPath: String?,
    onPick: (StudioPage) -> Unit,
    onFile: (String) -> Unit,
    onNewFile: () -> Unit,
    onDoc: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(Forge.r6)
                        .background(Brush.linearGradient(listOf(Forge.accent, Color(0xFF12A48D)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("F2", color = Forge.onAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(9.dp))
                Column {
                    Text(
                        state.projectName, color = Forge.text, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Text(
                        "FORGE2D ${state.projectId.take(8)}",
                        color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono
                    )
                }
            }
        }

        SectionLabel("页面")
        StudioPage.entries.forEach { p ->
            val on = p == page
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 1.dp)
                    .clip(Forge.r4)
                    .background(if (on) Forge.accentSoft else Color.Transparent)
                    .clickable { onPick(p) }
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    p.glyph, color = if (on) Forge.accent else Forge.textFaint,
                    fontSize = 11.sp, fontFamily = Forge.mono, modifier = Modifier.width(22.dp)
                )
                Text(
                    p.label, color = if (on) Forge.text else Forge.textDim,
                    fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        SectionLabel("工程文件", trailing = {
            Text(
                "+ 新建", color = Forge.accent, fontSize = 10.sp,
                modifier = Modifier.clickable { onNewFile() }.padding(4.dp)
            )
        })

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            var lastDir = ""
            files.forEach { f ->
                val dir = f.path.substringBeforeLast('/', "")
                if (dir != lastDir) {
                    lastDir = dir
                    Text(
                        "/" + dir,
                        color = Forge.textFaint, fontSize = 8.sp, fontFamily = Forge.mono,
                        modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 2.dp)
                    )
                }
                val on = f.path == openPath
                Row(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                        .clip(Forge.r4)
                        .background(if (on) Forge.panelHi else Color.Transparent)
                        .clickable { onFile(f.path) }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        extGlyph(f.path), color = extTint(f.path),
                        fontSize = 10.sp, fontFamily = Forge.mono, modifier = Modifier.width(20.dp)
                    )
                    Text(
                        f.path.substringAfterLast('/'), color = if (on) Forge.text else Forge.textDim,
                        fontSize = 11.sp, fontFamily = Forge.mono, maxLines = 1
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${f.size / 1024}K", color = Forge.textFaint,
                        fontSize = 8.sp, fontFamily = Forge.mono
                    )
                }
            }
            if (files.isEmpty()) {
                Text(
                    "工程里还没有文件", color = Forge.textFaint, fontSize = 10.sp,
                    modifier = Modifier.padding(start = 14.dp, top = 6.dp)
                )
            }
        }

        Hairline()
        Row(
            Modifier.fillMaxWidth().clickable { onDoc() }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("? ", color = Forge.accent, fontSize = 12.sp, fontFamily = Forge.mono)
            Text("入门 & 脚本语法", color = Forge.textDim, fontSize = 11.sp)
        }
    }
}

fun extGlyph(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "fgs" -> "ƒ"
    "json" -> "{}"
    "png", "jpg" -> "▩"
    "wav", "ogg" -> "♪"
    "md" -> "¶"
    "csv" -> "≡"
    else -> "·"
}

fun extTint(path: String): Color = when (path.substringAfterLast('.', "").lowercase()) {
    "fgs" -> Forge.accent
    "json" -> Forge.violet
    "png", "jpg" -> Forge.amber
    "wav", "ogg" -> Color(0xFF2F7BD8)
    else -> Forge.textFaint
}

/* ------------------------------------------------------------------ */
/* console                                                             */
/* ------------------------------------------------------------------ */
@Composable
private fun ConsolePage(state: EditorState, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Forge.bg)) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("控制台", color = Forge.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                BarChip("清空", Forge.textDim) { state.logs = "" }
                Spacer(Modifier.width(6.dp))
                BarChip("返回", Forge.textDim) { onBack() }
            }
            Spacer(Modifier.height(8.dp))
            PanelCard(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp)
                ) {
                    Text(
                        state.logs.ifEmpty { "— 暂无输出 —" },
                        color = Forge.textDim, fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace, lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* doc sheet                                                            */
/* ------------------------------------------------------------------ */
@Composable
private fun DocSheet(onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Forge.panel,
        title = { Text("Forge2D 速查", color = Forge.text, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DocLine("侧边栏", "所有页面和工程文件都在这里；点文件直接进代码页。")
                DocLine("文件", "可以是任意后缀（.fgs/.json/.txt/.csv…），也能自己输入路径建子目录。")
                DocLine("脚本", "on start { } / on update(dt) { } / on key(name) { }；变量 dt time ix iy x y vx vy grounded self。")
                DocLine("节点", "场景页右侧 +SPR/+LBL 加节点，点选后底部条改位置、删除。")
                DocLine("动画", "动画页选图集格子 → 设帧数/fps → 应用，节点立刻开始播。")
                DocLine("瓦片", "瓦片页里选区、笔刷、矩形、油漆桶、取色，笔触直接画在引擎视口上。")
                DocLine("打包", "一键导出工程 ZIP，看包名/版本/ABI/签名指纹。")
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("知道了", color = Forge.accent, fontSize = 13.sp)
            }
        }
    )
}

@Composable
private fun DocLine(k: String, v: String) {
    Column(Modifier.padding(bottom = 9.dp)) {
        Text(k, color = Forge.accent, fontSize = 11.sp, fontFamily = Forge.mono)
        Text(v, color = Forge.textDim, fontSize = 11.sp, lineHeight = 16.sp)
    }
}