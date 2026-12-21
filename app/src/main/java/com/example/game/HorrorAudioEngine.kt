package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time procedural horror audio synthesizer + looping user-supplied horror music track.
 */
class HorrorAudioEngine(private val context: Context) {
  private val sampleRate = 22050
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var droneJob: Job? = null
  private var musicPlayer: MediaPlayer? = null
  private var duckJob: Job? = null

  @Volatile var enabled: Boolean = true
    set(value) {
      field = value
      updateMusicVolume(if (value) baseMusicVol else 0f)
    }

  @Volatile private var tension: Float = 0.15f
  @Volatile private var isPlaying: Boolean = false
  @Volatile private var baseMusicVol: Float = 0.42f

  fun setTension(level: Float) {
    tension = level.coerceIn(0f, 1f)
  }

  private fun updateMusicVolume(vol: Float) {
    val v = vol.coerceIn(0f, 1f)
    runCatching {
      musicPlayer?.setVolume(v, v)
    }
  }

  fun duckMusicBriefly(durationMs: Long = 1600L) {
    if (!enabled) return
    duckJob?.cancel()
    duckJob = scope.launch {
      updateMusicVolume(0.14f)
      delay(durationMs)
      if (enabled && isPlaying) updateMusicVolume(baseMusicVol)
    }
  }

  fun startAmbience() {
    isPlaying = true
    startMusicLoop()
    if (droneJob?.isActive == true) return
    droneJob = scope.launch {
      val bufSamples = 2048
      val minBuf = AudioTrack.getMinBufferSize(
        sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(bufSamples * 2)
      val track = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build(),
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build(),
        )
        .setBufferSizeInBytes(minBuf)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()

      try {
        track.play()
        val buf = ShortArray(bufSamples)
        var t = 0.0
        val dt = 1.0 / sampleRate
        val rng = Random(404)
        var lastNoise = 0.0
        while (isActive && isPlaying) {
          if (!enabled) {
            buf.fill(0)
            track.write(buf, 0, buf.size)
            continue
          }
          val tens = tension
          for (i in 0 until bufSamples) {
            // Subtle deep hospital sub-drone + heartbeat underneath horror_music.m4a
            val sub = sin(2.0 * PI * 42.0 * t) * (0.14 + tens * 0.12)
            val hum = sin(2.0 * PI * 60.0 * t) * 0.03
            val eerieFifth = sin(2.0 * PI * (63.4 + sin(t * 0.35) * 1.4) * t) * (0.04 + tens * 0.10)
            val raw = (rng.nextDouble() - 0.5) * 0.09
            lastNoise = lastNoise * 0.94 + raw * 0.06
            val beatRate = 1.0 + tens * 1.25
            val phase = (t * beatRate) % 1.0
            val thump = if (tens > 0.32f) {
              val b1 = if (phase < 0.09) sin(phase / 0.09 * PI) * exp(-phase * 22.0) else 0.0
              val b2 = if (phase in 0.16..0.24) sin((phase - 0.16) / 0.08 * PI) * 0.65 * exp(-(phase - 0.16) * 24.0) else 0.0
              (b1 + b2) * tens * 0.55
            } else 0.0
            val sample = (sub + hum + eerieFifth + lastNoise + thump) * 0.36
            buf[i] = (sample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
            t += dt
          }
          track.write(buf, 0, buf.size)
        }
      } catch (_: Exception) {
        // Audio track closed or unavailable on headless environment
      } finally {
        try { track.stop() } catch (_: Exception) {}
        try { track.release() } catch (_: Exception) {}
      }
    }
  }

  private fun startMusicLoop() {
    runCatching {
      if (musicPlayer == null) {
        musicPlayer = MediaPlayer.create(context.applicationContext, R.raw.horror_music)?.apply {
          isLooping = true
          setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build(),
          )
        }
      }
      val v = if (enabled) baseMusicVol else 0f
      musicPlayer?.setVolume(v, v)
      if (musicPlayer?.isPlaying == false) {
        musicPlayer?.start()
      }
    }
  }

  fun pauseAmbience() {
    runCatching {
      if (musicPlayer?.isPlaying == true) musicPlayer?.pause()
    }
    updateMusicVolume(0f)
  }

  fun resumeAmbience() {
    if (!isPlaying) return
    val v = if (enabled) baseMusicVol else 0f
    runCatching {
      musicPlayer?.setVolume(v, v)
      if (enabled && musicPlayer?.isPlaying == false) musicPlayer?.start()
    }
  }

