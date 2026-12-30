package com.kazamakaede.moyureader.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kazamakaede.moyureader.data.FONT_SYSTEM_SANS
import com.kazamakaede.moyureader.data.FONT_SYSTEM_SERIF
import com.kazamakaede.moyureader.data.LocalFontInfo
import com.kazamakaede.moyureader.data.OpenBookData
import com.kazamakaede.moyureader.data.ParsedChapter
import com.kazamakaede.moyureader.data.ReaderRepository
import com.kazamakaede.moyureader.data.ReaderSearchMatch
import com.kazamakaede.moyureader.data.ReaderSearchOutcome
import com.kazamakaede.moyureader.data.ReaderTtsState
import com.kazamakaede.moyureader.data.RemoteFontInfo
import com.kazamakaede.moyureader.data.buildReaderSpeechText
import com.kazamakaede.moyureader.data.searchReaderChapters
import com.kazamakaede.moyureader.ui.components.MoyuCard
import com.kazamakaede.moyureader.ui.components.MoyuCircleButton
import com.kazamakaede.moyureader.ui.components.MoyuCircleTextButton
import com.kazamakaede.moyureader.ui.components.MoyuIcons
import com.kazamakaede.moyureader.ui.components.MoyuPrimaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSecondaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSheet
import com.kazamakaede.moyureader.ui.components.MoyuSlider
import com.kazamakaede.moyureader.ui.components.MoyuSpinner
import com.kazamakaede.moyureader.ui.components.SegmentedControl
import com.kazamakaede.moyureader.ui.components.ThinProgressBar
import com.kazamakaede.moyureader.ui.components.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ReaderSheet { Toc, Search, Settings, Fonts, Listen }

private val TtsRateValues = listOf(0.8f, 1.0f, 1.25f, 1.5f)
private val TtsRateLabels = listOf("0.8×", "1.0×", "1.25×", "1.5×")
private val AutoReadIntervalValues = listOf(5, 10, 15, 30)
private val AutoReadIntervalLabels = listOf("5 秒", "10 秒", "15 秒", "30 秒")

private val LineHeightValues = listOf(1.4f, 1.6f, 1.8f, 2.0f)
private val ReaderThemeModes = listOf("light", "dark", "system")
private val ReaderThemeLabels = listOf("浅色", "深色", "系统")

// 部分系统宋体的 kern 会让标点压进前一个字，阅读正文关闭字距调整
private const val ReaderFontFeatureSettings = "'kern' 0"

private val ReaderPageLineHeightStyle = LineHeightStyle(
  alignment = LineHeightStyle.Alignment.Center,
  trim = LineHeightStyle.Trim.None
)

private val ReaderPageLabelStyle = TextStyle(
  fontSize = 11.sp,
  lineHeight = 13.sp,
  fontWeight = FontWeight.Medium,
  letterSpacing = 0.8.sp,
  lineHeightStyle = ReaderPageLineHeightStyle
)

private fun readerTitleStyle(fontFamily: FontFamily): TextStyle = TextStyle(
  fontFamily = fontFamily,
  fontWeight = FontWeight.SemiBold,
  fontSize = 27.sp,
  lineHeight = 34.sp,
  letterSpacing = (-0.3).sp,
  fontFeatureSettings = ReaderFontFeatureSettings,
  lineHeightStyle = ReaderPageLineHeightStyle
)

private fun readerBodyStyle(
  fontSize: Int,
  lineHeightMult: Float,
  fontFamily: FontFamily
): TextStyle = TextStyle(
  fontFamily = fontFamily,
  fontSize = fontSize.sp,
  lineHeight = (fontSize * lineHeightMult).sp,
  letterSpacing = 0.1.sp,
  fontFeatureSettings = ReaderFontFeatureSettings,
  lineHeightStyle = ReaderPageLineHeightStyle
)

private sealed interface PageItem {
  data class Text(
    val text: String,
    val gapAfter: Dp,
    val start: Int,
    val end: Int
  ) : PageItem

  data class Gap(val height: Dp) : PageItem
}

private data class ReaderPage(
  val isChapterStart: Boolean,
  val items: List<PageItem>
)

private data class PageSlot(
  val chapterIndex: Int,
  val page: ReaderPage
)

private fun ratioToPage(ratio: Double, pageCount: Int): Int {
  if (pageCount <= 1) return 0
  return (ratio.coerceIn(0.0, 1.0) * (pageCount - 1)).roundToInt().coerceIn(0, pageCount - 1)
}

private fun pageToRatio(page: Int, pageCount: Int): Double {
  if (pageCount <= 1) return 0.0
  return page.coerceIn(0, pageCount - 1).toDouble() / (pageCount - 1)
}

private fun pageIndexForOffset(pages: List<ReaderPage>, offset: Int): Int {
  if (pages.isEmpty()) return 0
  var fallback = 0
  pages.forEachIndexed { pageIndex, page ->
    val texts = page.items.filterIsInstance<PageItem.Text>()
    if (texts.any { offset >= it.start && offset < it.end }) return pageIndex
    val firstStart = texts.firstOrNull()?.start
    if (firstStart != null && firstStart <= offset) fallback = pageIndex
  }
  return fallback
}

private fun chapterHeaderLabel(chapterIndex: Int, title: String): String {
  val clean = title.trim()
  return when {
    clean.isBlank() -> "第 ${chapterIndex + 1} 章"
    clean.contains("章") || clean.startsWith("Chapter", ignoreCase = true) -> clean
    else -> "第 ${chapterIndex + 1} 章 · $clean"
  }
}

private fun paginateChapter(
  chapter: ParsedChapter,
  chapterIndex: Int,
  totalChapters: Int,
  textMeasurer: TextMeasurer,
  widthPx: Int,
  heightPx: Int,
  density: Density,
  fontSize: Int,
  lineHeightMult: Float,
  fontFamily: FontFamily
): List<ReaderPage> {
  val bodyStyle = readerBodyStyle(fontSize, lineHeightMult, fontFamily)
  val titleStyle = readerTitleStyle(fontFamily)
  val gapDp = (fontSize * 0.62f).dp
  val blankDp = (fontSize * 0.55f).dp
  val gapPx: Float
  val blankPx: Float
  val headerSpacer1Px: Float
  val headerSpacer2Px: Float
  val runningGapPx: Float
  with(density) {
    gapPx = gapDp.roundToPx().toFloat()
    blankPx = blankDp.roundToPx().toFloat()
    headerSpacer1Px = 10.dp.roundToPx().toFloat()
    headerSpacer2Px = 20.dp.roundToPx().toFloat()
    runningGapPx = 12.dp.roundToPx().toFloat()
  }
  val constraints = Constraints(maxWidth = widthPx)
  val kickerLayout = textMeasurer.measure(
    AnnotatedString("第 ${chapterIndex + 1} 章 · 共 $totalChapters 章"),
    style = ReaderPageLabelStyle,
    constraints = constraints
  )
  val titleLayout = textMeasurer.measure(
    AnnotatedString(chapter.title),
    style = titleStyle,
    constraints = constraints
  )
  val runningLayout = textMeasurer.measure(
    AnnotatedString(chapterHeaderLabel(chapterIndex, chapter.title)),
    style = ReaderPageLabelStyle,
    overflow = TextOverflow.Ellipsis,
    maxLines = 1,
    constraints = constraints
  )
  val chapterHeaderHeightPx =
    kickerLayout.size.height + headerSpacer1Px + titleLayout.size.height + headerSpacer2Px
  val runningHeaderHeightPx = runningLayout.size.height + runningGapPx

  val pages = ArrayList<ReaderPage>()
  var items = ArrayList<PageItem>()
  var used = 0f
  var isFirstPage = true
  var avail = heightPx - 1f - chapterHeaderHeightPx

  fun finishPage() {
    pages.add(ReaderPage(isChapterStart = isFirstPage, items = items))
    items = ArrayList()
    used = 0f
    isFirstPage = false
    avail = heightPx - 1f - runningHeaderHeightPx
  }

  var rawOffset = 0
  for (raw in chapter.text.split("\n")) {
    val rawStart = rawOffset
    rawOffset += raw.length + 1
    val paragraph = raw.trim()
    if (paragraph.isEmpty()) {
      if (items.isNotEmpty()) {
        if (used + blankPx > avail) {
          finishPage()
        } else {
          items.add(PageItem.Gap(blankDp))
          used += blankPx
        }
      }
      continue
    }
    val paragraphStart = rawStart + raw.indexOf(paragraph)
    val layout = textMeasurer.measure(AnnotatedString(paragraph), style = bodyStyle, constraints = constraints)
    val lineCount = layout.lineCount
    var line = 0
    while (line < lineCount) {
      var fitEnd = line
      var nextUsed = used
      while (fitEnd < lineCount) {
        val lineHeight = layout.getLineBottom(fitEnd) - layout.getLineTop(fitEnd)
        if (nextUsed + lineHeight > avail) break
        nextUsed += lineHeight
        fitEnd++
      }
      if (fitEnd == line) {
        if (!isFirstPage || items.isNotEmpty()) {
          finishPage()
          continue
        }
        fitEnd = line + 1
        nextUsed = used + (layout.getLineBottom(line) - layout.getLineTop(line))
      }
      val startChar = layout.getLineStart(line)
      if (fitEnd >= lineCount) {
        items.add(
          PageItem.Text(
            text = paragraph.substring(startChar),
            gapAfter = gapDp,
            start = paragraphStart + startChar,
            end = paragraphStart + paragraph.length
          )
        )
        used = nextUsed + gapPx
        line = lineCount
      } else {
        val endChar = layout.getLineEnd(fitEnd - 1, visibleEnd = true)
        val piece = paragraph.substring(startChar, endChar).trimEnd()
        items.add(
          PageItem.Text(
            text = piece,
            gapAfter = 0.dp,
            start = paragraphStart + startChar,
            end = paragraphStart + startChar + piece.length
          )
        )
        used = nextUsed
        line = fitEnd
        finishPage()
      }
    }
  }
  if (items.isNotEmpty() || pages.isEmpty()) {
    finishPage()
  }
  return pages
}

