package com.wonderland.christmas.content

import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System

/**
 * 每帧驱动：[SpatialView] 的 update 回调在 Stage 里不一定逐帧触发，
 * 因此把动画推进放到全局 ECS 系统里。
 */
class SceneTicker : System() {

    override fun update(context: SceneUpdateContext) {
        activeController?.tickFrame(context.deltaTime)
    }

    companion object {
        @Volatile
        var activeController: ChristmasController? = null

        private var registered = false

        fun ensureRegistered() {
            if (registered) return
            System.register(SceneTicker::class.java)
            registered = true
        }

        fun unregisterIfIdle() {
            if (!registered) return
            if (activeController != null) return
            System.unregister(SceneTicker::class.java)
            registered = false
        }
    }
}
