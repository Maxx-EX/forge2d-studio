package com.forge2d.studio.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ProjectMeta(
    val id: String,
    val name: String,
    val template: String,
    val updatedAt: Long,
    val nodeCount: Int
)

/**
 * Projects live in app-private storage as plain files:
 *   projects/<id>/project.json
 *   projects/<id>/scene.json
 *   projects/<id>/scripts/<name>.fgs
 * Everything is human-readable JSON on purpose — you can pull it off the
 * device with adb and diff it.
 */
object ProjectStore {

    fun root(ctx: Context): File {
        val dir = File(ctx.filesDir, "projects")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun dir(ctx: Context, id: String): File {
        val d = File(root(ctx), id)
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun list(ctx: Context): List<ProjectMeta> {
        val out = ArrayList<ProjectMeta>()
        val files = root(ctx).listFiles() ?: return out
        for (f in files) {
            if (!f.isDirectory) continue
            val meta = File(f, "project.json")
            if (!meta.exists()) continue
            try {
                val o = JSONObject(meta.readText())
                out.add(
                    ProjectMeta(
                        id = o.optString("id", f.name),
                        name = o.optString("name", "Untitled"),
                        template = o.optString("template", "empty"),
                        updatedAt = o.optLong("updatedAt", meta.lastModified()),
                        nodeCount = o.optInt("nodeCount", 0)
                    )
                )
            } catch (_: Throwable) {
            }
        }
        out.sortByDescending { it.updatedAt }
        return out
    }

    fun create(
        ctx: Context,
        name: String,
        template: String,
        scene: String,
        scripts: Map<String, String>,
        extraScenes: Map<String, String> = emptyMap()
    ): ProjectMeta {
        val id = "p" + System.currentTimeMillis().toString(36)
        val d = dir(ctx, id)
        File(d, "scripts").mkdirs()
        File(d, "scenes").mkdirs()
        File(d, "scene.json").writeText(scene)
        for ((n, js) in extraScenes) File(File(d, "scenes"), "$n.json").writeText(js)
        for ((n, src) in scripts) File(File(d, "scripts"), n).writeText(src)
        val meta = ProjectMeta(id, name, template, System.currentTimeMillis(), 0)
        writeMeta(ctx, id, meta)
        return meta
    }

    fun writeMeta(ctx: Context, id: String, meta: ProjectMeta) {
        val o = JSONObject()
        o.put("id", meta.id)
        o.put("name", meta.name)
        o.put("template", meta.template)
        o.put("updatedAt", meta.updatedAt)
        o.put("nodeCount", meta.nodeCount)
        o.put("engine", "3.4.0")
        File(dir(ctx, id), "project.json").writeText(o.toString(2))
    }

    fun touch(ctx: Context, id: String, nodeCount: Int) {
        val metaFile = File(dir(ctx, id), "project.json")
        if (!metaFile.exists()) return
        try {
            val o = JSONObject(metaFile.readText())
            o.put("updatedAt", System.currentTimeMillis())
            o.put("nodeCount", nodeCount)
            metaFile.writeText(o.toString(2))
        } catch (_: Throwable) {
        }
    }

    fun readScene(ctx: Context, id: String): String? {
        val f = File(dir(ctx, id), "scene.json")
        return if (f.exists()) f.readText() else null
    }

    fun writeScene(ctx: Context, id: String, json: String) {
        File(dir(ctx, id), "scene.json").writeText(json)
    }

    fun writeExtraScene(ctx: Context, id: String, name: String, json: String) {
        val d = File(dir(ctx, id), "scenes")
        if (!d.exists()) d.mkdirs()
        File(d, "$name.json").writeText(json)
    }

    /** extra (non-main) scenes, keyed by scene name */
    fun readExtraScenes(ctx: Context, id: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val d = File(dir(ctx, id), "scenes")
        if (!d.exists()) d.mkdirs()
        d.listFiles()?.sortedBy { it.name }?.forEach { f ->
            if (f.isFile && f.name.endsWith(".json")) {
                out[f.name.removeSuffix(".json")] = f.readText()
            }
        }
        return out
    }

    fun readScripts(ctx: Context, id: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val d = File(dir(ctx, id), "scripts")
        if (!d.exists()) d.mkdirs()
        d.listFiles()?.sortedBy { it.name }?.forEach { f ->
            if (f.isFile && f.name.endsWith(".fgs")) out[f.name] = f.readText()
        }
        return out
    }

    fun writeScript(ctx: Context, id: String, name: String, src: String) {
        val d = File(dir(ctx, id), "scripts")
        if (!d.exists()) d.mkdirs()
        File(d, name).writeText(src)
    }

    fun deleteScript(ctx: Context, id: String, name: String) {
        File(File(dir(ctx, id), "scripts"), name).delete()
    }

    /* ------------------------------------------------------------------ */
    /* generic file tree (any extension, any depth)                        */
    /* ------------------------------------------------------------------ */
    data class ProjFile(val path: String, val size: Long, val modified: Long)

    fun listFiles(ctx: Context, id: String): List<ProjFile> {
        val root = dir(ctx, id)
        val out = ArrayList<ProjFile>()
        fun walk(d: File, prefix: String) {
            val kids = d.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })) ?: return
            for (f in kids) {
                if (f.name == "project.json") continue
                val rel = if (prefix.isEmpty()) f.name else "$prefix/${f.name}"
                if (f.isDirectory) walk(f, rel) else out.add(ProjFile(rel, f.length(), f.lastModified()))
            }
        }
        walk(root, "")
        return out
    }

    private fun safeFile(ctx: Context, id: String, path: String): File? {
        val root = dir(ctx, id).canonicalFile
        val f = File(root, path).canonicalFile
        return if (f.path.startsWith(root.path)) f else null
    }

    fun readFile(ctx: Context, id: String, path: String): String? {
        val f = safeFile(ctx, id, path) ?: return null
        return if (f.exists() && f.isFile) f.readText() else null
    }

    fun writeFile(ctx: Context, id: String, path: String, text: String): Boolean {
        val f = safeFile(ctx, id, path) ?: return false
        f.parentFile?.mkdirs()
        return try {
            f.writeText(text); true
        } catch (t: Throwable) {
            false
        }
    }

    /** default body for a freshly created file, by extension */
    fun starterFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "fgs" -> "# $name\n\non start {\n  log(\"hello from $name\")\n}\n"
        "json" -> "{\n  \"name\": \"$name\"\n}\n"
        "txt", "md" -> "# $name\n"
        "csv" -> "id,name,value\n1,example,0\n"
        else -> ""
    }

    fun createFile(ctx: Context, id: String, path: String): Boolean {
        val f = safeFile(ctx, id, path) ?: return false
        if (f.exists()) return false
        f.parentFile?.mkdirs()
        return try {
            f.writeText(starterFor(path)); true
        } catch (t: Throwable) {
            false
        }
    }

    fun deleteFile(ctx: Context, id: String, path: String): Boolean {
        val f = safeFile(ctx, id, path) ?: return false
        return f.deleteRecursively()
    }

    fun renameFile(ctx: Context, id: String, from: String, to: String): Boolean {
        val a = safeFile(ctx, id, from) ?: return false
        val b = safeFile(ctx, id, to) ?: return false
        if (!a.exists() || b.exists()) return false
        b.parentFile?.mkdirs()
        return a.renameTo(b)
    }

    fun projectSize(ctx: Context, id: String): Long =
        listFiles(ctx, id).sumOf { it.size }

    fun exportZip(ctx: Context, id: String, out: java.io.OutputStream): Int {
        var count = 0
        java.util.zip.ZipOutputStream(out).use { zip ->
            val root = dir(ctx, id)
            listFiles(ctx, id).forEach { pf ->
                val f = File(root, pf.path)
                if (!f.exists()) return@forEach
                zip.putNextEntry(java.util.zip.ZipEntry(pf.path))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                count++
            }
            zip.putNextEntry(java.util.zip.ZipEntry("README.txt"))
            zip.write(
                ("Forge2D Studio project export\nproject: $id\nfiles: $count\n" +
                    "open with Forge2D Studio 3.4+\n").toByteArray()
            )
            zip.closeEntry()
        }
        return count
    }

    fun delete(ctx: Context, id: String) {
        dir(ctx, id).deleteRecursively()
    }

    fun stamp(millis: Long): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date(millis))
    }
}