@Composable
fun ReaderScreen(
  repo: ReaderRepository,
  bookId: String,
  pageTurns: Flow<Int>,
  onThemeModeChange: (String) -> Unit,
  onBack: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val settings = repo.settings
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val textMeasurer = rememberTextMeasurer()

  var bookData by remember { mutableStateOf<OpenBookData?>(null) }
  var loading by remember { mutableStateOf(true) }
  var error by remember { mutableStateOf<String?>(null) }
  var reloadToken by remember { mutableIntStateOf(0) }
  var chapterIndex by remember { mutableIntStateOf(0) }
  var anchorRatio by remember { mutableDoubleStateOf(0.0) }
  var chromeVisible by remember { mutableStateOf(true) }
  var sheet by remember { mutableStateOf<ReaderSheet?>(null) }
  var lastSheet by remember { mutableStateOf(ReaderSheet.Toc) }
  var searchQuery by remember { mutableStateOf("") }
  var highlightQuery by remember { mutableStateOf("") }
  var activeSearchMatch by remember { mutableStateOf<ReaderSearchMatch?>(null) }
  var pendingSearchJump by remember { mutableStateOf<ReaderSearchMatch?>(null) }
  var fontSize by remember { mutableIntStateOf(settings.fontSize) }
  var lineHeight by remember { mutableFloatStateOf(settings.lineHeight) }
  var leaving by remember { mutableStateOf(false) }
  var fontId by remember { mutableStateOf(settings.readerFontId) }
  var fontsVersion by remember { mutableIntStateOf(0) }
  val readerFont = remember(fontId, fontsVersion) { repo.readerFonts.resolve(fontId) }
  var fontCatalog by remember { mutableStateOf(repo.readerFonts.cachedCatalog()) }
  var fontCatalogLoading by remember { mutableStateOf(false) }
  var fontCatalogError by remember { mutableStateOf<String?>(null) }
  var fontCatalogReload by remember { mutableIntStateOf(0) }
  var fontPreviewFamilies by remember { mutableStateOf<Map<String, FontFamily>>(emptyMap()) }
  var downloadingFontId by remember { mutableStateOf<String?>(null) }
  var fontDownloadProgress by remember { mutableFloatStateOf(0f) }
  var fontActionError by remember { mutableStateOf<String?>(null) }
  var fontImporting by remember { mutableStateOf(false) }
  val localFonts = remember(fontsVersion) { repo.readerFonts.localFonts() }
  val downloadedRemoteIds = remember(fontsVersion, fontCatalog) {
    fontCatalog.filter { repo.readerFonts.isRemoteDownloaded(it) }.map { it.id }.toSet()
  }

  val listenManager = repo.listenManager
  val listenState by listenManager.state.collectAsState()
  val ttsState = listenState.ttsState
  var ttsRate by remember { mutableFloatStateOf(settings.readerTtsRate) }
  var autoReadSeconds by remember { mutableIntStateOf(settings.readerAutoReadSeconds) }
  var autoReadEnabled by remember { mutableStateOf(false) }
  var canTurnNextPage by remember { mutableStateOf(false) }
  var pageKey by remember { mutableStateOf("") }
  var pendingTtsStart by remember { mutableStateOf(false) }
  val autoTurnRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 4) }

  fun beginTts() {
    autoReadEnabled = false
    listenManager.setRate(ttsRate)
    listenManager.start()
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { _ ->
    if (pendingTtsStart) {
      pendingTtsStart = false
      beginTts()
    }
  }

  fun requestStartTts() {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      pendingTtsStart = true
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      beginTts()
    }
  }

  fun toggleTts() {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    when (ttsState) {
      ReaderTtsState.Preparing, ReaderTtsState.Speaking -> listenManager.pause()
      ReaderTtsState.Paused, ReaderTtsState.Idle, is ReaderTtsState.Error -> requestStartTts()
    }
  }

  fun stopTts() {
    listenManager.stop()
  }

  DisposableEffect(listenManager) {
    onDispose { listenManager.stop() }
  }

  LaunchedEffect(autoReadEnabled, autoReadSeconds, pageKey, canTurnNextPage) {
    if (!autoReadEnabled) return@LaunchedEffect
    delay(autoReadSeconds * 1000L)
    if (!autoReadEnabled) return@LaunchedEffect
    if (canTurnNextPage) {
      autoTurnRequests.tryEmit(Unit)
    } else {
      autoReadEnabled = false
      Toast.makeText(context.applicationContext, "已读到末尾", Toast.LENGTH_SHORT).show()
    }
  }

  fun selectFont(id: String) {
    fontActionError = null
    fontId = id
    settings.readerFontId = id
  }

  fun downloadAndSelectFont(info: RemoteFontInfo) {
    if (repo.readerFonts.isRemoteDownloaded(info)) {
      fontsVersion += 1
      selectFont("remote:${info.id}")
      return
    }
    if (downloadingFontId != null) return
    fontActionError = null
    downloadingFontId = info.id
    fontDownloadProgress = 0f
    scope.launch {
      val result = repo.readerFonts.downloadRemoteFont(info) { progress ->
        if (downloadingFontId == info.id) fontDownloadProgress = progress
      }
      downloadingFontId = null
      if (result.ok && result.fontId != null) {
        fontsVersion += 1
        selectFont(result.fontId)
      } else {
        fontActionError = result.message
      }
    }
  }

  fun deleteLocalFont(id: String) {
    repo.readerFonts.deleteLocalFont(id)
    fontsVersion += 1
    if (fontId == id) selectFont(FONT_SYSTEM_SERIF)
  }

  val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    fontActionError = null
    fontImporting = true
    scope.launch {
      val result = repo.readerFonts.importLocalFont(uri)
      fontImporting = false
      if (result.ok && result.fontId != null) {
        fontsVersion += 1
        selectFont(result.fontId)
      } else {
        fontActionError = result.message
      }
    }
  }

  suspend fun loadPreviewFont(info: RemoteFontInfo) {
    if (fontPreviewFamilies.containsKey(info.id)) return
    val file = repo.readerFonts.cachedPreviewFile(info)
      ?: repo.readerFonts.loadPreviewFont(info)
      ?: return
    val family = runCatching { FontFamily(Font(file)) }.getOrNull() ?: return
    fontPreviewFamilies = fontPreviewFamilies + (info.id to family)
  }

  LaunchedEffect(sheet, fontCatalogReload) {
    if (sheet != ReaderSheet.Fonts) return@LaunchedEffect
    fontActionError = null
    val cached = repo.readerFonts.cachedCatalog()
    if (cached.isNotEmpty()) fontCatalog = cached
    val seed = if (cached.isNotEmpty()) cached else fontCatalog
    coroutineScope {
      seed.forEach { info -> launch { loadPreviewFont(info) } }
    }
    fontCatalogLoading = true
    fontCatalogError = null
    val result = repo.readerFonts.fetchCatalog()
    fontCatalog = result.fonts
    fontCatalogError = result.error
    fontCatalogLoading = false
    coroutineScope {
      result.fonts.forEach { info -> launch { loadPreviewFont(info) } }
    }
  }

  val chapters = bookData?.parsed?.chapters.orEmpty()
  val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
  val safeTop = maxOf(cutoutTop, 20.dp)
  val pageTop = safeTop + 14.dp
  val pageBottom = 36.dp

  val systemBarsHidden = !chromeVisible
  DisposableEffect(systemBarsHidden) {
    val window = (context as? Activity)?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, window.decorView)
      if (systemBarsHidden) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      if (systemBarsHidden && window != null) {
        WindowCompat.getInsetsController(window, window.decorView)
          .show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  LaunchedEffect(bookId, reloadToken) {
    loading = true
    error = null
    leaving = false
    chromeVisible = true
    sheet = null
    searchQuery = ""
    highlightQuery = ""
    activeSearchMatch = null
    pendingSearchJump = null
    autoReadEnabled = false
    listenManager.stop()
    runCatching { repo.openBook(bookId) }
      .onSuccess { loaded ->
        val list = loaded.parsed.chapters
        val restored = loaded.progress?.let { progress ->
          val byTitle = if (progress.chapterTitle.isNotBlank()) {
            list.indexOfFirst { it.title == progress.chapterTitle }
          } else {
            -1
          }
          if (byTitle >= 0) byTitle else progress.chapter.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        } ?: 0
        chapterIndex = restored
        anchorRatio = loaded.progress?.ratio?.coerceIn(0.0, 1.0) ?: 0.0
        bookData = loaded
      }
      .onFailure { error = it.message ?: "无法打开书籍" }
    loading = false
  }

  fun saveProgressAt(index: Int, ratio: Double) {
    val data = bookData ?: return
    val chapter = data.parsed.chapters.getOrNull(index) ?: return
    repo.saveProgress(
      bookId = bookId,
      title = data.book.title,
      chapter = index,
      chapterTitle = chapter.title,
      ratio = ratio.coerceIn(0.0, 1.0),
      totalChapters = data.parsed.chapters.size
    )
  }

  fun saveNow() {
    saveProgressAt(chapterIndex, anchorRatio)
  }

  fun switchChapter(target: Int, ratio: Double) {
    val list = bookData?.parsed?.chapters ?: return
    if (list.isEmpty()) return
    val next = target.coerceIn(0, list.lastIndex)
    if (next == chapterIndex) return
    saveProgressAt(chapterIndex, anchorRatio)
    chapterIndex = next
    anchorRatio = ratio.coerceIn(0.0, 1.0)
    saveProgressAt(next, anchorRatio)
  }

  fun goChapter(next: Int) {
    if (chapters.isEmpty()) return
    val target = next.coerceIn(0, chapters.lastIndex)
    if (target == chapterIndex) return
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    switchChapter(target, 0.0)
  }

  fun openSheet(target: ReaderSheet) {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    lastSheet = target
    sheet = target
  }

  fun leaveReader() {
    if (leaving) return
    val window = (context as? Activity)?.window
    if (window == null) {
      saveNow()
      onBack()
      return
    }
    if (chromeVisible) {
      saveNow()
      onBack()
      return
    }
    leaving = true
    WindowCompat.getInsetsController(window, window.decorView)
      .show(WindowInsetsCompat.Type.systemBars())
    scope.launch {
      val deadline = SystemClock.uptimeMillis() + 500L
      while (SystemClock.uptimeMillis() < deadline) {
        val insets = ViewCompat.getRootWindowInsets(window.decorView)
        if (
          insets != null &&
          insets.isVisible(WindowInsetsCompat.Type.statusBars()) &&
          insets.isVisible(WindowInsetsCompat.Type.navigationBars())
        ) {
          break
        }
        delay(16L)
      }
      saveNow()
      onBack()
    }
  }

  BackHandler {
    when (sheet) {
      ReaderSheet.Fonts -> {
        lastSheet = ReaderSheet.Settings
        sheet = ReaderSheet.Settings
      }
      null -> leaveReader()
      else -> sheet = null
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(palette.paper)
  ) {
    when {
      loading -> ReaderLoading()
      error != null -> ReaderErrorState(
        message = error ?: "无法打开书籍",
        onRetry = { reloadToken += 1 },
        onBack = { leaveReader() }
      )
      bookData != null -> {
        BoxWithConstraints(Modifier.fillMaxSize()) {
          val density = LocalDensity.current
          val horizontalPx = with(density) { 24.dp.roundToPx() * 2 }
          val verticalPx = with(density) { pageTop.roundToPx() + pageBottom.roundToPx() }
          val textWidthPx = (constraints.maxWidth - horizontalPx).coerceAtLeast(1)
          val textHeightPx = (constraints.maxHeight - verticalPx).coerceAtLeast(1)
          val metricsKey = "$fontSize|$lineHeight|$textWidthPx|$textHeightPx|${readerFont.cacheKey}"

          val paginationCache = remember(bookData, metricsKey) {
            object : LinkedHashMap<Int, List<ReaderPage>>(8, 0.75f, true) {
              override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, List<ReaderPage>>
              ): Boolean = size > 7
            }
          }
          fun pagesFor(index: Int): List<ReaderPage> {
            val list = chapters
            val chapter = list.getOrNull(index) ?: return emptyList()
            return paginationCache.getOrPut(index) {
              paginateChapter(
                chapter = chapter,
                chapterIndex = index,
                totalChapters = list.size,
                textMeasurer = textMeasurer,
                widthPx = textWidthPx,
                heightPx = textHeightPx,
                density = density,
                fontSize = fontSize,
                lineHeightMult = lineHeight,
                fontFamily = readerFont.family
              )
            }
          }
          LaunchedEffect(pendingSearchJump, chapterIndex, metricsKey) {
            val target = pendingSearchJump ?: return@LaunchedEffect
            if (target.chapterIndex == chapterIndex) return@LaunchedEffect
            val targetPages = pagesFor(target.chapterIndex)
            if (targetPages.isEmpty()) {
              pendingSearchJump = null
              return@LaunchedEffect
            }
            val pageIndex = pageIndexForOffset(targetPages, target.start)
            switchChapter(target.chapterIndex, pageToRatio(pageIndex, targetPages.size))
            pendingSearchJump = null
          }
          val currentPages = remember(bookData, chapterIndex, metricsKey) {
            pagesFor(chapterIndex)
          }
          val prevPreview = remember(bookData, chapterIndex, metricsKey) {
            if (chapterIndex > 0) pagesFor(chapterIndex - 1).lastOrNull() else null
          }
          val nextPreview = remember(bookData, chapterIndex, metricsKey) {
            if (chapterIndex < chapters.lastIndex) pagesFor(chapterIndex + 1).firstOrNull() else null
          }
          val slots = buildList {
            prevPreview?.let { add(PageSlot(chapterIndex - 1, it)) }
            currentPages.forEach { add(PageSlot(chapterIndex, it)) }
            nextPreview?.let { add(PageSlot(chapterIndex + 1, it)) }
          }
          val prevOffset = if (prevPreview != null) 1 else 0
          val initialPage = (prevOffset + ratioToPage(anchorRatio, currentPages.size))
            .coerceIn(0, (slots.size - 1).coerceAtLeast(0))

          if (slots.isNotEmpty()) {
            key(bookId, reloadToken, chapterIndex, metricsKey) {
              val pagerState = rememberPagerState(initialPage = initialPage) { slots.size }
              LaunchedEffect(pendingSearchJump, chapterIndex, currentPages) {
                val target = pendingSearchJump ?: return@LaunchedEffect
                if (target.chapterIndex != chapterIndex) return@LaunchedEffect
                val pageIndex = pageIndexForOffset(currentPages, target.start)
                val targetSlot = (prevOffset + pageIndex).coerceIn(0, slots.lastIndex)
                pagerState.scrollToPage(targetSlot)
                pendingSearchJump = null
              }
              fun turnPage(delta: Int, withHaptic: Boolean = true, animated: Boolean = true) {
                val target = pagerState.targetPage + delta
                if (target in 0..slots.lastIndex) {
                  if (withHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  scope.launch {
                    if (animated && motion) pagerState.animateScrollToPage(target)
                    else pagerState.scrollToPage(target)
                  }
                }
              }
              LaunchedEffect(pagerState) {
                pageTurns.collect { delta ->
                  if (sheet == null) turnPage(delta)
                }
              }
              LaunchedEffect(pagerState) {
                autoTurnRequests.collect { turnPage(1, withHaptic = false) }
              }
              LaunchedEffect(pagerState) {
                listenManager.pageTurns.collect { delta ->
                  turnPage(delta, withHaptic = false, animated = false)
                }
              }
              LaunchedEffect(pagerState) {
                var first = true
                snapshotFlow { pagerState.settledPage }.collectLatest { settled ->
                  val offset = prevOffset
                  val pageCount = currentPages.size
                  val slot = slots.getOrNull(settled)
                  val canNext = settled < slots.lastIndex
                  canTurnNextPage = canNext
                  if (slot != null) {
                    val speech = buildReaderSpeechText(
                      pageTexts = slot.page.items.filterIsInstance<PageItem.Text>().map { it.text },
                      isChapterStart = slot.page.isChapterStart,
                      chapterTitle = chapters.getOrNull(slot.chapterIndex)?.title.orEmpty()
                    )
                    pageKey = "${slot.chapterIndex}|$settled|$speech"
                    listenManager.updatePage(
                      book = bookData?.book,
                      chapterTitle = chapters.getOrNull(slot.chapterIndex)?.title.orEmpty(),
                      speechText = speech,
                      canNext = canNext,
                      canPrev = settled > 0
                    )
                  } else {
                    listenManager.updatePage(
                      book = bookData?.book,
                      chapterTitle = "",
                      speechText = "",
                      canNext = canNext,
                      canPrev = settled > 0
                    )
                  }
                  when {
                    settled < offset -> {
                      if (chapterIndex > 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        switchChapter(chapterIndex - 1, 1.0)
                      }
                    }
                    settled > offset + pageCount - 1 -> {
                      if (chapterIndex < chapters.lastIndex) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        switchChapter(chapterIndex + 1, 0.0)
                      }
                    }
                    else -> {
                      val ratio = pageToRatio(settled - offset, pageCount)
                      anchorRatio = ratio
                      if (first) {
                        first = false
                        return@collectLatest
                      }
                      delay(450)
                      saveProgressAt(chapterIndex, ratio)
                    }
                  }
                }
              }
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .pointerInput(pagerState) {
                    detectTapGestures { offset ->
                      val third = size.width / 3f
                      when {
                        offset.x < third -> turnPage(-1)
                        offset.x > size.width - third -> turnPage(1)
                        else -> {
                          chromeVisible = !chromeVisible
                          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                      }
                    }
                  }
              ) {
                HorizontalPager(
                  state = pagerState,
                  modifier = Modifier.fillMaxSize(),
                  beyondViewportPageCount = 1
                ) { pageIndex ->
                  val slot = slots.getOrNull(pageIndex) ?: return@HorizontalPager
                  ReaderPageContent(
                    page = slot.page,
                    chapterTitle = chapters.getOrNull(slot.chapterIndex)?.title.orEmpty(),
                    chapterIndex = slot.chapterIndex,
                    totalChapters = chapters.size,
                    fontSize = fontSize,
                    lineHeightMult = lineHeight,
                    fontFamily = readerFont.family,
                    topPadding = pageTop,
                    bottomPadding = pageBottom,
                    palette = palette,
                    highlightQuery = highlightQuery,
                    activeSearchMatch = activeSearchMatch
                  )
                }
              }
            }
          }
        }
      }
    }

    AnimatedVisibility(
      visible = chromeVisible,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth(),
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(140))
    ) {
      Box(
        Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              0f to palette.paper,
              0.56f to palette.paper.copy(alpha = 0.94f),
              1f to palette.paper.copy(alpha = 0f)
            )
          )
      ) {
        Spacer(Modifier.statusBarsPadding().height(76.dp))
      }
    }

    AnimatedVisibility(
      visible = chromeVisible && bookData != null,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(),
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(140))
    ) {
      Box(
        Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              0f to palette.paper.copy(alpha = 0f),
              0.42f to palette.paper.copy(alpha = 0.94f),
              1f to palette.paper
            )
          )
      ) {
        Spacer(Modifier.navigationBarsPadding().height(96.dp))
      }
    }

    AnimatedVisibility(
      visible = chromeVisible,
      modifier = Modifier.align(Alignment.TopCenter),
      enter = if (motion) {
        fadeIn(tween(180)) + slideInVertically(
          animationSpec = spring(dampingRatio = 0.9f, stiffness = 360f)
        ) { -it / 2 }
      } else {
        fadeIn(tween(120))
      },
      exit = if (motion) {
        fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 2 }
      } else {
        fadeOut(tween(100))
      }
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        MoyuCircleButton(
          icon = MoyuIcons.Back,
          contentDescription = "返回书架",
          onClick = { leaveReader() }
        )
        Box(
          modifier = Modifier
            .weight(1f)
            .height(44.dp)
            .glassSurface(palette, CircleShape),
          contentAlignment = Alignment.Center
        ) {
          if (loading) {
            ReaderTitleSkeleton(motion)
          } else {
            Text(
              text = bookData?.book?.title ?: "阅读",
              style = MaterialTheme.typography.labelLarge,
              color = palette.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 14.dp)
            )
          }
        }
        val listenActive = autoReadEnabled ||
          ttsState == ReaderTtsState.Preparing ||
          ttsState == ReaderTtsState.Speaking ||
          ttsState == ReaderTtsState.Paused
        Box {
          MoyuCircleButton(
            icon = MoyuIcons.Speaker,
            contentDescription = "听书与自动阅读",
            onClick = { openSheet(ReaderSheet.Listen) }
          )
          if (listenActive) {
            Box(
              Modifier
                .align(Alignment.TopEnd)
                .padding(top = 3.dp, end = 3.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(palette.accent)
                .border(1.5.dp, palette.paper, CircleShape)
            )
          }
        }
      }
    }

    AnimatedVisibility(
      visible = chromeVisible && bookData != null,
      modifier = Modifier.align(Alignment.BottomCenter),
      enter = if (motion) {
        fadeIn(tween(180)) + slideInVertically(
          animationSpec = spring(dampingRatio = 0.9f, stiffness = 360f)
        ) { it / 2 }
      } else {
        fadeIn(tween(120))
      },
      exit = if (motion) {
        fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 }
      } else {
        fadeOut(tween(100))
      }
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        MoyuCircleButton(
          icon = MoyuIcons.Search,
          contentDescription = "书内搜索",
          onClick = { openSheet(ReaderSheet.Search) },
          size = 46.dp
        )
        Row(
          modifier = Modifier
            .weight(1f)
            .height(46.dp)
            .glassSurface(palette, CircleShape),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val prevInteraction = remember { MutableInteractionSource() }
          val nextInteraction = remember { MutableInteractionSource() }
          val tocInteraction = remember { MutableInteractionSource() }
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .width(44.dp)
              .clickable(
                interactionSource = prevInteraction,
                indication = null,
                enabled = chapterIndex > 0
              ) { goChapter(chapterIndex - 1) },
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = MoyuIcons.Prev,
              contentDescription = "上一章",
              tint = if (chapterIndex > 0) palette.label else palette.tertiaryLabel,
              modifier = Modifier.size(20.dp)
            )
          }
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .clip(CircleShape)
              .clickable(
                interactionSource = tocInteraction,
                indication = null
              ) { openSheet(ReaderSheet.Toc) },
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = chapters.getOrNull(chapterIndex)?.title ?: "目录",
              style = MaterialTheme.typography.labelMedium,
              color = palette.label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 6.dp)
            )
          }
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .width(44.dp)
              .clickable(
                interactionSource = nextInteraction,
                indication = null,
                enabled = chapterIndex < chapters.lastIndex
              ) { goChapter(chapterIndex + 1) },
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = MoyuIcons.Next,
              contentDescription = "下一章",
              tint = if (chapterIndex < chapters.lastIndex) palette.label else palette.tertiaryLabel,
              modifier = Modifier.size(20.dp)
            )
          }
        }
        MoyuCircleTextButton(
          label = "Aa",
          contentDescription = "阅读设置",
          onClick = { openSheet(ReaderSheet.Settings) },
          size = 46.dp
        )
      }
    }
  }

  val visibleSheet = sheet ?: lastSheet
  MoyuSheet(
    visible = sheet != null,
    onDismiss = { sheet = null },
    animateSize = visibleSheet != ReaderSheet.Search
  ) {
    when (visibleSheet) {
      ReaderSheet.Toc -> TocSheetContent(
        bookTitle = bookData?.book?.title.orEmpty(),
        chapters = chapters,
        currentIndex = chapterIndex,
        onClose = { sheet = null },
        onSelect = { index ->
          sheet = null
          goChapter(index)
        }
      )
      ReaderSheet.Search -> ReaderSearchSheet(
        bookTitle = bookData?.book?.title.orEmpty(),
        chapters = chapters,
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        onClear = {
          searchQuery = ""
          highlightQuery = ""
          activeSearchMatch = null
        },
        onSelect = { match, query ->
          highlightQuery = query
          activeSearchMatch = match
          pendingSearchJump = match
          sheet = null
        },
        onClose = { sheet = null }
      )
      ReaderSheet.Settings -> ReaderSettingsSheet(
        fontSize = fontSize,
        onFontSize = { value ->
          fontSize = value.coerceIn(12, 32)
          settings.fontSize = fontSize
        },
        lineHeight = lineHeight,
        onLineHeight = { value ->
          lineHeight = value
          settings.lineHeight = value
        },
        fontFamily = readerFont.family,
        fontLabel = readerFont.label,
        onPickFont = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          lastSheet = ReaderSheet.Fonts
          sheet = ReaderSheet.Fonts
        },
        themeMode = settings.themeMode,
        onThemeMode = onThemeModeChange,
        previewText = chapters.getOrNull(chapterIndex)?.text.orEmpty(),
        onClose = { sheet = null }
      )
      ReaderSheet.Fonts -> ReaderFontSheet(
        catalog = fontCatalog,
        catalogLoading = fontCatalogLoading,
        catalogError = fontCatalogError,
        previewFamilies = fontPreviewFamilies,
        selectedFontId = readerFont.id,
        downloadedIds = downloadedRemoteIds,
        downloadingFontId = downloadingFontId,
        downloadProgress = fontDownloadProgress,
        localFonts = localFonts,
        error = fontActionError,
        importing = fontImporting,
        onSelect = { selectFont(it) },
        onSelectRemote = { downloadAndSelectFont(it) },
        onDeleteLocal = { deleteLocalFont(it) },
        onImport = { fontPicker.launch(arrayOf("*/*")) },
        onRetryCatalog = { fontCatalogReload += 1 },
        onBack = {
          lastSheet = ReaderSheet.Settings
          sheet = ReaderSheet.Settings
        },
        onClose = { sheet = null }
      )
      ReaderSheet.Listen -> ReaderListenSheet(
        ttsState = ttsState,
        ttsRate = ttsRate,
        autoReadEnabled = autoReadEnabled,
        autoReadSeconds = autoReadSeconds,
        onTtsRateChange = { rate ->
          ttsRate = rate
          settings.readerTtsRate = rate
          listenManager.setRate(rate)
        },
        onTtsToggle = { toggleTts() },
        onTtsStop = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          stopTts()
        },
        onAutoReadChange = { enabled ->
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          if (enabled) listenManager.stop()
          autoReadEnabled = enabled
        },
        onAutoReadSeconds = { seconds ->
          autoReadSeconds = seconds
          settings.readerAutoReadSeconds = seconds
        },
        onClose = { sheet = null }
      )
    }
  }
}

