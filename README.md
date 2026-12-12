# Forge2D Studio

**手机上的 2D 游戏引擎编辑器。** 引擎自研（第三代 · *Obsidian*），内核纯 C11，编辑器是 Kotlin + Jetpack Compose，
整套东西在 Android 手机上用 CMake / NDK / AGP / Gradle 直接构建，不依赖任何游戏框架、不依赖任何二进制素材。

> 这不是一个游戏，是一个**做游戏的工作台**：新建工程 → 摆节点 → 写 ForgeScript → 按 ▶ 直接在这台手机上跑。

| | |
|---|---|
| 引擎版本 | `4.0.0` · codename **Obsidian** |
| 内核 | C11，零第三方依赖，9 个模块 / ~4.8k 行 |
| 编辑器 | Kotlin 2.0 + Compose（Material3，浅色 low-glare 主题），~5.0k 行 · 6 个独立页面 |
| 渲染 | OpenGL ES 3.0，单 VBO 批渲染，预乘 alpha，天空渐变 + 文字软阴影 |
| 帧率 | vsync 可变步长，**60 / 90 / 120 / 144 / 165 / 240 Hz 自适应**（`Surface.setFrameRate` + 最高显示模式） |
| 物理 | AABB / 圆体、瓦片地图、单向平台、触发器 |
| 脚本 | ForgeScript（树遍历解释器，热编译，错误行号回传） |
| 编辑器服务 | 语法高亮 / 代码补全 / 瓦片绘制 **用 C 写**（`f2d_editor.c`） |
| AI | 内置 OpenAI 兼容对话，生成脚本 / 解释报错，可直接插入编辑器 |
| 音频 | AAudio 低延迟，16 voice 软件混音，失败自动降级静音 |
| 体积 | release **1.5 MB**（R8 + 资源压缩，`-keep com.forge2d.studio.**` 保住 JNI 绑定） |
| 最低系统 | Android 8.0（API 26），arm64-v8a / armeabi-v7a / x86_64 |

---

## 1. 它能做什么

- **建项目即进编辑器**：选模板 → 立刻进入工作台，引擎渲染视图常驻（切页面不重建 GL 上下文）。
- **侧边栏 = 工程文件树**：左上角 ☰ 拉出抽屉，上半是 7 个页面入口，下半是当前工程**全部文件**（递归、按目录分组、显示体积），点文件直接进代码页；「+ 新建」可以建**任意后缀**（`.fgs` / `.json` / `.md` / `.csv` / 无后缀…）并自己写子目录路径。
- **空白工程 = 起步工程**：不是空场景，而是地面瓦片 + 主角（物理 + 控制器脚本）+ 金币 + HUD + 相机边界，外加 `player.fgs / coin.fgs / world.fgs / guide.fgs` 四个基础文件，`guide.fgs` 是一份注释版语法速查。
- **动画页（专门一页）**：左边控制面板、右边是**透出的实时引擎画面**——选节点 → 点 4×4 actors 图集格子 → 扫帧数 / fps → 开循环 / 乒乓 → 应用，画面上立刻开始播。
- **浅色 low-glare 主题**：暖白纸面 + 墨灰字 + 单一深青强调色，长时间看代码不刺眼；代码高亮配色也换成日间色板。
- **一套完整示例游戏**「黑曜石行动」：三关平台跳跃，瓦片关卡 + 金币 + 史莱姆 + 通关自动切场景，新建即可玩。
- **另外三套模板**：平台跳跃（重力/瓦片/敌人/相机跟随）、俯视 RPG（八向移动/NPC/宝箱/触发区）、弹幕射击（对象模板生成/自动开火/粒子）。
- **场景图编辑**：层级树、父子变换、拖拽移动、点选拾取、显隐、旋转缩放、z 序。
- **游戏视图即编辑器视图**：同一个 GLSurfaceView，编辑态画网格 + 选中框，播放态跑物理和脚本，一键切换。
- **打包页（专门一页）**：工程规模统计、一键导出**整个工程 ZIP**（SAF 选路径）、复制当前场景 JSON、包名 / 版本 / ABI / 工具链、运行时读取的**签名证书 SHA-256**。
- **瓦片地图页**：专门的一页 —— 画笔 / 矩形 / 填充 / 吸管 / 撤销，调色板直接从图集切格子，可改画布行列，可**导入自己的 PNG 图集**（按 32px 自动切分），落笔直接写进 C 侧 tilemap。
- **文件页**：完整文件树，单文件可改名 / 删除，全部可导出；任意后缀都能建。
- **代码编辑器**：顶部文件 chip 横向切换、等宽 + 语法高亮 + **代码补全**（补全和高亮都是 C 算的，逐键不卡），保存即编译，编译错误带行号写进控制台；右侧常驻 API 速查。
- **AI 助手**：内置对话式生成，快捷提示「敌人 AI / 道具拾取 / 弹幕 / 解释代码 / 优化代码」，结果一键插入脚本；端点和 Key 在 App 内可改，只存本机。
- **运行时特效**：`time_scale` 慢动作、`cam_bounds` 相机边界、`fade` 黑场转场、`shake` 屏震，全部一行脚本调用。
- **零资产启动**：字体、角色、瓦片、音效全部在运行时程序化生成（`art/Assets.kt`），所以 APK 里没有一张图片、没有一个 wav。
- **工程是纯文本**：`scene.json` + `scripts/*.fgs`，可以直接 `adb pull` 出来 diff，也能进 Git。

