# 达芬奇镇 · Da Vinci Town Spatial（PICO OS 6 原生空间应用）

> **「先看，再量，再记，再问，然后——飞。」**
>
> 一座总在“碰巧”发生怪事的托斯卡纳小镇。跟随本地向导切科（Cecco），在 PICO OS 6 全空间（`DefaultStage`）中亲历 **序章（新手教程）+ 五个主题章节 + 终章**，通过观察、测量、镜像解密与机关互动，最终转动六枚联动圆盘，敲响正午的钟。

本项目是由原生 Three.js 网页版《达芬奇镇》完整重构移植而来的 **PICO Spatial SDK 6.2.8（Android / Kotlin + Spatial ECS + SpatialUI）** 原生 3D 空间应用——**无 WebView、无 Three.js 残留**，所有 3D 场景、机关动画、实时合成音效与 SpatialUI 交互界面均由 Kotlin 与 PICO Spatial 引擎原生驱动。

---

## 演示视频

仓库内置了在 **PICO Emulator 6.2.1** 上录制的 1 分钟实机 6DoF 空间运镜演示视频：

- 实机录屏：[demo_60s.mp4](./demo_60s.mp4)（MP4，约 62 秒，含 360° 环顾、仰视钟楼与空间侧移）

---

## 核心特性

- **全 7 章完整 3D 空间重建**：完整还原序章广场与挂画回廊、河边庭院与螺旋抽水机、岩洞蓝湖与里程计推车、达芬奇画室与铜镜笔记、宫廷厅与机械骑士、山顶飞行器错觉平台、钟楼底层六圆盘联动机关。
- **内置 4 步交互式 VR 新手教程**：第一关「序章 · 无人拉绳的钟」升级为实时分步引导，自动跟踪玩家传送、射线互动、视角转向与线索收集进度。
- **VR 空间人体工学 UI（`PicoTheme` + SpatialUI）**：
  - 全部 UI 面板（主菜单、左上精简 HUD、底部旁白条、右侧线索与终章圆盘参考板、证据/章节/设置弹窗）均挂载于原生相机锚点 `AnchorEntity(AnchorTarget.createCameraTarget())`，**实时跟随视线移动**；
  - 针对 104° 广角 VR 视场进行了双层大字与大按钮热区放大，并采用高对比深咖墨色 + 羊皮纸配色，避免浅底白字发虚；
  - 隐藏面板自动关闭 `enabled`，绝不遮挡指向 3D 线索热点的射线。
- **高辨识度 3D 交互反馈**：
  - 所有线索热点均采用 `CollisionComponent + InteractableComponent + HoverEffectComponent` 父子层级挂载，射线悬停即刻高亮，并配备自动朝向玩家的 **3D 悬浮中文标牌**；
  - 地面传送点采用 `0.88m` 亮金圆环 + 发光底盘 + 竖直光柱 + 目的地大标牌（如 `➜ 移动到 钟楼下`、`➜ 移动到 挂画回廊`），远距离一眼可辨。
- **零卡顿共享资源池**：全局共享 6 个 `.toGlobal()` 单位 `MeshResource` 与缓存材质/画作纹理，并在 `Dispatchers.IO` 后台解码画作，彻底消除切章 ANR 与资源释放崩溃。
- **零外部音频文件的实时 PCM 合成**：基于 Android `AudioTrack` 实时合成多泛音钟声、马头银琴音阶、抽水机和弦与圆盘敲击音效，支持音量调节。
- **进度与设置持久化**：使用 `SharedPreferences` 保存已完成章节、音量、字幕字号、舒适模式（防晕动）、金色热点提示与跳关解锁状态。

---

## 全七章内容一览

