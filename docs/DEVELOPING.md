# Forge2D Studio · 开发者文档

> 版本 **3.3.0 (Obsidian)** · 引擎代号 GEN 3 · 包名 `com.forge2d.studio`
> 一份文档讲清：怎么构建、引擎内部怎么跑、脚本怎么写、瓦片地图怎么用、AI 怎么接、APK 怎么签。

---

## 1. 这个 App 是什么

Forge2D Studio 是**跑在手机上的 2D 游戏工作台**，不是游戏本体。它由两层组成：

| 层 | 语言 | 职责 |
|---|---|---|
| 内核 `libforge2d.so` | C11 | 渲染（GLES 3.0 批处理）、物理、场景图、脚本 VM、音频、编辑器服务（语法高亮 / 代码补全 / 瓦片编辑） |
| 外壳 App | Kotlin + Jetpack Compose (M3) | 代码编辑器、场景编辑器、瓦片地图页、AI 面板、工程管理 |

两层只通过 `f2d_jni.c` 里的 `Java_com_forge2d_studio_engine_NativeEngine_*` 函数通信，
所有 native 调用都被 `EngineHost.onGl { }` 串到 GL 线程执行，UI 线程永远不会和渲染循环抢数据。

启动后**直接进入代码界面**（上次打开的工程的主脚本），左上角返回箭头才是工程列表。
这样"打开 App → 改一行脚本 → 运行"是一条直线。

---

## 2. 目录结构

```
forge2d/
├── app/
│   ├── build.gradle.kts            # AGP 8.7.3 / Kotlin 2.0.21 / NDK 27 / CMake 3.22.1
│   ├── forge2d-debug.keystore      # debug 与 release 共用（统一签名）
│   └── src/main/
│       ├── cpp/
│       │   ├── CMakeLists.txt
│       │   ├── include/            # f2d_core/math/render/scene/physics/script/audio/engine/editor/json
│       │   └── src/                # 同名 .c（10 个）
│       ├── java/com/forge2d/studio/
│       │   ├── MainActivity.kt     # 入口：代码首页 + HighRefresh
│       │   ├── EditorActivity.kt   # 编辑器宿主（可带 EXTRA_PLAY 直接跑）
│       │   ├── engine/             # EngineHost / EngineView / NativeEngine
│       │   ├── art/Assets.kt       # 程序化生成的全部贴图与字体图集
│       │   ├── data/               # ProjectStore / Templates / AiClient
│       │   └── ui/                 # Theme / Common / CodeHome / CodeEditor / EditorScreen
│       │                           # TilemapPanel / AiSheet / ScriptEditorDialog / HomeScreen
│       └── res/
├── docs/
│   ├── ENGINE.md                   # 引擎内部实现细节
│   └── DEVELOPING.md               # 本文件
├── gradle/libs.versions.toml       # 版本目录（唯一版本来源）
└── .github/workflows/android.yml   # CI：构建 + 统一签名校验 + 产物上传
```

---

## 3. 构建

### 3.1 本地（命令行）

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_SDK_ROOT=/path/to/android-sdk     # platform 35 / build-tools 35.0.0
export FORGE2D_AI_KEY=sk-...                     # 可选，不填则 AI 面板需在应用内填 key

