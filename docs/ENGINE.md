# Forge2D 引擎内部（Gen 3 · Obsidian）

这份文档写给要改引擎的人。目标：任何一个模块都能在半小时内看懂、单独替换。

## 0. 设计约束

| 约束 | 原因 |
|---|---|
| 纯 C11，零第三方依赖 | 交叉编译到三 ABI 只需 NDK 自带的 clang，CI 不会因为拉库失败 |
| 不用 C++ / 不用 STL / 不用异常 | 嵌入式风格：所有内存静态预分配，无 malloc 抖动 |
| 全部状态可序列化成一段 JSON | Kotlin 侧是唯一编辑者，引擎是纯函数式的「解析 → 模拟 → 序列化」 |
| GL 调用只出现在 `f2d_render.c` | 换后端（Vulkan / 软件光栅）只需替换这一个文件 |
| JNI 只出现在 `f2d_jni.c` | 上层看不到任何 C 结构体 |

容量上限（编译期常量，改大只是内存）：

```
节点 2048 · 粒子 3072 · 补间 96 · 脚本 256 · 纹理 256 · 批四边形 8192 · 接触点 256 · 音源 64
```

## 1. 帧循环

```
f2d_engine_frame(dt)            // 由 GLSurfaceView.RENDERMODE_CONTINUOUSLY 驱动
├─ dt 钳制 (0, 0.1]，平滑 fps
├─ if (playing)
│   ├─ f2d_physics_step(scene, dt)     // 积分 → 瓦片解算 → 窄相 → 接触表
│   ├─ f2d_scene_update(scene, dt)     // 动画帧、粒子、补间、子节点 world matrix 重算
│   ├─ f2d_script_update(scene, dt)    // 每个挂脚本的节点跑 on update
│   ├─ 接触事件 → f2d_script_event(EVT_COLLIDE, 对方名)
│   └─ 相机跟随（指数平滑 1 - e^(-6dt)，与帧率无关）
├─ else f2d_scene_update(...)          // 编辑态也让动画/粒子活着，方便预览
├─ 收集 DrawItem[]（按 z 排序，最后才排序，避免每帧 sort 稳定开销集中在一次）
├─ f2d_render_begin(fb, cam, zoom) → 网格 → 玩家 → gizmo → f2d_render_flush()
└─ 统计写入 E.stats（fps / draw / quad / node / contact / script）
```

**为什么先物理再脚本**：脚本要读到本帧最新的 `grounded`，否则跳一次会连续触发。

## 2. 渲染层

- 一个 `GL_STREAM_DRAW` VBO + 一个 8192 四边形的顶点数组，每帧 `glBufferSubData` 一次。
- 顶点格式 6 × f32：`x y u v r g b a`（颜色已预乘 alpha，混合 `GL_ONE, GL_ONE_MINUS_SRC_ALPHA`）。
- 每批 = 一个纹理 + 一个 scissor 状态；纹理切换就 `flush()`，所以绘制顺序里把同图集的节点聚在一起很值得。
- 纹理用**名字**登记（`f2d_tex_register(name, gl_id, w, h)`），`f2d_tex_lookup(name)` 取 id。
  这样 JSON 里存 `"tex":"actors"`，跨进程/跨 GL 上下文都成立——纹理 id 是会变的，名字不会。
- 字体：一张 16 × 6 的等宽位图（`F2D_FONT_COLS/ROWS`），`f2d_render_text` 按 UV 切格，支持换行与 scale。
- 坐标：**y 向下**，正交投影 `Mat4 ortho(0, w, h, 0)`，相机平移取负。所有物理/UI 命中测试共用这一套。

## 3. 场景图

```c
typedef struct Node {
    bool alive; char name[32]; char tag[24];
    int kind, parent, first_child, next_sibling;
    Vec2 pos, scale, anchor, size, uv;
    float rot; int z; bool visible, flip_x, flip_y;
    Color tint; int tex, font_tex;
    Anim anim; char text[192]; float font_scale; int align;
    Body body; Tilemap tm; Emitter em; int script;
} Node;
```