| 章节 | 名称 | 场景 | 核心画作 | 机关与线索玩法 | 镜像字 | 终章圆盘密码 |
|---|---|---|---|---|---|---|
| **序章（新手教程）** | 无人拉绳的钟 | 小镇广场、钟楼、挂画回廊 | 6 幅画（盖灰布）+ 手稿 | 4 步新手引导：查看钟绳、钟楼壁龛 M10、回廊缺角手稿 | `钟` | 圆盘 1「钟」45°（右上） |
| **第一章** | 刺柏与流水 | 河边庭院、无管喷泉 | 《吉内薇拉·班琪》 | 转动螺旋抽水机 M08 引水入喷泉、数刺柏倒影枝数、旋转桥 M13 布条 | `先看` | 圆盘 2「水」135°（右下） |
| **第二章** | 岩缝里的路 | 地下岩洞、蓝湖 | 《岩间圣母》 | 推动里程计推车 M07 4 次量出 12 米、观察潜水装置 M11、水仙丛布袋 | `再量` | 圆盘 3「路」270°（正左） |
| **第三章** | 镜中字 | 达芬奇画室 | 《蒙娜丽莎》 | 拿起铜镜 S14 翻转镜像笔记、触发自走车 M06 停靠、掀布查看罩色层 | `再记` | 圆盘 4「镜」90°（正右） |
| **第四章** | 两张面孔 | 宫廷厅（乐器区 / 兵器区） | 《抱貂女郎》 | 拨动马头银琴 M15 联动机械骑士 M12、阅读兵器区反字信、观察理想城 M14 | `再问` | 圆盘 5「琴」180°（正下） |
| **第五章** | 向上看 | 山顶平台、远眺小镇 | 《施洗者圣约翰》《圣母子与圣安妮》 | 启动空气螺旋 M01、在 C 点通过透视错觉将扑翼机 M02 翼骨拼成鸟形、降落伞 M03 绳结 | `然后——飞` | 圆盘 6「翼」315°（左上） |
| **终章** | 正午的钟 | 钟楼底层 | 全部 6 幅画 | 转动 6 枚圆盘（上方圆盘联动下方圆盘）至目标角度，亮灯揭幕敲响正午之钟 | 交棒 · 完 | 6/6 全部对齐通关 |

---

## 项目结构

```text
davinci-town-spatial/
├── README.md
├── demo_60s.mp4                                # PICO 模拟器 1 分钟实机演示录屏
├── build.gradle.kts / settings.gradle.kts
├── gradle/libs.versions.toml                   # Spatial SDK BOM 6.2.8 等依赖版本
└── app/src/
    ├── main/
    │   ├── assets/paintings/                   # 7 幅原版画作与手稿贴图（jpg）
    │   ├── AndroidManifest.xml
    │   └── java/com/davincitown/spatial/
    │       ├── Main.kt                         # DefaultStage + PicoTheme 应用入口
    │       ├── platform/
    │       │   ├── LaunchActivity.kt           # Spatial 启动 Activity
    │       │   └── SpatialApplication.kt       # Application 入口
    │       ├── content/
    │       │   └── HomeStage.kt                # SpatialView、相机锚点与 AttachmentPanel 编排
    │       ├── domain/
    │       │   └── DavinciDomain.kt            # 章节目录、圆盘联动状态机、逆世界变换数学
    │       ├── scene/
    │       │   └── ChapterBuilders.kt          # 全 7 章 3D 场景、光照、机关与剧情构建器
    │       ├── resources/
    │       │   └── SceneResources.kt           # SharedSceneResources（toGlobal 共享网格/材质/贴图）与标牌工厂
    │       ├── systems/
    │       │   └── DavinciAnimationSystem.kt   # ECS System：热点脉冲、标牌朝向与各章机关动画
    │       ├── interaction/
    │       │   └── DavinciGameController.kt    # 主控制器：切章、字幕队列、新手进度、传送、转向与存档
    │       ├── audio/
    │       │   └── ProceduralAudioEngine.kt    # Android AudioTrack 实时 PCM 音效合成器
    │       └── ui/
    │           └── DavinciSpatialUi.kt         # 全套 SpatialUI 面板（主菜单、HUD、旁白、线索、弹窗）
    └── test/java/com/davincitown/spatial/
        └── DavinciDomainTest.kt                # JVM 单元测试（坐标逆变换、解锁、UNC 回归、六圆盘解谜）
```

---

## 环境要求

