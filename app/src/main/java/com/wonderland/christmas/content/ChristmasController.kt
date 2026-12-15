package com.wonderland.christmas.content

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerActionData
import com.pico.spatial.tracking.controller.ControllerPose
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.wonderland.christmas.R
import com.wonderland.christmas.audio.SfxPlayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 「圣诞奇境」的三幕式体验控制器：
 * 1. 装饰圣诞树（挂彩球、点星星）
 * 2. 唤醒雪人小雪（挥手、喂热可可）
 * 3. 拆开礼物盲盒（集齐三件后烟花收尾）
 */
class ChristmasController(private val context: Context) {

    // ---------------- HUD 状态 ----------------

    var phaseTitle by mutableStateOf("第 1 幕 · 装饰圣诞树")
        private set

    var hint by mutableStateOf("点一下彩球，把它挂到树上")
        private set

    var finaleVisible by mutableStateOf(false)
        private set

    // ---------------- 基础对象 ----------------

    private val sfx = SfxPlayer(context)
    private val rnd = Random(20261224)

    private var content: SpatialViewContent? = null
    private var root: Entity? = null

    private var titlePanel: Entity? = null
    private var finalePanel: Entity? = null

    private var elapsed = 0f

    // ---------------- 场景节点 ----------------

    private val actions = HashMap<Entity, () -> Unit>()
    private val pokeTargets = mutableListOf<PokeTarget>()
    private val controllerProvider = ControllerTrackingProvider()
    private var triggerDown = false
    private var bDown = false
    private var xDown = false
    private var lastActionAt = 0L
    private var inputStarted = false

    private class PokeTarget(val entity: Entity, val radius: Float)

    // 引导光晕 / 瞄准点链 / 命中光斑
    private enum class GuideKind { ORB, STAR, SNOWMAN, COCOA, BELL, GIFT }

    private class Guide(val halo: Entity, val kind: GuideKind, val base: Float)

    private class Flash(val entity: Entity, val material: UnlitMaterial) {
        var life = 0f
    }

    private val guides = mutableListOf<Guide>()
    private val aimDots = mutableListOf<Entity>()
    private val flashes = mutableListOf<Flash>()
    private val guidedActs = HashSet<Phase>()
    private var guideEnabled = true
    private var guideMaterial: UnlitMaterial? = null

    private lateinit var unitSphere: MeshResource
    private lateinit var unitBox: MeshResource
    private lateinit var unitCone: MeshResource
    private lateinit var unitCylinder: MeshResource

    private class Orb(val hit: Entity, val ball: Entity, val color: Int) {
        var placed = false
        var slot = 0
    }

    private class TreeLight(val entity: Entity, val material: UnlitMaterial, val index: Int, val halo: Entity) {
        var lit = false
    }

    private class Gift(
        val group: Entity,
        val lid: Entity,
        val lidBase: Vector3,
        val toy: Entity,
        val toyBase: Vector3,
        val hit: Entity,
    ) {
        var opened = false
    }

    private class GiftSpec(
        val pos: Vector3,
        val size: Float,
        val box: Color4,
        val ribbon: Color4,
        val toy: Int,
    )

    private class Flake(val entity: Entity, var x: Float, var y: Float, var z: Float, val speed: Float, val phase: Float)

    /** 结局星尘的四种形态（借鉴「拾光圣诞」的单动作强反馈） */
    private enum class DustShape(val label: String) {
        TREE("圣诞树"),
        CLOUD("星光云"),
        RING("圣诞花环"),
        HEART("爱心");

        fun next(): DustShape = entries[(ordinal + 1) % entries.size]
    }

    private class Dust(val entity: Entity, val phase: Float) {
        var fx = 0f
        var fy = 0f
        var fz = 0f
        var tx = 0f
        var ty = 0f
        var tz = 0f
    }


    private class Spark(
        val entity: Entity,
        val material: UnlitMaterial,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var life: Float = 0f,
    )

    private class Confetti(
        val entity: Entity,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var spin: Float = 0f,
        var life: Float = 0f,
    )

    private class Steam(val entity: Entity, val index: Int)

    private class Motion(
        val entity: Entity,
        val duration: Float,
        var delay: Float = 0f,
        val fromPos: Vector3? = null,
        val toPos: Vector3? = null,
        val fromScale: Float? = null,
        val toScale: Float? = null,
        val fromYaw: Float? = null,
        val toYaw: Float? = null,
        val popHeight: Float = 0f,
        val onDone: (() -> Unit)? = null,
    ) {
        var time = 0f
        val transform: TransformComponent? = entity.components[TransformComponent::class.java]
    }

    private val orbs = mutableListOf<Orb>()
    private val treeLights = mutableListOf<TreeLight>()
    private val gifts = mutableListOf<Gift>()
    private val flakes = mutableListOf<Flake>()
    private val sparks = mutableListOf<Spark>()
    private val confetti = mutableListOf<Confetti>()
    private val steam = mutableListOf<Steam>()
    private val motions = mutableListOf<Motion>()
    private val dust = mutableListOf<Dust>()

    private lateinit var dustParent: Entity
    private var dustShape = DustShape.TREE
    private var dustMorph = 1f
    private var dustSpin = 0f

    var shapeLabel by mutableStateOf(DustShape.TREE.label)
        private set

    val nextShapeLabel: String
        get() = dustShape.next().label

    private lateinit var starNode: Entity
    private lateinit var starHalo: Entity
    private lateinit var starLight: Entity
    private var starMat: UnlitMaterial? = null
    private var starLit = false

    private lateinit var snowmanRoot: Entity
    private lateinit var snowmanBody: Entity
    private lateinit var blushLeft: Entity
    private lateinit var blushRight: Entity
    private var blushOn = false

    private var snowmanSpin = 0f
    private var snowmanSpinSpeed = 0f
    private var snowmanBaseY = 0.06f
    private var snowmanPop = 0f
    private var snowmanJump = -1f

    private lateinit var bellNode: Entity
    private var bellActive = false

    private var phase = Phase.DECORATE
    private var orbPlaced = 0
    private var snowmanTouches = 0
    private var cocoaServed = false
    private var giftsOpened = 0

    private var snowSpeedFactor = 1f
    private var bgmStarted = false

    private enum class Phase { DECORATE, SNOWMAN, GIFT, FINALE }

    private companion object {
        const val PANEL_TITLE = "hud_title"
        const val PANEL_FINALE = "hud_finale"

        val ROOT_POS = Vector3(0f, 1.35f, -2.60f)
        val TREE_CENTER = Vector3(0f, 0f, -0.15f)
        const val ROOT_SCALE = 0.65f
        const val FLASH_LIFE = 0.28f
        const val DUST_COUNT = 120

        val ORB_SLOTS = listOf(
            Vector3(-0.17f, 0.37f, 0.24f),
            Vector3(0.18f, 0.48f, 0.19f),
            Vector3(-0.02f, 0.61f, 0.16f),
        )
        val ORB_STARTS = listOf(
            Vector3(-0.30f, 0.11f, 0.52f),
            Vector3(0.00f, 0.11f, 0.58f),
            Vector3(0.30f, 0.11f, 0.52f),
        )
    }

    // ---------------- 主题 ----------------

    private var palette: ChristmasPalette = CLASSIC_PALETTE

    private val COL_SNOW get() = palette.snow
    private val COL_WOOD get() = palette.wood
    private val COL_PINE_DARK get() = palette.pineDark
    private val COL_PINE get() = palette.pine
    private val COL_RED get() = palette.red
    private val COL_GOLD get() = palette.gold
    private val COL_GREEN_BALL get() = palette.greenBall
    private val COL_CARROT get() = palette.carrot
    private val COL_COAL get() = palette.coal
    private val COL_BLUSH get() = palette.blush
    private val COL_COCOA get() = palette.cocoa
    private val COL_CREAM get() = palette.cream
    private val COL_LIGHT_OFF get() = palette.lightOff
    private val COL_LIGHT_ON get() = palette.lightOn
    private val COL_LIGHT_WARM get() = palette.lightWarm
    private val COL_HAT get() = palette.hat
    private val COL_BELL get() = palette.bell

    var themeId by mutableStateOf(ThemeId.CLASSIC)
        private set

    private val prefs by lazy { context.getSharedPreferences("christmas_wonderland", Context.MODE_PRIVATE) }

    init {
        val saved = runCatching { ThemeId.valueOf(prefs.getString("theme", ThemeId.CLASSIC.name)!!) }
            .getOrDefault(ThemeId.CLASSIC)
        themeId = saved
        palette = paletteOf(saved)
    }

    /** 切换主题：换调色板 → 重建场景。场景结构、交互、素材完全不动。 */
    fun cycleTheme() {
        applyTheme(themeId.next())
    }

