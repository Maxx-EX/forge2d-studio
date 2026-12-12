package com.forge2d.studio.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.data.ProjectStore
import com.forge2d.studio.engine.EngineHost

/** 文件页：当前工程的完整文件树，任意后缀，可新建/改名/删除/整包导出。 */
@Composable
fun FilesPage(
    state: EditorState,
    files: List<ProjectStore.ProjFile>,
    onOpen: (String) -> Unit,
    onChanged: () -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectStore.ProjFile?>(null) }
    var deleting by remember { mutableStateOf<ProjectStore.ProjFile?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf("") }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val n = try {
            ctx.contentResolver.openOutputStream(uri)?.use {
                ProjectStore.exportZip(ctx, state.projectId, it)
            } ?: 0
        } catch (t: Throwable) {
            0
        }
        toast = if (n > 0) "已导出 $n 个文件" else "导出失败"
        state.appendLog("[zip] export $n file(s)")
    }

    Column(Modifier.fillMaxSize().background(Forge.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("文件", color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${files.size} 个文件 · ${files.sumOf { it.size } / 1024} KB · " +
                        ProjectStore.dir(ctx, state.projectId).name,
                    color = Forge.textFaint, fontSize = 9.sp
                )
            }
            BarChip("+ 新建", Forge.accent) { creating = true }
            Spacer(Modifier.width(5.dp))
            BarChip("导出 ZIP", Forge.violet) { export.launch("${state.projectName}.zip") }
            Spacer(Modifier.width(5.dp))
            BarChip("返回", Forge.textDim) { onBack() }
        }
        Hairline()

        LazyColumn(Modifier.weight(1f)) {
            items(files) { f ->
                Column {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .clip(Forge.r4)
                            .background(Forge.panel)
                            .border(1.dp, Forge.stroke, Forge.r4)
                            .clickable { onOpen(f.path) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            extGlyph(f.path), color = extTint(f.path),
                            fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(26.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                f.path.substringAfterLast('/'), color = Forge.text,
                                fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1
                            )
                            Text(
                                f.path.substringBeforeLast('/', "根目录") + " · ${f.size / 1024} KB",
                                color = Forge.textFaint, fontSize = 9.sp,
                                fontFamily = Forge.mono
                            )
                        }
                        Text(
                            "⋯", color = Forge.textDim, fontSize = 16.sp,
                            modifier = Modifier.clickable { menuFor = f.path }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (menuFor == f.path) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BarChip("打开", Forge.accent) { menuFor = null; onOpen(f.path) }
                            BarChip("改名", Forge.textDim) { menuFor = null; renaming = f }
                            BarChip("删除", Forge.danger) { menuFor = null; deleting = f }
                            Spacer(Modifier.weight(1f))
                            BarChip("收起", Forge.textFaint) { menuFor = null }
                        }
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    Text(
                        toast.ifEmpty { "点任意文件进代码页；⋯ 改名或删除" },
                        color = if (toast.isEmpty()) Forge.textFaint else Forge.accent,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }

    if (creating) {
        NewFileDialog(
            onDismiss = { creating = false },
            onCreate = { path ->
                val ok = ProjectStore.createFile(ctx, state.projectId, path)
                toast = if (ok) "已创建 $path" else "创建失败（同名或路径非法）"
                creating = false
                onChanged()
            }
        )
    }

    renaming?.let { f ->
        var name by remember(f.path) { mutableStateOf(f.path) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = Forge.panel,
            title = { Text("重命名", color = Forge.text, fontSize = 15.sp) },
            text = {
                Column {
                    Text("相对路径（可带目录）", color = Forge.textDim, fontSize = 10.sp)
                    Spacer(Modifier.height(6.dp))
                    PathField(name) { name = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = ProjectStore.renameFile(ctx, state.projectId, f.path, name.trim())
                    toast = if (ok) "已改名" else "改名失败"
                    renaming = null
                    onChanged()
                }) { Text("确定", color = Forge.accent, fontSize = 13.sp) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) {
                    Text("取消", color = Forge.textDim, fontSize = 13.sp)
                }
            }
        )
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Forge.panel,
            title = { Text("删除文件", color = Forge.text, fontSize = 15.sp) },
            text = {
                Text(
                    "删除 ${f.path}？这一步不能撤销。",
                    color = Forge.textDim, fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ProjectStore.deleteFile(ctx, state.projectId, f.path)
                    toast = "已删除 ${f.path}"
                    deleting = null
                    onChanged()
                }) { Text("删除", color = Forge.danger, fontSize = 13.sp) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("取消", color = Forge.textDim, fontSize = 13.sp)
                }
            }
        )
    }
}

