package com.forge2d.studio.data

import com.forge2d.studio.art.Assets
import org.json.JSONArray
import org.json.JSONObject

/**
 * Starter kits. Each template is a full scene graph + ForgeScript set that
 * runs in the engine as-is, so "new project" always lands on something you
 * can press play on immediately.
 */
object Templates {

    data class Template(
        val id: String,
        val name: String,
        val blurb: String,
        val tag: String
    )

    val all = listOf(
        Template("platformer", "平台跳跃", "重力 / 碰撞 / 瓦片地图 / 敌人 / 相机跟随", "PLATFORMER"),
        Template("rpg", "俯视 RPG", "八向移动 / NPC / 触发区 / 无重力世界", "TOP-DOWN"),
        Template("shmup", "弹幕射击", "对象模板生成 / 自动开火 / 粒子 / 定时器", "SHMUP"),
        Template("empty", "空白工程", "只有一个相机和网格，从零开始", "BLANK")
    )

    fun build(templateId: String): Pair<String, Map<String, String>> = when (templateId) {
        "platformer" -> platformer()
        "rpg" -> rpg()
        "shmup" -> shmup()
        else -> empty()
    }

    /* ------------------------------------------------------------------ */
    /* node helpers                                                        */
    /* ------------------------------------------------------------------ */
    private fun node(
        id: Int,
        name: String,
        kind: Int = 0,
        x: Float = 0f,
        y: Float = 0f,
        w: Float = 32f,
        h: Float = 32f,
        parent: Int = -1
    ): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("parent", parent)
        o.put("kind", kind)
        o.put("tag", "")
        o.put("x", x.toDouble())
        o.put("y", y.toDouble())
        o.put("sx", 1.0)
        o.put("sy", 1.0)
        o.put("rot", 0.0)
        o.put("w", w.toDouble())
        o.put("h", h.toDouble())
        o.put("ax", 0.5)
        o.put("ay", 0.5)
        o.put("tint", "#ffffffff")
        o.put("visible", true)
        o.put("z", 0)
        o.put("tex", "")
        o.put("fontTex", "font")
        o.put("tmTex", "")
        o.put("flipX", false)
        o.put("flipY", false)
        o.put("uv", JSONArray().put(0.0).put(0.0).put(1.0).put(1.0))
        o.put(
            "anim", JSONObject()
                .put("mode", 0).put("frames", 1).put("fps", 8.0)
                .put("playing", true).put("loop", true).put("pingpong", false)
        )
        o.put("text", "")
        o.put("fontScale", 1.0)
        o.put("align", 0)
        o.put(
            "body", JSONObject()
                .put("on", false).put("type", 1).put("shape", 0)
                .put("hw", (w / 2f).toDouble()).put("hh", (h / 2f).toDouble())
                .put("vx", 0.0).put("vy", 0.0).put("grav", 1.0)
                .put("rest", 0.0).put("fric", 0.2)
                .put("layer", 1).put("mask", 65535).put("oneWay", false)
        )
        o.put(
            "tm", JSONObject()
                .put("cols", 0).put("rows", 0).put("tile", 32.0)
                .put("setCols", 8).put("setRows", 8).put("tiles", JSONArray())
        )
        o.put(
            "em", JSONObject()
                .put("rate", 12).put("life", 1.0)
                .put("spdMin", 20.0).put("spdMax", 60.0)
                .put("spread", 360.0).put("angle", 0.0)
                .put("sizeMin", 2.0).put("sizeMax", 5.0)
                .put("gx", 0.0).put("gy", 0.0).put("playing", false)
        )
        o.put("script", "")
        return o
    }

    private fun JSONObject.sprite(tex: String, cell: Int, frames: Int = 1, fps: Float = 8f): JSONObject {
        put("tex", tex)
        val uv = Assets.actorRunUv(cell, frames)
        put("uv", JSONArray().put(uv[0].toDouble()).put(uv[1].toDouble()).put(uv[2].toDouble()).put(uv[3].toDouble()))
        if (frames > 1) {
            put(
                "anim", JSONObject()
                    .put("mode", 1).put("frames", frames).put("fps", fps.toDouble())
                    .put("playing", true).put("loop", true).put("pingpong", false)
            )
        }
        return this
    }

    private fun JSONObject.tilemapTex(tex: String): JSONObject {
        put("tmTex", tex)
        return this
    }

    private fun JSONObject.body(
        type: Int,
        hw: Float,
        hh: Float,
        gravity: Float = 1f,
        rest: Float = 0f,
        fric: Float = 0.2f,
        layer: Int = 1,
        mask: Int = 65535,
        oneWay: Boolean = false
    ): JSONObject {
        val b = getJSONObject("body")
        b.put("on", true)
        b.put("type", type)
        b.put("hw", hw.toDouble())
        b.put("hh", hh.toDouble())
        b.put("grav", gravity.toDouble())
        b.put("rest", rest.toDouble())
        b.put("fric", fric.toDouble())
        b.put("layer", layer)
        b.put("mask", mask)
        b.put("oneWay", oneWay)
        return this
    }

    private fun JSONObject.script(name: String): JSONObject {
        put("script", name)
        return this
    }

    private fun JSONObject.tag(t: String): JSONObject {
        put("tag", t)
        return this
    }

    private fun scene(name: String, gx: Float, gy: Float, nodes: List<JSONObject>, bg: String = "#0a0c12"): String {
        val o = JSONObject()
        o.put("name", name)
        o.put("bg", bg)
        o.put("gravity", JSONArray().put(gx.toDouble()).put(gy.toDouble()))
        val arr = JSONArray()
        nodes.forEach { arr.put(it) }
        o.put("nodes", arr)
        return o.toString()
    }

    /* ------------------------------------------------------------------ */
    /* 1. platformer                                                       */
    /* ------------------------------------------------------------------ */
    private fun platformer(): Pair<String, Map<String, String>> {
        val cols = 48
        val rows = 18
        val tiles = IntArray(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i = r * cols + c
                when {
                    r >= 15 -> tiles[i] = 2
                    r == 14 -> tiles[i] = 1
                    r == 9 && c in 8..13 -> tiles[i] = 7
                    r == 6 && c in 18..24 -> tiles[i] = 7
                    r == 13 && c in 30..32 -> tiles[i] = 8
                    r == 13 && c in 20..21 -> tiles[i] = 8
                    else -> tiles[i] = 0
                }
            }
        }
        val tileArr = JSONArray()
        tiles.forEach { tileArr.put(it) }

        val ground = node(1, "Ground", kind = 3, x = 0f, y = 0f, w = (cols * 32).toFloat(), h = (rows * 32).toFloat())
        ground.put("ax", 0.0)
        ground.put("ay", 0.0)
        ground.put("z", 0)
        ground.tilemapTex("tiles")
        val tm = ground.getJSONObject("tm")
        tm.put("cols", cols)
        tm.put("rows", rows)
        tm.put("tile", 32.0)
        tm.put("setCols", 8)
        tm.put("setRows", 8)
        tm.put("tiles", tileArr)

        val hero = node(2, "Hero", kind = 1, x = 160f, y = 380f, w = 32f, h = 44f)
        hero.sprite("actors", Assets.A_HERO_WALK, frames = 3, fps = 10f)
        hero.put("z", 20)
        hero.put("tag", "player")
        hero.body(2, 13f, 21f, gravity = 1f, fric = 0.35f)
        hero.script("player.fgs")

        val nodes = ArrayList<JSONObject>()
        nodes.add(node(0, "World"))
        nodes.add(ground)
        nodes.add(hero)

        var id = 3
        val coinSpots = listOf(
            9 to 8, 10 to 8, 11 to 8, 12 to 5,
            19 to 5, 20 to 5, 21 to 5, 22 to 5,
            35 to 12, 36 to 12
        )
        for ((c, r) in coinSpots) {
            val coin = node(id++, "Coin$id", kind = 1, x = c * 32f + 16f, y = r * 32f + 16f, w = 24f, h = 24f)
            coin.sprite("actors", Assets.A_COIN)
            coin.put("z", 12)
            coin.body(3, 11f, 11f, gravity = 0f, layer = 2, mask = 1)
            coin.tag("coin")
            coin.script("coin.fgs")
            nodes.add(coin)
        }

        val slime = node(id++, "Slime", kind = 1, x = 560f, y = 420f, w = 34f, h = 28f)
        slime.sprite("actors", Assets.A_SLIME, frames = 3, fps = 6f)
        slime.put("z", 18)
        slime.body(2, 15f, 12f, gravity = 1f, fric = 0.4f)
        slime.tag("enemy")
        slime.script("slime.fgs")
        nodes.add(slime)

        val goal = node(id++, "Goal", kind = 1, x = 1440f, y = 400f, w = 40f, h = 48f)
        goal.sprite("actors", Assets.A_FLAG)
        goal.put("z", 15)
        goal.body(3, 20f, 24f, gravity = 0f, layer = 2, mask = 1)
        goal.script("goal.fgs")
        nodes.add(goal)

        val hud = node(id++, "HUD", kind = 2, x = 0f, y = -46f, w = 200f, h = 30f, parent = 2)
        hud.put("text", "FORGE2D")
        hud.put("fontScale", 1.0)
        hud.put("align", 1)
        hud.put("z", 90)
        nodes.add(hud)

        val scripts = mapOf(
            "player.fgs" to PLAYER_SCRIPT,
            "coin.fgs" to COIN_SCRIPT,
            "slime.fgs" to SLIME_SCRIPT,
            "goal.fgs" to GOAL_SCRIPT
        )
        return scene("Main", 0f, 1800f, nodes) to scripts
    }

    /* ------------------------------------------------------------------ */
    /* 2. top-down rpg                                                     */
    /* ------------------------------------------------------------------ */
    private fun rpg(): Pair<String, Map<String, String>> {
        val cols = 32
        val rows = 22
        val tiles = IntArray(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i = r * cols + c
                val edge = r == 0 || c == 0 || r == rows - 1 || c == cols - 1
                tiles[i] = when {
                    edge -> 3
                    (r == 6 && c in 4..12) -> 4
                    (c == 20 && r in 8..16) -> 3
                    ((r + c) % 17 == 0) -> 9
                    else -> 1
                }
            }
        }
        val tileArr = JSONArray()
        tiles.forEach { tileArr.put(it) }

        val ground = node(1, "Terrain", kind = 3, w = (cols * 32).toFloat(), h = (rows * 32).toFloat())
        ground.put("ax", 0.0)
        ground.put("ay", 0.0)
        ground.tilemapTex("tiles")
        val tm = ground.getJSONObject("tm")
        tm.put("cols", cols); tm.put("rows", rows); tm.put("tile", 32.0)
        tm.put("setCols", 8); tm.put("setRows", 8); tm.put("tiles", tileArr)

        val hero = node(2, "Hero", kind = 1, x = 320f, y = 320f, w = 32f, h = 44f)
        hero.sprite("actors", Assets.A_HERO_WALK, frames = 3, fps = 9f)
        hero.put("z", 20)
        hero.tag("player")
        hero.body(2, 13f, 20f, gravity = 0f)
        hero.script("rpg_player.fgs")

        val npc = node(3, "Villager", kind = 1, x = 640f, y = 300f, w = 32f, h = 44f)
        npc.sprite("actors", Assets.A_HERO_IDLE)
        npc.put("tint", "#ffe8b0b0")
        npc.put("z", 18)
        npc.script("npc.fgs")

        val chest = node(4, "Chest", kind = 1, x = 720f, y = 600f, w = 32f, h = 32f)
        chest.sprite("actors", Assets.A_GEM)
        chest.put("z", 16)
        chest.body(3, 20f, 20f, gravity = 0f, layer = 2, mask = 1)
        chest.script("chest.fgs")

        val label = node(5, "Hint", kind = 2, x = 360f, y = 60f, w = 420f, h = 30f)
        label.put("text", "WASD / 摇杆移动 · 走到宝石上拾取")
        label.put("fontScale", 1.0)
        label.put("align", 1)
        label.put("z", 80)

        val nodes = listOf(node(0, "World"), ground, hero, npc, chest, label)
        val scripts = mapOf(
            "rpg_player.fgs" to RPG_PLAYER_SCRIPT,
            "npc.fgs" to NPC_SCRIPT,
            "chest.fgs" to CHEST_SCRIPT
        )
        return scene("Main", 0f, 0f, nodes) to scripts
    }

    /* ------------------------------------------------------------------ */
    /* 3. shmup                                                            */
    /* ------------------------------------------------------------------ */
    private fun shmup(): Pair<String, Map<String, String>> {
        val ship = node(1, "Player", kind = 1, x = 360f, y = 1050f, w = 28f, h = 36f)
        ship.sprite("actors", Assets.A_HERO_JUMP)
        ship.put("tint", "#ff9fe8ff")
        ship.put("z", 30)
        ship.tag("player")
        ship.body(2, 12f, 16f, gravity = 0f)
        ship.script("ship.fgs")

        val bullet = node(2, "BulletTemplate", kind = 1, x = 0f, y = -4000f, w = 6f, h = 16f)
        bullet.sprite("actors", Assets.A_COIN)
        bullet.put("tint", "#ffe0ff9f")
        bullet.body(2, 3f, 8f, gravity = 0f, layer = 4, mask = 8)
        bullet.script("bullet.fgs")

        val enemy = node(3, "EnemyTemplate", kind = 1, x = 0f, y = -4000f, w = 32f, h = 32f)
        enemy.sprite("actors", Assets.A_BAT, frames = 2, fps = 8f)
        enemy.body(2, 14f, 14f, gravity = 0f, layer = 8, mask = 65535)
        enemy.script("enemy.fgs")

        val spawner = node(4, "Spawner", x = 360f, y = -100f)
        spawner.script("spawner.fgs")

        val stars = node(5, "Stars", kind = 4, x = 360f, y = 600f, w = 8f, h = 8f)
        val em = stars.getJSONObject("em")
        em.put("rate", 40)
        em.put("life", 2.2)
        em.put("spdMin", 60.0)
        em.put("spdMax", 220.0)
        em.put("spread", 360.0)
        em.put("sizeMin", 1.0)
        em.put("sizeMax", 3.0)
        em.put("playing", true)
        stars.put("z", 1)

        val hud = node(6, "HUD", kind = 2, x = 360f, y = 120f, w = 400f, h = 30f)
        hud.put("text", "FORGE 2D · SHOOTER")
        hud.put("align", 1)
        hud.put("fontScale", 1.0)
        hud.put("z", 90)

        val nodes = listOf(node(0, "World"), stars, bullet, enemy, spawner, ship, hud)
        val scripts = mapOf(
            "ship.fgs" to SHIP_SCRIPT,
            "bullet.fgs" to BULLET_SCRIPT,
            "enemy.fgs" to ENEMY_SCRIPT,
            "spawner.fgs" to SPAWNER_SCRIPT
        )
        return scene("Main", 0f, 0f, nodes) to scripts
    }

    private fun empty(): Pair<String, Map<String, String>> {
        val nodes = listOf(
            node(0, "World"),
            node(1, "Camera", x = 0f, y = 0f)
        )
        return scene("Main", 0f, 900f, nodes) to mapOf("main.fgs" to EMPTY_SCRIPT)
    }

    /* ------------------------------------------------------------------ */
    /* scripts                                                             */
    /* ------------------------------------------------------------------ */
    private const val PLAYER_SCRIPT = """# ForgeScript · 平台跳跃角色
# ix / iy = 虚拟摇杆轴 ( -1 .. 1 )
# action("jump") = 跳跃按钮是否按住
# x y vx vy grounded = 引擎内建变量

var speed = 215
var jump_force = 660
var coyote = 0

on start {
  log("hero ready")
}

on update(dt) {
  push(ix * speed, vy)

  if (grounded == 1) {
    coyote = 0.12
  } else {
    coyote = coyote - dt
  }

  if (action("jump") == 1 && coyote > 0) {
    push(ix * speed, -jump_force)
    coyote = 0
    play("jump")
    emit(6)
  }

  if (y > 760) {
    setpos(160, 300)
    push(0, 0)
  }
}
"""

    private const val COIN_SCRIPT = """on collide(other) {
  if (other == "Hero") {
    play("coin")
    emit(12)
    destroy()
  }
}
"""

    private const val SLIME_SCRIPT = """var dir = 1
var home_x = 0

on start {
  home_x = x
}

on update(dt) {
  push(dir * 75, vy)
  if (x > home_x + 80) { dir = -1 }
  if (x < home_x - 80) { dir = 1 }
}

on collide(other) {
  if (other == "Hero") {
    play("hit")
    emit(8)
  }
}
"""

    private const val GOAL_SCRIPT = """var done = 0

on collide(other) {
  if (other == "Hero" && done == 0) {
    done = 1
    play("win")
    emit(60)
  }
}
"""

    private const val RPG_PLAYER_SCRIPT = """var speed = 165

on update(dt) {
  push(ix * speed, iy * speed)
}
"""

    private const val NPC_SCRIPT = """var t = 0

on update(dt) {
  t = t + dt
  if (t > 2) {
    t = 0
    emit(4)
  }
}
"""

    private const val CHEST_SCRIPT = """var opened = 0

on collide(other) {
  if (other == "Hero" && opened == 0) {
    opened = 1
    play("coin")
    emit(30)
    destroy()
  }
}
"""

    private const val SHIP_SCRIPT = """var t = 0

on update(dt) {
  push(ix * 330, 0)
  t = t + dt
  if (t > 0.16) {
    t = 0
    spawn("BulletTemplate", x, y - 22)
    play("shoot")
  }
}
"""

    private const val BULLET_SCRIPT = """on update(dt) {
  push(0, -620)
  if (y < -30) { destroy() }
}

on collide(other) {
  if (other == "EnemyTemplate") {
    emit(10)
    destroy()
  }
}
"""

    private const val ENEMY_SCRIPT = """var vy = 95
var sway = 0

on start {
  sway = rand(0, 6)
}

on update(dt) {
  sway = sway + dt
  push(sin(sway) * 90, vy)
  if (y > 1400) { destroy() }
}

on collide(other) {
  if (other == "Player") {
    play("hit")
    emit(14)
    destroy()
  }
}
"""

    private const val SPAWNER_SCRIPT = """var t = 0

on update(dt) {
  t = t + dt
  if (t > 1.15) {
    t = 0
    spawn("EnemyTemplate", rand(60, 660), -40)
  }
}
"""

    private const val EMPTY_SCRIPT = """# 从零开始
# 引擎内建: x y vx vy grounded ix iy dt time
# 函数: move setpos push spawn destroy emit play text log rand sin cos abs floor

on start {
  log("new scene online")
}

on update(dt) {

}
"""
}