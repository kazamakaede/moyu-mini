package com.kazamakaede.moyureader.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.kazamakaede.moyureader.MoyuReaderApplication
import com.kazamakaede.moyureader.R
import com.kazamakaede.moyureader.ui.components.coverPaletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

data class ListenPlaybackUiState(
  val ttsState: ReaderTtsState = ReaderTtsState.Idle,
  val bookTitle: String = "",
  val chapterTitle: String = "",
  val canNext: Boolean = false,
  val canPrev: Boolean = false,
  val rate: Float = 1.0f
)

class ListenPlaybackManager(context: Context) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val tts = ReaderTts(appContext)
  private val _state = MutableStateFlow(ListenPlaybackUiState())
  val state: StateFlow<ListenPlaybackUiState> = _state
  val pageTurns = MutableSharedFlow<Int>(extraBufferCapacity = 8)

  private var pageText = ""
  private var rate = 1.0f
  private var serviceStarted = false
  private var coverKey = ""
  private var coverBitmap: Bitmap? = null
  private val fallbackArt: Bitmap? by lazy { loadAppIcon() }

  private val progressTicker = object : Runnable {
    override fun run() {
      if (_state.value.ttsState == ReaderTtsState.Speaking) {
        updatePlaybackState()
        mainHandler.postDelayed(this, 500L)
      }
    }
  }

  private val mediaSession = MediaSession(appContext, "MoyuReaderListen").apply {
    setCallback(object : MediaSession.Callback() {
      override fun onPlay() {
        start()
      }

      override fun onPause() {
        pause()
      }

      override fun onStop() {
        stop()
      }

      override fun onSkipToNext() {
        requestPageTurn(1)
      }

      override fun onSkipToPrevious() {
        requestPageTurn(-1)
      }

      override fun onSeekTo(pos: Long) {
        tts.seekTo(pos)
        updatePlaybackState()
        mainHandler.postDelayed({ updatePlaybackState() }, 300L)
      }
    })
    isActive = true
  }

  init {
    tts.onStateChanged = { next ->
      updateState { it.copy(ttsState = next) }
      updateMetadata()
      when (next) {
        ReaderTtsState.Speaking -> startTicker()
        ReaderTtsState.Preparing -> {
          stopTicker()
          ensureService()
        }
        ReaderTtsState.Paused -> stopTicker()
        ReaderTtsState.Idle,
        is ReaderTtsState.Error -> {
          stopTicker()
          stopServiceIfIdle()
        }
      }
    }
    tts.onDone = {
      if (_state.value.canNext) {
        pageTurns.tryEmit(1)
      } else {
        tts.stop()
        Toast.makeText(appContext, "已读到末尾", Toast.LENGTH_SHORT).show()
      }
    }
    updatePlaybackState()
  }

  fun updatePage(
    book: BookRecord?,
    chapterTitle: String,
    speechText: String,
    canNext: Boolean,
    canPrev: Boolean
  ) {
    val textChanged = speechText != pageText
    pageText = speechText
    ensureCover(book)
    updateState {
      it.copy(
        bookTitle = book?.title.orEmpty(),
        chapterTitle = chapterTitle,
        canNext = canNext,
        canPrev = canPrev
      )
    }
    updateMetadata()
    if (textChanged && speechText.isNotBlank()) {
      when (_state.value.ttsState) {
        ReaderTtsState.Speaking, ReaderTtsState.Preparing -> tts.play(speechText, rate)
        ReaderTtsState.Paused -> tts.play(speechText, rate, startPaused = true)
        else -> {}
      }
    }
  }

  fun setRate(newRate: Float) {
    rate = newRate.coerceIn(0.5f, 2.0f)
    tts.setRate(rate)
    updateState { it.copy(rate = rate) }
    updateMetadata()
  }

  fun start() {
    if (pageText.isBlank()) return
    ensureService()
    if (_state.value.ttsState == ReaderTtsState.Paused) {
      tts.resume()
    } else {
      tts.play(pageText, rate)
    }
  }

  fun pause() {
    tts.pause()
  }

  fun stop() {
    tts.stop()
  }

  fun toggle() {
    when (_state.value.ttsState) {
      ReaderTtsState.Preparing, ReaderTtsState.Speaking -> pause()
      ReaderTtsState.Paused, ReaderTtsState.Idle, is ReaderTtsState.Error -> start()
    }
  }

  fun requestPageTurn(delta: Int) {
    val current = _state.value
    if (delta > 0 && !current.canNext) return
    if (delta < 0 && !current.canPrev) return
    pageTurns.tryEmit(delta)
  }

  fun buildNotification(context: Context): Notification {
    ensureChannel(context)
    val current = _state.value
    val title = current.bookTitle.ifBlank { "摸鱼阅读" }
    val subtitle = current.chapterTitle.ifBlank { "听书" }
    val paused = current.ttsState == ReaderTtsState.Paused
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
      ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
    val contentIntent = PendingIntent.getActivity(
      context,
      0,
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    fun actionIntent(action: String, requestCode: Int): PendingIntent {
      val intent = Intent(context, ListenPlaybackService::class.java).setAction(action)
      return PendingIntent.getForegroundService(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }
    val prevAction = Notification.Action.Builder(
      Icon.createWithResource(context, android.R.drawable.ic_media_previous),
      "上一页",
      actionIntent(ListenPlaybackService.ACTION_PREV, 1)
    ).build()
    val toggleAction = Notification.Action.Builder(
      Icon.createWithResource(
        context,
        if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
      ),
      if (paused) "继续朗读" else "暂停朗读",
      actionIntent(ListenPlaybackService.ACTION_TOGGLE, 2)
    ).build()
    val nextAction = Notification.Action.Builder(
      Icon.createWithResource(context, android.R.drawable.ic_media_next),
      "下一页",
      actionIntent(ListenPlaybackService.ACTION_NEXT, 3)
    ).build()
    val stopAction = Notification.Action.Builder(
      Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
      "停止朗读",
      actionIntent(ListenPlaybackService.ACTION_STOP, 4)
    ).build()
    val style = Notification.MediaStyle()
      .setMediaSession(mediaSession.sessionToken)
      .setShowActionsInCompactView(0, 1, 2)
    return Notification.Builder(context, ListenPlaybackService.CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_listen)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setContentIntent(contentIntent)
      .setDeleteIntent(actionIntent(ListenPlaybackService.ACTION_STOP, 5))
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setOngoing(current.ttsState == ReaderTtsState.Preparing || current.ttsState == ReaderTtsState.Speaking)
      .setStyle(style)
      .addAction(prevAction)
      .addAction(toggleAction)
      .addAction(nextAction)
      .addAction(stopAction)
      .build()
  }

  private fun updateState(transform: (ListenPlaybackUiState) -> ListenPlaybackUiState) {
    val next = transform(_state.value)
    if (next == _state.value) return
    _state.value = next
    updatePlaybackState()
  }

  private fun ensureCover(book: BookRecord?) {
    val key = if (book == null) "" else "${book.bookId}|${book.title}|${book.author}|${book.format}"
    if (key == coverKey) return
    coverKey = key
    coverBitmap = if (book != null) runCatching { generateCoverBitmap(book) }.getOrNull() ?: fallbackArt else fallbackArt
  }

  private fun updateMetadata() {
    val current = _state.value
    val builder = MediaMetadata.Builder()
      .putString(MediaMetadata.METADATA_KEY_TITLE, current.bookTitle.ifBlank { "摸鱼阅读" })
      .putString(MediaMetadata.METADATA_KEY_ARTIST, current.chapterTitle.ifBlank { "听书" })
    if (tts.durationMs > 0L) {
      builder.putLong(MediaMetadata.METADATA_KEY_DURATION, tts.durationMs)
    }
    (coverBitmap ?: fallbackArt)?.let {
      builder.putBitmap(MediaMetadata.METADATA_KEY_ART, it)
      builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it)
    }
    mediaSession.setMetadata(builder.build())
  }

  private fun updatePlaybackState() {
    val state = _state.value.ttsState
    val playbackState = when (state) {
      ReaderTtsState.Preparing, ReaderTtsState.Speaking -> PlaybackState.STATE_PLAYING
      ReaderTtsState.Paused -> PlaybackState.STATE_PAUSED
      else -> PlaybackState.STATE_STOPPED
    }
    val actions = PlaybackState.ACTION_PLAY or
      PlaybackState.ACTION_PAUSE or
      PlaybackState.ACTION_PLAY_PAUSE or
      PlaybackState.ACTION_STOP or
      PlaybackState.ACTION_SKIP_TO_NEXT or
      PlaybackState.ACTION_SKIP_TO_PREVIOUS or
      PlaybackState.ACTION_SEEK_TO
    val duration = tts.durationMs
    val position = if (duration > 0L) {
      tts.positionMs.coerceIn(0L, duration)
    } else {
      PlaybackState.PLAYBACK_POSITION_UNKNOWN
    }
    val speed = if (playbackState == PlaybackState.STATE_PLAYING) 1f else 0f
    mediaSession.setPlaybackState(
      PlaybackState.Builder()
        .setActions(actions)
        .setState(playbackState, position, speed)
        .build()
    )
  }

  private fun startTicker() {
    mainHandler.removeCallbacks(progressTicker)
    mainHandler.postDelayed(progressTicker, 500L)
  }

  private fun stopTicker() {
    mainHandler.removeCallbacks(progressTicker)
  }

  private fun ensureService() {
    if (serviceStarted) return
    serviceStarted = true
    val intent = Intent(appContext, ListenPlaybackService::class.java)
      .setAction(ListenPlaybackService.ACTION_SYNC)
    runCatching { ContextCompat.startForegroundService(appContext, intent) }
  }

  private fun stopServiceIfIdle() {
    if (!serviceStarted) return
    serviceStarted = false
    runCatching { appContext.stopService(Intent(appContext, ListenPlaybackService::class.java)) }
  }

  private fun generateCoverBitmap(book: BookRecord): Bitmap {
    val palette = coverPaletteFor(book.bookId)
    val width = 512
    val height = 768
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
      0f,
      0f,
      0f,
      height.toFloat(),
      palette.top.toArgb(),
      palette.bottom.toArgb(),
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    paint.shader = null
    paint.color = palette.accent.copy(alpha = 0.16f).toArgb()
    canvas.drawCircle(width * 0.96f, height * 0.12f, width * 0.62f, paint)
    paint.color = Color.White.copy(alpha = 0.06f).toArgb()
    canvas.drawCircle(width * 0.05f, height * 0.92f, width * 0.5f, paint)
    paint.color = Color.White.copy(alpha = 0.045f).toArgb()
    val sweep = Path().apply {
      moveTo(width * 0.55f, 0f)
      lineTo(width * 0.80f, 0f)
      lineTo(width * 0.34f, height.toFloat())
      lineTo(width * 0.09f, height.toFloat())
      close()
    }
    canvas.drawPath(sweep, paint)
    paint.color = Color.White.copy(alpha = 0.22f).toArgb()
    val lineX = width * 0.07f
    canvas.drawRect(lineX, 0f, lineX + 2f, height.toFloat(), paint)

    val marginX = width * 0.11f
    val maxTextWidth = width - marginX * 2
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = palette.text.toArgb()
      typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
      textSize = 58f
    }
    var baseline = height * 0.25f + titlePaint.textSize
    val titleLines = wrapCoverText(book.title, titlePaint, maxTextWidth, 3)
    titleLines.forEach { line ->
      canvas.drawText(line, marginX, baseline, titlePaint)
      baseline += titlePaint.textSize * 1.2f
    }
    if (book.author.isNotBlank()) {
      val authorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.text.copy(alpha = 0.76f).toArgb()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 32f
      }
      baseline += height * 0.035f
      canvas.drawText(
        ellipsizeCoverText(book.author.trim(), authorPaint, maxTextWidth),
        marginX,
        baseline,
        authorPaint
      )
    }
    val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = palette.text.copy(alpha = 0.86f).toArgb()
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textSize = 26f
      letterSpacing = 0.05f
    }
    canvas.drawText(
      if (book.format == "epub") "EPUB" else "TXT",
      marginX,
      height - height * 0.09f,
      tagPaint
    )
    return bitmap
  }

  private fun wrapCoverText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
    val clean = text.trim().replace(Regex("\\s+"), " ")
    if (clean.isEmpty()) return emptyList()
    val lines = mutableListOf<String>()
    var start = 0
    while (start < clean.length && lines.size < maxLines) {
      var end = start + 1
      while (end <= clean.length && paint.measureText(clean.substring(start, end)) <= maxWidth) end++
      val cut = (end - 1).coerceIn(start + 1, clean.length)
      if (lines.size == maxLines - 1 && cut < clean.length) {
        var clipped = clean.substring(start, cut)
        while (clipped.length > 1 && paint.measureText("$clipped…") > maxWidth) clipped = clipped.dropLast(1)
        lines.add("$clipped…")
        break
      }
      lines.add(clean.substring(start, cut))
      start = cut
    }
    return lines
  }

  private fun ellipsizeCoverText(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    var clipped = text
    while (clipped.length > 1 && paint.measureText("$clipped…") > maxWidth) clipped = clipped.dropLast(1)
    return "$clipped…"
  }

  private fun loadAppIcon(): Bitmap? = runCatching {
    val drawable = appContext.applicationInfo.loadIcon(appContext.packageManager)
    val size = 256
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    bitmap
  }.getOrNull()

  private fun ensureChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(ListenPlaybackService.CHANNEL_ID) != null) return
    val channel = NotificationChannel(
      ListenPlaybackService.CHANNEL_ID,
      "听书播放",
      NotificationManager.IMPORTANCE_LOW
    ).apply {
      description = "听书播放控制"
      setShowBadge(false)
      lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    }
    manager.createNotificationChannel(channel)
  }
}