./gradlew :app:assembleDebug        # 调试包，17 MB 左右，3 个 ABI
./gradlew :app:assembleRelease      # 发布包，11 MB 左右
./gradlew :app:bundleRelease        # AAB
```

三件套版本必须对齐：**AGP 8.7.3 + Gradle 8.9 + JDK 17**。
NDK 固定 `27.0.12077973`（`ndkVersion` 写在 `app/build.gradle.kts`，CMake 用 `3.22.1`）。

### 3.2 版本目录

所有版本号只写在 `gradle/libs.versions.toml`，模块里用 `libs.xxx` 引用。
升级 Compose 只需要改 `composeBom` 一行。

### 3.3 CI（GitHub Actions）

`.github/workflows/android.yml` 在每次 push 到 `main` 时：

1. 装 JDK 17 + SDK 组件（platform-tools / platforms;android-35 / build-tools;35.0.0 / ndk;27.0.12077973 / cmake;3.22.1）；
2. 依次跑 `assembleDebug`、`assembleRelease`、`bundleRelease`；
3. 注入 `secrets.FORGE2D_AI_KEY` 与 `vars.FORGE2D_AI_BASE` / `vars.FORGE2D_AI_MODEL` 作为 `buildConfigField`；
4. **统一签名校验**：用 `apksigner verify --print-certs` 取 debug 与 release 的证书 SHA-256，不一致直接 `::error::` 失败；
5. 上传 `Forge2D-Studio-debug.apk` / `Forge2D-Studio-release.apk` / `Forge2D-Studio-release.aab`。

---

## 4. 引擎架构（GEN 3）

### 4.1 模块表

| 文件 | 行数量级 | 作用 |
|---|---|---|
| `f2d_core.c` | 270 | 日志环形缓冲、内存池、时间 |
| `f2d_math.c` | — | vec2 / mat3 / rect / 缓动 |
| `f2d_render.c` | 390 | 单 draw call 批处理（8192 四边形）、纹理槽、文字图集 |
| `f2d_scene.c` | 730 | 节点树、动画、粒子发射器、场景序列化 |
| `f2d_physics.c` | 280 | AABB + 圆、静态/动态/触发器、接触点、单向平台 |
| `f2d_script.c` | 1180 | ForgeScript 词法/语法/求值、事件分发 |
| `f2d_audio.c` | 175 | AAudio 混音，64 音源 |
| `f2d_json.c` | 270 | 无依赖 JSON 读写 |
| `f2d_engine.c` | 550 | 帧循环、相机、HUD、编辑器 gizmo、**3.2 运行时特效** |
| `f2d_editor.c` | 380 | 高亮 tokenizer、补全引擎、瓦片编辑内核 |
| `f2d_jni.c` | 620 | 唯一的 JNI 边界 |

固定容量（避免运行期 malloc）：节点 2048、粒子 3072、tween 96、脚本 256、纹理 256、批四边形 8192、接触点 256、音源 64。

### 4.2 帧循环

```
Choreographer/GLSurfaceView vsync
   └─ NativeEngine.nativeFrame(dt)
        dt = clamp(dt, 0, 0.1) * time_scale
        └─ playing ? [physics_step → scene_update → script_update → 接触事件 → 相机跟随/边界钳制]
                   : scene_update            （编辑态也让动画和粒子活着）
        └─ render: 天空渐变 → 网格(编辑态) → 按 z 排序的节点 → 粒子 → gizmo → 淡入淡出遮罩
        └─ 统计：draw calls / quads / nodes / fps
```

### 4.3 高刷新率（60 → 240 Hz）

- `HighRefresh.apply(activity)`：读 `display.supportedModes`，取最大 `refreshRate`，把它写进 `window.attributes.preferredDisplayModeId`。
- `HighRefresh.pinSurface(surface)`：API 30+ 调 `Surface.setFrameRate(hz, FIXED_SOURCE)`，把 GL surface 钉在这个频率。
- 渲染路径是纯 vsync 驱动 + `dt` 可变步长，所以 60/90/120/144/165/240 Hz 全部自适应；
  帧率上限只受 GPU 与批处理量影响，没有人为 60 帧节流。
- 实测口径：视口左上角 `FPS` 就是引擎滑动平均后的真实帧率。

### 4.4 3.2 新增运行时能力

| API（C） | 脚本动作 | 说明 |
|---|---|---|
| `f2d_engine_set_time_scale(v)` | `time_scale(0.35)` | 0–4 倍速，慢动作/子弹时间；`stop()` 与 `play()` 会复位成 1 |
| `f2d_engine_set_camera_bounds(x,y,w,h)` | `cam_bounds(0,0,1536,576)` | 相机钳制在世界矩形内，避免镜头拍到关卡外的空白 |
| `f2d_engine_clear_camera_bounds()` | `cam_free()` | 解除钳制 |
| `f2d_engine_fade(dur)` | `fade(0.45)` | 全屏黑场淡出（切场景/复活用） |
| `f2d_engine_shake(amp,dur)` | `shake(4, 0.2)` | 屏震，幅度按剩余时间平方衰减 |

此外渲染层默认给所有 `LABEL` 节点加了 1.6×scale 的软阴影（深色文字压在浅色背景上也清楚），
背景从纯色改成 18 段垂直渐变（由场景 `bg` 推出来），整体观感比 3.1 干净很多。

---

## 5. ForgeScript 完整参考

### 5.1 语法

```
var speed = 215          # 全局变量（字符串/数字）
on start { ... }         # 事件块，可多个
on update(dt) { ... }
on collide(other) { ... }   # other = 对方节点名
on touch(x, y) { ... }
if / else / while / return / break / continue
算术 + - * / 、比较 == != < <= > >= 、逻辑 and or not
```

### 5.2 内建只读变量

| 变量 | 含义 |
|---|---|
| `dt` | 本帧时间（秒，已乘 time_scale） |
| `time` | 累计运行时间 |
| `ix` `iy` | 虚拟摇杆轴，-1..1 |
| `cam_x` `cam_y` | 相机世界坐标 |
| `time_scale` | 当前时间缩放 |
| `x` `y` | 自身世界坐标 |
| `vx` `vy` | 自身速度 |
| `grounded` | 是否着地（1/0） |
| `rot` | 自身旋转角 |
| `self` | 自身节点名 |

### 5.3 动作

| 分组 | 调用 |
|---|---|
| 运动 | `move(dx,dy)` `setpos(x,y)` `push(vx,vy)` `impulse(vx,vy)` `getvx()` `getvy()` |
| 变换 | `scale(sx,sy)` `rotate(deg)` `tint("#ff3be0c0")` `alpha(a)` `visible(v)` `hide()` `show()` |
| 表现 | `emit(n)` `text("...")` `shake(amp,dur)` `fade(dur)` `time_scale(v)` |
| 场景 | `cam_bounds(x,y,w,h)` `cam_free()` `restart()` `goto_scene("Level2")` `spawn("Slime",x,y)` `destroy()` |
| 音频 | `play("coin")` `loop_sound("bgm")` |
| 调试 | `log("hi")` |

### 5.4 查询与数学

`find_x("Slime")` `find_y(...)` `find_tag_x("enemy")` `find_tag_y(...)` `tag_count("coin")`
`dist(ax,ay,bx,by)` `dist_to("Hero")` `action("jump")` `overlap("Goal")` `hits("Slime")`
`count("Coin")` `pressed("jump")` `axis(0)`

`rand(a,b)` `abs` `sin` `cos` `floor` `ceil` `round` `sqrt` `sign` `min` `max` `clamp(v,lo,hi)` `lerp(a,b,t)`

### 5.5 一个能跑的角色控制器

```fgs
var speed = 215
var jump_force = 660
var coyote = 0