- 节点池是数组 + `alive` 标记，**id 即下标**，删除不移动内存，所以 id 稳定、父子指针用下标存。
- `first_child / next_sibling` 是左孩子右兄弟树，遍历无递归、无分配。
- `f2d_node_world_matrix(n)` 沿 parent 链累乘（带环检测），只在需要时算，一帧内缓存到节点。
- 拾取 `f2d_scene_pick(x, y)` 从**后往前**（高 z 优先）做逆变换 + 包围盒测试。

## 4. 物理

| 阶段 | 做什么 |
|---|---|
| 积分 | 半隐式欧拉；`body.gravity` 是重力倍率，`0` = 不受重力（俯视 RPG 就是这么做的） |
| 瓦片解算 | 按 AABB 覆盖的格子逐轴分离，解决「先 X 后 Y」的抖动；单向平台只在「下落且上一帧底在平台之上」时才挡 |
| 窄相 | AABB / 圆，两两 O(n²) 但先做轴对齐早退；`layer / mask` 位掩码过滤 |
| 单向平台 | `one_way` 标记，从下往上穿，从上往下站 |
| 传感器 | `type == 3` 只产生接触事件，不产生分离冲量 |
| raycast | `f2d_physics_raycast(from, to, mask, &hit)`，DDA 走格子 |

接触表 `g_contacts[256]` 每帧重建，`f2d_physics_contact(i, &a, &b)` 读出后由 engine 派发脚本事件。
`grounded` 在分离阶段判定：本帧 Y 方向有「从上方压住」的接触即为真。

## 5. ForgeScript

三阶段：**Lexer → Parser（AST，Arena 分配）→ 树遍历求值**。

- 语法：`on <event> (params) { ... }`，语句 = `var/let`、赋值、`if/else`、`while`、`return`、`break/continue`、表达式语句。
- 类型：只有 `number` / `string` / `nil`，算术自动转 number。
- 编译产物 `Program` 内嵌一个 `Arena`，重编译时整个 arena 一起丢弃，**不泄漏**。
- 求值环境：`Env { Node* n; Scene* s; float dt; }`，未定义变量走「内建变量表 → 全局变量表 → nil」。
- 错误：`f2d_script_compile` 返回索引，`f2d_script_error(idx)` 返回 `"line 12: expected ')'`, 编辑器直接贴到控制台。
- 事件：`EVT_START / EVT_UPDATE / EVT_COLLIDE / EVT_TOUCH`，`collide` 的 `other` 传对方节点名。

性能：单脚本 update 走的是 switch 派发 + 直接指针，实测空脚本 2048 节点约 0.4 ms（arm64 中端机）。
超过这个量级应该把热点逻辑挪进 C，而不是优化解释器。

## 6. 音频

- `AAudioStream`，`AAUDIO_PERFORMANCE_MODE_LOW_LATENCY`，48 kHz / 立体声 / float。
- 回调里对 16 个 voice 做线性插值重采样 + 简单等功率声像，voice 用无锁「先写后发布」的方式领取。
- 音源是 PCM（编辑器里由 `Assets.kt` 用正弦/噪声/包络算出来的），注册成 `snd id -> pcm`。
- **任何一步失败（无 AAudio、设备被占用）都降级为静音**，绝不让游戏因为没声音而崩。

## 7. 线程模型

```
┌ UI 线程（Compose）───────────────┐        ┌ GL 线程 ─────────────────────┐
│ EditorState.mutate()             │        │ f2d_engine_frame(dt) 每帧    │
│   └─ EngineHost.onGl { ... } ────┼─queue─▶│ 所有 native* 调用在这里串行   │
│      CountDownLatch 等待 3s      │◀───────┤ 返回结果                      │
└──────────────────────────────────┘        └──────────────────────────────┘
```

