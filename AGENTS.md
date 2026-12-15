# ChristmasWonderland（圣诞奇境）

PICO Spatial SDK（Kotlin + SpatialUI + Spatial ECS）空间应用，面向 PICO × TRAE「圣诞空间奇境」征集赛。

## 现在是什么

Stage 全空间里的一块悬浮雪地：装饰圣诞树 → 唤醒雪人 → 拆礼物盲盒，三段交互全部由点击 3D 物体驱动，带程序合成音效与 BGM。

## 关键文件

- `app/src/main/java/com/wonderland/christmas/Main.kt`：`DefaultStage { PicoTheme { HomeStage() } }` 入口。
- `app/src/main/java/com/wonderland/christmas/content/HomeStage.kt`：SpatialView、点击手势与 AttachmentPanel HUD（含「换主题 / 再玩一次」）。
- `app/src/main/java/com/wonderland/christmas/content/ChristmasController.kt`：场景搭建、三幕状态机、每帧动画与特效。
- `app/src/main/java/com/wonderland/christmas/content/Theme.kt`：三套主题调色板（经典圣诞夜 / 冰雪星蓝 / 暖金木屋），所有颜色、灯光色温、光晕都从这里取。
- `app/src/main/java/com/wonderland/christmas/audio/SfxPlayer.kt`：SoundPool 音效与 BGM。
- `app/src/main/res/raw/*.wav`：程序合成的音效（16-bit PCM）。
- `app/src/main/AndroidManifest.xml`：Stage id / style（Mixed MR）。

## 主题系统

换主题 = 换一份 `ChristmasPalette` + `rebuildScene()`，场景结构、交互、素材不动：

- 入口：结局面板「换主题」按钮、手柄 B 键、调试广播 `--es step theme`。
- 主题持久化在 `SharedPreferences("christmas_wonderland").theme`。
- 新增主题：在 `Theme.kt` 加一份 palette + `ThemeId` 枚举项 + `paletteOf` 分支即可。

## 引导与反馈

- 每幕第一次交互前，可点目标带呼吸光晕（`GuideKind`），首次成功交互后本幕不再出现；`guided_done` 写入 SharedPreferences 后二次启动不再引导。
- 手柄扳机射线命中：目标处生成 0.28s 光斑；手柄指向时有 8 点瞄准点链（需真实手柄位姿，仿真器无法验证）。

## 结局星尘彩蛋（借鉴「拾光圣诞」）

- 结局触发后，120 颗粒子（`DUST_COUNT`）从树身散开，可在 **圣诞树 / 星光云 / 圣诞花环 / 爱心** 四形态间切换。
- 入口：结局面板「换形态」按钮、手柄 X 键、调试广播 `--es step shape`。
- 形态由 `shapeTarget()` 程序化生成，切换用 easeOutCubic 1.15s 插值；星尘位于树前方（局部 z=0.78），缓慢自转 0.35 rad/s。

## 约束

- 2D UI 全部使用 SpatialUI 组件 + `PicoTheme`，禁止 Material/Material3。
- 3D 内容用代码创建 Entity / ModelComponent，没有外部模型资源。
- PBR / Unlit 材质、PointLight / DirectionalLight 直接通过 ECS 组件设置。
- 交互实体必须同时具备 `CollisionComponent` 与 `InteractableComponent`。
- 每帧动画写在 `SpatialView(update = ...)` 回调里，不通过 Compose 状态驱动 3D。

## 构建

```powershell
$env:JAVA_HOME="C:\Users\Lenovo\.pico\primer-cli\jdk\jdk-21.0.13.1+2"
.\gradlew.bat :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

模拟器：`pico-cli emulator create --avd christmas_test -y`，启动后用 `pico-cli app install/launch`。
