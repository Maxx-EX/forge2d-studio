package com.forge2d.studio.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.forge2d.studio.engine.NativeEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Every sprite in the boxed starter kit is generated procedurally at boot,
 * so the project has zero binary art dependency and still ships beautiful
 * (well: deliberate) pixel art.
 */
object Assets {

    const val ATLAS_COLS = 8
    const val ATLAS_ROWS = 2
    const val ACTOR = 32
    const val TILE = 32
    const val TILE_COLS = 8
    const val TILE_ROWS = 8

    /* actor atlas cells */
    const val A_HERO_IDLE = 0
    const val A_HERO_WALK = 1      // 1..3 are the walk cycle
    const val A_HERO_JUMP = 4
    const val A_HERO_ATTACK = 5
    const val A_DOOR = 6
    const val A_FLAG = 7
    const val A_SLIME = 8          // 8..10 frames
    const val A_BAT = 11           // 11..12
    const val A_COIN = 13
    const val A_GEM = 14
    const val A_KEY = 15

    fun actorUv(cell: Int): FloatArray {
        val col = cell % ATLAS_COLS
        val row = cell / ATLAS_COLS
        return floatArrayOf(
            col.toFloat() / ATLAS_COLS,
            row.toFloat() / ATLAS_ROWS,
            1f / ATLAS_COLS,
            1f / ATLAS_ROWS
        )
    }

    /** uv of a horizontal run of [frames] cells starting at [cell]. */
    fun actorRunUv(cell: Int, frames: Int): FloatArray {
        val col = cell % ATLAS_COLS
        val row = cell / ATLAS_COLS
        return floatArrayOf(
            col.toFloat() / ATLAS_COLS,
            row.toFloat() / ATLAS_ROWS,
            frames.toFloat() / ATLAS_COLS,
            1f / ATLAS_ROWS
        )
    }

    fun tileUv(index: Int): FloatArray {
        val li = (index - 1).coerceAtLeast(0)
        val col = li % TILE_COLS
        val row = (li / TILE_COLS) % TILE_ROWS
        return floatArrayOf(
            col.toFloat() / TILE_COLS,
            row.toFloat() / TILE_ROWS,
            1f / TILE_COLS,
            1f / TILE_ROWS
        )
    }

    /** the built-in 8x8 tileset bitmap, for the palette UI */
    fun builtinTiles(): Bitmap = tilesBitmap ?: buildTiles()

    /** kept alive (not recycled) so the asset browser can show real thumbnails */
    var actorsBitmap: Bitmap? = null
        private set
    var tilesBitmap: Bitmap? = null
        private set

    fun uploadAll() {
        val font = buildFont()
        val actors = buildActors()
        val tiles = buildTiles()
        actorsBitmap = actors
        tilesBitmap = tiles
        upload("font", font)
        upload("actors", actors, recycle = false)
        upload("tiles", tiles, recycle = false)
        registerSounds()
    }

    /** uploads any bitmap (imported tilesets use this) */
    fun uploadBitmap(name: String, bmp: Bitmap) = upload(name, bmp, recycle = false)

    private fun upload(name: String, bmp: Bitmap, recycle: Boolean = true) {
        val buf = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(buf)
        buf.rewind()
        NativeEngine.nativeUploadTexture(name, buf, bmp.width, bmp.height)
        if (recycle) bmp.recycle()
    }