- **所有** native 调用都从 `EngineHost.onGl {}` 走，保证不会和渲染循环抢同一个 `E`。
- 唯一的例外是 `nativeFrame / nativeResize`，它们本来就只在 GL 线程被调用。
- `EngineHost.onGl` 在 GL 线程内部调用时**直接执行**（防死锁）。
- 资产上传只在 `onSurfaceCreated` 里做一次；GL 上下文重建时 `assetsLoaded` 复位重新上传。

## 8. 扩展点

| 想加什么 | 改哪里 |
|---|---|
| 新图元 / 新 shader | `f2d_render.c`（`flush` 前加 draw path） |
| 新物理形状（胶囊/多边形） | `f2d_physics.c` 的窄相 + `Body.shape` 新枚举 |
| 新脚本内建函数 | `f2d_script.c` 的 `call_native` + `ScriptEditorDialog` 的 API 面板 |
| 新节点类型 | `NodeKind` 枚举 + `f2d_engine.c` 的绘制分支 + `Templates.kt` |
| 新模板 | `Templates.kt` 加一个 `Template(...)` 和对应构造函数 |
| 导出游戏 | 目前没做「打包成独立 APK」，最省事的做法是把 `EditorActivity` 换成 `GameActivity`（只留 `EngineView` + 播放），scene 从 assets 读 |
---

## 附录 · 3.2 增量（Obsidian 收尾）

### A.1 `f2d_editor.c`（编辑器服务，纯 C）

| 函数 | 复杂度 | 说明 |
|---|---|---|
| `f2d_editor_highlight` | O(n) | 手写 tokenizer，输出 `(startByte, lenByte, kind)` 扁平三元组；kind 1 关键字 / 2 内建 / 3 字符串 / 4 数字 / 5 注释 / 6 事件名 |
| `f2d_editor_complete` | O(n + m) | 先扫 `var/let` 收集用户变量，再按前缀匹配 变量 → 内建 → 关键字 → `on` 后事件；返回 NUL 分隔 packed 名 |
| `f2d_editor_word_at` | O(n) | 取光标处标识符 |
| `f2d_tile_set/get/fill/rect/resize/count_nonzero/world_to_cell` | — | fill 用堆上显式栈做 4 邻域填充；resize 保留重叠区并零填充 |

**为什么放在 C**：高亮每键一次、补全每次光标移动一次、画笔拖动每帧一次。放进 Kotlin 会持续分配字符串，
放进 C 只有一次 JNI 往返 + 一个静态缓冲（`static int buf[4096*3]`）。

### A.2 渲染补充

- 天空：`f2d_engine_frame` 在 `f2d_render_begin` 之后画 18 条竖直色带，颜色由 `scene.bg` 向暗侧插值，
  一次 draw 循环内完成，不额外分配。
- 文字阴影：`LABEL` 先画一层 `alpha*0.55` 的黑字，偏移 `1.6 * fontScale`，再画正文。
- 转场：`fade_alpha` 从 1 衰减到 0，最后以全屏四边形叠在场景之上。

### A.3 高刷链路

```
MainActivity.HighRefresh.apply(activity)
   display.supportedModes -> max refreshRate -> window.attributes.preferredDisplayModeId
EngineView (API 30+)
   holder.addCallback -> HighRefresh.pinSurface(holder.surface)
   surface.setFrameRate(hz, FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
ForgeRenderer.onDrawFrame
   dt = (now - last) / 1e9; clamp(0, 0.1); nativeFrame(dt)
```

引擎内部对 dt 没有任何"假设 60 帧"的常量：物理步进、动画、粒子、缓动全部按秒计。

### A.4 编辑器与场景的边界

`EditorState.activeScene` 是唯一真相：等于 `"Main"` 时保存写 `scene.json`，否则写 `scenes/<Name>.json`；
`mainSceneJson` 缓存主场景内容，切回 `Main` 时直接用它，避免把子场景内容覆盖进主场景。