    fun applyTheme(id: ThemeId) {
        themeId = id
        palette = paletteOf(id)
        prefs.edit().putString("theme", id.name).apply()
        rebuildScene()
        phase = Phase.DECORATE
        phaseTitle = "第 1 幕 · 装饰圣诞树"
        hint = "点一下彩球，把它挂到树上"
        finaleVisible = false
        titlePanel?.enabled = true
        finalePanel?.enabled = false
        sfx.play(R.raw.sfx_tap, 0.6f)
        println("[Christmas] theme -> ${id.name} targets=${pokeTargets.size}")
    }


    // ---------------- 生命周期 ----------------

    fun build(viewContent: SpatialViewContent, attachments: SpatialViewAttachments) {
        content = viewContent

        titlePanel = attachments.entity(PANEL_TITLE)?.also {
            it.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 2.10f, -2.25f))
            viewContent.addEntity(it)
        }
        finalePanel = attachments.entity(PANEL_FINALE)?.also {
            it.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 2.20f, -2.15f))
            it.enabled = false
            viewContent.addEntity(it)
        }

        rebuildScene()
        sfx.startBgm()

        startControllerInput()
        SceneTicker.activeController = this
        SceneTicker.ensureRegistered()
    }

    fun release() {
        content = null
        controllerProvider.stop()
        root?.destroy()
        root = null
        if (SceneTicker.activeController === this) {
            SceneTicker.activeController = null
            SceneTicker.unregisterIfIdle()
        }
        sfx.release()
    }

    fun reset() {
        rebuildScene()
        phase = Phase.DECORATE
        phaseTitle = "第 1 幕 · 装饰圣诞树"
        hint = "点一下彩球，把它挂到树上"
        finaleVisible = false
        titlePanel?.enabled = true
        finalePanel?.enabled = false
        sfx.play(R.raw.sfx_tap, 0.7f)
    }

    private fun rebuildScene() {
        root?.destroy()
        actions.clear()
        pokeTargets.clear()
        orbs.clear()
        treeLights.clear()
        gifts.clear()
        flakes.clear()
        sparks.clear()
        confetti.clear()
        steam.clear()
        motions.clear()
        dust.clear()

        orbPlaced = 0
        snowmanTouches = 0
        cocoaServed = false
        giftsOpened = 0
        blushOn = false
        starLit = false
        bellActive = false
        snowmanSpin = 0f
        snowmanSpinSpeed = 0f
        snowSpeedFactor = 1f

        // 每次重建都重新创建基础网格：旧的网格会随旧场景实体一起释放
        unitSphere = MeshResource.createSphere(1f)
        unitBox = MeshResource.createBox(Vector3.ONE, 0f)
        unitCone = MeshResource.createCone(1f, 1f)
        unitCylinder = MeshResource.createCylinder(1f, 1f)

        val sceneRoot = Entity()
        sceneRoot.setName("christmas_wonderland_root")
        sceneRoot.components[TransformComponent::class.java]?.apply {
            setPosition(ROOT_POS)
            setScaleVector(Vector3(ROOT_SCALE, ROOT_SCALE, ROOT_SCALE))
        }
        content?.addEntity(sceneRoot)
        root = sceneRoot

        resetInteractionHelpers()
        buildEnvironment(sceneRoot)
        buildTree(sceneRoot)
        println("[Christmas] after tree targets=${pokeTargets.size}")
        buildSnowman(sceneRoot)
        println("[Christmas] after snowman targets=${pokeTargets.size}")
        buildCocoa(sceneRoot)
        buildBell(sceneRoot)
        println("[Christmas] after bell targets=${pokeTargets.size}")
        buildGifts(sceneRoot)
        println("[Christmas] after gifts targets=${pokeTargets.size}")
        buildSnow(sceneRoot)
        buildFireworks(sceneRoot)
        buildLights(sceneRoot)
        buildInteractionHelpers(sceneRoot)
        buildStarDust(sceneRoot)
        println("[Christmas] scene built, pokeTargets=${pokeTargets.size} guides=${guides.size} dust=${dust.size}")
    }

    // ---------------- 结局星尘：四种形态 ----------------

    private fun buildStarDust(parent: Entity) {
        dustParent = Entity()
        dustParent.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, 0.78f))
        dustParent.enabled = false
        parent.addChild(dustParent)

        val warm = matGlow(Color4(0.95f, 0.82f, 0.45f, 1f))
        val cool = matGlow(Color4(0.72f, 0.86f, 1f, 1f))
        for (i in 0 until DUST_COUNT) {
            val mat = if (i % 3 == 0) warm else cool
            val size = if (i % 5 == 0) 0.026f else 0.018f
            val entity = addVisual(dustParent, unitSphere, mat, Vector3.ZERO, Vector3(size, size, size))
            val target = shapeTarget(DustShape.TREE, i)
            entity.components[TransformComponent::class.java]?.setPosition(target)
            val d = Dust(entity, i * 0.37f)
            d.fx = target.x; d.fy = target.y; d.fz = target.z
            d.tx = target.x; d.ty = target.y; d.tz = target.z
            dust.add(d)
        }
        dustShape = DustShape.TREE
        shapeLabel = dustShape.label
        dustMorph = 1f
        dustSpin = 0f
    }

    /** 第 i 颗粒子在指定形态下的目标位置（局部坐标，父节点保证统一旋转）。 */
    private fun shapeTarget(shape: DustShape, index: Int): Vector3 {
        val n = DUST_COUNT
        val p = index.toFloat() / n
        return when (shape) {
            DustShape.TREE -> {
                val y = 0.26f + p * 0.74f
                val radius = (0.40f - p * 0.34f) * (0.86f + 0.14f * sin(index * 1.7f))
                val angle = p * PI.toFloat() * 2f * 6f + index * 0.55f
                Vector3(cos(angle) * radius, y, sin(angle) * radius * 0.8f)
            }
            DustShape.CLOUD -> {
                val golden = 2.39996f
                val a = index * golden
                val z = 1f - 2f * (index + 0.5f) / n
                val r = kotlin.math.sqrt((1f - z * z).coerceAtLeast(0f))
                val jitter = 0.82f + 0.18f * sin(index * 2.3f)
                Vector3(cos(a) * r * 0.48f * jitter, 0.58f + z * 0.28f, sin(a) * r * 0.30f * jitter)
            }
            DustShape.RING -> {
                val a = p * PI.toFloat() * 2f
                val wobble = 1f + 0.06f * sin(index * 1.9f)
                Vector3(cos(a) * 0.45f * wobble, 0.56f + sin(a) * 0.45f * wobble, sin(index * 2.1f) * 0.04f)
            }
            DustShape.HEART -> {
                val t = p * PI.toFloat() * 2f
                val hx = 16f * sin(t) * sin(t) * sin(t)
                val hy = 13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)
                val k = 0.032f * (0.94f + 0.06f * sin(index * 1.3f))
                Vector3(hx * k, 0.56f + hy * k, sin(index * 2.7f) * 0.04f)
            }
        }
    }

    /** 切形态：所有粒子同时从当前位置弹到新形态。 */
    fun cycleShape() {
        morphTo(dustShape.next())
    }

    private fun morphTo(shape: DustShape) {
        dustParent.enabled = true
        dustShape = shape
        shapeLabel = shape.label
        dust.forEachIndexed { index, d ->
            val tf = d.entity.components[TransformComponent::class.java]
            if (tf != null) {
                val p = tf.position
                d.fx = p?.x ?: d.tx
                d.fy = p?.y ?: d.ty
                d.fz = p?.z ?: d.tz
            }
            val target = shapeTarget(shape, index)
            d.tx = target.x
            d.ty = target.y
            d.tz = target.z
        }
        dustMorph = 0f
        sfx.play(R.raw.sfx_star, 0.8f)
        println("[Christmas] shape -> ${shape.name}")
    }

    private fun updateDust(dt: Float) {
        if (!dustParent.enabled) return
        dustSpin += dt * 0.35f
        dustParent.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, dustSpin, 0f))
        if (dustMorph >= 1f) return
        dustMorph = (dustMorph + dt / 1.15f).coerceAtMost(1f)
        val e = 1f - (1f - dustMorph) * (1f - dustMorph) * (1f - dustMorph)
        dust.forEach { d ->
            val x = d.fx + (d.tx - d.fx) * e
            val y = d.fy + (d.ty - d.fy) * e
            val z = d.fz + (d.tz - d.fz) * e
            d.entity.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
        }
    }

    private fun buildInteractionHelpers(parent: Entity) {
        // 瞄准点链：手柄指向时的一串小光点，替代难画准的长射线
        val aimMat = matGlow(Color4(0.80f, 0.88f, 1f, 1f))
        for (i in 0 until 8) {
            val dot = addVisual(parent, unitSphere, aimMat, Vector3.ZERO, Vector3(0.008f, 0.008f, 0.008f))
            dot.enabled = false
            aimDots.add(dot)
        }

        // 命中光斑池
        val flashMat = matGlow(Color4(0.95f, 0.90f, 0.70f, 1f))
        for (i in 0 until 6) {
            val e = addVisual(parent, unitSphere, flashMat, Vector3.ZERO, Vector3(0.03f, 0.03f, 0.03f))
            e.enabled = false
            flashes.add(Flash(e, flashMat))
        }
    }

    private fun resetInteractionHelpers() {
        guides.clear()
        aimDots.clear()
        flashes.clear()
        guideMaterial = null
        guidedActs.clear()
        guideEnabled = !prefs.getBoolean("guided_done", false)
    }

    // ---------------- 对外交互 ----------------

    fun onTap(entity: Entity?) {
        val target = entity ?: run {
            println("[Christmas] tap received with null target")
            return
        }
        println("[Christmas] tap -> entity ${target.getName()} id=${target.id} known=${actions.containsKey(target)}")
        performAction(target)
    }

    private fun performAction(target: Entity) {
        val now = System.currentTimeMillis()
        if (now - lastActionAt < 260L) return
        val action = actions[target] ?: return
        lastActionAt = now
        if (guidedActs.add(phase)) {
            prefs.edit().putBoolean("guided_done", true).apply()
        }
        action.invoke()
    }

    private fun startControllerInput() {
        if (inputStarted) return
        inputStarted = true
        controllerProvider.addControllerActionListener(object :
            ControllerTrackingProvider.ControllerActionListener {
            override fun onControllerAction(data: ControllerActionData) {
                val right = data.right ?: return
                val pressed = right.triggerPressed
                if (pressed && !triggerDown) {
                    pokeWith(controllerProvider.latestData?.right)
                }
                triggerDown = pressed
                // B 键：换主题（和 HUD 按钮等价）
                val bPressed = right.bButtonPressed
                if (bPressed && !bDown) {
                    cycleTheme()
                }
                bDown = bPressed
                // X 键：切换星尘形态（结局彩蛋）
                val xPressed = right.xButtonPressed
                if (xPressed && !xDown) {
                    cycleShape()
                }
                xDown = xPressed
            }
        })
        controllerProvider.start()
    }

    // 手柄射线拾取：不依赖 Compose 手势层的覆盖范围
    private fun pokeWith(pose: ControllerPose?) {
        val p = pose ?: return
        val origin = p.position
        val dir = p.rotation.rotateVector(Vector3(0f, 0f, -1f)).normalize()
        println("[Christmas] poke origin=$origin dir=$dir targets=${pokeTargets.size}")
        var best: Entity? = null
        var bestDist = Float.MAX_VALUE
        for (target in pokeTargets) {
            val center = target.entity.convertPositionTo(Vector3.ZERO, null)
            val oc = center.minus(origin)
            val proj = oc.x * dir.x + oc.y * dir.y + oc.z * dir.z
            if (proj <= 0f) continue
            val distSq = oc.length() * oc.length() - proj * proj
            if (distSq <= target.radius * target.radius && proj < bestDist) {
                bestDist = proj
                best = target.entity
            }
        }
        println("[Christmas] controller poke hit=${best?.id}")
        if (best != null) {
            spawnFlash(
                Vector3(
                    origin.x + dir.x * bestDist,
                    origin.y + dir.y * bestDist,
                    origin.z + dir.z * bestDist
                )
            )
            performAction(best)
        }
    }

    // 调试入口：模拟器验证阶段通过 adb 广播驱动剧情，发布前可移除
    fun debugTrigger(step: String) {
        println("[Christmas] debug trigger: $step")
        when (step) {
            "orb" -> orbs.firstOrNull { !it.placed }?.let { onOrbTapped(it) }
            "star" -> onStarTapped()
            "snowman" -> onSnowmanTapped()
            "cocoa" -> onCocoaTapped()
            "bell" -> onBellTapped()
            "gift" -> gifts.firstOrNull { !it.opened }?.let { onGiftTapped(it) }
            "theme" -> cycleTheme()
            "shape" -> cycleShape()
            "reset" -> reset()
        }
    }

    fun tickFrame(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        elapsed += dt

        if (!bgmStarted && elapsed > 0.8f) {
            bgmStarted = sfx.startBgm()
        }

        updateMotions(dt)
        updateSnow(dt)
        updateTwinkle()
        updateSnowman(dt)
        updateBell(dt)
        updateGifts(dt)
        updateEffects(dt)
        updateGuides()
        updateAimDots()
        updateFlashes(dt)
        updateDust(dt)
    }

    // ---------------- 场景搭建 ----------------

    private fun buildEnvironment(parent: Entity) {
        addVisual(parent, unitBox, matPbr(COL_WOOD, 0.75f), Vector3(0f, 0.03f, 0f), Vector3(1.70f, 0.06f, 1.28f))
        addVisual(parent, unitBox, matPbr(COL_SNOW, 0.85f), Vector3(0f, 0.066f, 0f), Vector3(1.66f, 0.03f, 1.24f))

        // 雪地边缘两圈半透明裙边：把硬切边化开，让雪地"融"进桌面
        addVisual(
            parent, unitBox, matUnlit(palette.snowEdge, transparent = true),
            Vector3(0f, 0.0825f, 0f), Vector3(1.76f, 0.004f, 1.34f)
        )
        addVisual(
            parent, unitBox, matUnlit(palette.snowEdgeOuter, transparent = true),
            Vector3(0f, 0.0822f, 0f), Vector3(1.86f, 0.003f, 1.44f)
        )

        // 背后的雪丘
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(-0.58f, 0.08f, -0.50f), Vector3(0.28f, 0.12f, 0.18f))
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(0.56f, 0.08f, -0.52f), Vector3(0.31f, 0.13f, 0.19f))
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(0.00f, 0.07f, -0.58f), Vector3(0.33f, 0.10f, 0.16f))

        // 两棵背景小松树
        buildMiniPine(parent, Vector3(-0.70f, 0.08f, -0.36f), 0.9f)
        buildMiniPine(parent, Vector3(0.72f, 0.08f, -0.40f), 0.75f)

        // 主题色雾幕：换主题时背景气质立刻变化，不用改任何结构
        addVisual(
            parent, unitSphere, matGlow(palette.backdrop),
            Vector3(0f, 0.52f, -1.10f), Vector3(2.30f, 1.55f, 0.02f)
        )

        // 暖光 + 冷光：色温由主题决定
        val warm = Entity()
        warm.components.set(PointLightComponent(palette.ambientWarm, palette.ambientWarmIntensity, 4.5f))
        warm.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.05f, 0.10f))
        parent.addChild(warm)

        val fill = Entity()
        fill.components.set(PointLightComponent(palette.ambientCool, palette.ambientCoolIntensity, 4.0f))
        fill.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.35f, -0.7f))
        parent.addChild(fill)

        val moon = Entity()
        moon.components.set(DirectionalLightComponent(palette.moonColor, palette.moonIntensity, false))
        moon.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-55f, 25f, 0f))
        parent.addChild(moon)
    }

    private fun buildMiniPine(parent: Entity, base: Vector3, scale: Float) {
        addVisual(
            parent, unitCylinder, matPbr(COL_WOOD, 0.8f),
            Vector3(base.x, base.y + 0.03f * scale, base.z),
            Vector3(0.022f * scale, 0.12f * scale, 0.022f * scale)
        )
        addVisual(
            parent, unitCone, matPbr(COL_PINE_DARK, 0.7f),
            Vector3(base.x, base.y + 0.18f * scale, base.z),
            Vector3(0.15f * scale, 0.30f * scale, 0.15f * scale)
        )
        addVisual(
            parent, unitCone, matPbr(COL_PINE, 0.7f),
            Vector3(base.x, base.y + 0.30f * scale, base.z),
            Vector3(0.10f * scale, 0.24f * scale, 0.10f * scale)
        )
        addVisual(
            parent, unitSphere, matPbr(COL_SNOW, 0.9f),
            Vector3(base.x, base.y + 0.40f * scale, base.z),
            Vector3(0.05f * scale, 0.035f * scale, 0.05f * scale)
        )
    }

    private fun buildTree(parent: Entity) {
        // 树干
        addVisual(
            parent, unitCylinder, matPbr(COL_WOOD, 0.8f),
            Vector3(TREE_CENTER.x, 0.19f, TREE_CENTER.z),
            Vector3(0.05f, 0.26f, 0.05f)
        )

        // 四层树冠
        val layers = listOf(
            Triple(Vector3(0f, 0.35f, TREE_CENTER.z), 0.42f, 0.38f),
            Triple(Vector3(0f, 0.51f, TREE_CENTER.z), 0.34f, 0.32f),
            Triple(Vector3(0f, 0.65f, TREE_CENTER.z), 0.25f, 0.26f),
            Triple(Vector3(0f, 0.77f, TREE_CENTER.z), 0.16f, 0.22f),
        )
        layers.forEachIndexed { index, (pos, radius, height) ->
            val mat = if (index % 2 == 0) matPbr(COL_PINE_DARK, 0.65f) else matPbr(COL_PINE, 0.65f)
            addVisual(parent, unitCone, mat, pos, Vector3(radius, height, radius))
        }

        // 树尖积雪
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(0f, 0.53f, TREE_CENTER.z), Vector3(0.07f, 0.03f, 0.07f))
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(0f, 0.67f, TREE_CENTER.z), Vector3(0.055f, 0.025f, 0.055f))
        addVisual(parent, unitSphere, matPbr(COL_SNOW, 0.9f), Vector3(0f, 0.79f, TREE_CENTER.z), Vector3(0.045f, 0.02f, 0.045f))

        // 灯串：每颗灯配一个加色光晕，点亮时才有存在感
        val lightMesh = unitSphere
        val haloMat = matGlow()
        for (i in 0 until 24) {
            val p = i / 23f
            val y = 0.24f + p * 0.55f
            val radius = 0.45f - p * 0.31f
            val angle = i * 1.75f
            val x = cos(angle) * radius
            val z = TREE_CENTER.z + sin(angle) * radius * 0.75f + 0.05f
            val material = matUnlit(COL_LIGHT_OFF)
            val entity = addVisual(
                parent, lightMesh, material,
                Vector3(x, y, z),
                Vector3(0.010f, 0.010f, 0.010f)
            )
            val halo = addVisual(entity, unitSphere, haloMat, Vector3.ZERO, Vector3(4f, 4f, 4f))
            halo.enabled = false
            treeLights.add(TreeLight(entity, material, i, halo))
        }

        // 树顶星星（四根交叉的薄板拼成八角星）
        val goldMat = matUnlit(COL_GOLD)
        starMat = goldMat
        starNode = Entity()
        starNode.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.00f, TREE_CENTER.z))
        parent.addChild(starNode)
        listOf(0f, 45f, 90f, 135f).forEach { angle ->
            addVisual(
                starNode, unitBox, goldMat, Vector3.ZERO, Vector3(0.20f, 0.045f, 0.022f),
                EulerAngles(0f, 0f, angle)
            )
        }
        addVisual(starNode, unitSphere, goldMat, Vector3.ZERO, Vector3(0.032f, 0.032f, 0.032f))
        // 点亮后的星芒：中心小光球 + 两条交叉的细长加色亮条
        starHalo = Entity()
        starNode.addChild(starHalo)
        addVisual(
            starHalo, unitSphere, matGlow(palette.starCore),
            Vector3.ZERO, Vector3(0.13f, 0.13f, 0.13f)
        )
        val flareMat = matGlow(palette.starFlare)
        addVisual(starHalo, unitBox, flareMat, Vector3.ZERO, Vector3(0.34f, 0.022f, 0.022f))
        addVisual(starHalo, unitBox, flareMat, Vector3.ZERO, Vector3(0.022f, 0.34f, 0.022f))
        starHalo.enabled = false
        starLight = Entity()
        starLight.components.set(PointLightComponent(Color4(1f, 0.86f, 0.52f, 1f), 3.2f, 3.2f))
        starLight.components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.00f, TREE_CENTER.z))
        starLight.enabled = false
        parent.addChild(starLight)
        addHitProxy(parent, Vector3(0f, 1.00f, TREE_CENTER.z), 0.18f) { onStarTapped() }
        addGuide(parent, Vector3(0f, 1.00f, TREE_CENTER.z), 0.15f, GuideKind.STAR)

        // 托盘与彩球
        addVisual(
            parent, unitBox, matPbr(COL_WOOD, 0.8f),
            Vector3(0f, 0.085f, 0.55f), Vector3(0.78f, 0.03f, 0.22f)
        )
        // 托盘整体也是可点区域，避免小彩球太难瞄准
        addHitProxy(parent, Vector3(0f, 0.14f, 0.55f), 0.34f) {
            orbs.firstOrNull { !it.placed }?.let { onOrbTapped(it) }
        }
        val ballMats = listOf(
            matPbr(COL_RED, 0.25f, 0.15f, Color4(0.25f, 0.02f, 0.02f, 1f)),
            matPbr(COL_GOLD, 0.2f, 0.55f, Color4(0.30f, 0.20f, 0.03f, 1f)),
            matPbr(COL_GREEN_BALL, 0.25f, 0.15f, Color4(0.02f, 0.16f, 0.06f, 1f)),
        )
        for (i in 0 until 3) {
            val hit = Entity()
            hit.components.set(
                CollisionComponent(
                    listOf(ShapeResource.createSphere(0.11f)),
                    PhysicsMaterialResource()
                )
            )
            hit.components.set(InteractableComponent())
            hit.components[TransformComponent::class.java]?.setPosition(ORB_STARTS[i])
            parent.addChild(hit)
            val ball = addVisual(hit, unitSphere, ballMats[i], Vector3.ZERO, Vector3(0.055f, 0.055f, 0.055f))
            val orb = Orb(hit, ball, i)
            orbs.add(orb)
            actions[hit] = { onOrbTapped(orb) }
            pokeTargets.add(PokeTarget(hit, 0.11f * 0.65f))
            addGuide(parent, ORB_STARTS[i], 0.072f, GuideKind.ORB)
        }
    }

    private fun buildSnowman(parent: Entity) {
        snowmanRoot = Entity()
        snowmanRoot.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0.62f, snowmanBaseY, 0.20f))
            setScaleVector(Vector3(0.01f, 0.01f, 0.01f))
        }
        snowmanRoot.enabled = false
        parent.addChild(snowmanRoot)

        snowmanBody = Entity()
        snowmanRoot.addChild(snowmanBody)

        val bodyMat = matPbr(COL_SNOW, 0.85f)
        val headMat = matPbr(COL_SNOW, 0.82f)
        addVisual(snowmanBody, unitSphere, bodyMat, Vector3(0f, 0.18f, 0f), Vector3(0.16f, 0.16f, 0.16f))
        addVisual(snowmanBody, unitSphere, headMat, Vector3(0f, 0.40f, 0f), Vector3(0.115f, 0.115f, 0.115f))

        val coal = matPbr(COL_COAL, 0.5f)
        addVisual(snowmanBody, unitSphere, coal, Vector3(-0.045f, 0.43f, 0.098f), Vector3(0.016f, 0.016f, 0.016f))
        addVisual(snowmanBody, unitSphere, coal, Vector3(0.045f, 0.43f, 0.098f), Vector3(0.016f, 0.016f, 0.016f))
        addVisual(snowmanBody, unitSphere, coal, Vector3(-0.022f, 0.375f, 0.104f), Vector3(0.010f, 0.010f, 0.010f))
        addVisual(snowmanBody, unitSphere, coal, Vector3(0.000f, 0.368f, 0.108f), Vector3(0.010f, 0.010f, 0.010f))
        addVisual(snowmanBody, unitSphere, coal, Vector3(0.022f, 0.375f, 0.104f), Vector3(0.010f, 0.010f, 0.010f))

        addVisual(
            snowmanBody, unitCone, matPbr(COL_CARROT, 0.6f),
            Vector3(0f, 0.405f, 0.128f), Vector3(0.018f, 0.09f, 0.018f), EulerAngles(90f, 0f, 0f)
        )

        // 纽扣
        val buttonMat = matPbr(COL_COAL, 0.5f)
        addVisual(snowmanBody, unitSphere, buttonMat, Vector3(0f, 0.245f, 0.148f), Vector3(0.016f, 0.016f, 0.016f))
        addVisual(snowmanBody, unitSphere, buttonMat, Vector3(0f, 0.185f, 0.156f), Vector3(0.016f, 0.016f, 0.016f))
        addVisual(snowmanBody, unitSphere, buttonMat, Vector3(0f, 0.125f, 0.148f), Vector3(0.016f, 0.016f, 0.016f))

        // 围巾
        addVisual(snowmanBody, unitCylinder, matPbr(COL_RED, 0.6f), Vector3(0f, 0.315f, 0f), Vector3(0.10f, 0.03f, 0.10f))
        addVisual(
            snowmanBody, unitBox, matPbr(COL_RED, 0.6f),
            Vector3(0.055f, 0.26f, 0.075f), Vector3(0.035f, 0.12f, 0.015f), EulerAngles(0f, 0f, 12f)
        )

        // 帽子
        addVisual(snowmanBody, unitCylinder, matPbr(COL_HAT, 0.65f), Vector3(0f, 0.505f, 0f), Vector3(0.095f, 0.11f, 0.095f))
        addVisual(snowmanBody, unitCylinder, matPbr(COL_HAT, 0.65f), Vector3(0f, 0.462f, 0f), Vector3(0.125f, 0.02f, 0.125f))

        // 树枝手臂
        addVisual(
            snowmanBody, unitCylinder, matPbr(COL_WOOD, 0.85f),
            Vector3(-0.16f, 0.27f, 0f), Vector3(0.008f, 0.15f, 0.008f), EulerAngles(0f, 0f, 55f)
        )
        addVisual(
            snowmanBody, unitCylinder, matPbr(COL_WOOD, 0.85f),
            Vector3(0.16f, 0.27f, 0f), Vector3(0.008f, 0.15f, 0.008f), EulerAngles(0f, 0f, -55f)
        )

        // 腮红（喂可可后出现）
        val blushMat = matPbr(COL_BLUSH, 0.6f, 0f, Color4(0.30f, 0.06f, 0.08f, 1f))
        blushLeft = addVisual(snowmanBody, unitSphere, blushMat, Vector3(-0.072f, 0.392f, 0.092f), Vector3(0.022f, 0.012f, 0.014f))
        blushRight = addVisual(snowmanBody, unitSphere, blushMat, Vector3(0.072f, 0.392f, 0.092f), Vector3(0.022f, 0.012f, 0.014f))
        blushLeft.enabled = false
        blushRight.enabled = false

        // 雪人的点击区域
        addHitProxy(snowmanRoot, Vector3(0f, 0.28f, 0f), 0.30f) { onSnowmanTapped() }
        addGuide(snowmanRoot, Vector3(0f, 0.30f, 0f), 0.27f, GuideKind.SNOWMAN)
    }

    private fun buildCocoa(parent: Entity) {
        // 小凳子与热可可
        addVisual(parent, unitCylinder, matPbr(COL_WOOD, 0.8f), Vector3(0.62f, 0.11f, 0.56f), Vector3(0.07f, 0.10f, 0.07f))
        addVisual(parent, unitCylinder, matPbr(COL_CREAM, 0.5f), Vector3(0.62f, 0.18f, 0.56f), Vector3(0.045f, 0.075f, 0.045f))
        addVisual(parent, unitCylinder, matPbr(COL_COCOA, 0.35f), Vector3(0.62f, 0.216f, 0.56f), Vector3(0.040f, 0.008f, 0.040f))
        addVisual(
            parent, unitCylinder, matPbr(COL_CREAM, 0.5f),
            Vector3(0.672f, 0.18f, 0.56f), Vector3(0.018f, 0.018f, 0.018f), EulerAngles(0f, 0f, 90f)
        )

        val steamMat = matUnlit(Color4(1f, 1f, 1f, 0.35f), transparent = true)
        for (i in 0 until 5) {
            val puff = addVisual(
                parent, unitSphere, steamMat.copyForSteam(),
                Vector3(0.62f, 0.28f + i * 0.05f, 0.56f),
                Vector3(0.018f, 0.018f, 0.018f)
            )
            puff.enabled = false
            steam.add(Steam(puff, i))
        }

        addHitProxy(parent, Vector3(0.62f, 0.20f, 0.56f), 0.10f) { onCocoaTapped() }
        addGuide(parent, Vector3(0.62f, 0.21f, 0.56f), 0.12f, GuideKind.COCOA)
    }

    private fun buildBell(parent: Entity) {
        bellNode = Entity()
        bellNode.components[TransformComponent::class.java]?.setPosition(Vector3(0.62f, 0.92f, 0.20f))
        bellNode.enabled = false
        parent.addChild(bellNode)
        val gold = matUnlit(COL_BELL)
        addVisual(bellNode, unitSphere, gold, Vector3(0f, 0f, 0f), Vector3(0.052f, 0.056f, 0.052f))
        addVisual(bellNode, unitCylinder, gold, Vector3(0f, 0.07f, 0f), Vector3(0.018f, 0.03f, 0.018f))
        addVisual(bellNode, unitSphere, matUnlit(Color4(0.55f, 0.40f, 0.12f, 1f)), Vector3(0f, -0.055f, 0f), Vector3(0.018f, 0.018f, 0.018f))
        addHitProxy(bellNode, Vector3(0f, 0f, 0f), 0.13f) { onBellTapped() }
        addGuide(bellNode, Vector3.ZERO, 0.15f, GuideKind.BELL)
    }

    private fun buildGifts(parent: Entity) {
        val specs = listOf(
            GiftSpec(Vector3(-0.52f, 0.08f, 0.34f), 0.22f, COL_RED, COL_GOLD, 0),
            GiftSpec(Vector3(-0.46f, 0.08f, 0.50f), 0.18f, COL_PINE, COL_CREAM, 1),
            GiftSpec(Vector3(-0.68f, 0.08f, 0.56f), 0.20f, Color4(0.16f, 0.32f, 0.52f, 1f), COL_GOLD, 2),
        )

        specs.forEachIndexed { index, spec ->
            val group = Entity()
            group.components[TransformComponent::class.java]?.setPosition(spec.pos)
            parent.addChild(group)

            val boxMat = matPbr(spec.box, 0.5f)
            val ribbonMat = matPbr(spec.ribbon, 0.35f, 0.25f, spec.ribbon.times(0.25f))
            val size = spec.size

            addVisual(group, unitBox, boxMat, Vector3(0f, size * 0.5f, 0f), Vector3(size, size, size))
            addVisual(group, unitBox, ribbonMat, Vector3(0f, size * 0.5f, 0f), Vector3(size + 0.006f, size + 0.004f, size * 0.18f))
            addVisual(group, unitBox, ribbonMat, Vector3(0f, size * 0.5f, 0f), Vector3(size * 0.18f, size + 0.004f, size + 0.006f))

            val lidBase = Vector3(0f, size + 0.028f, 0f)
            val lid = Entity()
            lid.components[TransformComponent::class.java]?.setPosition(lidBase)
            group.addChild(lid)
            addVisual(lid, unitBox, boxMat, Vector3.ZERO, Vector3(size + 0.03f, 0.05f, size + 0.03f))
            addVisual(lid, unitBox, ribbonMat, Vector3.ZERO, Vector3(size + 0.034f, 0.052f, 0.045f))
            addVisual(lid, unitBox, ribbonMat, Vector3.ZERO, Vector3(0.045f, 0.052f, size + 0.034f))
            addVisual(lid, unitBox, ribbonMat, Vector3(0f, 0.045f, 0f), Vector3(0.035f, 0.06f, 0.035f), EulerAngles(0f, 0f, 35f))
            addVisual(lid, unitBox, ribbonMat, Vector3(0f, 0.045f, 0f), Vector3(0.035f, 0.06f, 0.035f), EulerAngles(0f, 0f, -35f))

            val toyBase = Vector3(0f, size + 0.12f, 0f)
            val toy = Entity()
            toy.components[TransformComponent::class.java]?.setPosition(toyBase)
            toy.enabled = false
            group.addChild(toy)
            when (spec.toy) {
                0 -> {
                    addVisual(toy, unitSphere, matPbr(COL_SNOW, 0.3f, 0.1f, Color4(0.18f, 0.20f, 0.26f, 1f)), Vector3.ZERO, Vector3(0.055f, 0.055f, 0.055f))
                    addVisual(toy, unitSphere, matPbr(COL_RED, 0.4f), Vector3(0.02f, 0.035f, 0.045f), Vector3(0.012f, 0.012f, 0.012f))
                }
                1 -> {
                    addVisual(toy, unitSphere, matPbr(COL_GOLD, 0.25f, 0.45f), Vector3(0f, 0.03f, 0f), Vector3(0.045f, 0.045f, 0.045f))
                    addVisual(toy, unitCylinder, matPbr(COL_CREAM, 0.5f), Vector3(0f, -0.03f, 0f), Vector3(0.012f, 0.09f, 0.012f))
                }
                else -> {
                    addVisual(toy, unitCone, matPbr(COL_PINE, 0.6f), Vector3(0f, 0.04f, 0f), Vector3(0.06f, 0.13f, 0.06f))
                    addVisual(toy, unitCylinder, matPbr(COL_WOOD, 0.8f), Vector3(0f, -0.05f, 0f), Vector3(0.012f, 0.05f, 0.012f))
                }
            }

            val hit = Entity()
            hit.components.set(
                CollisionComponent(
                    listOf(ShapeResource.createSphere(size * 0.72f)),
                    PhysicsMaterialResource()
                )
            )
            hit.components.set(InteractableComponent())
            hit.components[TransformComponent::class.java]?.setPosition(Vector3(0f, size * 0.5f, 0f))
            group.addChild(hit)

            val gift = Gift(group, lid, lidBase, toy, toyBase, hit)
            gifts.add(gift)
            actions[hit] = { onGiftTapped(gift) }
            pokeTargets.add(PokeTarget(hit, size * 0.72f * 0.65f))
            addGuide(group, Vector3(0f, size * 0.5f, 0f), size * 0.78f, GuideKind.GIFT)
        }
    }

    private fun buildSnow(parent: Entity) {
        val flakeMat = matUnlit(Color4(1f, 1f, 1f, 0.85f), transparent = true)
        for (i in 0 until 170) {
            val x = rnd.nextFloat() * 1.9f - 0.95f
            val y = rnd.nextFloat() * 1.4f + 0.1f
            val z = rnd.nextFloat() * 1.2f - 0.65f
            val scale = 0.005f + rnd.nextFloat() * 0.005f
            val e = addVisual(parent, unitSphere, flakeMat, Vector3(x, y, z), Vector3(scale, scale, scale))
            flakes.add(Flake(e, x, y, z, 0.08f + rnd.nextFloat() * 0.12f, rnd.nextFloat() * 6.28f))
        }
    }

    private fun buildFireworks(parent: Entity) {
        val colors = listOf(
            Color4(1f, 0.78f, 0.30f, 1f),
            Color4(1f, 0.32f, 0.30f, 1f),
            Color4(0.42f, 0.90f, 0.55f, 1f),
            Color4(0.55f, 0.75f, 1f, 1f),
            Color4(1f, 1f, 1f, 1f),
        )
        for (i in 0 until 30) {
            val material = matUnlit(colors[i % colors.size])
            val e = addVisual(parent, unitSphere, material, Vector3(0f, -10f, 0f), Vector3(0.02f, 0.02f, 0.02f))
            e.enabled = false
            sparks.add(Spark(e, material))
        }

        val confettiColors = listOf(COL_GOLD, COL_RED, COL_GREEN_BALL, COL_CREAM, Color4(0.5f, 0.7f, 1f, 1f))
        for (i in 0 until 24) {
            val e = addVisual(
                parent, unitBox, matUnlit(confettiColors[i % confettiColors.size]),
                Vector3(0f, -10f, 0f), Vector3(0.03f, 0.008f, 0.018f)
            )
            e.enabled = false
            confetti.add(Confetti(e))
        }
    }

    private fun buildLights(parent: Entity) {
        // 场景左前方的暖光小灯笼，负责把氛围拉起来
        val lanternMat = matUnlit(COL_LIGHT_WARM)
        addVisual(parent, unitSphere, lanternMat, Vector3(-0.78f, 0.30f, 0.52f), Vector3(0.035f, 0.045f, 0.035f))
        addVisual(parent, unitSphere, lanternMat, Vector3(0.80f, 0.26f, 0.40f), Vector3(0.030f, 0.038f, 0.030f))

        // 树下的氛围光晕，颜色跟随主题
        val glow = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(palette.groundGlow)
        }
        addVisual(parent, unitSphere, glow, Vector3(0f, 0.084f, 0.02f), Vector3(0.62f, 0.004f, 0.50f))

        // 接触阴影：把悬浮的物件"按"回雪地上
        addShadow(parent, Vector3(TREE_CENTER.x, 0f, TREE_CENTER.z), 0.42f, 0.34f)
        addShadow(parent, Vector3(0.62f, 0f, 0.20f), 0.19f, 0.17f)
        addShadow(parent, Vector3(0.62f, 0f, 0.56f), 0.09f, 0.09f)
        addShadow(parent, Vector3(-0.52f, 0f, 0.34f), 0.15f, 0.15f)
        addShadow(parent, Vector3(-0.46f, 0f, 0.50f), 0.13f, 0.13f)
        addShadow(parent, Vector3(-0.68f, 0f, 0.56f), 0.14f, 0.14f)
        addShadow(parent, Vector3(-0.70f, 0f, -0.36f), 0.16f, 0.15f)
        addShadow(parent, Vector3(0.72f, 0f, -0.40f), 0.14f, 0.13f)
    }

    private fun addShadow(parent: Entity, center: Vector3, rx: Float, rz: Float) {
        addVisual(
            parent, unitSphere, matUnlit(palette.shadowColor, transparent = true),
            Vector3(center.x, 0.0875f, center.z), Vector3(rx, 0.0035f, rz)
        )
    }

    // ---------------- 交互逻辑 ----------------

    private fun onOrbTapped(orb: Orb) {
        println("[Christmas] orb tapped color=${orb.color} placed=${orb.placed} phase=$phase")
        if (phase != Phase.DECORATE || orb.placed) return
        if (orbPlaced >= ORB_SLOTS.size) return
        orb.placed = true
        val slot = ORB_SLOTS[orbPlaced]
        orb.slot = orbPlaced
        orbPlaced++
        sfx.play(R.raw.sfx_tap, 0.6f)

        motions.add(
            Motion(
                entity = orb.hit,
                duration = 0.55f,
                fromPos = ORB_STARTS[orb.color],
                toPos = slot,
                fromScale = 1f,
                toScale = 1f,
                popHeight = 0.10f,
                onDone = {
                    sfx.play(R.raw.sfx_chime, 0.85f)
                    lightUpLights(orbPlaced * 8)
                    if (orbPlaced == ORB_SLOTS.size) {
                        hint = "彩球挂好啦，点一下树顶的星星"
                    } else {
                        hint = "很好，再挂 ${ORB_SLOTS.size - orbPlaced} 颗彩球"
                    }
                }
            )
        )
    }

    private fun onStarTapped() {
        if (phase != Phase.DECORATE) return
        if (orbPlaced < ORB_SLOTS.size) {
            hint = "先把 ${ORB_SLOTS.size - orbPlaced} 颗彩球挂上树，再点星星"
            sfx.play(R.raw.sfx_tap, 0.5f)
            return
        }
        phase = Phase.SNOWMAN
        sfx.play(R.raw.sfx_star, 0.9f)
        starLit = true
        starMat?.setBaseColor(Color4(1f, 0.94f, 0.62f, 1f))
        starHalo.enabled = true
        starLight.enabled = true
        lightUpLights(24)
        phaseTitle = "第 2 幕 · 唤醒小雪人"
        hint = "树亮了！雪堆里好像有动静……"
        snowSpeedFactor = 1.15f

        motions.add(
            Motion(
                entity = snowmanRoot,
                duration = 0.75f,
                delay = 0.35f,
                fromScale = 0.05f,
                toScale = 1f,
                popHeight = 0.06f,
                onDone = {
                    snowmanRoot.enabled = true
                    phaseTitle = "第 2 幕 · 唤醒小雪人"
                    hint = "点一下小雪人，跟它打个招呼"
                }
            )
        )
        snowmanRoot.enabled = true
    }

    private fun onSnowmanTapped() {
        if (phase != Phase.SNOWMAN) return
        snowmanTouched()
        snowmanSpinSpeed = 260f
        sfx.play(R.raw.sfx_wave, 0.9f)
        if (snowmanTouches == 1) {
            hint = "小雪人笑啦，再摸摸它，或者给它一杯热可可"
        } else if (snowmanTouches == 2) {
            hint = "它好像有点冷，点一下旁边的热可可"
        }
        checkSnowmanReady()
    }

    private fun onCocoaTapped() {
        if (phase != Phase.SNOWMAN) return
        if (cocoaServed) {
            hint = "小雪已经喝过啦，再陪它玩一玩"
            return
        }
        cocoaServed = true
        snowmanTouched()
        sfx.play(R.raw.sfx_cocoa, 0.9f)
        steam.forEach { it.entity.enabled = true }
        blushLeft.enabled = true
        blushRight.enabled = true
        blushOn = true
        hint = "小雪捧着热可可，脸都红了"
        checkSnowmanReady()
    }

    private fun snowmanTouched() {
        snowmanTouches++
        snowmanPop = 1f
        if (snowmanTouches >= 3) {
            snowmanSpinSpeed = 220f
        }
    }

    private fun checkSnowmanReady() {
        if (snowmanTouches < 3 || bellActive) return
        bellActive = true
        snowmanJump = 0f
        sfx.play(R.raw.sfx_sneeze, 0.95f)
        hint = "啊嚏——小雪打喷嚏，掉出来一个铃铛！"
        bellNode.enabled = true
        motions.add(
            Motion(
                entity = bellNode,
                duration = 0.9f,
                fromPos = Vector3(0.62f, 1.25f, 0.20f),
                toPos = Vector3(0.62f, 0.82f, 0.20f),
                popHeight = 0.06f
            )
        )
    }

    private fun onBellTapped() {
        if (phase != Phase.SNOWMAN || !bellActive) return
        phase = Phase.GIFT
        bellActive = false
        bellNode.enabled = false
        sfx.play(R.raw.sfx_bell, 0.95f)
        phaseTitle = "第 3 幕 · 拆开礼物"
        hint = "三份礼物可以拆了，点开看看"
        gifts.forEachIndexed { index, gift ->
            gift.group.components[TransformComponent::class.java]?.setScaleVector(Vector3(0.92f, 0.92f, 0.92f))
            motions.add(
                Motion(
                    entity = gift.group,
                    duration = 0.5f,
                    delay = index * 0.12f,
                    fromScale = 0.92f,
                    toScale = 1f,
                    popHeight = 0f
                )
            )
        }
    }

    private fun onGiftTapped(gift: Gift) {
        if (phase != Phase.GIFT || gift.opened) return
        gift.opened = true
        giftsOpened++
        sfx.play(R.raw.sfx_unwrap, 0.9f)
        motions.add(
            Motion(
                entity = gift.lid,
                duration = 0.8f,
                fromPos = gift.lidBase,
                toPos = Vector3(gift.lidBase.x + 0.10f, gift.lidBase.y + 0.34f, gift.lidBase.z),
                fromYaw = 0f,
                toYaw = 160f,
                popHeight = 0.02f
            )
        )
        gift.toy.enabled = true
        gift.toy.components[TransformComponent::class.java]?.setScaleVector(Vector3(0.01f, 0.01f, 0.01f))
        motions.add(
            Motion(
                entity = gift.toy,
                duration = 0.7f,
                delay = 0.15f,
                fromPos = gift.toyBase,
                toPos = Vector3(gift.toyBase.x, gift.toyBase.y + 0.16f, gift.toyBase.z),
                fromScale = 0.01f,
                toScale = 1f
            )
        )

        val groupPos = gift.group.components[TransformComponent::class.java]?.position ?: Vector3.ZERO
        burstConfetti(groupPos)
        sfx.play(R.raw.sfx_pop, 0.7f)

        if (giftsOpened >= 3) {
            startFinale()
        } else {
            hint = "还有 ${3 - giftsOpened} 份礼物，继续拆"
        }
    }

    private fun startFinale() {
        phase = Phase.FINALE
        phaseTitle = "Merry Christmas!"
        hint = "圣诞快乐，愿你今夜做个好梦"
        finaleVisible = true
        titlePanel?.enabled = false
        finalePanel?.enabled = true
        snowSpeedFactor = 2.2f
        starLit = true
        sfx.play(R.raw.sfx_finale, 0.95f)

        // 结局彩蛋：星尘从树身散开成星光云，可用「换形态」在树/云/花环/爱心之间切换
        morphTo(DustShape.CLOUD)

        val sceneRoot = root ?: return
        val burstAt = listOf(
            Vector3(-0.38f, 1.18f, -0.42f),
            Vector3(0.34f, 1.34f, -0.50f),
            Vector3(0.00f, 1.06f, -0.28f),
            Vector3(-0.10f, 1.42f, -0.62f),
            Vector3(0.42f, 1.06f, -0.30f),
            Vector3(-0.46f, 1.30f, -0.35f),
        )
        burstAt.forEachIndexed { index, pos ->
            motions.add(
                Motion(
                    entity = sceneRoot,
                    duration = 0.01f,
                    delay = 0.55f + index * 0.45f,
                    onDone = { launchFirework(pos) }
                )
            )
        }
        launchFirework(burstAt[0])
    }

    // ---------------- 每帧更新 ----------------

    private fun updateMotions(dt: Float) {
        val iterator = motions.iterator()
        while (iterator.hasNext()) {
            val motion = iterator.next()
            if (motion.delay > 0f) {
                motion.delay -= dt
                continue
            }
            motion.time += dt
            val raw = (motion.time / motion.duration).coerceIn(0f, 1f)
            val t = 1f - (1f - raw) * (1f - raw) * (1f - raw)
            val tf = motion.transform
            if (tf == null) {
                iterator.remove()
                continue
            }

            motion.fromPos?.let { from ->
                val to = motion.toPos ?: from
                val x = from.x + (to.x - from.x) * t
                val y = from.y + (to.y - from.y) * t + sin(raw * PI.toFloat()) * motion.popHeight
                val z = from.z + (to.z - from.z) * t
                tf.setPosition(Vector3(x, y, z))
            }
            val fromScale = motion.fromScale
            val toScale = motion.toScale
            if (fromScale != null && toScale != null) {
                val s = fromScale + (toScale - fromScale) * t
                tf.setScaleVector(Vector3(s, s, s))
            }
            val fromYaw = motion.fromYaw
            val toYaw = motion.toYaw
            if (fromYaw != null && toYaw != null) {
                val yaw = fromYaw + (toYaw - fromYaw) * t
                tf.setEulerAngles(EulerAngles(0f, yaw, 0f))
            }
            if (raw >= 1f) {
                motion.onDone?.invoke()
                iterator.remove()
            }
        }
    }

    private fun updateSnow(dt: Float) {
        for (flake in flakes) {
            flake.y -= flake.speed * dt * snowSpeedFactor
            if (flake.y < 0.06f) {
                flake.y = 1.45f + rnd.nextFloat() * 0.12f
                flake.x = rnd.nextFloat() * 1.9f - 0.95f
                flake.z = rnd.nextFloat() * 1.2f - 0.65f
            }
            val sway = sin(elapsed * 1.2f + flake.phase) * 0.02f
            flake.entity.components[TransformComponent::class.java]
                ?.setPosition(Vector3(flake.x + sway, flake.y, flake.z))
        }
    }

    private fun updateTwinkle() {
        treeLights.forEach { light ->
            if (!light.lit) return@forEach
            val tf = light.entity.components[TransformComponent::class.java] ?: return@forEach
            val base = if (starLit) 1.35f else 1f
            val k = (0.85f + 0.20f * sin(elapsed * 3.4f + light.index * 0.9f)) * base
            tf.setScaleVector(Vector3(0.014f * k, 0.014f * k, 0.014f * k))
            val haloK = 2.3f + 0.7f * sin(elapsed * 3.4f + light.index * 0.9f)
            light.halo.components[TransformComponent::class.java]
                ?.setScaleVector(Vector3(haloK, haloK, haloK))
        }
        if (starLit) {
            starNode.components[TransformComponent::class.java]?.let { tf ->
                val k = 1f + 0.08f * sin(elapsed * 2.6f)
                tf.setScaleVector(Vector3(k, k, k))
            }
            val haloK = 1f + 0.10f * sin(elapsed * 2.6f)
            starHalo.components[TransformComponent::class.java]
                ?.setScaleVector(Vector3(haloK, haloK, haloK))
        }
    }

    private fun updateSnowman(dt: Float) {
        if (!snowmanRoot.enabled) return
        val tf = snowmanRoot.components[TransformComponent::class.java] ?: return
        if (snowmanSpinSpeed != 0f) {
            snowmanSpin += snowmanSpinSpeed * dt
            snowmanSpinSpeed *= (1f - dt * 1.8f)
            if (snowmanSpinSpeed < 8f) snowmanSpinSpeed = 0f
        }
        if (snowmanJump >= 0f) {
            snowmanJump += dt * 1.5f
            if (snowmanJump > 1f) snowmanJump = -1f
        }
        val jumpOffset = if (snowmanJump >= 0f) sin(snowmanJump * PI.toFloat()) * 0.12f else 0f
        val bob = sin(elapsed * 2.2f) * 0.006f
        tf.setPosition(Vector3(0.62f, snowmanBaseY + bob + jumpOffset, 0.20f))
        tf.setEulerAngles(EulerAngles(0f, snowmanSpin, 0f))

        if (snowmanPop > 0f) {
            snowmanPop = (snowmanPop - dt * 2.6f).coerceAtLeast(0f)
            val phase = 1f - snowmanPop
            val k = 1f + 0.10f * sin(phase * PI.toFloat())
            val bodyTf = snowmanBody.components[TransformComponent::class.java]
            bodyTf?.setScaleVector(Vector3(k, k, k))
        }

        if (blushOn) {
            // 腮红随呼吸微微放大，保留一点生命感
            val k = 1f + 0.10f * sin(elapsed * 3f)
            blushLeft.components[TransformComponent::class.java]
                ?.setScaleVector(Vector3(0.022f * k, 0.012f, 0.014f))
            blushRight.components[TransformComponent::class.java]
                ?.setScaleVector(Vector3(0.022f * k, 0.012f, 0.014f))
        }
    }

    private fun updateBell(dt: Float) {
        if (!bellNode.enabled) return
        bellNode.components[TransformComponent::class.java]?.let { tf ->
            val pos = tf.position
            tf.setPosition(Vector3(0.62f, pos.y + sin(elapsed * 2.4f) * 0.0015f, 0.20f))
            tf.setEulerAngles(EulerAngles(0f, elapsed * 140f, 0f))
        }
    }

    private fun updateGifts(dt: Float) {
        gifts.forEach { gift ->
            if (!gift.opened) return@forEach
            val tf = gift.toy.components[TransformComponent::class.java] ?: return@forEach
            tf.setEulerAngles(EulerAngles(0f, elapsed * 120f, 0f))
        }
    }

    private fun updateEffects(dt: Float) {
        // 烟花
        for (spark in sparks) {
            if (!spark.entity.enabled) continue
            spark.life -= dt
            if (spark.life <= 0f) {
                spark.entity.enabled = false
                continue
            }
            val tf = spark.entity.components[TransformComponent::class.java] ?: continue
            val pos = tf.position
            val nx = pos.x + spark.vx * dt
            val ny = pos.y + spark.vy * dt
            val nz = pos.z + spark.vz * dt
            spark.vy -= 2.0f * dt
            val fade = (spark.life / 2.6f).coerceIn(0.25f, 1f)
            tf.setPosition(Vector3(nx, ny, nz))
            tf.setScaleVector(Vector3(0.038f * fade, 0.038f * fade, 0.038f * fade))
        }

        // 彩纸
        for (piece in confetti) {
            if (!piece.entity.enabled) continue
            piece.life -= dt
            if (piece.life <= 0f) {
                piece.entity.enabled = false
                continue
            }
            val tf = piece.entity.components[TransformComponent::class.java] ?: continue
            val pos = tf.position
            piece.vy -= 2.6f * dt
            piece.spin += dt * 8f
            tf.setPosition(Vector3(pos.x + piece.vx * dt, pos.y + piece.vy * dt, pos.z + piece.vz * dt))
            tf.setEulerAngles(EulerAngles(piece.spin, piece.spin * 0.7f, piece.spin * 0.5f))
        }

        // 热可可蒸汽
        for (puff in steam) {
            if (!puff.entity.enabled) continue
            val tf = puff.entity.components[TransformComponent::class.java] ?: continue
            val cycle = 2.4f
            val t = ((elapsed + puff.index * 0.45f) % cycle) / cycle
            val y = 0.26f + t * 0.34f
            val sway = sin((elapsed + puff.index) * 1.6f) * 0.02f
            val k = 0.008f + t * 0.022f
            tf.setPosition(Vector3(0.62f + sway, y, 0.56f))
            tf.setScaleVector(Vector3(k, k, k))
        }
    }

    // ---------------- 特效与工具 ----------------

    private fun lightUpLights(count: Int) {
        treeLights.forEach { light ->
            if (light.lit || light.index >= count) return@forEach
            light.lit = true
            light.material.setBaseColor(if (light.index % 3 == 0) COL_LIGHT_WARM else COL_LIGHT_ON)
            light.halo.enabled = true
        }
    }

    private fun launchFirework(origin: Vector3) {
        sfx.play(R.raw.sfx_firework, 0.85f)
        sparks.forEachIndexed { index, spark ->
            val theta = rnd.nextFloat() * 2f * PI.toFloat()
            val phi = acos(2f * rnd.nextFloat() - 1f)
            val speed = 1.6f + rnd.nextFloat() * 1.8f
            spark.vx = sin(phi) * cos(theta) * speed
            spark.vy = cos(phi) * speed
            spark.vz = sin(phi) * sin(theta) * speed
            spark.life = 1.8f + rnd.nextFloat() * 0.9f
            spark.entity.enabled = true
            spark.entity.components[TransformComponent::class.java]?.setPosition(
                Vector3(origin.x + rnd.nextFloat() * 0.02f, origin.y, origin.z + rnd.nextFloat() * 0.02f)
            )
            spark.material.setBaseColor(
                if (index % 2 == 0) Color4(1f, 0.82f, 0.38f, 1f) else Color4(1f, 0.95f, 0.80f, 1f)
            )
        }
    }

    private fun burstConfetti(origin: Vector3) {
        confetti.forEachIndexed { index, piece ->
            val angle = (index / confetti.size.toFloat()) * 2f * PI.toFloat()
            val speed = 0.55f + rnd.nextFloat() * 0.8f
            piece.vx = cos(angle) * speed * 0.6f
            piece.vy = 1.1f + rnd.nextFloat() * 1.1f
            piece.vz = sin(angle) * speed * 0.6f
            piece.life = 1.1f + rnd.nextFloat() * 0.8f
            piece.spin = rnd.nextFloat() * 6f
            piece.entity.enabled = true
            piece.entity.components[TransformComponent::class.java]?.setPosition(
                Vector3(origin.x, origin.y + 0.12f, origin.z)
            )
        }
    }

    // ---------------- 建模工具 ----------------

    private fun addVisual(
        parent: Entity,
        mesh: MeshResource,
        material: Material,
        position: Vector3,
        scale: Vector3 = Vector3.ONE,
        angles: EulerAngles? = null,
    ): Entity {
        val entity = Entity()
        entity.components.set(ModelComponent(mesh, material))
        entity.components[TransformComponent::class.java]?.apply {
            setPosition(position)
            setScaleVector(scale)
            if (angles != null) setEulerAngles(angles)
        }
        parent.addChild(entity)
        return entity
    }

    private fun addHitProxy(parent: Entity, position: Vector3, radius: Float, onTap: () -> Unit): Entity {
        val entity = Entity()
        entity.components.set(
            CollisionComponent(
                listOf(ShapeResource.createSphere(radius)),
                PhysicsMaterialResource()
            )
        )
        entity.components.set(InteractableComponent())
        entity.components[TransformComponent::class.java]?.setPosition(position)
        parent.addChild(entity)
        actions[entity] = onTap
        pokeTargets.add(PokeTarget(entity, radius * 0.65f))
        return entity
    }

    // ---------------- 引导 / 瞄准 / 命中反馈 ----------------

    /** 可点目标外圈的呼吸光晕，只在每个幕的第一次交互前出现。 */
    private fun addGuide(parent: Entity, position: Vector3, radius: Float, kind: GuideKind) {
        if (!guideEnabled) return
        val mat = guideMaterial ?: matGlow(Color4(0.40f, 0.36f, 0.26f, 1f)).also { guideMaterial = it }
        val halo = addVisual(parent, unitSphere, mat, position, Vector3(radius, radius, radius))
        halo.enabled = false
        guides.add(Guide(halo, kind, radius))
    }

    private fun updateGuides() {
        if (!guideEnabled || guides.isEmpty()) return
        val allowed = !guidedActs.contains(phase)
        guides.forEach { guide ->
            val shouldShow = allowed && when (phase) {
                Phase.DECORATE -> when (guide.kind) {
                    GuideKind.ORB -> orbPlaced < ORB_SLOTS.size
                    GuideKind.STAR -> orbPlaced >= ORB_SLOTS.size
                    else -> false
                }
                Phase.SNOWMAN -> when (guide.kind) {
                    GuideKind.SNOWMAN, GuideKind.COCOA -> true
                    GuideKind.BELL -> bellActive
                    else -> false
                }
                Phase.GIFT -> when (guide.kind) {
                    GuideKind.BELL -> bellActive
                    GuideKind.GIFT -> true
                    else -> false
                }
                Phase.FINALE -> false
            }
            guide.halo.enabled = shouldShow
            if (shouldShow) {
                val k = guide.base * (1f + 0.16f * sin(elapsed * 3.4f))
                guide.halo.components[TransformComponent::class.java]?.setScaleVector(Vector3(k, k, k))
            }
        }
    }

    private fun updateAimDots() {
        if (aimDots.isEmpty()) return
        val pose = controllerProvider.latestData?.right
        if (pose == null) {
            aimDots.forEach { it.enabled = false }
            return
        }
        val origin = pose.position
        val dir = pose.rotation.rotateVector(Vector3(0f, 0f, -1f)).normalize()
        aimDots.forEachIndexed { index, dot ->
            val dist = 0.14f + index * 0.16f
            val world = Vector3(
                origin.x + dir.x * dist,
                origin.y + dir.y * dist,
                origin.z + dir.z * dist
            )
            dot.enabled = true
            dot.components[TransformComponent::class.java]?.setPosition(worldToSceneLocal(world))
        }
    }

    private fun updateFlashes(dt: Float) {
        flashes.forEach { flash ->
            if (!flash.entity.enabled) return@forEach
            flash.life -= dt
            if (flash.life <= 0f) {
                flash.entity.enabled = false
                return@forEach
            }
            val t = 1f - flash.life / FLASH_LIFE
            val s = 0.035f + 0.085f * t
            flash.entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(s, s, s))
        }
    }

    private fun spawnFlash(worldPos: Vector3) {
        val flash = flashes.firstOrNull { !it.entity.enabled } ?: return
        flash.entity.enabled = true
        flash.life = FLASH_LIFE
        flash.entity.components[TransformComponent::class.java]?.apply {
            setPosition(worldToSceneLocal(worldPos))
            setScaleVector(Vector3(0.03f, 0.03f, 0.03f))
        }
    }

    private fun worldToSceneLocal(world: Vector3): Vector3 = Vector3(
        (world.x - ROOT_POS.x) / ROOT_SCALE,
        (world.y - ROOT_POS.y) / ROOT_SCALE,
        (world.z - ROOT_POS.z) / ROOT_SCALE
    )

    private fun matPbr(
        color: Color4,
        roughness: Float = 0.55f,
        metallic: Float = 0f,
        emissive: Color4? = null,
    ): PhysicallyBasedMaterial {
        val material = PhysicallyBasedMaterial.create()
        material.setBaseColor(color)
        material.setRoughness(roughness)
        material.setMetallic(metallic)
        if (emissive != null) material.setEmissiveColor(emissive)
        return material
    }

    private fun matUnlit(color: Color4, transparent: Boolean = false): UnlitMaterial {
        val material = if (transparent) {
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply { setOpacity(color.alpha) }
        } else {
            UnlitMaterial.create(BlendingMode.OPAQUE)
        }
        material.setBaseColor(color)
        return material
    }

    // 加色光晕：没有后处理 bloom 时用它伪造"发亮"的观感
    private fun matGlow(color: Color4 = palette.haloColor): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(color)
        }

    // 透明度需要为每一缕热气单独准备，避免共享材质互相影响
    private fun UnlitMaterial.copyForSteam(): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 1f, 1f, 0.35f))
            setOpacity(0.35f)
        }

    private fun acos(x: Float): Float = kotlin.math.acos(x.toDouble()).toFloat()
}