    /* ------------------------------------------------------------------ */
    /* bitmap font: 16 x 6 monospace cells                                  */
    /* ------------------------------------------------------------------ */
    private fun buildFont(): Bitmap {
        val cellW = 22
        val cellH = 30
        val bmp = Bitmap.createBitmap(cellW * 16, cellH * 6, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.MONOSPACE
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        for (i in 0 until 96) {
            val ch = (32 + i).toChar()
            if (ch == ' ') continue
            val col = i % 16
            val row = i / 16
            canvas.drawText(ch.toString(), col * cellW + cellW / 2f, row * cellH + cellH * 0.76f, paint)
        }
        return bmp
    }

    /* ------------------------------------------------------------------ */
    /* actor atlas                                                          */
    /* ------------------------------------------------------------------ */
    private fun buildActors(): Bitmap {
        val bmp = Bitmap.createBitmap(ACTOR * ATLAS_COLS, ACTOR * ATLAS_ROWS, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun box(x: Float, y: Float, w: Float, h: Float, color: Int) {
            p.color = color
            p.style = Paint.Style.FILL
            c.drawRect(RectF(x, y, x + w, y + h), p)
        }

        fun round(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
            p.color = color
            p.style = Paint.Style.FILL
            c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, p)
        }

        fun hero(cell: Int, step: Int, jumping: Boolean = false, attacking: Boolean = false) {
            val ox = (cell % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (cell / ATLAS_COLS) * ACTOR.toFloat()
            val bob = if (jumping) -2f else 0f
            // legs
            if (!jumping) {
                val swing = when (step) {
                    0 -> 0f
                    1 -> 3f
                    2 -> 0f
                    else -> -3f
                }
                box(ox + 11f + swing, oy + 24f, 4f, 6f, 0xFF20507A.toInt())
                box(ox + 17f - swing, oy + 24f, 4f, 6f, 0xFF20507A.toInt())
            } else {
                box(ox + 10f, oy + 24f, 5f, 5f, 0xFF20507A.toInt())
                box(ox + 18f, oy + 22f, 5f, 5f, 0xFF20507A.toInt())
            }
            // body
            round(ox + 9f, oy + 12f + bob, 14f, 14f, 4f, 0xFF3BE0C0.toInt())
            box(ox + 9f, oy + 20f + bob, 14f, 3f, 0xFF19A88C.toInt())
            // head
            round(ox + 10f, oy + 3f + bob, 12f, 11f, 5f, 0xFFF2C89A.toInt())
            // eyes
            box(ox + 13f, oy + 7f + bob, 2.5f, 3f, 0xFF16181F.toInt())
            box(ox + 18f, oy + 7f + bob, 2.5f, 3f, 0xFF16181F.toInt())
            // scarf
            box(ox + 9f, oy + 13f + bob, 14f, 2f, 0xFFFF7A45.toInt())
            if (attacking) {
                box(ox + 23f, oy + 10f, 7f, 2.5f, 0xFFE8E8F0.toInt())
            }
        }

        hero(A_HERO_IDLE, 0)
        hero(A_HERO_WALK + 0, 1)
        hero(A_HERO_WALK + 1, 2)
        hero(A_HERO_WALK + 2, 3)
        hero(A_HERO_JUMP, 0, jumping = true)
        hero(A_HERO_ATTACK, 0, attacking = true)

        // door
        run {
            val ox = (A_DOOR % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (A_DOOR / ATLAS_COLS) * ACTOR.toFloat()
            round(ox + 6f, oy + 2f, 20f, 28f, 8f, 0xFF6B4A2F.toInt())
            round(ox + 9f, oy + 5f, 14f, 22f, 6f, 0xFF2A1D14.toInt())
            box(ox + 19f, oy + 16f, 2.5f, 2.5f, 0xFFFFD166.toInt())
        }

        // flag / checkpoint
        run {
            val ox = (A_FLAG % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (A_FLAG / ATLAS_COLS) * ACTOR.toFloat()
            box(ox + 12f, oy + 3f, 3f, 27f, 0xFFBFC6D4.toInt())
            val fp = Paint(Paint.ANTI_ALIAS_FLAG)
            fp.color = 0xFF3BE0C0.toInt()
            val path = android.graphics.Path()
            path.moveTo(ox + 15f, oy + 4f)
            path.lineTo(ox + 28f, oy + 10f)
            path.lineTo(ox + 15f, oy + 16f)
            path.close()
            c.drawPath(path, fp)
        }

        // slime frames
        for (f in 0 until 3) {
            val cell = A_SLIME + f
            val ox = (cell % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (cell / ATLAS_COLS) * ACTOR.toFloat()
            val squash = if (f == 1) 2f else 0f
            round(ox + 5f, oy + 12f + squash, 22f, 18f - squash, 9f, 0xFF7BD66B.toInt())
            box(ox + 12f, oy + 19f, 3f, 4f, 0xFF14161C.toInt())
            box(ox + 19f, oy + 19f, 3f, 4f, 0xFF14161C.toInt())
            box(ox + 10f, oy + 14f, 4f, 2f, 0xFFB8F0A8.toInt())
        }

        // bat
        for (f in 0 until 2) {
            val cell = A_BAT + f
            val ox = (cell % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (cell / ATLAS_COLS) * ACTOR.toFloat()
            val wing = if (f == 0) 4f else 9f
            round(ox + 12f, oy + 12f, 10f, 10f, 5f, 0xFF9A6BD6.toInt())
            p.color = 0xFF7B4FB8.toInt()
            val path = android.graphics.Path()
            path.moveTo(ox + 12f, oy + 15f)
            path.lineTo(ox + 2f, oy + 15f - wing)
            path.lineTo(ox + 4f, oy + 20f)
            path.close()
            c.drawPath(path, p)
            val path2 = android.graphics.Path()
            path2.moveTo(ox + 22f, oy + 15f)
            path2.lineTo(ox + 30f, oy + 15f - wing)
            path2.lineTo(ox + 28f, oy + 20f)
            path2.close()
            c.drawPath(path2, p)
            box(ox + 15f, oy + 15f, 2f, 2f, 0xFFFFE066.toInt())
            box(ox + 19f, oy + 15f, 2f, 2f, 0xFFFFE066.toInt())
        }

        // coin
        run {
            val ox = (A_COIN % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (A_COIN / ATLAS_COLS) * ACTOR.toFloat()
            p.color = 0xFFFFD166.toInt()
            c.drawCircle(ox + 16f, oy + 16f, 9f, p)
            p.color = 0xFFFFEFB0.toInt()
            c.drawCircle(ox + 13f, oy + 13f, 3.2f, p)
        }

        // gem
        run {
            val ox = (A_GEM % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (A_GEM / ATLAS_COLS) * ACTOR.toFloat()
            p.color = 0xFF5FC8FF.toInt()
            val path = android.graphics.Path()
            path.moveTo(ox + 16f, oy + 5f)
            path.lineTo(ox + 26f, oy + 15f)
            path.lineTo(ox + 16f, oy + 27f)
            path.lineTo(ox + 6f, oy + 15f)
            path.close()
            c.drawPath(path, p)
            p.color = 0xFFC9EEFF.toInt()
            val hi = android.graphics.Path()
            hi.moveTo(ox + 16f, oy + 5f)
            hi.lineTo(ox + 16f, oy + 15f)
            hi.lineTo(ox + 6f, oy + 15f)
            hi.close()
            c.drawPath(hi, p)
        }

        // key
        run {
            val ox = (A_KEY % ATLAS_COLS) * ACTOR.toFloat()
            val oy = (A_KEY / ATLAS_COLS) * ACTOR.toFloat()
            p.color = 0xFFE8E8F0.toInt()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f
            c.drawCircle(ox + 12f, oy + 12f, 5f, p)
            p.style = Paint.Style.FILL
            box(ox + 16f, oy + 10f, 11f, 3f, 0xFFE8E8F0.toInt())
            box(ox + 23f, oy + 13f, 3f, 4f, 0xFFE8E8F0.toInt())
        }

        return bmp
    }

    /* ------------------------------------------------------------------ */
    /* tileset                                                              */
    /* ------------------------------------------------------------------ */
    private fun buildTiles(): Bitmap {
        val bmp = Bitmap.createBitmap(TILE * TILE_COLS, TILE * TILE_ROWS, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rnd = Random(7)

        fun cellRect(i: Int): RectF {
            val col = i % TILE_COLS
            val row = i / TILE_COLS
            return RectF(
                col * TILE.toFloat(), row * TILE.toFloat(),
                col * TILE.toFloat() + TILE, row * TILE.toFloat() + TILE
            )
        }

        // 1 grass top
        run {
            val r = cellRect(0)
            p.color = 0xFF6B4A2F.toInt(); c.drawRect(r, p)
            p.color = 0xFF4FBF6A.toInt(); c.drawRect(RectF(r.left, r.top, r.right, r.top + 9f), p)
            p.color = 0xFF39A455.toInt(); c.drawRect(RectF(r.left, r.top + 9f, r.right, r.top + 13f), p)
            p.color = 0xFF8B6239.toInt()
            for (k in 0 until 6) {
                val x = r.left + rnd.nextFloat() * 30f
                val y = r.top + 15f + rnd.nextFloat() * 14f
                c.drawRect(x, y, x + 3f, y + 3f, p)
            }
        }
        // 2 dirt
        run {
            val r = cellRect(1)
            p.color = 0xFF6B4A2F.toInt(); c.drawRect(r, p)
            p.color = 0xFF7C5737.toInt()
            for (k in 0 until 9) {
                val x = r.left + rnd.nextFloat() * 28f
                val y = r.top + rnd.nextFloat() * 28f
                c.drawRect(x, y, x + 4f, y + 4f, p)
            }
            p.color = 0xFF5A3E27.toInt(); c.drawRect(r.left, r.top, r.right, r.top + 2f, p)
        }
        // 3 stone
        run {
            val r = cellRect(2)
            p.color = 0xFF4A5262.toInt(); c.drawRect(r, p)
            p.color = 0xFF5C6579.toInt()
            for (k in 0 until 5) {
                val x = r.left + rnd.nextFloat() * 24f
                val y = r.top + rnd.nextFloat() * 24f
                c.drawRect(x, y, x + 7f, y + 5f, p)
            }
            p.color = 0xFF39404D.toInt()
            c.drawRect(r.left, r.bottom - 3f, r.right, r.bottom, p)
        }
        // 4 brick
        run {
            val r = cellRect(3)
            p.color = 0xFF8E4A3C.toInt(); c.drawRect(r, p)
            p.color = 0xFF3A2A26.toInt()
            c.drawRect(r.left, r.top + 15f, r.right, r.top + 18f, p)
            c.drawRect(r.left + 15f, r.top, r.left + 18f, r.top + 15f, p)
            c.drawRect(r.left + 7f, r.top + 18f, r.left + 10f, r.bottom, p)
            c.drawRect(r.left + 23f, r.top + 18f, r.left + 26f, r.bottom, p)
        }
        // 5 water
        run {
            val r = cellRect(4)
            p.color = 0xFF2E7DD1.toInt(); c.drawRect(r, p)
            p.color = 0xFF4E9BE6.toInt()
            c.drawRect(r.left, r.top + 6f, r.right, r.top + 9f, p)
            c.drawRect(r.left, r.top + 20f, r.right, r.top + 23f, p)
        }
        // 6 lava
        run {
            val r = cellRect(5)
            p.color = 0xFFD1441E.toInt(); c.drawRect(r, p)
            p.color = 0xFFFF8A3D.toInt()
            c.drawRect(r.left, r.top + 8f, r.right, r.top + 12f, p)
            c.drawRect(r.left, r.top + 22f, r.right, r.top + 25f, p)
        }
        // 7 one-way platform
        run {
            val r = cellRect(6)
            p.color = 0xFF9A6B3F.toInt(); c.drawRect(RectF(r.left, r.top, r.right, r.top + 10f), p)
            p.color = 0xFFC08A55.toInt(); c.drawRect(RectF(r.left, r.top, r.right, r.top + 4f), p)
            p.color = 0xFF3A2A26.toInt()
            c.drawRect(r.left + 6f, r.top + 10f, r.left + 9f, r.top + 16f, p)
            c.drawRect(r.left + 21f, r.top + 10f, r.left + 24f, r.top + 16f, p)
        }
        // 8 spikes
        run {
            val r = cellRect(7)
            p.color = 0xFFB9C2D0.toInt()
            for (k in 0 until 3) {
                val path = android.graphics.Path()
                val bx = r.left + k * 11f
                path.moveTo(bx, r.bottom)
                path.lineTo(bx + 5.5f, r.top + 6f)
                path.lineTo(bx + 11f, r.bottom)
                path.close()
                c.drawPath(path, p)
            }
        }
        // 9 ladder
        run {
            val r = cellRect(8)
            p.color = 0xFF8A5A2B.toInt()
            c.drawRect(r.left + 6f, r.top, r.left + 10f, r.bottom, p)
            c.drawRect(r.left + 22f, r.top, r.left + 26f, r.bottom, p)
            for (k in 0 until 4) {
                c.drawRect(r.left + 6f, r.top + 4f + k * 8f, r.left + 26f, r.top + 7f + k * 8f, p)
            }
        }
        // 10 crate
        run {
            val r = cellRect(9)
            p.color = 0xFFB98545.toInt(); c.drawRect(r, p)
            p.color = 0xFF8A5A2B.toInt()
            c.drawRect(r.left + 2f, r.top + 2f, r.right - 2f, r.top + 5f, p)
            c.drawRect(r.left + 2f, r.bottom - 5f, r.right - 2f, r.bottom - 2f, p)
            c.drawRect(r.left + 2f, r.top + 2f, r.left + 5f, r.bottom - 2f, p)
            c.drawRect(r.right - 5f, r.top + 2f, r.right - 2f, r.bottom - 2f, p)
        }
        // 11 torch wall
        run {
            val r = cellRect(10)
            p.color = 0xFF4A5262.toInt(); c.drawRect(r, p)
            p.color = 0xFF8A5A2B.toInt(); c.drawRect(r.left + 13f, r.top + 12f, r.left + 19f, r.bottom - 4f, p)
            p.color = 0xFFFFC93C.toInt(); c.drawCircle(r.left + 16f, r.top + 11f, 6f, p)
            p.color = 0xFFFF7A45.toInt(); c.drawCircle(r.left + 16f, r.top + 10f, 3.2f, p)
        }
        // 12 ice
        run {
            val r = cellRect(11)
            p.color = 0xFF8ECBE8.toInt(); c.drawRect(r, p)
            p.color = 0xFFC9EEFF.toInt(); c.drawRect(r.left + 4f, r.top + 4f, r.right - 4f, r.top + 8f, p)
        }

        return bmp
    }

    /* ------------------------------------------------------------------ */
    /* procedural sfx                                                       */
    /* ------------------------------------------------------------------ */
    private fun registerSounds() {
        reg("jump", tone(320f, 720f, 130, 0.35f))
        reg("coin", tone(880f, 1500f, 130, 0.30f))
        reg("hit", tone(220f, 70f, 190, 0.35f, noise = 0.25f))
        reg("shoot", tone(700f, 220f, 90, 0.22f))
        reg("win", tone(520f, 1200f, 320, 0.30f))
    }

    private fun reg(name: String, buf: ByteBuffer) {
        val frames = buf.capacity() / 2
        NativeEngine.nativeRegisterSound(name, buf, frames, 44100)
    }

    private fun tone(startHz: Float, endHz: Float, ms: Int, vol: Float, noise: Float = 0f): ByteBuffer {
        val n = 44100 * ms / 1000
        val buf = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
        var phase = 0.0
        val rnd = Random(11)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val f = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * f / 44100.0
            val env = (1f - t) * (1f - t)
            var s = sin(phase).toFloat() * vol * env
            if (noise > 0f) s += (rnd.nextFloat() * 2f - 1f) * noise * env
            val v = (s * 32767f).toInt().coerceIn(-32768, 32767)
            buf.putShort(v.toShort())
        }
        buf.rewind()
        return buf
    }
}