@Composable
private fun ReaderPageContent(
  page: ReaderPage,
  chapterTitle: String,
  chapterIndex: Int,
  totalChapters: Int,
  fontSize: Int,
  lineHeightMult: Float,
  fontFamily: FontFamily,
  topPadding: Dp,
  bottomPadding: Dp,
  palette: MoyuPalette,
  highlightQuery: String,
  activeSearchMatch: ReaderSearchMatch?
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 24.dp)
      .padding(top = topPadding, bottom = bottomPadding)
  ) {
    if (page.isChapterStart) {
      Text(
        "第 ${chapterIndex + 1} 章 · 共 $totalChapters 章",
        style = ReaderPageLabelStyle,
        color = palette.paperSecondary
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = chapterTitle,
        style = readerTitleStyle(fontFamily),
        color = palette.paperText
      )
      Spacer(Modifier.height(20.dp))
    } else {
      Text(
        text = chapterHeaderLabel(chapterIndex, chapterTitle),
        style = ReaderPageLabelStyle,
        color = palette.paperSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(Modifier.height(12.dp))
    }
    val lastIndex = page.items.lastIndex
    page.items.forEachIndexed { index, item ->
      when (item) {
        is PageItem.Text -> Text(
          text = buildPageHighlightedText(
            text = item.text,
            itemStart = item.start,
            query = highlightQuery,
            activeMatch = activeSearchMatch,
            chapterIndex = chapterIndex,
            palette = palette
          ),
          style = readerBodyStyle(fontSize, lineHeightMult, fontFamily),
          color = palette.paperText,
          modifier = Modifier.padding(bottom = if (index == lastIndex) 0.dp else item.gapAfter)
        )
        is PageItem.Gap -> Spacer(Modifier.height(item.height))
      }
    }
  }
}