  fun stopAmbience() {
    isPlaying = false
    duckJob?.cancel()
    duckJob = null
    droneJob?.cancel()
    droneJob = null
    runCatching {
      musicPlayer?.stop()
      musicPlayer?.release()
    }
    musicPlayer = null
  }

  fun playFootstep(isSprint: Boolean, isCrouch: Boolean) {
    if (!enabled) return
    val dur = if (isSprint) 0.12f else if (isCrouch) 0.08f else 0.105f
    val vol = if (isSprint) 0.62f else if (isCrouch) 0.22f else 0.44f
    playBurst(dur) { p, t, rng ->
      val env = exp(-t * 28.0)
      // Heavy heel strike + hard echoing tile click + subtle wet blood squelch
      val heel = sin(2.0 * PI * (if (isSprint) 128.0 else 96.0) * t) * 0.72
      val echo = if (t > 0.032) sin(2.0 * PI * 210.0 * (t - 0.032)) * 0.28 * exp(-(t - 0.032) * 34.0) else 0.0
      val scuff = (rng.nextDouble() - 0.5) * 0.72 * (1.0 - p)
      (heel + echo + scuff) * env * vol
    }
  }

  fun playLand(intensity: Float) {
    if (!enabled) return
    val vol = (0.48f + intensity * 0.45f).coerceAtMost(0.88f)
    playBurst(0.22f) { _, t, rng ->
      val env = exp(-t * 17.0)
      val thud = sin(2.0 * PI * (72.0 - t * 185.0).coerceAtLeast(30.0) * t) * 0.95
      val grit = (rng.nextDouble() - 0.5) * 0.42 * exp(-t * 24.0)
      (thud + grit) * env * vol
    }
  }

  fun playFlashlightClick() {
    if (!enabled) return
    playBurst(0.055f) { _, t, rng ->
      val c1 = if (t < 0.012) exp(-t * 260.0) * (sin(2.0 * PI * 2400.0 * t) + (rng.nextDouble() - 0.5)) else 0.0
      val c2 = if (t in 0.022..0.045) exp(-(t - 0.022) * 280.0) * sin(2.0 * PI * 3100.0 * t) * 0.7 else 0.0
      (c1 + c2) * 0.44
    }
  }

  fun playDrawerSlide(isMetal: Boolean, opening: Boolean) {
    if (!enabled) return
    val dur = if (isMetal) 0.44f else 0.38f
    playBurst(dur) { p, t, rng ->
      val env = sin(p * PI) * (0.75 + 0.25 * sin(t * 58.0))
      val freq = if (isMetal) {
        if (opening) 380.0 + p * 120.0 else 480.0 - p * 140.0
      } else {
        if (opening) 165.0 + p * 40.0 else 195.0 - p * 45.0
      }
      val scrape = sin(2.0 * PI * freq * t) * 0.28 + (rng.nextDouble() - 0.5) * (if (isMetal) 0.56 else 0.42)
      val endClunk = if (p > 0.90) sin(2.0 * PI * (if (isMetal) 240.0 else 110.0) * t) * exp(-(p - 0.90) * 60.0) * 0.72 else 0.0
      (scrape * env * 0.32) + endClunk * 0.34
    }
  }

  fun playDoorCreak(opening: Boolean) {
    if (!enabled) return
    playBurst(0.58f) { p, t, _ ->
      val env = sin(p * PI)
      val base = if (opening) 245.0 + sin(p * 12.0) * 38.0 + p * 115.0 else 330.0 - p * 125.0
      val saw = ((t * base) % 1.0) * 2.0 - 1.0
      val squeak = sin(2.0 * PI * base * 1.9 * t) * 0.28
      (saw * 0.22 + squeak * 0.16) * env
    }
  }

  fun playLockedRattle() {
    if (!enabled) return
    playBurst(0.24f) { p, t, rng ->
      val r1 = if (p < 0.35) exp(-t * 40.0) else 0.0
      val r2 = if (p in 0.45..0.85) exp(-(t - 0.10) * 42.0) else 0.0
      (sin(2.0 * PI * 320.0 * t) * 0.45 + (rng.nextDouble() - 0.5) * 0.65) * (r1 + r2) * 0.45
    }
  }

