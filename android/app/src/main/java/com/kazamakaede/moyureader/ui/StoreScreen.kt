package com.kazamakaede.moyureader.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazamakaede.moyureader.data.ReaderRepository
import com.kazamakaede.moyureader.data.StoreBookDetail
import com.kazamakaede.moyureader.data.StoreBookLink
import com.kazamakaede.moyureader.data.StoreBookMeta
import com.kazamakaede.moyureader.data.StoreClient
import com.kazamakaede.moyureader.data.StoreCoverMemory
import com.kazamakaede.moyureader.data.StoreDownloadPhase
import com.kazamakaede.moyureader.data.StoreDownloadState
import com.kazamakaede.moyureader.data.StoreException
import com.kazamakaede.moyureader.data.StoreRankCacheTtlMs
import com.kazamakaede.moyureader.data.StoreSearchItem
import com.kazamakaede.moyureader.data.storeCoverKey
import com.kazamakaede.moyureader.data.storeErrorMessage
import com.kazamakaede.moyureader.ui.components.FloatingToast
import com.kazamakaede.moyureader.ui.components.MoyuCard
import com.kazamakaede.moyureader.ui.components.MoyuCircleButton
import com.kazamakaede.moyureader.ui.components.MoyuFrostedHeader
import com.kazamakaede.moyureader.ui.components.MoyuIcons
import com.kazamakaede.moyureader.ui.components.MoyuPrimaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSecondaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSheet
import com.kazamakaede.moyureader.ui.components.MoyuSpinner
import com.kazamakaede.moyureader.ui.components.MoyuTabBarBottomPadding
import com.kazamakaede.moyureader.ui.components.SegmentedControl
import com.kazamakaede.moyureader.ui.components.ThinProgressBar
import com.kazamakaede.moyureader.ui.components.coverPaletteFor
import com.kazamakaede.moyureader.ui.components.glassSurface
import com.kazamakaede.moyureader.ui.components.moyuFrostedSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private data class RankEntry(
  val rank: Int,
  val bookId: String,
  val detail: StoreBookDetail?
)

private data class StoreRankUiState(
  val channel: Int,
  val listType: Int,
  val items: List<RankEntry>,
  val loading: Boolean,
  val error: String?
)

private fun storeRankTitle(channel: Int, listType: Int): String =
  "番茄${if (channel == 1) "男频" else "女频"}${if (listType == 2) "阅读榜" else "新书榜"}"