private fun buildPageHighlightedText(
  text: String,
  itemStart: Int,
  query: String,
  activeMatch: ReaderSearchMatch?,
  chapterIndex: Int,
  palette: MoyuPalette
): AnnotatedString {
  val q = query.trim()
  val builder = AnnotatedString.Builder(text)
  if (q.isNotEmpty()) {
    var from = 0
    while (from <= text.length - q.length) {
      val found = text.indexOf(q, from, ignoreCase = true)
      if (found < 0) break
      builder.addStyle(SpanStyle(background = palette.accent.copy(alpha = 0.18f)), found, found + q.length)
      from = found + q.length
    }
  }
  if (activeMatch != null && activeMatch.chapterIndex == chapterIndex) {
    val start = maxOf(activeMatch.start, itemStart)
    val end = minOf(activeMatch.end, itemStart + text.length)
    if (start < end) {
      builder.addStyle(
        SpanStyle(background = palette.accent.copy(alpha = 0.44f)),
        start - itemStart,
        end - itemStart
      )
    }
  }
  return builder.toAnnotatedString()
}

private fun buildSnippetAnnotatedString(match: ReaderSearchMatch, palette: MoyuPalette): AnnotatedString {
  val builder = AnnotatedString.Builder(match.snippet)
  val start = match.highlightStart.coerceIn(0, match.snippet.length)
  val end = match.highlightEnd.coerceIn(start, match.snippet.length)
  if (end > start) {
    builder.addStyle(SpanStyle(background = palette.accent.copy(alpha = 0.24f)), start, end)
  }
  return builder.toAnnotatedString()
}

