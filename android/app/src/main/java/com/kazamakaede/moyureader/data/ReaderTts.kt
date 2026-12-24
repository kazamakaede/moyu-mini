package com.kazamakaede.moyureader.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

sealed interface ReaderTtsState {
  data object Idle : ReaderTtsState
  data object Preparing : ReaderTtsState
  data object Speaking : ReaderTtsState
  data object Paused : ReaderTtsState
  data class Error(val message: String) : ReaderTtsState
}

fun buildReaderSpeechText(
  pageTexts: List<String>,
  isChapterStart: Boolean,
  chapterTitle: String
): String {
  val body = pageTexts.map { it.trim() }.filter { it.isNotEmpty() }
  val title = chapterTitle.trim()
  val parts = buildList {
    if (isChapterStart && title.isNotEmpty() && body.firstOrNull() != title) add(title)
    addAll(body)
  }
  return parts.joinToString("\n")
}

class ReaderTts(context: Context) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private var engine: TextToSpeech? = null
  private var ready = false
  private var pendingText: String? = null
  private var pendingRate = 1.0f
  private var pendingStartPaused = false
  private var activeSynthId: String? = null
  private var synthSeq = 0
  private var currentState: ReaderTtsState = ReaderTtsState.Idle
  private var mediaPlayer: MediaPlayer? = null
  private var prepared = false
  private var durationMsValue = 0L
  private val speechFile: File
    get() = File(appContext.cacheDir, "listen_speech.wav")

  var onStateChanged: (ReaderTtsState) -> Unit = {}
  var onDone: () -> Unit = {}

  val positionMs: Long
    get() = if (prepared) runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L) else 0L

  val durationMs: Long
    get() = durationMsValue

  private fun updateState(next: ReaderTtsState) {
    if (currentState == next) return
    currentState = next
    onStateChanged(next)
  }

  fun setRate(rate: Float) {
    val clean = rate.coerceIn(0.5f, 2.0f)
    val changed = clean != pendingRate
    pendingRate = clean
    if (changed && (currentState == ReaderTtsState.Speaking || currentState == ReaderTtsState.Paused || currentState == ReaderTtsState.Preparing)) {
      val text = pendingText
      if (!text.isNullOrBlank()) {
        play(text, clean, startPaused = currentState == ReaderTtsState.Paused)
      }
    }
  }

  fun play(text: String, rate: Float, startPaused: Boolean = false) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    pendingText = clean
    pendingRate = rate.coerceIn(0.5f, 2.0f)
    pendingStartPaused = startPaused
    val current = engine
    if (current != null && ready) {
      synthesizeAndPlay(current)
      return
    }
    updateState(ReaderTtsState.Preparing)
    if (current == null) {
      val created = TextToSpeech(appContext) { status ->
        mainHandler.post { handleInit(status) }
      }
      engine = created
    }
  }

  fun pause() {
    when (currentState) {
      ReaderTtsState.Speaking -> {
        runCatching { mediaPlayer?.takeIf { prepared }?.pause() }
        updateState(ReaderTtsState.Paused)
      }
      ReaderTtsState.Preparing -> {
        activeSynthId = null
        runCatching { engine?.stop() }
        updateState(ReaderTtsState.Paused)
      }
      else -> {}
    }
  }

  fun resume() {
    if (currentState != ReaderTtsState.Paused) return
    val player = mediaPlayer
    if (player != null && prepared) {
      runCatching {
        player.start()
        updateState(ReaderTtsState.Speaking)
      }.onFailure {
        updateState(ReaderTtsState.Error("无法继续朗读"))
      }
    } else {
      val text = pendingText
      if (!text.isNullOrBlank()) {
        play(text, pendingRate, startPaused = false)
      }
    }
  }

  fun stop() {
    activeSynthId = null
    pendingText = null
    pendingStartPaused = false
    runCatching { engine?.stop() }
    releasePlayer()
    durationMsValue = 0L
    updateState(ReaderTtsState.Idle)
  }

  fun seekTo(positionMs: Long) {
    val player = mediaPlayer ?: return
    if (!prepared) return
    runCatching { player.seekTo(positionMs.coerceAtLeast(0L), MediaPlayer.SEEK_CLOSEST) }
  }

  fun shutdown() {
    stop()
    ready = false
    runCatching { engine?.shutdown() }
    engine = null
    runCatching { speechFile.delete() }
    currentState = ReaderTtsState.Idle
    onStateChanged = {}
    onDone = {}
  }

  private fun handleInit(status: Int) {
    val tts = engine
    if (status != TextToSpeech.SUCCESS || tts == null) {
      releaseEngine("系统语音引擎初始化失败")
      return
    }
    val language = runCatching { tts.setLanguage(Locale.SIMPLIFIED_CHINESE) }
      .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    val fallback = if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
      runCatching { tts.setLanguage(Locale.CHINA) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
    } else {
      language
    }
    if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
      releaseEngine("系统未安装中文语音引擎")
      return
    }
    runCatching {
      tts.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
    }
    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) {}

      override fun onDone(utteranceId: String?) {
        mainHandler.post {
          if (utteranceId != null && utteranceId == activeSynthId) {
            activeSynthId = null
            startPlayer(pendingStartPaused)
          }
        }
      }

      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) {
        mainHandler.post {
          if (utteranceId != null && utteranceId == activeSynthId) {
            activeSynthId = null
            updateState(ReaderTtsState.Error("朗读出错，请重试"))
          }
        }
      }

      override fun onError(utteranceId: String?, errorCode: Int) {
        mainHandler.post {
          if (utteranceId != null && utteranceId == activeSynthId) {
            activeSynthId = null
            updateState(ReaderTtsState.Error("朗读出错，请重试"))
          }
        }
      }
    })
    ready = true
    val pending = pendingText
    if (pending != null) {
      synthesizeAndPlay(tts)
    } else {
      updateState(ReaderTtsState.Idle)
    }
  }

  @Suppress("DEPRECATION")
  private fun synthesizeAndPlay(tts: TextToSpeech) {
    val text = pendingText ?: return
    releasePlayer()
    durationMsValue = 0L
    activeSynthId = null
    val file = speechFile
    runCatching { file.delete() }
    val id = "moyu-synth-${++synthSeq}"
    activeSynthId = id
    updateState(ReaderTtsState.Preparing)
    val params = Bundle().apply {
      putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
    }
    runCatching { tts.setSpeechRate(pendingRate) }
    val result = runCatching {
      tts.synthesizeToFile(text, params, file, id)
    }.getOrDefault(TextToSpeech.ERROR)
    if (result == TextToSpeech.ERROR) {
      activeSynthId = null
      updateState(ReaderTtsState.Error("无法合成语音"))
    }
  }

  private fun startPlayer(startPaused: Boolean) {
    val file = speechFile
    if (!file.isFile || file.length() <= 0L) {
      updateState(ReaderTtsState.Error("语音文件生成失败"))
      return
    }
    releasePlayer()
    val player = MediaPlayer()
    mediaPlayer = player
    try {
      player.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      player.setDataSource(file.absolutePath)
      player.setOnPreparedListener { mp ->
        if (mediaPlayer !== mp) return@setOnPreparedListener
        prepared = true
        durationMsValue = runCatching { mp.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
        if (startPaused || pendingStartPaused) {
          updateState(ReaderTtsState.Paused)
        } else {
          runCatching { mp.start() }
            .onSuccess { updateState(ReaderTtsState.Speaking) }
            .onFailure { updateState(ReaderTtsState.Error("无法启动朗读")) }
        }
      }
      player.setOnCompletionListener { mp ->
        if (mediaPlayer !== mp) return@setOnCompletionListener
        prepared = false
        onDone()
      }
      player.setOnErrorListener { mp, _, _ ->
        if (mediaPlayer === mp) {
          updateState(ReaderTtsState.Error("播放出错，请重试"))
        }
        true
      }
      player.prepareAsync()
    } catch (_: Exception) {
      releasePlayer()
      updateState(ReaderTtsState.Error("无法播放语音"))
    }
  }

  private fun releasePlayer() {
    prepared = false
    val player = mediaPlayer
    mediaPlayer = null
    if (player != null) {
      runCatching { player.reset() }
      runCatching { player.release() }
    }
  }

  private fun releaseEngine(message: String) {
    activeSynthId = null
    pendingText = null
    ready = false
    releasePlayer()
    runCatching { engine?.shutdown() }
    engine = null
    updateState(ReaderTtsState.Error(message))
  }
}