---

## 2. 目录结构

```
forge2d/
├─ app/
│  ├─ build.gradle.kts            # AGP 8.7.3 / compileSdk 35 / NDK 27 / CMake 3.22.1
│  ├─ forge2d-debug.keystore      # 演示用固定签名（让 CI 产物可覆盖安装）
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ cpp/                     # ── 引擎内核（纯 C11）──
│     │  ├─ CMakeLists.txt
│     │  ├─ include/
│     │  │  ├─ f2d_math.h         # Vec2 / Color / Mat3 仿射 / Mat4 正交 / 缓动
│     │  │  ├─ f2d_core.h         # 环形日志、StrBuf、Arena、哈希
│     │  │  ├─ f2d_json.h         # 递归下降 JSON
│     │  │  ├─ f2d_scene.h        # 节点池 / 粒子 / tween / 瓦片地图 / 序列化
│     │  │  ├─ f2d_render.h       # GLES3 批渲染 + 纹理名注册表 + 图元
│     │  │  ├─ f2d_physics.h      # 积分 / 分离 / 单向平台 / 触发 / raycast
│     │  │  ├─ f2d_audio.h        # AAudio 混音器
│     │  │  ├─ f2d_script.h       # ForgeScript 编译器 + VM
│     │  │  └─ f2d_engine.h       # 引擎门面（对外唯一入口）
│     │  └─ src/                  # 与上面一一对应的 .c，外加 f2d_jni.c
│     └─ java/com/forge2d/studio/
│        ├─ MainActivity.kt       # 竖屏：工程首页
│        ├─ EditorActivity.kt     # 横屏：编辑器
│        ├─ engine/
│     │  ├─ NativeEngine.kt       # 全部 external fun（唯一 JNI 声明处）
│     │  └─ EngineHost.kt         # GLSurfaceView + GL 线程任务队列
│        ├─ art/Assets.kt         # 程序化生成图集与音效，上传成 GL 纹理
│        ├─ data/AiClient.kt      # OpenAI 兼容 /chat/completions 客户端
│        ├─ data/
│     │  ├─ ProjectStore.kt       # 工程落盘（filesDir/projects/<id>/…）
│     │  └─ Templates.kt          # 三套模板的 scene.json + 脚本
│        └─ ui/
│           ├─ Theme.kt Common.kt # 暗色工业风设计系统
│           ├─ HomeScreen.kt      # 工程列表 / 新建 / 删除
│           ├─ EditorScreen.kt    # 顶栏 + 图标 Rail + 视口 + 右侧面板
│           ├─ EditorState.kt     # 编辑器状态（唯一 native 调用编排层）
│           ├─ TilemapPanel.kt    # 瓦片地图页（工具 / 调色板 / 画布 / 导入）
│           ├─ CodeEditor.kt      # 高亮 + 补全（调 C）
│           ├─ AiSheet.kt         # AI 面板与设置
│           └─ ScriptEditorDialog.kt
├─ .github/workflows/android.yml  # CI：装 SDK/NDK → 构建 debug+release → 传 artifact
├─ gradle/wrapper/                # Gradle 8.9
└─ docs/ENGINE.md                 # 引擎内部实现细节
```