on update(dt) {
  push(ix * speed, vy)

  if (grounded == 1) { coyote = 0.12 } else { coyote = coyote - dt }

  if (action("jump") == 1 && coyote > 0) {
    push(ix * speed, -jump_force)
    coyote = 0
    emit(6)
  }

  # 松开跳跃键 -> 截断上升速度，做出可变跳跃高度
  if (action("jump") == 0 && vy < -180) { push(0, -(vy * 0.55)) }

  if (y > 700) { fade(0.3) restart() }
}
```

---

## 5.5 编辑器页面结构（4.0）

```
MainActivity ── HomeScreen           项目列表 / 新建（模板选择）
      └─ EditorActivity ── StudioScreen
                            ├ TopBar   ☰ · 项目名 · 运行/保存/工程
                            ├ 页面 chip 条（横向滚动）
                            ├ Drawer   7 个页面入口 + 工程文件树（+新建）
                            └ 内容区
                                SCENE    引擎视口 + HUD + 工具轨 + 节点列表 + 选中条 + 摇杆
                                CODE     文件 chip 切换 + CodeEditor + AI + 保存/编译
                                ANIM     控制面板 + 透出引擎的实时预览
                                TILES    引擎视口 + 瓦片面板（画笔/矩形/填充/吸管/撤销）
                                FILES    文件树：新建/改名/删除/导出 ZIP
                                PACKAGE  工程统计 + 导出 + 构建信息 + 签名指纹
                                CONSOLE  引擎日志