- **JDK**：17（推荐 OpenJDK 17）
- **Android SDK**：Compile / Min / Target SDK **35**（`arm64-v8a`）
- **PICO Spatial SDK**：BOM **`6.2.8`**
- **运行设备**：PICO OS 6 真机头显，或 **PICO Emulator 6.2.1**（推荐搭配 `pico-cli` 使用）

---

## 快速开始

### 1. 运行单元测试与编译 Debug APK

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain
```

构建产物位于：
`app/build/outputs/apk/debug/app-debug.apk`

### 2. 启动 PICO 模拟器并安装运行

```bash
# 启动 PICO 模拟器（需提前通过 pico-cli 或 Android Studio 配置好 AVD）
pico-cli emulator start --avd Pico_Emulator_6_2

# 安装并启动应用
pico-cli app install app/build/outputs/apk/debug/app-debug.apk --device emulator-5554
pico-cli app launch com.davincitown.spatial --device emulator-5554
```

> 如使用 Android Studio 打开本工程，请先执行一次 **Sync Project with Gradle Files**。

---

## 操作指南（VR 头显 & PICO 模拟器）

| 操作 | PICO 真机头显 | PICO 模拟器（macOS / Windows） |
|---|---|---|
| **点击按钮 / 线索热点 / 传送环** | 手柄射线对准目标后扣动扳机 | 鼠标左键直接点击目标 |
| **360° 环顾四周** | 自然转动头部，或点击左上 HUD **「↶ 左转 / 右转 ↷」** | 按住**鼠标右键拖拽**，或点击左上 HUD **「↶ 左转 / 右转 ↷」**（45° 步进） |
| **6DoF 空间移动** | 物理走动或点击地面发光的 **「➜ 移动到 ...」** 传送点 | 键盘 **`W / A / S / D`**（`Q / E` 升降）或点击地面传送点 / 左上 HUD「快捷操作」 |
| **查看线索 / 跳关 / 调设置** | 点击左上随动 HUD 的 **「证据」「章节」「设置」** | 同左；可在「设置」中开启 **「解锁全部章节」** 直接体验任意章节 |

---

## 移植工程要点（Three.js → PICO Spatial SDK）

1. **第一人称传送与视角适配**：PICO Spatial 引擎接管系统 HMD 相机，因此通过 `DavinciCatalog.computeInverseWorldRootTransform()` 将当前传送点坐标与朝向逆变换到唯一根节点 `migrated_scene_root`，让玩家始终立于当前点位面向目标，同时保留完整 6DoF 自由转头。
2. **共享资源生命周期与防 ANR**：在 PICO Spatial ECS 中销毁实体树会按引用计数自动关闭未持久化的资源。本项目通过 `SharedSceneResources` 将 6 个单位基础网格与缓存材质/画作纹理全部调用 `.toGlobal()` 持久化，切章时通过 `TransformComponent` 缩放复用，既避免重复创建 GPU Buffer 引发 ANR，又杜绝切章复用已关闭资源闪退。
3. **动态 Canvas 贴图原生化**：网页版第 3 章镜像笔记、第 4 章反字信、第 6 章六圆盘字面及 3D 悬浮标签牌，全部通过 Android `Bitmap` + `Canvas` + `TextureResource.create(bitmap)` 原生绘制。
4. **几何体参数对齐**：PICO Spatial SDK 6.2.8 中 `MeshResource.createCylinder(height, radius)` 与 `MeshResource.createCone(height, radius)` 参数顺序为 `(高度, 半径)`，封装层 `SceneBuildHelper` 已统一做参数适配。

---

## 单元测试

运行 `./gradlew :app:testDebugUnitTest` 将执行 [DavinciDomainTest.kt](app/src/test/java/com/davincitown/spatial/DavinciDomainTest.kt)，覆盖：
- 世界根节点逆变换（节点定位与朝向角）
- 章节解锁与跳关规则
- 序章画布揭幕映射回归测试（第五章双画揭幕 & 终章通关回序章安全边界）
- 终章六圆盘联动旋转与通关判定逻辑