@Composable
private fun TocSheetContent(
  bookTitle: String,
  chapters: List<ParsedChapter>,
  currentIndex: Int,
  onClose: () -> Unit,
  onSelect: (Int) -> Unit
) {
  val palette = LocalMoyuPalette.current
  val listState = rememberLazyListState()
  LaunchedEffect(Unit) {
    if (chapters.isNotEmpty()) {
      listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
    }
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text("目录", style = MaterialTheme.typography.titleLarge, color = palette.label)
      if (bookTitle.isNotBlank()) {
        Text(
          bookTitle,
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭目录",
      onClick = onClose,
      size = 36.dp
    )
  }
  LazyColumn(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(max = 460.dp),
    state = listState,
    contentPadding = PaddingValues(bottom = 6.dp)
  ) {
    itemsIndexed(chapters) { index, chapter ->
      val selected = index == currentIndex
      val interaction = remember { MutableInteractionSource() }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 2.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(if (selected) palette.accent.copy(alpha = 0.10f) else Color.Transparent)
          .pressScale(interaction)
          .clickable(
            interactionSource = interaction,
            indication = null
          ) { onSelect(index) }
          .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = (index + 1).toString().padStart(2, '0'),
          style = MaterialTheme.typography.labelSmall,
          color = if (selected) palette.accent else palette.tertiaryLabel,
          modifier = Modifier.width(28.dp)
        )
        Text(
          text = chapter.title,
          style = MaterialTheme.typography.bodyMedium,
          color = if (selected) palette.accent else palette.label,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        if (selected) {
          Box(
            Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(palette.accent)
          )
        }
      }
    }
  }
}