```

**为什么引擎视图常驻**：`EngineView`（GLSurfaceView）挂在 `StudioScreen` 最底层的 `Box` 里，
所有页面画在它上一层。切换页面只换覆盖层，GL 上下文和 C 侧场景状态都不重建 ——
否则每次切页都会触发 `nativeInit` 把场景清空。

**指针路由**（`ScenePage.kt` 的 `SceneSurface`，单入口）：
`playing` → `nativeTouch(phase, nx, ny)`；`tileMode` → `screenToWorld` 后 `paintAt`；
否则 → `nativePick` 选中 / 拖动 `nudgeSelected`。

**文件读写**：`ProjectStore` 全部走 `canonicalPath` 前缀校验，禁止 `../` 越出工程目录；
`starterFor(name)` 按后缀给初始内容（`.fgs` 给带 `on start` 的脚本骨架）。

---

## 6. 瓦片地图页

从编辑器右上角瓦片图标或顶栏 `TILE` 进入，也可以从菜单"瓦片地图页"进。

**内置图集（8×8 = 64 格，索引 1 基）**

| 索引 | 内容 | 索引 | 内容 |
|---|---|---|---|
| 1 | 草 | 7 | 单向平台 |
| 2 | 泥 | 8 | 尖刺 |
| 3 | 石 | 9 | 梯子 |
| 4 | 砖 | 10 | 木箱 |
| 5 | 水 | 11 | 火把 |
| 6 | 岩浆 | 12 | 冰 |

**工具**：画笔（拖动连续落笔）、矩形、填充（4 邻域，显式栈，不递归爆栈）、吸管、撤销（24 步）。

**自己上传图集**：`导入 PNG` → 系统相册选择 → 按 `tilePx = 32` 切格 →
贴图以 `user_<base36>` 名字上传进纹理槽，并调用 `nativeTileSetup` 重建 palette。
图集列数由 `bitmap.width / 32` 自动推出，palette 直接画 Bitmap 的 `srcOffset/srcSize` 切片，
`FilterQuality.None` 保证像素不糊。

**坐标换算**：屏幕点 → `nativeWorldToScreen` 反解 → `f2d_tile_world_to_cell` → 写格子。
一次往返的 `nativePaintWorld(id, wx, wy, tile)` 专门给拖动落笔用，避免每格两次 JNI。

**画布尺寸**：`nativeTileResize` 保留重叠区、其余零填充，并重建 body 尺寸，方便中途扩图。

---

## 7. 代码编辑器（补全与高亮都在 C 里）

- `nativeHighlight(src)` → `int[]`，每 3 个一组 `(start_byte, len_byte, kind)`，
  kind：1 关键字 / 2 内建 / 3 字符串 / 4 数字 / 5 注释 / 6 事件名（`on` 之后的 start/update/collide/touch）。
  支持 `#` 与 `//` 注释、`"` `'` 字符串与转义。
- `nativeComplete(src, caretByte, kindOut)` → `String[]`（NUL 分隔解包），优先级：
  用户 `var/let` 变量 → 内建函数 → 关键字 → 若前一个 token 是 `on` 再补事件名。前缀匹配，大小写不敏感。
- **偏移陷阱**：C 用 UTF-8 字节，Kotlin 用 UTF-16 char。`CodeEditor.kt` 里的 `byteMap()` 建
  字节↔字符映射表 + 二分查表，中文注释不会让高亮串位。

补全条是横向可滚的 chip 条，点击用新词替换当前 token；词性用颜色区分（关键字砖红、内建墨绿、字符串土黄、数字靛蓝）。

---

## 8. AI 面板

- 端点：任意 **OpenAI 兼容** `/chat/completions`。默认
  `https://discovery-api.intern-ai.org.cn/v1`，模型 `deepseek-v4.1-flash-1017`。
- Key 三种来源：`FORGE2D_AI_KEY` 环境变量（构建期烧进 `BuildConfig`）、应用内 AI 设置、SharedPreferences 持久化。
- 系统提示词里内嵌完整 ForgeScript 语法，并要求"只输出代码、不要解释"，返回后 `stripFences()` 去掉 Markdown 围栏。
- 快捷动作：敌人 AI / 道具拾取 / 弹幕模式 / 解释代码 / 优化代码；结果可复制或直接插入编辑器。

> 安全边界：Key 会编进 APK，属于个人工具；对外分发请改成自建后端代理。

---

## 9. 场景文件格式

工程目录：`<files>/projects/<id>/`，内含 `scene.json`、`scenes/<Name>.json`、`<script>.fgs`、`meta.json`。

```json
{
  "name": "Level1", "bg": "#ff070a10", "gravity": [0, 1800],
  "nodes": [{
    "id": 2, "name": "Hero", "parent": 0, "kind": 1, "tag": "player",
    "x": 112, "y": 400, "sx": 1, "sy": 1, "rot": 0, "w": 32, "h": 44,
    "ax": 0.5, "ay": 0.5, "tint": "#ffffffff", "visible": true, "z": 20,
    "tex": "actors", "flipX": false, "flipY": false,
    "uv": [0, 0, 0.25, 0.25],
    "anim": {"mode": 1, "frames": 3, "fps": 10, "playing": true, "loop": true, "pingpong": false},
    "body": {"on": true, "type": 2, "shape": 0, "hw": 13, "hh": 21, "vx": 0, "vy": 0,
             "grav": 1, "rest": 0, "fric": 0.35, "layer": 1, "mask": 1, "oneWay": false},
    "tm": {"cols": 48, "rows": 18, "tile": 32, "setCols": 8, "setRows": 8, "tiles": []},
    "em": {"rate": 0, "life": 1, "spdMin": 40, "spdMax": 120, "spread": 3.14, "angle": -1.57,
           "sizeMin": 3, "sizeMax": 6, "gx": 0, "gy": 200, "playing": false},
    "script": "player.fgs"
  }]
}
```

