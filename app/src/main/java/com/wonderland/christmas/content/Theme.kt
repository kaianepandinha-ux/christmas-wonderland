package com.wonderland.christmas.content

import com.pico.spatial.core.math.Color4

/**
 * 主题层：场景里所有颜色、灯光色温、光晕强度都从这里取，
 * 换主题只需要换一份 [ChristmasPalette]，场景结构、交互和素材全部不动。
 */
enum class ThemeId(val label: String) {
    CLASSIC("经典圣诞夜"),
    ICE_BLUE("冰雪星蓝"),
    WARM_CABIN("暖金木屋");

    fun next(): ThemeId = entries[(ordinal + 1) % entries.size]
}

class ChristmasPalette(
    val snow: Color4,
    val wood: Color4,
    val pineDark: Color4,
    val pine: Color4,
    val red: Color4,
    val gold: Color4,
    val greenBall: Color4,
    val carrot: Color4,
    val coal: Color4,
    val blush: Color4,
    val cocoa: Color4,
    val cream: Color4,
    val lightOff: Color4,
    val lightOn: Color4,
    val lightWarm: Color4,
    val hat: Color4,
    val bell: Color4,
    // 灯光与氛围
    val haloColor: Color4,
    val backdrop: Color4,
    val snowEdge: Color4,
    val snowEdgeOuter: Color4,
    val starCore: Color4,
    val starFlare: Color4,
    val ambientWarm: Color4,
    val ambientWarmIntensity: Float,
    val ambientCool: Color4,
    val ambientCoolIntensity: Float,
    val moonColor: Color4,
    val moonIntensity: Float,
    val groundGlow: Color4,
    val shadowColor: Color4,
)

private fun c(r: Float, g: Float, b: Float, a: Float = 1f) = Color4(r, g, b, a)

val CLASSIC_PALETTE = ChristmasPalette(
    snow = c(0.97f, 0.98f, 1f),
    wood = c(0.35f, 0.22f, 0.13f),
    pineDark = c(0.07f, 0.26f, 0.15f),
    pine = c(0.11f, 0.35f, 0.19f),
    red = c(0.80f, 0.11f, 0.14f),
    gold = c(0.98f, 0.75f, 0.26f),
    greenBall = c(0.16f, 0.56f, 0.33f),
    carrot = c(0.96f, 0.47f, 0.09f),
    coal = c(0.07f, 0.07f, 0.08f),
    blush = c(0.98f, 0.47f, 0.50f),
    cocoa = c(0.44f, 0.24f, 0.14f),
    cream = c(0.98f, 0.93f, 0.82f),
    lightOff = c(0.88f, 0.74f, 0.46f),
    lightOn = c(1.00f, 0.86f, 0.52f),
    lightWarm = c(1.00f, 0.62f, 0.28f),
    hat = c(0.16f, 0.26f, 0.44f),
    bell = c(0.98f, 0.78f, 0.30f),
    haloColor = c(0.52f, 0.38f, 0.16f),
    backdrop = c(0.06f, 0.16f, 0.12f, 0.20f),
    snowEdge = c(0.97f, 0.98f, 1f, 0.55f),
    snowEdgeOuter = c(0.97f, 0.98f, 1f, 0.22f),
    starCore = c(1.00f, 0.86f, 0.52f, 0.90f),
    starFlare = c(1.00f, 0.62f, 0.28f, 0.90f),
    ambientWarm = c(1f, 0.72f, 0.42f),
    ambientWarmIntensity = 2.6f,
    ambientCool = c(0.62f, 0.76f, 1f),
    ambientCoolIntensity = 1.1f,
    moonColor = c(0.85f, 0.90f, 1f),
    moonIntensity = 0.9f,
    groundGlow = c(1f, 0.62f, 0.28f, 0.45f),
    shadowColor = c(0.05f, 0.09f, 0.12f, 0.26f),
)