@Composable
private fun ReaderSearchSheet(
  bookTitle: String,
  chapters: List<ParsedChapter>,
  query: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
  onSelect: (ReaderSearchMatch, String) -> Unit,
  onClose: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val trimmed = query.trim()
  var outcome by remember(chapters) { mutableStateOf<ReaderSearchOutcome?>(null) }
  var searching by remember { mutableStateOf(false) }
  val focusRequester = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current

  LaunchedEffect(trimmed, chapters) {
    if (trimmed.isEmpty()) {
      outcome = null
      searching = false
      return@LaunchedEffect
    }
    outcome = null
    searching = true
    delay(120)
    outcome = withContext(Dispatchers.Default) {
      searchReaderChapters(chapters, trimmed)
    }
    searching = false
  }

  LaunchedEffect(Unit) {
    withFrameNanos { }
    runCatching { focusRequester.requestFocus() }
    keyboard?.show()
  }

  val statusTop = maxOf(
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
    WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
  )
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val sheetHeight = if (maxHeight == Dp.Infinity) {
      420.dp
    } else {
      minOf(420.dp, (maxHeight - statusTop - 12.dp).coerceAtLeast(0.dp))
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .height(sheetHeight)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(Modifier.weight(1f)) {
          Text("书内搜索", style = MaterialTheme.typography.titleLarge, color = palette.label)
          if (bookTitle.isNotBlank()) {
            Text(
              bookTitle,
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        MoyuCircleButton(
          icon = MoyuIcons.Close,
          contentDescription = "关闭搜索",
          onClick = onClose,
          size = 36.dp
        )
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(44.dp)
          .clip(CircleShape)
          .background(palette.fill)
          .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = MoyuIcons.Search,
          contentDescription = null,
          tint = palette.secondaryLabel,
          modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
          BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(focusRequester),
            singleLine = true,
            textStyle = TextStyle(
              color = palette.label,
              fontSize = 15.sp,
              lineHeight = 20.sp
            ),
            cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            decorationBox = { innerTextField ->
              if (query.isEmpty()) {
                Text(
                  "搜索全书内容",
                  style = MaterialTheme.typography.bodyMedium,
                  color = palette.tertiaryLabel
                )
              }
              innerTextField()
            }
          )
        }
        if (query.isNotEmpty()) {
          val interaction = remember { MutableInteractionSource() }
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClear
              ),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = MoyuIcons.Close,
              contentDescription = "清除搜索",
              tint = palette.secondaryLabel,
              modifier = Modifier.size(14.dp)
            )
          }
        }
      }
      Spacer(Modifier.height(8.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      ) {
        val current = outcome
        when {
          trimmed.isEmpty() -> {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center
            ) {
              Text(
                "输入关键词，搜索全书内容",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryLabel
              )
            }
          }
          searching && current == null -> {
            Row(
              modifier = Modifier.fillMaxSize(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center
            ) {
              MoyuSpinner(size = 16.dp)
              Spacer(Modifier.width(8.dp))
              Text(
                "正在搜索…",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryLabel
              )
            }
          }
          current == null || current.totalCount == 0 -> {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center
            ) {
              Text(
                "未找到与「$trimmed」相关的内容",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryLabel
              )
            }
          }
          else -> {
            Column(Modifier.fillMaxSize()) {
              Text(
                text = if (current.matches.size < current.totalCount) {
                  "共 ${current.totalCount} 处 · 仅显示前 ${current.matches.size} 处"
                } else {
                  "共 ${current.totalCount} 处"
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryLabel
              )
              Spacer(Modifier.height(4.dp))
              LazyColumn(
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f),
                contentPadding = PaddingValues(bottom = 6.dp)
              ) {
                itemsIndexed(
                  current.matches,
                  key = { _, match -> "${match.chapterIndex}:${match.start}" }
                ) { _, match ->
                  val interaction = remember { MutableInteractionSource() }
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(vertical = 2.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .pressScale(interaction)
                      .clickable(
                        interactionSource = interaction,
                        indication = null
                      ) { onSelect(match, trimmed) }
                      .padding(horizontal = 12.dp, vertical = 10.dp)
                  ) {
                    Text(
                      text = chapters.getOrNull(match.chapterIndex)?.title
                        ?: "第 ${match.chapterIndex + 1} 章",
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.accent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                      text = buildSnippetAnnotatedString(match, palette),
                      style = MaterialTheme.typography.bodyMedium,
                      color = palette.label,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReaderSettingsSheet(
  fontSize: Int,
  onFontSize: (Int) -> Unit,
  lineHeight: Float,
  onLineHeight: (Float) -> Unit,
  fontFamily: FontFamily,
  fontLabel: String,
  onPickFont: () -> Unit,
  themeMode: String,
  onThemeMode: (String) -> Unit,
  previewText: String,
  onClose: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text("阅读设置", style = MaterialTheme.typography.titleLarge, color = palette.label)
      Text("排版与主题", style = MaterialTheme.typography.bodySmall, color = palette.secondaryLabel)
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭阅读设置",
      onClick = onClose,
      size = 36.dp
    )
  }
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(palette.paper)
      .border(1.dp, palette.separator.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
      .padding(horizontal = 18.dp, vertical = 14.dp)
  ) {
    Text(
      text = previewText.trim().ifBlank { "读书之乐，在于随时可以沉浸其中。" },
      style = readerBodyStyle(fontSize, lineHeight, fontFamily),
      color = palette.paperText,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis
    )
  }
  Spacer(Modifier.height(16.dp))
  Text("字体", style = MaterialTheme.typography.labelSmall, color = palette.secondaryLabel)
  Spacer(Modifier.height(4.dp))
  val fontInteraction = remember { MutableInteractionSource() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(44.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(palette.fill)
      .clickable(
        interactionSource = fontInteraction,
        indication = null,
        onClick = onPickFont
      )
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = fontLabel.ifBlank { "宋体" },
      style = MaterialTheme.typography.bodyMedium,
      color = palette.label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Icon(
      imageVector = MoyuIcons.Next,
      contentDescription = null,
      tint = palette.tertiaryLabel,
      modifier = Modifier.size(16.dp)
    )
  }
  Spacer(Modifier.height(12.dp))
  Text("字号", style = MaterialTheme.typography.labelSmall, color = palette.secondaryLabel)
  Spacer(Modifier.height(4.dp))
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    MoyuCircleButton(
      icon = MoyuIcons.Minus,
      contentDescription = "减小字号",
      onClick = { onFontSize((fontSize - 1).coerceIn(12, 32)) },
      enabled = fontSize > 12,
      size = 36.dp,
      haptic = true
    )
    MoyuSlider(
      value = fontSize.toFloat(),
      onValueChange = { onFontSize(it.roundToInt()) },
      valueRange = 12f..32f,
      steps = 20,
      modifier = Modifier.weight(1f)
    )
    MoyuCircleButton(
      icon = MoyuIcons.Plus,
      contentDescription = "增大字号",
      onClick = { onFontSize((fontSize + 1).coerceIn(12, 32)) },
      enabled = fontSize < 32,
      size = 36.dp,
      haptic = true
    )
  }
  Spacer(Modifier.height(12.dp))
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "行距",
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel,
      modifier = Modifier.width(38.dp)
    )
    SegmentedControl(
      options = LineHeightValues.map { it.toString() },
      selectedIndex = lineHeightIndex(lineHeight),
      onSelect = { index -> onLineHeight(LineHeightValues[index]) },
      modifier = Modifier.weight(1f)
    )
  }
  Spacer(Modifier.height(10.dp))
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "主题",
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel,
      modifier = Modifier.width(38.dp)
    )
    SegmentedControl(
      options = ReaderThemeLabels,
      selectedIndex = ReaderThemeModes.indexOf(themeMode).let { if (it >= 0) it else 2 },
      onSelect = { index -> onThemeMode(ReaderThemeModes[index]) },
      modifier = Modifier.weight(1f)
    )
  }
  Spacer(Modifier.height(6.dp))
}


@Composable
private fun ReaderListenSheet(
  ttsState: ReaderTtsState,
  ttsRate: Float,
  autoReadEnabled: Boolean,
  autoReadSeconds: Int,
  onTtsRateChange: (Float) -> Unit,
  onTtsToggle: () -> Unit,
  onTtsStop: () -> Unit,
  onAutoReadChange: (Boolean) -> Unit,
  onAutoReadSeconds: (Int) -> Unit,
  onClose: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val haptic = LocalHapticFeedback.current
  val rateIndex = TtsRateValues.indexOfFirst { abs(it - ttsRate) < 0.01f }.let { if (it >= 0) it else 1 }
  val intervalIndex = AutoReadIntervalValues.indexOf(autoReadSeconds).let { if (it >= 0) it else 2 }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(max = 520.dp)
      .verticalScroll(rememberScrollState())
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 2.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Column(Modifier.weight(1f)) {
        Text("听书与自动阅读", style = MaterialTheme.typography.titleLarge, color = palette.label)
        Text(
          "系统语音朗读与定时翻页",
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel
        )
      }
      MoyuCircleButton(
        icon = MoyuIcons.Close,
        contentDescription = "关闭听书设置",
        onClick = onClose,
        size = 36.dp
      )
    }

    Text(
      "听书",
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
    MoyuCard(Modifier.fillMaxWidth()) {
      Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            Modifier.size(14.dp),
            contentAlignment = Alignment.Center
          ) {
            when (ttsState) {
              ReaderTtsState.Preparing,
              ReaderTtsState.Speaking -> MoyuSpinner(size = 14.dp)
              else -> Box(
                Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(
                    when (ttsState) {
                      is ReaderTtsState.Error -> palette.error
                      ReaderTtsState.Paused -> palette.accent
                      else -> palette.tertiaryLabel
                    }
                  )
              )
            }
          }
          Spacer(Modifier.width(9.dp))
          Text(
            text = when (ttsState) {
              ReaderTtsState.Idle -> "未开始"
              ReaderTtsState.Preparing -> "正在准备语音…"
              ReaderTtsState.Speaking -> "正在朗读…"
              ReaderTtsState.Paused -> "已暂停"
              is ReaderTtsState.Error -> ttsState.message
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (ttsState is ReaderTtsState.Error) palette.error else palette.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(12.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "语速",
            style = MaterialTheme.typography.labelSmall,
            color = palette.secondaryLabel,
            modifier = Modifier.width(38.dp)
          )
          SegmentedControl(
            options = TtsRateLabels,
            selectedIndex = rateIndex,
            onSelect = { index ->
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onTtsRateChange(TtsRateValues[index])
            },
            modifier = Modifier.weight(1f)
          )
        }
        Spacer(Modifier.height(14.dp))
        val stopEnabled = ttsState == ReaderTtsState.Preparing ||
          ttsState == ReaderTtsState.Speaking ||
          ttsState == ReaderTtsState.Paused
        val primaryText = when (ttsState) {
          ReaderTtsState.Idle -> "开始朗读"
          ReaderTtsState.Preparing, ReaderTtsState.Speaking -> "暂停朗读"
          ReaderTtsState.Paused -> "继续朗读"
          is ReaderTtsState.Error -> "重试朗读"
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          MoyuSecondaryButton(
            text = "停止",
            onClick = onTtsStop,
            enabled = stopEnabled,
            modifier = Modifier.weight(1f)
          )
          MoyuPrimaryButton(
            text = primaryText,
            onClick = onTtsToggle,
            modifier = Modifier.weight(1f)
          )
        }
      }
    }

    Spacer(Modifier.height(16.dp))
    Text(
      "自动阅读",
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
    MoyuCard(Modifier.fillMaxWidth()) {
      Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            Modifier.size(14.dp),
            contentAlignment = Alignment.Center
          ) {
            if (autoReadEnabled) {
              MoyuSpinner(size = 14.dp)
            } else {
              Box(
                Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(palette.tertiaryLabel)
              )
            }
          }
          Spacer(Modifier.width(9.dp))
          Text(
            if (autoReadEnabled) "正在自动阅读…" else "未开始",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.label
          )
        }
        Spacer(Modifier.height(12.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "间隔",
            style = MaterialTheme.typography.labelSmall,
            color = palette.secondaryLabel,
            modifier = Modifier.width(38.dp)
          )
          SegmentedControl(
            options = AutoReadIntervalLabels,
            selectedIndex = intervalIndex,
            onSelect = { index ->
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onAutoReadSeconds(AutoReadIntervalValues[index])
            },
            modifier = Modifier.weight(1f)
          )
        }
        Spacer(Modifier.height(14.dp))
        MoyuPrimaryButton(
          text = if (autoReadEnabled) "停止自动阅读" else "开始自动阅读",
          onClick = { onAutoReadChange(!autoReadEnabled) },
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text(
          "按间隔自动翻页，不朗读；与听书互斥。",
          style = MaterialTheme.typography.labelSmall,
          color = palette.tertiaryLabel
        )
      }
    }
    Spacer(Modifier.height(6.dp))
  }
}

