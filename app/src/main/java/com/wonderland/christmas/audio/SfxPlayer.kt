package com.wonderland.christmas.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.wonderland.christmas.R

/**
 * 简单的音效播放器：SoundPool 播放短音效，BGM 单独一条循环流。
 */
class SfxPlayer(context: Context) {

    private val pool: SoundPool

    private val soundIds = HashMap<Int, Int>()

    private var bgmId = 0
    private var bgmStream = 0

    init {
        pool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()

        listOf(
            R.raw.sfx_chime,
            R.raw.sfx_star,
            R.raw.sfx_wave,
            R.raw.sfx_spin,
            R.raw.sfx_cocoa,
            R.raw.sfx_sneeze,
            R.raw.sfx_bell,
            R.raw.sfx_unwrap,
            R.raw.sfx_pop,
            R.raw.sfx_firework,
            R.raw.sfx_finale,
            R.raw.sfx_tap,
        ).forEach { res ->
            soundIds[res] = pool.load(context, res, 1)
        }
        bgmId = pool.load(context, R.raw.bgm_musicbox, 1)
    }

    fun play(resId: Int, volume: Float = 0.9f) {
        val id = soundIds[resId] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun startBgm(): Boolean {
        if (bgmId == 0) return false
        if (bgmStream != 0) return true
        bgmStream = pool.play(bgmId, 0.30f, 0.30f, 0, -1, 1f)
        return bgmStream != 0
    }

    fun stopBgm() {
        if (bgmStream != 0) {
            pool.stop(bgmStream)
            bgmStream = 0
        }
    }

    fun release() {
        stopBgm()
        pool.release()
    }
}