private data class StoreDetailTarget(
  val bookId: String,
  val title: String,
  val author: String,
  val coverUrl: String,
  val initialDetail: StoreBookDetail? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StoreScreen(
  repo: ReaderRepository,
  onOpenBook: (String) -> Unit,
  onOverlayVisibilityChange: (Boolean) -> Unit
) {
  val palette = LocalMoyuPalette.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  val downloadState by repo.storeDownloadManager.state.collectAsState()

  var configured by remember { mutableStateOf(repo.storeClient.isConfigured()) }
  var query by rememberSaveable { mutableStateOf("") }
  var submittedQuery by rememberSaveable { mutableStateOf<String?>(null) }
  var searchResults by remember { mutableStateOf<List<StoreSearchItem>?>(null) }
  var searching by remember { mutableStateOf(false) }
  var searchError by remember { mutableStateOf<String?>(null) }
  var searchJob by remember { mutableStateOf<Job?>(null) }

  var channel by rememberSaveable { mutableIntStateOf(1) }
  var listType by rememberSaveable { mutableIntStateOf(2) }
  val initialRankCache = remember { repo.storeCache.readRank(channel, listType) }
  var rankItems by remember {
    mutableStateOf(
      initialRankCache?.items.orEmpty().mapIndexed { index, detail ->
        RankEntry(index + 1, detail.bookId, detail)
      }
    )
  }
  var rankLoading by remember { mutableStateOf(false) }
  var rankError by remember { mutableStateOf<String?>(null) }
  var rankReload by remember { mutableIntStateOf(0) }
  var appliedRefresh by remember { mutableIntStateOf(0) }
  var rankSlideDirection by remember { mutableIntStateOf(1) }

  var detailTarget by remember { mutableStateOf<StoreDetailTarget?>(null) }
  var lastDetailTarget by remember { mutableStateOf<StoreDetailTarget?>(null) }
  var showSettings by remember { mutableStateOf(false) }
  var notice by remember { mutableStateOf<String?>(null) }
  var noticeError by remember { mutableStateOf(false) }

  val overlayActive = detailTarget != null || showSettings
  val contentScrollState = rememberScrollState()
  val motion = LocalMotionEnabled.current
  val density = LocalDensity.current
  val backdropSource = rememberGraphicsLayer()
  val backdropBlur = rememberGraphicsLayer()
  var headerHeightPx by remember { mutableIntStateOf(0) }
  var rankScrollSignal by remember { mutableIntStateOf(0) }
  val headerHeight = with(density) { headerHeightPx.toDp() }
  LaunchedEffect(submittedQuery, configured) {
    contentScrollState.scrollTo(0)
  }
  LaunchedEffect(channel, listType) {
    repeat(20) {
      rankScrollSignal += 1
      withFrameNanos { }
    }
  }
  LaunchedEffect(overlayActive) {
    if (overlayActive) {
      onOverlayVisibilityChange(true)
    } else {
      delay(300)
      onOverlayVisibilityChange(false)
    }
  }
  DisposableEffect(Unit) {
    onDispose { onOverlayVisibilityChange(false) }
  }

  fun openDetail(target: StoreDetailTarget) {
    lastDetailTarget = target
    detailTarget = target
  }

  fun clearSearch() {
    searchJob?.cancel()
    searchJob = null
    query = ""
    submittedQuery = null
    searchResults = null
    searchError = null
    searching = false
  }

  fun cachedRankEntries(c: Int, lt: Int): List<RankEntry>? {
    val cached = runCatching { repo.storeCache.readRank(c, lt) }.getOrNull() ?: return null
    if (cached.items.isEmpty()) return null
    return cached.items.mapIndexed { index, detail ->
      RankEntry(index + 1, detail.bookId, detail)
    }
  }

  fun selectChannel(next: Int) {
    if (next == channel) return
    if (submittedQuery != null) clearSearch()
    val oldIndex = if (channel == 1) 0 else 1
    val newIndex = if (next == 1) 0 else 1
    rankSlideDirection = if (newIndex >= oldIndex) 1 else -1
    val cached = cachedRankEntries(next, listType)
    channel = next
    rankItems = cached.orEmpty()
    rankLoading = cached == null
    rankError = null
  }

  fun selectListType(next: Int) {
    if (next == listType) return
    if (submittedQuery != null) clearSearch()
    val oldIndex = if (listType == 2) 0 else 1
    val newIndex = if (next == 2) 0 else 1
    rankSlideDirection = if (newIndex >= oldIndex) 1 else -1
    val cached = cachedRankEntries(channel, next)
    listType = next
    rankItems = cached.orEmpty()
    rankLoading = cached == null
    rankError = null
  }

  fun submitSearch() {
    val q = query.trim()
    if (q.isEmpty()) return
    focusManager.clearFocus()
    if (!configured) {
      noticeError = true
      notice = "请先在右上角设置书城访问密码"
      return
    }
    searchJob?.cancel()
    submittedQuery = q
    searching = true
    searchError = null
    searchResults = emptyList()
    searchJob = scope.launch {
      try {
        val items = repo.storeClient.search(q)
        if (submittedQuery == q) {
          searchResults = items
          searching = false
        }
      } catch (cancel: CancellationException) {
        throw cancel
      } catch (error: Exception) {
        if (submittedQuery == q) {
          searchError = storeErrorMessage(error)
          searching = false
        }
      }
    }
  }

  LaunchedEffect(channel, listType, rankReload, configured) {
    if (!configured) {
      rankItems = emptyList()
      rankLoading = false
      rankError = null
      return@LaunchedEffect
    }
    val forceRefresh = rankReload != appliedRefresh
    if (forceRefresh) appliedRefresh = rankReload
    val cached = withContext(Dispatchers.IO) {
      runCatching { repo.storeCache.readRank(channel, listType) }.getOrNull()
    }
    val hadCached = !cached?.items.isNullOrEmpty()
    if (hadCached) {
      rankItems = cached!!.items.mapIndexed { index, detail ->
        RankEntry(index + 1, detail.bookId, detail)
      }
      rankError = null
      rankLoading = false
    } else {
      rankLoading = true
      rankError = null
    }
    val fresh = cached != null &&
      System.currentTimeMillis() - cached.savedAt < StoreRankCacheTtlMs
    if (!forceRefresh && fresh) return@LaunchedEffect
    rankLoading = true
    if (!hadCached) rankItems = emptyList()
    try {
      val result = repo.refreshRank(
        channel = channel,
        listType = listType,
        force = forceRefresh,
        onIds = { ids ->
          if (!hadCached) {
            rankItems = ids.mapIndexed { index, id -> RankEntry(index + 1, id, null) }
          }
        },
        onDetail = { id, detail ->
          if (!hadCached) {
            rankItems = rankItems.map { entry ->
              if (entry.bookId == id) entry.copy(detail = detail) else entry
            }
          }
        }
      )
      if (result.complete) {
        val currentDetails = rankItems.map { it.detail }
        if (!hadCached || currentDetails != result.items) {
          rankItems = result.ids.mapIndexed { index, id ->
            RankEntry(index + 1, id, result.items[index])
          }
        }
        rankError = null
      } else if (!hadCached) {
        rankItems = result.ids.mapIndexed { index, id ->
          RankEntry(index + 1, id, result.items[index])
        }
        if (result.items.none { it != null }) rankError = "榜单书籍信息加载失败，请稍后重试"
      } else if (forceRefresh) {
        noticeError = true
        notice = "榜单刷新失败，请稍后重试"
      }
      rankLoading = false
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (error: Exception) {
      if (hadCached) {
        rankError = null
        rankLoading = false
        if (forceRefresh) {
          noticeError = true
          notice = storeErrorMessage(error)
        }
      } else {
        rankError = storeErrorMessage(error)
        rankLoading = false
      }
    }
  }

  LaunchedEffect(downloadState.phase, downloadState.bookId) {
    if (detailTarget == null) {
      when (downloadState.phase) {
        StoreDownloadPhase.Done -> {
          noticeError = false
          notice = downloadState.message.ifBlank { "已加入书架" }
        }
        StoreDownloadPhase.Failed -> {
          noticeError = true
          notice = downloadState.error.ifBlank { "下载失败" }
        }
        else -> Unit
      }
    }
  }

  val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

  Box(
    Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .moyuFrostedSource(backdropSource, palette.background) {
          contentScrollState.value
          rankScrollSignal
          headerHeightPx
        }
    ) {
      CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        if (configured && submittedQuery == null) {
          AnimatedContent(
            targetState = StoreRankUiState(channel, listType, rankItems, rankLoading, rankError),
            modifier = Modifier.fillMaxSize(),
            contentKey = { it.channel to it.listType },
            transitionSpec = {
              val sizeTransform = SizeTransform(clip = false)
              if (!motion) {
                (fadeIn(tween(120)) togetherWith fadeOut(tween(100))).using(sizeTransform)
              } else {
                val dir = rankSlideDirection
                (slideInHorizontally(tween(260)) { width -> dir * width } togetherWith
                  slideOutHorizontally(tween(260)) { width -> -dir * width }).using(sizeTransform)
              }
            },
            label = "storeRankContent"
          ) { state ->
            val tabScrollState = rememberScrollState()
            LaunchedEffect(tabScrollState) {
              snapshotFlow { tabScrollState.value }.collect { rankScrollSignal += 1 }
            }
            Column(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(tabScrollState)
                .padding(horizontal = 20.dp)
                .padding(
                  top = headerHeight + 12.dp,
                  bottom = MoyuTabBarBottomPadding + navBottom
                )
            ) {
              when {
                state.loading && state.items.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  for (rank in 1..10) {
                    StoreRankRow(
                      entry = RankEntry(rank, "placeholder-$rank", null),
                      client = repo.storeClient,
                      loadingMore = true,
                      onClick = {}
                    )
                  }
                }
                state.error != null && state.items.isEmpty() -> StoreErrorCard(
                  state.error ?: "",
                  onRetry = { rankReload += 1 }
                )
                state.items.isEmpty() -> StoreHintCard("暂无榜单数据", "点击刷新重试。")
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  state.items.forEach { entry ->
                    StoreRankRow(
                      entry = entry,
                      client = repo.storeClient,
                      loadingMore = state.loading,
                      onClick = {
                        val detail = entry.detail
                        openDetail(
                          StoreDetailTarget(
                            bookId = entry.bookId,
                            title = detail?.title.orEmpty(),
                            author = detail?.author.orEmpty(),
                            coverUrl = detail?.coverUrl.orEmpty(),
                            initialDetail = detail
                          )
                        )
                      }
                    )
                  }
                }
              }
            }
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(contentScrollState)
              .padding(horizontal = 20.dp)
              .padding(
                top = headerHeight + 12.dp,
                bottom = MoyuTabBarBottomPadding + navBottom
              )
          ) {
            if (!configured) {
              StoreSetupCard(onOpenSettings = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showSettings = true
              })
            } else {
              val results = searchResults.orEmpty()
              when {
                searching -> StoreLoadingRow("正在搜索…")
                searchError != null -> StoreErrorCard(searchError ?: "", onRetry = { submitSearch() })
                results.isEmpty() -> StoreHintCard("没有找到相关书籍", "换个关键词试试，支持书名和作者。")
                else -> {
                  Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                  ) {
                    Text(
                      "搜索结果",
                      style = MaterialTheme.typography.titleLarge,
                      color = palette.label,
                      modifier = Modifier.weight(1f)
                    )
                    Text(
                      "${results.size} 本",
                      style = MaterialTheme.typography.bodySmall,
                      color = palette.secondaryLabel
                    )
                  }
                  Spacer(Modifier.height(10.dp))
                  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    results.forEach { item ->
                      StoreSearchRow(
                        item = item,
                        client = repo.storeClient,
                        onClick = {
                          openDetail(
                            StoreDetailTarget(
                              bookId = item.bookId,
                              title = item.title,
                              author = item.author,
                              coverUrl = item.coverUrl
                            )
                          )
                        }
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

    val rankTitle = storeRankTitle(channel, listType)
    MoyuFrostedHeader(
      sourceLayer = backdropSource,
      blurLayer = backdropBlur,
      onHeightChanged = { headerHeightPx = it },
      invalidate = {
        contentScrollState.value
        rankScrollSignal
        headerHeightPx
      },
      modifier = Modifier.align(Alignment.TopCenter)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(top = 16.dp, bottom = 12.dp)
      ) {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              "书城",
              style = MaterialTheme.typography.displaySmall,
              color = palette.label
            )
            Spacer(Modifier.height(4.dp))
            Text(
              "番茄榜单与搜索 · 下载到本地书架",
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel
            )
          }
          MoyuCircleButton(
            icon = MoyuIcons.Sliders,
            contentDescription = "书城设置",
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              showSettings = true
            }
          )
        }
        if (configured) {
          Spacer(Modifier.height(14.dp))
          StoreSearchBar(
            query = query,
            onQueryChange = { next ->
              query = next
              if (next.isBlank() && submittedQuery != null) clearSearch()
            },
            onSubmit = { submitSearch() },
            onClear = { clearSearch() }
          )
          Spacer(Modifier.height(14.dp))
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            SegmentedControl(
              options = listOf("男频", "女频"),
              selectedIndex = if (channel == 1) 0 else 1,
              onSelect = { selectChannel(if (it == 0) 1 else 0) },
              modifier = Modifier.weight(1f)
            )
            SegmentedControl(
              options = listOf("阅读榜", "新书榜"),
              selectedIndex = if (listType == 2) 0 else 1,
              onSelect = { selectListType(if (it == 0) 2 else 1) },
              modifier = Modifier.weight(1f)
            )
          }
        }
        if (configured && submittedQuery == null) {
          Spacer(Modifier.height(16.dp))
          Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(Modifier.weight(1f)) {
              AnimatedContent(
                targetState = rankTitle,
                transitionSpec = {
                  if (!motion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                  } else {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                  }
                },
                label = "storeRankTitle"
              ) { title ->
                Text(
                  title,
                  style = MaterialTheme.typography.titleLarge,
                  color = palette.label
                )
              }
              Text(
                "榜单前 10 · 点击查看详情并下载",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryLabel
              )
            }
            StoreActionPill("刷新") {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              rankReload += 1
            }
          }
        }
      }
      Box(
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(1.dp)
          .background(palette.hairline.copy(alpha = 0.7f))
      )
    }

    val activeDownload = downloadState.phase == StoreDownloadPhase.Starting ||
      downloadState.phase == StoreDownloadPhase.Downloading ||
      downloadState.phase == StoreDownloadPhase.Importing
    if (activeDownload && detailTarget == null) {
      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = MoyuTabBarBottomPadding)
          .widthIn(max = 300.dp)
          .shadow(if (palette.isDark) 0.dp else 6.dp, CircleShape, clip = false)
          .glassSurface(palette, CircleShape)
          .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        MoyuSpinner(size = 14.dp)
        Spacer(Modifier.width(8.dp))
        Text(
          text = "${downloadState.title.takeIf { it.isNotBlank() }?.let { "正在下载《$it》" } ?: "正在下载"} ${(downloadState.progress * 100).roundToInt()}%",
          style = MaterialTheme.typography.bodySmall,
          color = palette.label,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    FloatingToast(
      message = notice,
      onDismiss = { notice = null },
      isError = noticeError,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = MoyuTabBarBottomPadding)
    )
  }

  MoyuSheet(
    visible = detailTarget != null,
    onDismiss = { detailTarget = null }
  ) {
    val target = lastDetailTarget
    if (target != null) {
      StoreDetailSheetContent(
        target = target,
        repo = repo,
        downloadState = downloadState,
        onDetailRefreshed = { fresh ->
          val entry = rankItems.firstOrNull { it.bookId == fresh.bookId }
          if (entry != null && entry.detail != fresh) {
            rankItems = rankItems.map { item ->
              if (item.bookId == fresh.bookId) item.copy(detail = fresh) else item
            }
          }
          scope.launch(Dispatchers.IO) {
            for (ch in 0..1) {
              for (lt in listOf(2, 1)) {
                runCatching { repo.storeCache.updateRankDetail(ch, lt, fresh) }
              }
            }
          }
        },
        onClose = { detailTarget = null },
        onRead = { bookId ->
          detailTarget = null
          onOpenBook(bookId)
        }
      )
    }
  }

  MoyuSheet(
    visible = showSettings,
    onDismiss = { showSettings = false }
  ) {
    StoreSettingsSheetContent(
      initialServerUrl = repo.settings.storeServerUrl,
      initialPassword = repo.settings.storePassword,
      onClose = { showSettings = false },
      onSaveAndTest = { url, password ->
        val normalized = url.trim().trimEnd('/')
        val fail = when {
          !normalized.startsWith("http://") && !normalized.startsWith("https://") ->
            "服务地址必须是 http(s) 链接"
          password.isBlank() -> "请输入访问密码"
          else -> null
        }
        if (fail != null) {
          Result.failure(StoreException(fail))
        } else {
          repo.settings.storeServerUrl = normalized
          repo.settings.storePassword = password.trim()
          val result = runCatching { repo.storeClient.getStatus() }
          result.fold(
            onSuccess = { status ->
              configured = true
              rankReload += 1
              noticeError = false
              notice = "书城已连接"
              Result.success("已连接书城 · v${status.version.ifBlank { "2.5.2" }}")
            },
            onFailure = { error ->
              configured = false
              Result.failure(error)
            }
          )
        }
      }
    )
  }
}

