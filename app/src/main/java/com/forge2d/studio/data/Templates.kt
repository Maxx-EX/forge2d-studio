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
        Template("demo", "示例游戏 · 黑曜石行动", "三关完整平台游戏：瓦片关卡 / 敌人 / 金币 / 通关切场景", "FULL GAME"),
        Template("empty", "空白工程", "地面 + 主角 + 金币 + 4 个基础脚本，带初始代码直接开跑", "BLANK")
    )

    /** a full game: main scene + extra scenes + scripts */
    data class Game(
        val main: String,
        val scripts: Map<String, String>,
        val extraScenes: Map<String, String> = emptyMap()
    )

    fun build(templateId: String): Game = when (templateId) {
        "platformer" -> Game(platformer().first, platformer().second)
        "rpg" -> Game(rpg().first, rpg().second)
        "shmup" -> Game(shmup().first, shmup().second)
        "demo" -> demo()
        else -> Game(empty().first, empty().second)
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

    /**
     * 「空白」不是空场景：给出一个能立刻跑起来的最小骨架 ——
     * 地面瓦片图、主角（含物理与脚本）、三枚金币、HUD 提示、相机边界，
     * 外加 4 个基础脚本文件（含一份注释版语法速查 guide.fgs）。
     */
    private fun empty(): Pair<String, Map<String, String>> {
        val lv = Level(40, 18).apply {
            ground(0, 39, 16)
            platform(8, 11, 13)
            platform(18, 21, 11)
            platform(28, 31, 13)
            coin(9, 11); coin(19, 9); coin(29, 11)
            startC = 3; startR = 14
        }

        val tileArr = JSONArray()
        lv.tiles.forEach { tileArr.put(it) }

        val nodes = ArrayList<JSONObject>()
        val world = node(0, "World")
        world.script("world.fgs")
        nodes.add(world)

        val ground = node(1, "Ground", kind = 3, x = 0f, y = 0f, w = (lv.cols * 32).toFloat(), h = (lv.rows * 32).toFloat())
        ground.put("ax", 0.0)
        ground.put("ay", 0.0)
        ground.put("z", 0)
        ground.tilemapTex("tiles")
        val tm = ground.getJSONObject("tm")
        tm.put("cols", lv.cols)
        tm.put("rows", lv.rows)
        tm.put("tile", 32.0)
        tm.put("setCols", 8)
        tm.put("setRows", 8)
        tm.put("tiles", tileArr)
        nodes.add(ground)

        val hero = node(2, "Hero", kind = 1, x = lv.startC * 32f + 16f, y = lv.startR * 32f + 16f, w = 32f, h = 44f)
        hero.sprite("actors", Assets.A_HERO_WALK, frames = 3, fps = 10f)
        hero.put("z", 20)
        hero.tag("player")
        hero.body(2, 13f, 21f, gravity = 1f, fric = 0.35f)
        hero.script("player.fgs")
        nodes.add(hero)

        var id = 3
        for ((i, c) in lv.coins.withIndex()) {
            val coin = node(id++, "Coin$i", kind = 1, x = c[0] * 32f + 16f, y = c[1] * 32f + 16f, w = 24f, h = 24f)
            coin.sprite("actors", Assets.A_COIN)
            coin.put("z", 12)
            coin.body(3, 11f, 11f, gravity = 0f, layer = 2, mask = 1)
            coin.tag("coin")
            coin.script("coin.fgs")
            nodes.add(coin)
        }

        val hud = node(id++, "HUD", kind = 2, x = 0f, y = -60f, w = 320f, h = 22f, parent = 2)
        hud.put("text", "摇杆移动 · JUMP 跳跃 · 碰金币计数")
        hud.put("fontScale", 0.85)
        hud.put("align", 1)
        hud.put("z", 90)
        nodes.add(hud)

        return scene("Main", 0f, 1800f, nodes) to mapOf(
            "player.fgs" to STARTER_PLAYER,
            "coin.fgs" to COIN_SCRIPT,
            "world.fgs" to STARTER_WORLD,
            "guide.fgs" to GUIDE_SCRIPT
        )
    }

    /* ------------------------------------------------------------------ */
    /* scripts                                                             */
    /* ------------------------------------------------------------------ */
    /* ------------------------------------------------------------------ */
    /* 空白工程的初始代码                                                   */
    /* ------------------------------------------------------------------ */
    private const val STARTER_PLAYER = """# player.fgs · 主角控制器（可以直接改）
# 内建：ix iy 摇杆轴 / x y 位置 / vx vy 速度 / grounded 着地 / dt 帧时间
# 想调手感就改下面这三个数字

var speed = 215        # 水平速度
var jump_force = 660   # 起跳初速度
var coyote_max = 0.12  # 土狼时间（离地后还能跳的宽限）

var coyote = 0

on start {
  log("hero ready · speed=" + speed)
}

on update(dt) {
  # 水平推进（保留竖直速度，交给重力）
  push(ix * speed, vy)

  if (grounded == 1) {
    coyote = coyote_max
  } else {
    coyote = coyote - dt
  }

  if (action("jump") == 1 && coyote > 0) {
    push(ix * speed, -jump_force)
    coyote = 0
    emit(6)
    play("jump")
  }

  # 松开跳跃键就截断上升速度 -> 可变跳跃高度
  if (action("jump") == 0 && vy < -180) {
    push(0, -(vy * 0.55))
  }

  # 掉出世界 -> 淡出重开
  if (y > 700) {
    fade(0.3)
    restart()
  }
}
"""

    private const val STARTER_WORLD = """# world.fgs · 挂在 World 根节点上
# 相机边界 = 地图像素尺寸，镜头不会拍到关卡外的空白

on start {
  cam_bounds(0, 0, 1280, 576)
  log("world bounds 1280x576")
}
"""

    private const val GUIDE_SCRIPT = """# guide.fgs · 这份文件只是速查表，删掉也不影响运行
#
# ── 变量 ────────────────────────────────
# var hp = 3
# var name = "Slime"
#
# ── 事件 ────────────────────────────────
# on start { }          场景开始
# on update(dt) { }     每帧
# on collide(other) { } 碰到 other 节点
# on touch(x, y) { }    点屏幕
#
# ── 动作 ────────────────────────────────
# move(dx, dy)  setpos(x, y)  push(vx, vy)  impulse(vx, vy)
# scale(sx, sy)  rotate(deg)  tint("#ff00ff00")  alpha(0.5)
# hide()  show()  emit(12)  text("hi")  destroy()
# play("coin")  loop_sound("bgm")
# shake(4, 0.2)  fade(0.4)  time_scale(0.35)  cam_bounds(0,0,1280,576)
# restart()  goto_scene("Level2")  spawn("Slime", x, y)
# log("debug")
#
# ── 查询 ────────────────────────────────
# grounded  vy  x  y  ix  iy  dt  time  cam_x  cam_y
# find_x("Slime")  find_tag_x("enemy")  tag_count("coin")
# dist(ax, ay, bx, by)  dist_to("Hero")  overlap("Goal")
# action("jump")  axis(0)  pressed("fire")
#
# ── 数学 ────────────────────────────────
# rand(a,b) abs sin cos floor ceil round sqrt sign min max clamp lerp
"""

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

  # 释放跳跃键时截断上升速度（可变跳跃高度）
  if (action("jump") == 0 && vy < -180) {
    push(0, -(vy * 0.55))
  }

  # 掉出关卡 -> 淡出重开
  if (y > 700) {
    fade(0.3)
    restart()
  }
}
"""

    private const val COIN_SCRIPT = """on collide(other) {
  if (other == "Hero") {
    play("coin")
    emit(14)
    shake(1.2, 0.10)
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
    emit(10)
    shake(3.0, 0.16)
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

    /* ------------------------------------------------------------------ */
    /* 4. demo game · Obsidian Run (three levels, real tilemaps)            */
    /* ------------------------------------------------------------------ */
    private class Level(val cols: Int, val rows: Int) {
        val tiles = IntArray(cols * rows)
        val coins = ArrayList<IntArray>()
        val slimes = ArrayList<IntArray>()
        var startC = 3
        var startR = 12
        var goalC = cols - 3
        var goalR = 12

        fun set(c: Int, r: Int, t: Int) {
            if (c in 0 until cols && r in 0 until rows) tiles[r * cols + c] = t
        }

        fun ground(from: Int, to: Int, top: Int) {
            for (c in from..to) {
                set(c, top, 1)
                for (r in top + 1 until rows) set(c, r, 2)
            }
        }

        fun platform(from: Int, to: Int, row: Int, t: Int = 7) {
            for (c in from..to) set(c, row, t)
        }

        fun spikes(from: Int, to: Int, row: Int) {
            for (c in from..to) set(c, row, 8)
        }

        fun coin(c: Int, r: Int) = coins.add(intArrayOf(c, r))
        fun slime(c: Int, r: Int) = slimes.add(intArrayOf(c, r))
    }

    private fun levelScene(name: String, lv: Level, goalScript: String): String {
        val tileArr = JSONArray()
        lv.tiles.forEach { tileArr.put(it) }

        val nodes = ArrayList<JSONObject>()
        nodes.add(node(0, "World"))

        val ground = node(1, "Ground", kind = 3, x = 0f, y = 0f, w = (lv.cols * 32).toFloat(), h = (lv.rows * 32).toFloat())
        ground.put("ax", 0.0)
        ground.put("ay", 0.0)
        ground.put("z", 0)
        ground.tilemapTex("tiles")
        val tm = ground.getJSONObject("tm")
        tm.put("cols", lv.cols)
        tm.put("rows", lv.rows)
        tm.put("tile", 32.0)
        tm.put("setCols", 8)
        tm.put("setRows", 8)
        tm.put("tiles", tileArr)
        nodes.add(ground)

        val hero = node(2, "Hero", kind = 1, x = lv.startC * 32f + 16f, y = lv.startR * 32f + 16f, w = 32f, h = 44f)
        hero.sprite("actors", Assets.A_HERO_WALK, frames = 3, fps = 10f)
        hero.put("z", 20)
        hero.tag("player")
        hero.body(2, 13f, 21f, gravity = 1f, fric = 0.35f)
        hero.script("player.fgs")
        nodes.add(hero)

        var id = 3
        for ((i, c) in lv.coins.withIndex()) {
            val coin = node(id++, "Coin$i", kind = 1, x = c[0] * 32f + 16f, y = c[1] * 32f + 16f, w = 24f, h = 24f)
            coin.sprite("actors", Assets.A_COIN)
            coin.put("z", 12)
            coin.body(3, 11f, 11f, gravity = 0f, layer = 2, mask = 1)
            coin.tag("coin")
            coin.script("coin.fgs")
            nodes.add(coin)
        }

        for ((i, c) in lv.slimes.withIndex()) {
            val slime = node(id++, "Slime$i", kind = 1, x = c[0] * 32f + 16f, y = c[1] * 32f + 16f, w = 34f, h = 28f)
            slime.sprite("actors", Assets.A_SLIME, frames = 3, fps = 6f)
            slime.put("z", 18)
            slime.body(2, 15f, 12f, gravity = 1f, fric = 0.4f)
            slime.tag("enemy")
            slime.script("slime.fgs")
            nodes.add(slime)
        }

        val goal = node(id++, "Goal", kind = 1, x = lv.goalC * 32f + 16f, y = lv.goalR * 32f + 16f, w = 40f, h = 48f)
        goal.sprite("actors", Assets.A_FLAG)
        goal.put("z", 15)
        goal.body(3, 20f, 24f, gravity = 0f, layer = 2, mask = 1)
        goal.tag("goal")
        goal.script(goalScript)
        nodes.add(goal)

        val hud = node(id++, "HUD", kind = 2, x = 0f, y = -50f, w = 260f, h = 22f, parent = 2)
        hud.put("text", name.uppercase())
        hud.put("fontScale", 1.0)
        hud.put("align", 1)
        hud.put("z", 90)
        nodes.add(hud)

        return scene(name, 0f, 1800f, nodes)
    }

    private fun goalScriptVar(next: String, worldW: Float, worldH: Float): String = """var done = 0

on start {
  cam_bounds(0, 0, $worldW, $worldH)
}

on collide(other) {
  if (other == "Hero" && done == 0) {
    done = 1
    play("win")
    emit(60)
    shake(4.0, 0.2)
    fade(0.45)
    log("level clear")
    goto_scene("$next")
  }
}
"""

    private fun winScene(): String {
        val nodes = ArrayList<JSONObject>()
        nodes.add(node(0, "World"))
        val title = node(1, "Title", kind = 2, x = 0f, y = 240f, w = 400f, h = 60f)
        title.put("text", "ALL CLEAR")
        title.put("fontScale", 3.0)
        title.put("align", 1)
        title.put("tint", "#ff3be0c0")
        title.put("z", 5)
        nodes.add(title)
        val sub = node(2, "Sub", kind = 2, x = 0f, y = 320f, w = 400f, h = 40f)
        sub.put("text", "FORGE2D · OBSIDIAN RUN")
        sub.put("fontScale", 1.0)
        sub.put("align", 1)
        sub.put("tint", "#ff8492a6")
        sub.put("z", 5)
        nodes.add(sub)
        return scene("Win", 0f, 0f, nodes)
    }

    private fun demo(): Game {
        /* ---- level 1: teach running + jumping ---- */
        val l1 = Level(48, 18).apply {
            ground(0, 17, 14)
            ground(20, 33, 14)
            ground(36, 47, 14)
            platform(10, 13, 11)
            platform(23, 26, 10)
            platform(29, 31, 12, 4)
            coin(11, 10); coin(12, 10); coin(24, 9); coin(25, 9); coin(38, 12); coin(39, 12)
            slime(24, 13); slime(40, 13)
            startC = 3; startR = 12
            goalC = 45; goalR = 12
        }

        /* ---- level 2: spikes and one-way platforms ---- */
        val l2 = Level(52, 18).apply {
            ground(0, 15, 14)
            ground(19, 30, 14)
            ground(34, 51, 14)
            spikes(8, 10, 13)
            spikes(23, 25, 13)
            platform(16, 18, 11)
            platform(31, 33, 11)
            platform(20, 22, 9)
            platform(40, 44, 11, 4)
            coin(16, 10); coin(17, 10); coin(21, 8); coin(41, 10); coin(42, 10); coin(43, 10)
            slime(26, 13); slime(44, 13); slime(46, 13)
            startC = 3; startR = 12
            goalC = 49; goalR = 12
        }

        /* ---- level 3: ice + long jumps ---- */
        val l3 = Level(56, 18).apply {
            ground(0, 12, 14)
            ground(16, 26, 14)
            ground(30, 41, 14)
            ground(45, 55, 14)
            for (c in 16..26) { set(c, 14, 12) }
            for (c in 30..41) { set(c, 14, 12) }
            spikes(34, 36, 13)
            platform(13, 15, 11, 7)
            platform(27, 29, 11, 7)
            platform(42, 44, 11, 7)
            platform(20, 22, 9, 7)
            coin(13, 10); coin(14, 10); coin(21, 8); coin(28, 10); coin(43, 10); coin(50, 12)
            slime(24, 13); slime(38, 13); slime(48, 13); slime(52, 13)
            startC = 3; startR = 12
            goalC = 53; goalR = 12
        }

        return Game(
            main = levelScene("Level1", l1, "goal_l1.fgs"),
            scripts = mapOf(
                "player.fgs" to PLAYER_SCRIPT,
                "coin.fgs" to COIN_SCRIPT,
                "slime.fgs" to SLIME_SCRIPT,
                "goal_l1.fgs" to goalScriptVar("Level2", 48 * 32f, 18 * 32f),
                "goal_l2.fgs" to goalScriptVar("Level3", 52 * 32f, 18 * 32f),
                "goal_l3.fgs" to goalScriptVar("Win", 56 * 32f, 18 * 32f)
            ),
            extraScenes = mapOf(
                "Level2" to levelScene("Level2", l2, "goal_l2.fgs"),
                "Level3" to levelScene("Level3", l3, "goal_l3.fgs"),
                "Win" to winScene()
            )
        )
    }
}