private data class FontCardSpec(
  val key: String,
  val name: String,
  val subtitle: String,
  val family: FontFamily,
  val selected: Boolean,
  val downloading: Boolean = false,
  val progress: Float = 0f,
  val removable: Boolean = false,
  val onClick: () -> Unit,
  val onDelete: (() -> Unit)? = null
)

@Composable
private fun ReaderFontSheet(
  catalog: List<RemoteFontInfo>,
  catalogLoading: Boolean,
  catalogError: String?,
  previewFamilies: Map<String, FontFamily>,
  selectedFontId: String,
  downloadedIds: Set<String>,
  downloadingFontId: String?,
  downloadProgress: Float,
  localFonts: List<LocalFontInfo>,
  error: String?,
  importing: Boolean,
  onSelect: (String) -> Unit,
  onSelectRemote: (RemoteFontInfo) -> Unit,
  onDeleteLocal: (String) -> Unit,
  onImport: () -> Unit,
  onRetryCatalog: () -> Unit,
  onBack: () -> Unit,
  onClose: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val haptic = LocalHapticFeedback.current
  val scrollState = rememberScrollState()

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    MoyuCircleButton(
      icon = MoyuIcons.Back,
      contentDescription = "返回阅读设置",
      onClick = onBack,
      size = 36.dp
    )
    Column(Modifier.weight(1f)) {
      Text("选择字体", style = MaterialTheme.typography.titleLarge, color = palette.label)
      Text(
        "系统字体与在线开源字体",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel
      )
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭字体选择",
      onClick = onClose,
      size = 36.dp
    )
  }

  if (catalog.isEmpty() && catalogLoading) {
    Row(
      Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      MoyuSpinner(size = 18.dp)
      Spacer(Modifier.width(8.dp))
      Text(
        "正在获取字体库…",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel
      )
    }
  }
  if (catalog.isEmpty() && !catalogLoading && catalogError != null) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        "字体库加载失败：$catalogError",
        style = MaterialTheme.typography.bodySmall,
        color = palette.error,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(8.dp))
      MoyuSecondaryButton(
        text = "重试",
        onClick = onRetryCatalog,
        modifier = Modifier.width(120.dp)
      )
    }
    Spacer(Modifier.height(8.dp))
  }

  val cards = buildList {
    add(
      FontCardSpec(
        key = FONT_SYSTEM_SERIF,
        name = "宋体",
        subtitle = "系统默认",
        family = FontFamily.Serif,
        selected = selectedFontId == FONT_SYSTEM_SERIF,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelect(FONT_SYSTEM_SERIF)
        }
      )
    )
    add(
      FontCardSpec(
        key = FONT_SYSTEM_SANS,
        name = "黑体",
        subtitle = "系统字体",
        family = FontFamily.SansSerif,
        selected = selectedFontId == FONT_SYSTEM_SANS,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelect(FONT_SYSTEM_SANS)
        }
      )
    )
    catalog.forEach { info ->
      val id = "remote:${info.id}"
      val downloaded = info.id in downloadedIds
      val isDownloading = downloadingFontId == info.id
      add(
        FontCardSpec(
          key = id,
          name = info.name,
          subtitle = when {
            isDownloading -> "${(downloadProgress * 100).roundToInt()}%"
            downloaded -> "已下载"
            else -> formatFontSize(info.size)
          },
          family = previewFamilies[info.id] ?: FontFamily.Default,
          selected = selectedFontId == id,
          downloading = isDownloading,
          progress = downloadProgress,
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectRemote(info)
          }
        )
      )
    }
    localFonts.forEach { info ->
      add(
        FontCardSpec(
          key = info.id,
          name = info.label,
          subtitle = "本地",
          family = FontFamily.Default,
          selected = selectedFontId == info.id,
          removable = true,
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(info.id)
          },
          onDelete = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onDeleteLocal(info.id)
          }
        )
      )
    }
  }

  Column(
    Modifier
      .fillMaxWidth()
      .heightIn(max = 340.dp)
      .verticalScroll(scrollState),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    cards.chunked(3).forEach { row ->
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        row.forEach { card -> FontCard(card, Modifier.weight(1f)) }
        repeat(3 - row.size) {
          Spacer(Modifier.weight(1f))
        }
      }
    }
  }

  if (error != null) {
    Spacer(Modifier.height(10.dp))
    Text(
      error,
      style = MaterialTheme.typography.bodySmall,
      color = palette.error,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.fillMaxWidth()
    )
  }
  Spacer(Modifier.height(12.dp))
  MoyuSecondaryButton(
    text = if (importing) "正在导入字体…" else "导入本地字体",
    onClick = {
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      onImport()
    },
    enabled = !importing,
    loading = importing,
    modifier = Modifier.fillMaxWidth()
  )
  Spacer(Modifier.height(8.dp))
  Text(
    "字体文件只保存在本机；在线字体下载后可离线使用。",
    style = MaterialTheme.typography.labelSmall,
    color = palette.tertiaryLabel,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth()
  )
  Spacer(Modifier.height(6.dp))
}