val ICE_BLUE_PALETTE = ChristmasPalette(
    snow = c(0.90f, 0.96f, 1.00f),
    wood = c(0.30f, 0.26f, 0.26f),
    pineDark = c(0.05f, 0.20f, 0.30f),
    pine = c(0.09f, 0.33f, 0.45f),
    red = c(0.72f, 0.16f, 0.34f),
    gold = c(0.60f, 0.86f, 1.00f),
    greenBall = c(0.20f, 0.62f, 0.86f),
    carrot = c(0.98f, 0.62f, 0.32f),
    coal = c(0.06f, 0.09f, 0.14f),
    blush = c(0.94f, 0.55f, 0.62f),
    cocoa = c(0.36f, 0.26f, 0.28f),
    cream = c(0.93f, 0.97f, 1.00f),
    lightOff = c(0.62f, 0.78f, 0.92f),
    lightOn = c(0.82f, 0.95f, 1.00f),
    lightWarm = c(0.55f, 0.82f, 1.00f),
    hat = c(0.10f, 0.17f, 0.36f),
    bell = c(0.86f, 0.93f, 1.00f),
    haloColor = c(0.26f, 0.46f, 0.82f),
    backdrop = c(0.06f, 0.20f, 0.36f, 0.26f),
    snowEdge = c(0.90f, 0.96f, 1f, 0.55f),
    snowEdgeOuter = c(0.90f, 0.96f, 1f, 0.22f),
    starCore = c(0.82f, 0.95f, 1.00f, 0.90f),
    starFlare = c(0.55f, 0.82f, 1.00f, 0.90f),
    ambientWarm = c(0.58f, 0.76f, 1.00f),
    ambientWarmIntensity = 2.4f,
    ambientCool = c(0.40f, 0.56f, 0.92f),
    ambientCoolIntensity = 1.3f,
    moonColor = c(0.78f, 0.88f, 1.00f),
    moonIntensity = 1.05f,
    groundGlow = c(0.44f, 0.66f, 1f, 0.40f),
    shadowColor = c(0.04f, 0.10f, 0.20f, 0.28f),
)

val WARM_CABIN_PALETTE = ChristmasPalette(
    snow = c(0.99f, 0.95f, 0.87f),
    wood = c(0.42f, 0.26f, 0.14f),
    pineDark = c(0.11f, 0.21f, 0.12f),
    pine = c(0.18f, 0.32f, 0.16f),
    red = c(0.86f, 0.24f, 0.12f),
    gold = c(1.00f, 0.80f, 0.34f),
    greenBall = c(0.24f, 0.58f, 0.28f),
    carrot = c(0.98f, 0.52f, 0.10f),
    coal = c(0.09f, 0.07f, 0.06f),
    blush = c(0.99f, 0.50f, 0.44f),
    cocoa = c(0.48f, 0.26f, 0.14f),
    cream = c(1.00f, 0.94f, 0.80f),
    lightOff = c(0.92f, 0.78f, 0.52f),
    lightOn = c(1.00f, 0.84f, 0.48f),
    lightWarm = c(1.00f, 0.66f, 0.28f),
    hat = c(0.26f, 0.22f, 0.20f),
    bell = c(1.00f, 0.82f, 0.34f),
    haloColor = c(0.72f, 0.48f, 0.18f),
    backdrop = c(0.22f, 0.12f, 0.05f, 0.24f),
    snowEdge = c(0.99f, 0.95f, 0.87f, 0.55f),
    snowEdgeOuter = c(0.99f, 0.95f, 0.87f, 0.22f),
    starCore = c(1.00f, 0.84f, 0.48f, 0.92f),
    starFlare = c(1.00f, 0.66f, 0.28f, 0.92f),
    ambientWarm = c(1.00f, 0.74f, 0.42f),
    ambientWarmIntensity = 3.1f,
    ambientCool = c(0.86f, 0.70f, 0.48f),
    ambientCoolIntensity = 0.8f,
    moonColor = c(1.00f, 0.88f, 0.70f),
    moonIntensity = 0.8f,
    groundGlow = c(1f, 0.66f, 0.30f, 0.50f),
    shadowColor = c(0.12f, 0.08f, 0.04f, 0.28f),
)

fun paletteOf(id: ThemeId): ChristmasPalette = when (id) {
    ThemeId.CLASSIC -> CLASSIC_PALETTE
    ThemeId.ICE_BLUE -> ICE_BLUE_PALETTE
    ThemeId.WARM_CABIN -> WARM_CABIN_PALETTE
}