  fun playUnlock() {
    if (!enabled) return
    playBurst(0.32f) { _, t, _ ->
      val k1 = if (t < 0.10) sin(2.0 * PI * 860.0 * t) * exp(-t * 28.0) else 0.0
      val k2 = if (t in 0.12..0.28) sin(2.0 * PI * 540.0 * (t - 0.12)) * exp(-(t - 0.12) * 20.0) else 0.0
      (k1 + k2) * 0.42
    }
  }

  fun playItemPickup() {
    if (!enabled) return
    playBurst(0.24f) { _, t, _ ->
      val n1 = sin(2.0 * PI * 520.0 * t) * exp(-t * 18.0) * 0.38
      val n2 = if (t > 0.07) sin(2.0 * PI * 780.0 * (t - 0.07)) * exp(-(t - 0.07) * 18.0) * 0.38 else 0.0
      n1 + n2
    }
  }

  fun playCrowbarPry() {
    if (!enabled) return
    playBurst(0.40f) { _, t, rng ->
      val clang = sin(2.0 * PI * 610.0 * t) * exp(-t * 11.0) * 0.46
      val crack = if (t > 0.14) ((rng.nextDouble() - 0.5) * 1.15) * exp(-(t - 0.14) * 30.0) else 0.0
      (clang + crack) * 0.56
    }
  }

  /** Terrifying layered monster arrival sound: guttural sub-bass growl, distorted roar, shriek & panic gasp! */
  fun playScareSting() {
    if (!enabled) return
    duckMusicBriefly(1800L)
    playBurst(1.65f) { p, t, rng ->
      val env = (1.0 - exp(-t * 48.0)) * exp(-t * 1.65)
      // Deep vibrating monster throat growl
      val growlMod = 0.65 + 0.35 * sin(2.0 * PI * 19.0 * t)
      val growl = (sin(2.0 * PI * (68.0 - p * 18.0) * t) + sin(2.0 * PI * 102.5 * t) * 0.6) * growlMod * 0.55
      // Dissonant bowed horror shriek
      val shriek = sin(2.0 * PI * (940.0 - p * 380.0 + sin(t * 32.0) * 55.0) * t) * 0.24 * exp(-t * 2.2)
      // Raspy rushing monster breath
      val roar = (rng.nextDouble() - 0.5) * 0.52 * exp(-t * 2.4) * growlMod
      // Distorted sub slam
      val slam = sin(2.0 * PI * 42.0 * t) * 0.55 * exp(-t * 4.2)
      (growl + shriek + roar + slam) * env * 0.78
    }
  }

  /** Distant eerie monster whisper/growl echoing down the dark hospital corridor */
  fun playDistantMonsterBreath() {
    if (!enabled) return
    playBurst(1.4f) { p, t, rng ->
      val env = sin(p * PI) * (0.7 + 0.3 * sin(t * 9.0))
      val low = sin(2.0 * PI * (56.0 + sin(t * 3.0) * 8.0) * t) * 0.42
      val breath = (rng.nextDouble() - 0.5) * 0.28
      (low + breath) * env * 0.36
    }
  }

  fun playBreakerClunk() {
    if (!enabled) return
    playBurst(0.35f) { _, t, _ ->
      val clunk = sin(2.0 * PI * 140.0 * t) * exp(-t * 26.0) * 0.65
      val humUp = if (t > 0.08) sin(2.0 * PI * 120.0 * t) * (1.0 - exp(-(t - 0.08) * 10.0)) * 0.22 else 0.0
      clunk + humUp
    }
  }

  private fun playBurst(durationSec: Float, gen: (progress: Double, time: Double, rng: Random) -> Double) {
    scope.launch {
      val count = (sampleRate * durationSec).toInt().coerceAtLeast(128)
      val buf = ShortArray(count)
      val rng = Random(System.nanoTime())
      for (i in 0 until count) {
        val t = i.toDouble() / sampleRate
        val p = i.toDouble() / count
        val s = gen(p, t, rng).coerceIn(-0.98, 0.98)
        buf[i] = (s * Short.MAX_VALUE).toInt().toShort()
      }
      try {
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build(),
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build(),
          )
          .setBufferSizeInBytes(count * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
        track.write(buf, 0, count)
        track.play()
        kotlinx.coroutines.delay((durationSec * 1000).toLong() + 120L)
        track.stop()
        track.release()
      } catch (_: Exception) {}
    }
  }
}