**分层原则**：Compose 只碰 `EditorState`；`EditorState` 只碰 `NativeEngine`；`NativeEngine` 只被 `f2d_jni.c` 实现；
C 侧唯一的输入输出是 **scene JSON** 字符串。所以「重置引擎状态」= 重新解析一次 JSON，没有隐藏状态。

---

## 3. 构建

### 3.1 在手机上（Termux，不走 CI）

```bash
pkg install openjdk-17 gradle android-sdk cmake ninja clang
sdkmanager "platforms;android-35" "build-tools;35.0.0" "ndk;27.0.12077973" "cmake;3.22.1"
cd forge2d
echo "sdk.dir=$HOME/../usr/opt/android-sdk" > local.properties   # 指向你的 SDK
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3.2 在电脑上

前置：JDK 17、Android SDK（platform 35 + build-tools 35 + **NDK 27.0.12077973** + CMake 3.22.1）。

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
./gradlew assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # → app/build/outputs/apk/release/app-release.apk
```

### 3.3 GitHub Actions（推荐）

推送到 `main` 或手动 `Run workflow`，CI 会：装 JDK 17 → 装 SDK/NDK/CMake → `assembleDebug assembleRelease` →
把两个 APK 传到 **Artifacts → forge2d-apk**。打 `v*` 标签还会自动发 Release 附 APK。

```bash
git tag v3.3.0 && git push origin v3.3.0
```

---

## 4. 上手 5 分钟

1. 打开 App → **+ 新建工程** → 选「平台跳跃」→ 创建。
2. 进入编辑器：左侧 Rail 依次是 **层级 / 属性 / 资源 / 控制台 / 脚本**。
3. 视口里点角色 → 右侧属性改 `X / Y / W / H`，或在视口里直接拖动。
4. 右上 **▶** 开跑：左下虚拟摇杆移动，右下 `JUMP` 跳。再点一次 **■** 回到编辑态。
5. 脚本页点开 `player.fgs` 改数值 → 保存 → 再 ▶ 立刻生效。
6. 返回键自动保存，工程文件在 `Android/data/com.forge2d.studio/files/projects/<id>/`。

### 编辑器快捷键位（横屏）

| 位置 | 作用 |
|---|---|
| 顶栏 ▶ / ■ | 播放 / 停止（停止时自动 restart 回编辑快照） |
| 顶栏 网格 / 适配 / 保存 | 网格 32px、视口缩放到 100%、立即落盘 |
| 视口拖拽 | 移动选中节点（编辑态） |
| 视口双指 | 缩放 |
| 左下摇杆 | 播放态输入轴 `ix / iy` |
| 右下 JUMP / FIRE | 播放态 `action("jump") / action("fire")` |

---

## 5. ForgeScript 速查

> 完整语言参考、瓦片工作流、AI 配置、排错表都在 **[docs/DEVELOPING.md](docs/DEVELOPING.md)**。

脚本是**事件块 + 语句**的小语言，编译成 AST 后按树遍历求值，无 GC 压力。