@Composable
private fun FontCard(spec: FontCardSpec, modifier: Modifier = Modifier) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val shape = RoundedCornerShape(12.dp)
  Box(
    modifier
      .height(78.dp)
      .clip(shape)
      .background(if (spec.selected) palette.accent.copy(alpha = 0.10f) else palette.fill)
      .border(
        width = if (spec.selected) 1.5.dp else 1.dp,
        color = if (spec.selected) palette.accent else palette.hairline.copy(alpha = 0.55f),
        shape = shape
      )
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = spec.onClick
      )
      .padding(horizontal = 4.dp, vertical = 6.dp)
  ) {
    Column(
      Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Text(
        text = spec.name,
        fontFamily = spec.family,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = if (spec.selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (spec.selected) palette.accent else palette.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(4.dp))
      if (spec.downloading) {
        ThinProgressBar(
          progress = spec.progress.takeIf { it > 0f } ?: 0.05f,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
          height = 2.dp
        )
        Spacer(Modifier.height(3.dp))
        Text(
          spec.subtitle,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
          color = palette.secondaryLabel,
          maxLines = 1
        )
      } else {
        Text(
          spec.subtitle,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
          color = palette.tertiaryLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    if (spec.selected) {
      Icon(
        imageVector = MoyuIcons.Check,
        contentDescription = null,
        tint = palette.accent,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(4.dp)
          .size(13.dp)
      )
    }
    if (spec.removable && spec.onDelete != null) {
      val deleteInteraction = remember { MutableInteractionSource() }
      Box(
        Modifier
          .align(Alignment.TopStart)
          .size(22.dp)
          .clip(CircleShape)
          .clickable(
            interactionSource = deleteInteraction,
            indication = null,
            onClick = spec.onDelete
          ),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = MoyuIcons.Close,
          contentDescription = "删除本地字体",
          tint = palette.tertiaryLabel,
          modifier = Modifier.size(12.dp)
        )
      }
    }
  }
}

private fun formatFontSize(size: Long): String {
  if (size <= 0L) return ""
  val kb = size / 1024f
  return if (kb >= 1024f) {
    String.format(Locale.US, "%.1f MB", kb / 1024f)
  } else {
    "${kb.roundToInt().coerceAtLeast(1)} KB"
  }
}

@Composable
private fun ReaderTitleSkeleton(motion: Boolean) {
  val palette = LocalMoyuPalette.current
  val alpha = if (motion) {
    val transition = rememberInfiniteTransition(label = "readerTitleSkeleton")
    val animated by transition.animateFloat(
      initialValue = 0.55f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 900),
        repeatMode = RepeatMode.Reverse
      ),
      label = "readerTitleSkeletonAlpha"
    )
    animated
  } else {
    1f
  }
  Box(
    Modifier
      .width(96.dp)
      .height(12.dp)
      .clip(CircleShape)
      .background(palette.fillStrong.copy(alpha = alpha))
  )
}

@Composable
private fun ReaderLoading() {
  val palette = LocalMoyuPalette.current
  Column(
    Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .navigationBarsPadding(),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    MoyuSpinner(size = 28.dp)
    Spacer(Modifier.height(12.dp))
    Text(
      "正在打开…",
      style = MaterialTheme.typography.bodySmall,
      color = palette.paperSecondary
    )
  }
}

@Composable
private fun ReaderErrorState(
  message: String,
  onRetry: () -> Unit,
  onBack: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  Column(
    Modifier
      .fillMaxSize()
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Text(
      "无法打开这本书",
      style = MaterialTheme.typography.titleLarge,
      color = palette.label
    )
    Spacer(Modifier.height(8.dp))
    Text(
      message,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.secondaryLabel,
      textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      MoyuSecondaryButton(text = "返回书架", onClick = onBack)
      MoyuPrimaryButton(text = "重试", onClick = onRetry, modifier = Modifier.width(120.dp))
    }
  }
}

private fun lineHeightIndex(value: Float): Int {
  var best = 0
  var bestDiff = Float.MAX_VALUE
  LineHeightValues.forEachIndexed { index, candidate ->
    val diff = abs(candidate - value)
    if (diff < bestDiff) {
      bestDiff = diff
      best = index
    }
  }
  return best
}