@Composable
fun NewFileDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var path by remember { mutableStateOf("scripts/new_file.fgs") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Forge.panel,
        title = { Text("新建文件", color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("相对路径 · 后缀随意", color = Forge.textDim, fontSize = 10.sp)
                Spacer(Modifier.height(6.dp))
                PathField(path) { path = it }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(
                        "scripts/player.fgs",
                        "scripts/enemy.fgs",
                        "scenes/level2.json",
                        "data/notes.md"
                    ).forEach { preset ->
                        BarChip(preset.substringAfterLast('/'), Forge.textDim) { path = preset }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "· .fgs 是引擎脚本，保存即编译\n" +
                        "· .json 放进 scenes/ 就是一张额外场景\n" +
                        "· 其它后缀按纯文本存，随工程一起导出",
                    color = Forge.textFaint, fontSize = 9.sp, lineHeight = 14.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(path.trim()) }) {
                Text("创建", color = Forge.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = Forge.textDim, fontSize = 13.sp)
            }
        }
    )
}

@Composable
private fun PathField(value: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(Forge.r4)
            .background(Forge.bg)
            .border(1.dp, Forge.stroke, Forge.r4)
            .padding(10.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Forge.text, fontSize = 12.sp, fontFamily = Forge.mono),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Forge.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/* ------------------------------------------------------------------ */
/* 打包页                                                              */
/* ------------------------------------------------------------------ */
@Composable
fun PackagePage(state: EditorState, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var toast by remember { mutableStateOf("") }
    val files = remember { ProjectStore.listFiles(ctx, state.projectId) }
    val bytes = files.sumOf { it.size }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val n = try {
            ctx.contentResolver.openOutputStream(uri)?.use {
                ProjectStore.exportZip(ctx, state.projectId, it)
            } ?: 0
        } catch (t: Throwable) {
            0
        }
        toast = if (n > 0) "工程已导出（$n 个文件）" else "导出失败"
    }

    val info = remember {
        runCatching {
            val pi = ctx.packageManager.getPackageInfo(
                ctx.packageName,
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            )
            val sig = pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            val sha = if (sig != null) {
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(sig).joinToString("") { "%02x".format(it) }
            } else "n/a"
            Triple(pi.versionName ?: "?", pi.longVersionCode, sha)
        }.getOrDefault(Triple("?", 0L, "n/a"))
    }

    Column(Modifier.fillMaxSize().background(Forge.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("打包", color = Forge.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("工程导出 · 构建信息 · 签名指纹", color = Forge.textFaint, fontSize = 9.sp)
            }
            BarChip("返回", Forge.textDim) { onBack() }
        }
        Hairline()

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            SectionLabel("工程")
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    KV("项目", state.projectName)
                    KV("ID", state.projectId)
                    KV("场景", state.activeScene + if (state.extraScenes.isEmpty()) "" else " +${state.extraScenes.size}")
                    KV("节点", state.nodes.size.toString())
                    KV("文件", "${files.size} 个 · ${bytes / 1024} KB")
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionLabel("导出")
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "导出的是整个工程目录：场景 JSON、脚本、贴图引用和所有自定义文件，解压后可直接再导回编辑器。",
                        color = Forge.textDim, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentButton("导出工程 ZIP") {
                            export.launch("${state.projectName.replace(' ', '_')}.zip")
                        }
                        Box(
                            Modifier.clip(Forge.r6).background(Forge.panelHi)
                                .border(1.dp, Forge.stroke, Forge.r6)
                                .clickable {
                                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                                    val json = EngineHost.onGl {
                                        com.forge2d.studio.engine.NativeEngine.nativeSaveScene()
                                    } ?: state.sceneJson
                                    cm?.setPrimaryClip(
                                        android.content.ClipData.newPlainText("scene", json)
                                    )
                                    toast = "当前场景 JSON 已复制"
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Text("复制场景 JSON", color = Forge.textDim, fontSize = 12.sp)
                        }
                    }
                    if (toast.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(toast, color = Forge.accent, fontSize = 10.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionLabel("构建")
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    KV("包名", ctx.packageName)
                    KV("版本", "${info.first} (${info.second})")
                    KV("引擎", "FORGE2D " + com.forge2d.studio.engine.NativeEngine.nativeVersion())
                    KV("ABI", "arm64-v8a · armeabi-v7a · x86_64")
                    KV("工具链", "CMake 3.22 · NDK 27 · AGP 8.7 · Gradle 8.9")
                    KV("缩略", "R8 + resource shrink")
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionLabel("签名")
            PanelCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("APK 签名证书 SHA-256", color = Forge.textDim, fontSize = 10.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        info.third,
                        color = Forge.accent, fontSize = 9.sp,
                        fontFamily = Forge.mono, lineHeight = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "debug 与 release 共用同一签名，CI 出的包和本机出的包可以互相覆盖安装。",
                        color = Forge.textFaint, fontSize = 9.sp, lineHeight = 14.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun KV(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, color = Forge.textFaint, fontSize = 10.sp, modifier = Modifier.width(72.dp))
        Text(
            v, color = Forge.text, fontSize = 10.sp,
            fontFamily = Forge.mono, modifier = Modifier.weight(1f)
        )
    }
}