```fgs
# player.fgs
on start {
  log("player online")
}

on update(dt) {
  vx = ix * 220
  if (action("jump")) {
    if (grounded) {
      push(vx, -620)
      play("jump")
      emit(6)
    }
  }
}

on collide(other) {
  if (other == "Slime") {
    push(-vx * 1.2, -260)
    play("hit")
  }
  if (other == "Coin") {
    play("coin")
    destroy()
  }
}

on touch(tx, ty) {
  log("tapped")
}
```

**内建变量**：`x y vx vy grounded ix iy dt time cam_x cam_y self rot`
**动作**：`push impulse move setpos scale rotate tint alpha visible show hide text emit spawn destroy play loop_sound restart goto_scene`
**世界查询**：`find_x find_y dist_to dist tag_count action overlap`
**数学**：`rand abs sin cos floor ceil round sqrt min max clamp sign`

完整语义见 [docs/ENGINE.md](docs/ENGINE.md)。

---

## 6. 场景 JSON（唯一的状态格式）

```json
{
  "name": "Main",
  "bg": "#ff0a0c12",
  "gravity": [0, 1800],
  "nodes": [
    {
      "id": 1, "name": "Hero", "parent": -1, "kind": 1, "tag": "player",
      "x": 120, "y": 300, "sx": 1, "sy": 1, "rot": 0, "w": 28, "h": 34,
      "ax": 0.5, "ay": 0.5, "tint": "#ffffffff", "visible": true, "z": 0,
      "tex": "actors", "uv": [0, 0, 0.125, 0.5],
      "anim": { "mode": 0, "frames": 4, "fps": 8, "playing": true, "loop": true, "pingpong": false },
      "text": "", "fontScale": 1, "align": 0,
      "body": { "on": true, "type": 1, "shape": 0, "hw": 14, "hh": 17,
                "vx": 0, "vy": 0, "grav": 1, "rest": 0, "fric": 0.9,
                "layer": 1, "mask": 4294967295, "oneWay": false },
      "tm": { "cols": 0, "rows": 0, "tile": 32, "tiles": [] },
      "em": { "rate": 0, "life": 1, "spdMin": 0, "spdMax": 0, "spread": 0, "angle": 0,
              "sizeMin": 2, "sizeMax": 4, "gx": 0, "gy": 0, "playing": false },
      "script": "player.fgs"
    }
  ]
}
```

节点 `kind`：`0` 空节点 / `1` 精灵 / `2` 文本 / `3` 瓦片地图 / `4` 粒子发射器 / `5` 触发器。
`body.type`：`0` 静态 / `1` 动态 / `2` 运动学 / `3` 传感器；`body.shape`：`0` AABB / `1` 圆。
`tm` 是瓦片地图（`tiles` 长度 = `cols × rows`，`0` 表示空，`1..12` 对应内置瓦片图集），
`em` 是粒子发射器。这就是引擎的**全部**持久化状态——没有隐藏字段。

---

## 6.5 签名

debug 和 release **用同一个 keystore**（`app/forge2d-debug.keystore`，别名/密码都是 `forge2d`），
所以两个 APK 可以互相覆盖安装，CI 里还有一步 `Verify unified signing` 会比对两包的证书 SHA-256，
不一致直接 fail。要上架，换掉这个 keystore 即可，其它配置不用动。

## 7. 已知边界（诚实说明）

- 引擎是**2D**的，没有 3D 管线、没有骨骼动画、没有光照贴图；精灵动画按帧格切片。
- 脚本是解释执行，热点逻辑（上千实体同屏）会先撞物理分离的 O(n²)，再撞解释器。
- 音频只有软件混音 + 单声道 PCM 源，没做流式音乐（BGM 请用短循环片段）。
- 演示 keystore 写在仓库里，方便 CI 产出可覆盖安装的 APK；**上架请换成你自己的签名**。
- 编辑器没有撤销栈（`Ctrl+Z` 那条线还没做），改动请靠 Git 或「保存前看一眼」。

---

## 8. License

MIT。