@Composable
private fun StoreSetupCard(onOpenSettings: () -> Unit) {
  val palette = LocalMoyuPalette.current
  MoyuCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(18.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(palette.accent.copy(alpha = 0.12f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = MoyuIcons.Store,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(22.dp)
          )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          Text(
            "连接书城",
            style = MaterialTheme.typography.titleMedium,
            color = palette.label
          )
          Text(
            "填写访问密码后即可浏览番茄榜单、搜索并下载小说",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel
          )
        }
      }
      Spacer(Modifier.height(14.dp))
      MoyuPrimaryButton(
        text = "配置书城",
        onClick = onOpenSettings,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

@Composable
private fun StoreSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onClear: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(42.dp)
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
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(
          color = palette.label,
          fontSize = 15.sp,
          lineHeight = 20.sp
        ),
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        decorationBox = { innerTextField ->
          if (query.isEmpty()) {
            Text(
              "搜索书名、作者",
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
          modifier = Modifier.size(16.dp)
        )
      }
    } else {
      Spacer(Modifier.width(8.dp))
    }
  }
}

@Composable
private fun StoreSearchRow(
  item: StoreSearchItem,
  client: StoreClient,
  onClick: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  MoyuCard(
    modifier = Modifier
      .fillMaxWidth()
      .pressScale(interaction)
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick
      )
  ) {
    Row(Modifier.fillMaxWidth().padding(12.dp)) {
      StoreCover(
        client = client,
        bookId = item.bookId,
        title = item.title,
        author = item.author,
        coverUrl = item.coverUrl,
        modifier = Modifier.width(58.dp)
      )
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text(
          item.title.ifBlank { "未命名书籍" },
          style = MaterialTheme.typography.titleMedium,
          color = palette.label,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        if (item.author.isNotBlank()) {
          Spacer(Modifier.height(2.dp))
          Text(
            item.author,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        if (item.abstract.isNotBlank()) {
          Spacer(Modifier.height(4.dp))
          Text(
            item.abstract.replace('\n', ' '),
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        val meta = buildList {
          item.category.takeIf { it.isNotBlank() }?.let { add(it) }
          if (item.wordCount > 0) formatWordCount(item.wordCount)?.let { add(it) }
          item.score?.takeIf { it > 0 }?.let { add(String.format(Locale.US, "%.1f 分", it)) }
        }.joinToString(" · ")
        if (meta.isNotEmpty()) {
          Spacer(Modifier.height(4.dp))
          Text(
            meta,
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
private fun StoreRankRow(
  entry: RankEntry,
  client: StoreClient,
  loadingMore: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val detail = entry.detail
  val density = LocalDensity.current
  val titleHeight = with(density) { MaterialTheme.typography.titleMedium.lineHeight.toDp() } * 2f + 3.dp
  val bodyHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() } + 1.dp
  val descHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() } * 2f + 2.dp
  val labelHeight = with(density) { MaterialTheme.typography.labelSmall.lineHeight.toDp() } + 1.dp
  val cardHeight = 24.dp + titleHeight + 2.dp + bodyHeight + 4.dp + descHeight + 4.dp + labelHeight
  val meta = if (detail != null) {
    buildList {
      add(if (detail.finished) "已完结" else "连载中")
      detail.readCountText.takeIf { it.isNotBlank() }?.let { add(it) }
      detail.category.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")
  } else {
    ""
  }

  MoyuCard(
    modifier = Modifier
      .fillMaxWidth()
      .height(cardHeight)
      .pressScale(interaction)
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick
      )
  ) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(cardHeight)
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        Modifier.width(28.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          entry.rank.toString().padStart(2, '0'),
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.Bold,
          fontSize = 20.sp,
          color = if (entry.rank <= 3) palette.accent else palette.tertiaryLabel
        )
      }
      Spacer(Modifier.width(6.dp))
      StoreCover(
        client = client,
        bookId = entry.bookId,
        paletteSeed = "rank-${entry.rank}",
        title = detail?.title.orEmpty(),
        author = detail?.author.orEmpty(),
        coverUrl = detail?.coverUrl.orEmpty(),
        modifier = Modifier.width(58.dp)
      )
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Box(
          Modifier
            .fillMaxWidth()
            .height(titleHeight),
          contentAlignment = Alignment.TopStart
        ) {
          Text(
            text = detail?.title?.takeIf { it.isNotBlank() }
              ?: if (loadingMore) "正在加载…" else "点击查看详情",
            style = MaterialTheme.typography.titleMedium,
            color = if (detail != null) palette.label else palette.secondaryLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(2.dp))
        Box(
          Modifier
            .fillMaxWidth()
            .height(bodyHeight),
          contentAlignment = Alignment.CenterStart
        ) {
          when {
            detail != null -> Text(
              detail.author.ifBlank { "\u00A0" },
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            loadingMore -> SkeletonBar(width = 64.dp, height = 11.dp)
          }
        }
        Spacer(Modifier.height(4.dp))
        Box(
          Modifier
            .fillMaxWidth()
            .height(descHeight),
          contentAlignment = Alignment.TopStart
        ) {
          when {
            detail != null -> Text(
              detail.description.replace('\n', ' ').ifBlank { "\u00A0" },
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            loadingMore -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
              SkeletonBar(width = 176.dp, height = 10.dp)
              SkeletonBar(width = 124.dp, height = 10.dp)
            }
          }
        }
        Spacer(Modifier.height(4.dp))
        Box(
          Modifier
            .fillMaxWidth()
            .height(labelHeight),
          contentAlignment = Alignment.CenterStart
        ) {
          when {
            detail != null -> Text(
              meta,
              style = MaterialTheme.typography.labelSmall,
              color = palette.accent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            loadingMore -> SkeletonBar(width = 128.dp, height = 9.dp)
            else -> Text(
              "加载信息失败，点击重试",
              style = MaterialTheme.typography.labelSmall,
              color = palette.tertiaryLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SkeletonBar(width: Dp, height: Dp) {
  val palette = LocalMoyuPalette.current
  Box(
    Modifier
      .width(width)
      .height(height)
      .clip(CircleShape)
      .background(palette.fill)
  )
}

@Composable
private fun StoreCover(
  client: StoreClient,
  bookId: String,
  title: String,
  author: String,
  coverUrl: String,
  paletteSeed: String = bookId,
  modifier: Modifier = Modifier
) {
  val motion = LocalMotionEnabled.current
  val url = coverUrl.trim()
  val cacheKey = if (bookId.isBlank()) url else storeCoverKey(bookId)
  var bitmap by remember(cacheKey) {
    val initial = if (url.isEmpty()) {
      null
    } else {
      StoreCoverMemory.get(cacheKey) ?: run {
        val bytes = runCatching { client.cachedCoverBytes(url, cacheKey) }.getOrNull()
        val decoded = bytes?.takeIf { it.isNotEmpty() }?.let {
          BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap()
        }
        if (decoded != null) StoreCoverMemory.put(cacheKey, decoded)
        decoded
      }
    }
    mutableStateOf(initial)
  }
  var failed by remember(cacheKey) { mutableStateOf(false) }
  LaunchedEffect(cacheKey, url) {
    if (url.isEmpty() || bitmap != null) return@LaunchedEffect
    failed = false
    try {
      val bytes = client.fetchImage(url, cacheKey)
      val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      if (decoded != null) {
        val loaded = decoded.asImageBitmap()
        StoreCoverMemory.put(cacheKey, loaded)
        bitmap = loaded
      } else {
        failed = true
      }
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (_: Exception) {
      failed = true
    }
  }
  val imageAlpha by animateFloatAsState(
    targetValue = if (bitmap != null) 1f else 0f,
    animationSpec = tween(if (motion) 240 else 0),
    label = "storeCoverFade"
  )
  val coverPalette = coverPaletteFor(paletteSeed)
  val shape = RoundedCornerShape(8.dp)
  BoxWithConstraints(
    modifier = modifier
      .aspectRatio(2f / 3f)
      .shadow(4.dp, shape, clip = false)
      .clip(shape)
      .background(Brush.linearGradient(listOf(coverPalette.top, coverPalette.bottom)))
      .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
  ) {
    val width = maxWidth
    val bmp = bitmap
    if (bmp == null && (url.isEmpty() || failed)) {
      Column(
        Modifier
          .fillMaxSize()
          .padding(horizontal = width * 0.11f, vertical = width * 0.12f)
      ) {
        Spacer(Modifier.weight(0.2f))
        Text(
          text = title.ifBlank { "…" },
          color = coverPalette.text,
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.SemiBold,
          fontSize = (width.value * 0.14f).coerceIn(9f, 20f).sp,
          lineHeight = (width.value * 0.14f * 1.2f).coerceIn(11f, 24f).sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
        if (author.isNotBlank()) {
          Spacer(Modifier.height(width * 0.04f))
          Text(
            text = author,
            color = coverPalette.text.copy(alpha = 0.76f),
            fontSize = (width.value * 0.08f).coerceIn(6f, 10f).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
    if (bmp != null) {
      Image(
        bitmap = bmp,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .alpha(imageAlpha)
      )
    }
  }
}

@Composable
private fun StoreDetailSheetContent(
  target: StoreDetailTarget,
  repo: ReaderRepository,
  downloadState: StoreDownloadState,
  onDetailRefreshed: (StoreBookDetail) -> Unit,
  onClose: () -> Unit,
  onRead: (String) -> Unit
) {
  val palette = LocalMoyuPalette.current
  val storeLinks by repo.storeLinks.collectAsState()
  var detail by remember(target.bookId) { mutableStateOf(target.initialDetail) }
  var loading by remember(target.bookId) { mutableStateOf(target.initialDetail == null) }
  var loadError by remember(target.bookId) { mutableStateOf<String?>(null) }
  var reloadKey by remember(target.bookId) { mutableIntStateOf(0) }
  var descExpanded by remember(target.bookId) { mutableStateOf(false) }

  LaunchedEffect(target.bookId, reloadKey) {
    val hadDetail = detail != null
    if (!hadDetail) {
      loading = true
      loadError = null
    }
    try {
      val fresh = repo.storeClient.preview(target.bookId, forceRefresh = true)
      detail = fresh
      loadError = null
      onDetailRefreshed(fresh)
      repo.observeStoreDetail(fresh, fresh = true)
      repo.adoptLegacyDownload(fresh)
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (error: Exception) {
      if (!hadDetail) {
        loadError = storeErrorMessage(error)
      }
    }
    loading = false
  }

  val shownTitle = detail?.title?.takeIf { it.isNotBlank() } ?: target.title
  val shownAuthor = detail?.author?.takeIf { it.isNotBlank() } ?: target.author

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        "书籍详情",
        style = MaterialTheme.typography.labelSmall,
        color = palette.secondaryLabel,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        shownTitle.ifBlank { if (loading) "加载中…" else "书籍详情" },
        style = MaterialTheme.typography.titleLarge,
        color = palette.label,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      if (shownAuthor.isNotBlank()) {
        Text(
          shownAuthor,
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭书籍详情",
      onClick = onClose,
      size = 36.dp
    )
  }

  when {
    loading && detail == null -> Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 36.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      MoyuSpinner(size = 20.dp)
      Spacer(Modifier.width(10.dp))
      Text(
        "正在加载书籍信息…",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.secondaryLabel
      )
    }
    detail == null && loadError != null -> Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        loadError ?: "加载失败",
        style = MaterialTheme.typography.bodyMedium,
        color = palette.error,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(12.dp))
      MoyuSecondaryButton(text = "重试", onClick = { reloadKey += 1 })
    }
    detail != null -> {
      val d = detail!!
      Row(Modifier.fillMaxWidth()) {
        StoreCover(
          client = repo.storeClient,
          bookId = d.bookId,
          title = d.title,
          author = d.author,
          coverUrl = d.coverUrl,
          modifier = Modifier.width(92.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
          val tagLine = (listOf(d.category) + d.tags)
            .filter { it.isNotBlank() }
            .distinct()
            .take(5)
            .joinToString(" · ")
          if (tagLine.isNotBlank()) {
            Text(
              tagLine,
              style = MaterialTheme.typography.labelMedium,
              color = palette.accent,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
          }
          val meta = buildList {
            add(if (d.finished) "已完结" else "连载中")
            if (d.chapterCount > 0) add("${d.chapterCount} 章")
            formatWordCount(d.wordCount)?.let { add(it) }
          }.joinToString(" · ")
          Text(
            meta,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.label,
            fontWeight = FontWeight.Medium
          )
          d.score?.takeIf { it > 0 }?.let { score ->
            Spacer(Modifier.height(3.dp))
            Text(
              String.format(Locale.US, "评分 %.1f", score),
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel
            )
          }
          if (d.readCountText.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
              d.readCountText,
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel
            )
          }
        }
      }
      if (d.description.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        val longDesc = d.description.length > 68 || d.description.count { it == '\n' } >= 3
        Text(
          text = d.description,
          style = MaterialTheme.typography.bodyMedium,
          color = palette.secondaryLabel,
          maxLines = if (descExpanded) 8 else 3,
          overflow = TextOverflow.Ellipsis
        )
        if (longDesc) {
          val interaction = remember { MutableInteractionSource() }
          Text(
            text = if (descExpanded) "收起" else "展开全部",
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            modifier = Modifier
              .padding(top = 4.dp)
              .clip(RoundedCornerShape(6.dp))
              .clickable(
                interactionSource = interaction,
                indication = null
              ) { descExpanded = !descExpanded }
              .padding(vertical = 4.dp, horizontal = 2.dp)
          )
        }
      }
      Spacer(Modifier.height(14.dp))
      val link = storeLinks.values.firstOrNull { it.storeBookId == target.bookId }
      StoreDownloadPanel(
        detail = d,
        link = link,
        state = downloadState,
        repo = repo,
        onRead = onRead,
        onClose = onClose
      )
    }
  }
  Spacer(Modifier.height(6.dp))
}

@Composable
private fun StoreDownloadPanel(
  detail: StoreBookDetail,
  link: StoreBookLink?,
  state: StoreDownloadState,
  repo: ReaderRepository,
  onRead: (String) -> Unit,
  onClose: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val haptic = LocalHapticFeedback.current
  val manager = repo.storeDownloadManager
  val active = state.phase == StoreDownloadPhase.Starting ||
    state.phase == StoreDownloadPhase.Downloading ||
    state.phase == StoreDownloadPhase.Importing
  val sameBook = state.bookId == detail.bookId

  when {
    active && sameBook -> {
      Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            state.message.ifBlank { "正在下载…" },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          Spacer(Modifier.width(8.dp))
          Text(
            "${(state.progress * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = palette.secondaryLabel
          )
        }
        Spacer(Modifier.height(8.dp))
        ThinProgressBar(
          progress = state.progress.takeIf { it > 0f } ?: 0.05f,
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        MoyuSecondaryButton(
          text = if (state.isUpdate) "取消更新" else "取消下载",
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            manager.cancel()
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
    active && !sameBook -> {
      Column(Modifier.fillMaxWidth()) {
        Text(
          "正在下载《${state.title}》，请稍候…",
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        MoyuPrimaryButton(
          text = "下载到书架",
          onClick = {},
          enabled = false,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
    state.phase == StoreDownloadPhase.Done && sameBook && state.importedBookId != null -> {
      Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(palette.success.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = MoyuIcons.Check,
              contentDescription = null,
              tint = palette.success,
              modifier = Modifier.size(14.dp)
            )
          }
          Spacer(Modifier.width(9.dp))
          Column(Modifier.weight(1f)) {
            Text(
              if (state.isUpdate) "已更新到最新" else "已加入书架",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.label,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              state.message,
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          MoyuSecondaryButton(
            text = "完成",
            onClick = {
              manager.clearResult()
              onClose()
            },
            modifier = Modifier.weight(1f)
          )
          MoyuPrimaryButton(
            text = "开始阅读",
            onClick = {
              val bookId = state.importedBookId ?: return@MoyuPrimaryButton
              manager.clearResult()
              onClose()
              onRead(bookId)
            },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
    state.phase == StoreDownloadPhase.Failed && sameBook -> {
      Column(Modifier.fillMaxWidth()) {
        Text(
          state.error.ifBlank { state.message.ifBlank { "下载失败" } },
          style = MaterialTheme.typography.bodyMedium,
          color = palette.error,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        MoyuPrimaryButton(
          text = if (state.isUpdate) "重新更新" else "重新下载",
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (state.isUpdate && link != null) {
              manager.startUpdate(link, maxOf(detail.chapterCount, link.latestChapters))
            } else {
              manager.start(detail.toStoreMeta())
            }
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
    link != null -> {
      val updateAvailable = link.hasUpdate ||
        (detail.chapterCount > 0 && detail.chapterCount > link.remoteChapters)
      val latest = maxOf(detail.chapterCount, link.latestChapters)
      Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(
                (if (updateAvailable) palette.accent else palette.success).copy(alpha = 0.14f)
              ),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = MoyuIcons.Check,
              contentDescription = null,
              tint = if (updateAvailable) palette.accent else palette.success,
              modifier = Modifier.size(14.dp)
            )
          }
          Spacer(Modifier.width(9.dp))
          Column(Modifier.weight(1f)) {
            Text(
              if (updateAvailable) "有新章节" else "已在书架",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.label,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              if (updateAvailable) {
                "书城已更新至 $latest 章 · 上次下载 ${link.remoteChapters} 章"
              } else {
                "已是最新 · 本地共 ${link.localChapters.coerceAtLeast(latest)} 章"
              },
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Spacer(Modifier.height(12.dp))
        if (updateAvailable) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoyuSecondaryButton(
              text = "开始阅读",
              onClick = { onRead(link.localBookId) },
              modifier = Modifier.weight(1f)
            )
            MoyuPrimaryButton(
              text = "更新到最新",
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                manager.startUpdate(link, maxOf(detail.chapterCount, link.latestChapters))
              },
              modifier = Modifier.weight(1f)
            )
          }
        } else {
          MoyuPrimaryButton(
            text = "开始阅读",
            onClick = { onRead(link.localBookId) },
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }
    else -> {
      MoyuPrimaryButton(
        text = "下载到书架",
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          manager.start(detail.toStoreMeta())
        },
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

private fun StoreBookDetail.toStoreMeta(): StoreBookMeta = StoreBookMeta(
  storeBookId = bookId,
  title = title,
  author = author,
  finished = finished,
  chapterCount = chapterCount
)

@Composable
private fun StoreSettingsSheetContent(
  initialServerUrl: String,
  initialPassword: String,
  onClose: () -> Unit,
  onSaveAndTest: suspend (String, String) -> Result<String>
) {
  val palette = LocalMoyuPalette.current
  val scope = rememberCoroutineScope()
  var serverUrl by remember { mutableStateOf(initialServerUrl) }
  var password by remember { mutableStateOf(initialPassword) }
  var busy by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf<String?>(null) }
  var statusOk by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text("书城设置", style = MaterialTheme.typography.titleLarge, color = palette.label)
      Text(
        "连接番茄小说下载服务",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel
      )
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭书城设置",
      onClick = onClose,
      size = 36.dp
    )
  }
  StoreField(
    label = "服务地址",
    value = serverUrl,
    onValueChange = { serverUrl = it },
    placeholder = "https://moyu.liaoym.cloud/tomato",
    keyboardType = KeyboardType.Uri
  )
  Spacer(Modifier.height(8.dp))
  StoreField(
    label = "访问密码",
    value = password,
    onValueChange = { password = it },
    placeholder = "填写书城访问密码",
    keyboardType = KeyboardType.Password,
    secret = true
  )
  Spacer(Modifier.height(8.dp))
  Text(
    "下载服务部署在 moyu.liaoym.cloud，下载完成的 EPUB 会保存到本机书架，可离线阅读。",
    style = MaterialTheme.typography.bodySmall,
    color = palette.secondaryLabel
  )
  Spacer(Modifier.height(12.dp))
  MoyuPrimaryButton(
    text = if (busy) "连接中…" else "保存并连接",
    onClick = {
      scope.launch {
        busy = true
        status = null
        val result = onSaveAndTest(serverUrl, password)
        result.onSuccess {
          status = it
          statusOk = true
        }
        result.onFailure {
          status = storeErrorMessage(it)
          statusOk = false
        }
        busy = false
      }
    },
    enabled = !busy,
    loading = busy,
    modifier = Modifier.fillMaxWidth()
  )
  status?.let { message ->
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(if (statusOk) palette.success else palette.error)
      )
      Spacer(Modifier.width(8.dp))
      Text(
        message,
        style = MaterialTheme.typography.bodySmall,
        color = if (statusOk) palette.label else palette.error,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
  Spacer(Modifier.height(6.dp))
}

@Composable
private fun StoreField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  keyboardType: KeyboardType = KeyboardType.Text,
  secret: Boolean = false
) {
  val palette = LocalMoyuPalette.current
  Column(
    Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(palette.fill)
      .padding(horizontal = 14.dp, vertical = 8.dp)
  ) {
    Text(
      label,
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel
    )
    Spacer(Modifier.height(1.dp))
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      textStyle = TextStyle(
        color = palette.label,
        fontSize = 15.sp,
        lineHeight = 20.sp
      ),
      cursorBrush = SolidColor(palette.accent),
      visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      decorationBox = { innerTextField ->
        Box {
          if (value.isEmpty()) {
            Text(
              placeholder,
              style = MaterialTheme.typography.bodyMedium,
              color = palette.tertiaryLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          innerTextField()
        }
      }
    )
  }
}

@Composable
private fun StoreActionPill(text: String, onClick: () -> Unit) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = palette.accent,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier
      .pressScale(interaction)
      .clip(CircleShape)
      .background(palette.accent.copy(alpha = 0.10f))
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick
      )
      .padding(horizontal = 12.dp, vertical = 7.dp)
  )
}

@Composable
private fun StoreLoadingRow(text: String) {
  val palette = LocalMoyuPalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 28.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    MoyuSpinner(size = 20.dp)
    Spacer(Modifier.width(10.dp))
    Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.secondaryLabel
    )
  }
}

@Composable
private fun StoreErrorCard(message: String, onRetry: () -> Unit) {
  val palette = LocalMoyuPalette.current
  MoyuCard(Modifier.fillMaxWidth()) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.error,
        textAlign = TextAlign.Center
      )
      Spacer(Modifier.height(12.dp))
      MoyuSecondaryButton(text = "重试", onClick = onRetry)
    }
  }
}

@Composable
private fun StoreHintCard(title: String, subtitle: String) {
  val palette = LocalMoyuPalette.current
  MoyuCard(Modifier.fillMaxWidth()) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = palette.label
      )
      Spacer(Modifier.height(4.dp))
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel,
        textAlign = TextAlign.Center
      )
    }
  }
}

private fun formatWordCount(count: Int): String? {
  if (count <= 0) return null
  return if (count >= 10000) {
    val wan = count / 10000f
    val text = if (wan >= 100f) "%.0f".format(Locale.US, wan) else "%.1f".format(Locale.US, wan)
    "${text}万字"
  } else {
    "${count}字"
  }
}