class ListenPlaybackService : Service() {
  companion object {
    const val ACTION_SYNC = "com.kazamakaede.moyureader.listen.SYNC"
    const val ACTION_TOGGLE = "com.kazamakaede.moyureader.listen.TOGGLE"
    const val ACTION_PREV = "com.kazamakaede.moyureader.listen.PREV"
    const val ACTION_NEXT = "com.kazamakaede.moyureader.listen.NEXT"
    const val ACTION_STOP = "com.kazamakaede.moyureader.listen.STOP"
    const val CHANNEL_ID = "listen_playback"
    const val NOTIFICATION_ID = 2401
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var isForeground = false
  private val manager: ListenPlaybackManager
    get() = (application as MoyuReaderApplication).repository.listenManager
  private val notificationManager: NotificationManager
    get() = getSystemService(NotificationManager::class.java)

  override fun onCreate() {
    super.onCreate()
    ensureChannel()
    scope.launch {
      manager.state.collect { state ->
        if (state.ttsState == ReaderTtsState.Idle || state.ttsState is ReaderTtsState.Error) {
          if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
          }
          stopSelf()
        } else if (isForeground) {
          notificationManager.notify(NOTIFICATION_ID, manager.buildNotification(this@ListenPlaybackService))
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    ensureChannel()
    val mgr = manager
    when (intent?.action) {
      ACTION_TOGGLE -> mgr.toggle()
      ACTION_PREV -> mgr.requestPageTurn(-1)
      ACTION_NEXT -> mgr.requestPageTurn(1)
      ACTION_STOP -> mgr.stop()
    }
    val notification = mgr.buildNotification(this)
    if (!isForeground) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      isForeground = true
    } else {
      notificationManager.notify(NOTIFICATION_ID, notification)
    }
    val current = mgr.state.value.ttsState
    if (current == ReaderTtsState.Idle || current is ReaderTtsState.Error) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      isForeground = false
      stopSelf()
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    scope.cancel()
    isForeground = false
    val current = manager.state.value.ttsState
    if (current != ReaderTtsState.Idle && current !is ReaderTtsState.Error) {
      manager.stop()
    }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun ensureChannel() {
    if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel = NotificationChannel(
      CHANNEL_ID,
      "听书播放",
      NotificationManager.IMPORTANCE_LOW
    ).apply {
      description = "听书播放控制"
      setShowBadge(false)
      lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    }
    notificationManager.createNotificationChannel(channel)
  }
}