- `kind`：0 EMPTY / 1 SPRITE / 2 LABEL / 3 TILEMAP / 4 PARTICLES
- `body.type`：0 NONE / 1 STATIC / 2 DYNAMIC / 3 TRIGGER；`shape`：0 BOX / 1 CIRCLE
- 瓦片索引 1 基，`li = tile - 1`，`sx = li % setCols`，`sy = (li / setCols) % setRows`

---

## 10. 签名与产物

- `app/forge2d-debug.keystore`，alias / storepass / keypass 全部 `forge2d`，
  **debug 与 release 共用这一张证书** —— 同一台机器上 debug 包可以直接覆盖安装 release 包。
- CI 用 `apksigner verify --print-certs` 取两个包的 SHA-256 做一致性校验，不一致构建立刻失败。
- 产物体积：debug ≈ 17 MB（3 ABI + 调试符号），release ≈ **1.5 MB**（R8 全量 shrink + `shrinkResources`，
  `material-icons-extended` 里没用到的图标会被删掉；`-keep class com.forge2d.studio.**` 保证 JNI 符号与类名不被改写）。

---

## 11. 排错

| 症状 | 处理 |
|---|---|
| `Failed to find package 'tools'` | 不要用 `setup-android` action，手动把 `cmdline-tools/*/bin` 加进 PATH，再用 `sdkmanager` 装组件 |
| Gradle 卡在 `registry.bin.lock` / `journal-1.lock` | 杀掉 GradleMain / GradleDaemon / KotlinCompileDaemon，删 `~/.gradle/daemon/8.9/*.lock` 与 `~/.gradle/caches/journal-1/*.lock` |
| 中文注释导致高亮错位 | 检查 `byteMap()` 是否被绕过（直接用 char 偏移传给 native） |
| 补全条不出现 | `EngineHost.onGl` 在引擎未就绪时返回 null，`CodeEditor` 会退回直接调 native |
| 场景切换后编辑器保存串场景 | `EditorState.activeScene` 决定写 `scene.json` 还是 `scenes/<Name>.json` |
| 相机拍到关卡外 | 在关卡脚本 `on start` 里调 `cam_bounds(0, 0, cols*32, rows*32)` |

---

## 12. 版本历史

| 版本 | 关键变化 |
|---|---|
| 4.0.0 | **UI 全量重做**：`HomeScreen`（建项目即进编辑器）+ `StudioScreen`（顶栏 / 模态侧边栏 / 页面路由 / 状态条）+ 6 个独立页面（场景 · 代码 · 动画 · 瓦片 · 文件 · 打包 · 控制台）；侧边栏递归列出工程全部文件并按目录分组，支持**任意后缀**新建、改名、删除；新增 `ProjectStore` 通用文件 API（`listFiles/readFile/writeFile/createFile/deleteFile/renameFile/exportZip`）；新增动画页（图集 4×4 点选 + 帧数/fps/循环/乒乓 + 透出引擎的实时预览）与 JNI `nativeSetAnim/nativePlayAnim`；打包页（工程 ZIP 导出 / 场景 JSON 复制 / 运行时读签名 SHA-256）；引擎渲染视图常驻，切页面不重建 GL 上下文 |
| 3.0.0 | 首个可用版本：C 引擎 9 模块 + Compose 编辑器 + CI 出包 |
| 3.1.0 | 瓦片地图页、C 侧高亮/补全、AI 面板、三关示例游戏、统一签名校验 |
| 3.3.0 | 系统层转浅色（窗口/状态栏/导航栏 + 深色图标）、release 开 R8 与资源压缩（11 MB → 1.5 MB）、C 侧 -O3 + gc-sections、空白模板改为完整起步工程、资源面板可视化（图集缩略图 / 精灵格点选 / 相册贴图）、`nativeSetSprite` |
| 3.2.0 | 浅色 low-glare 设计体系、代码直进首页、240 Hz 高刷、时间缩放 / 相机边界 / 淡出 / 文字阴影、相机钳制、version catalog、AAB 产物、本文档 |