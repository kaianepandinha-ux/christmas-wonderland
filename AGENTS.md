# ChristmasWonderland（圣诞奇境）

PICO Spatial SDK（Kotlin + SpatialUI + Spatial ECS）空间应用，面向 PICO × TRAE「圣诞空间奇境」征集赛。

## 现在是什么

Stage 全空间里的一块悬浮雪地：装饰圣诞树 → 唤醒雪人 → 拆礼物盲盒，三段交互全部由点击 3D 物体驱动，带程序合成音效与 BGM。

## 关键文件

- `app/src/main/java/com/wonderland/christmas/Main.kt`：`DefaultStage { PicoTheme { HomeStage() } }` 入口。
- `app/src/main/java/com/wonderland/christmas/content/HomeStage.kt`：SpatialView、点击手势与 AttachmentPanel HUD。
- `app/src/main/java/com/wonderland/christmas/content/ChristmasController.kt`：场景搭建、三幕状态机、每帧动画与特效。
- `app/src/main/java/com/wonderland/christmas/audio/SfxPlayer.kt`：SoundPool 音效与 BGM。
- `app/src/main/res/raw/*.wav`：程序合成的音效（16-bit PCM）。
- `app/src/main/AndroidManifest.xml`：Stage id / style（Mixed MR）。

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
