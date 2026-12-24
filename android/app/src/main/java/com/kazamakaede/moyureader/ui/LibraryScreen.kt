package com.kazamakaede.moyureader.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazamakaede.moyureader.data.BookWithProgress
import com.kazamakaede.moyureader.data.ReaderRepository
import com.kazamakaede.moyureader.data.StoreBookLink
import com.kazamakaede.moyureader.data.StoreDownloadPhase
import com.kazamakaede.moyureader.data.StoreDownloadState
import com.kazamakaede.moyureader.ui.components.BookCover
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
import com.kazamakaede.moyureader.ui.components.ThinProgressBar
import com.kazamakaede.moyureader.ui.components.moyuFrostedSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
  repo: ReaderRepository,
  onOpenBook: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onOverlayVisibilityChange: (Boolean) -> Unit
) {
  val palette = LocalMoyuPalette.current
  val motion = LocalMotionEnabled.current
  val books by repo.books.collectAsState()
  val storeLinks by repo.storeLinks.collectAsState()
  val updateState by repo.updater.state.collectAsState()
  val downloadState by repo.storeDownloadManager.state.collectAsState()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  var importing by remember { mutableStateOf(false) }
  var notice by remember { mutableStateOf<String?>(null) }
  var noticeError by remember { mutableStateOf(false) }
  var updateTarget by remember { mutableStateOf<StoreBookLink?>(null) }
  var lastUpdateTarget by remember { mutableStateOf<StoreBookLink?>(null) }

  fun openBook(bookId: String) {
    val link = storeLinks[bookId]
    if (link != null && link.hasUpdate) {
      lastUpdateTarget = link
      updateTarget = link
    } else {
      onOpenBook(bookId)
    }
  }

  val overlayActive = updateTarget != null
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

  LaunchedEffect(downloadState.phase, downloadState.bookId, downloadState.importedBookId) {
    if (!downloadState.isUpdate) return@LaunchedEffect
    when (downloadState.phase) {
      StoreDownloadPhase.Done -> {
        repo.refreshLibrary()
        if (updateTarget == null) {
          noticeError = false
          notice = downloadState.message.ifBlank { "已更新到最新" }
          repo.storeDownloadManager.clearResult()
        }
      }
      StoreDownloadPhase.Failed -> {
        if (updateTarget == null) {
          noticeError = true
          notice = downloadState.error.ifBlank { "更新失败" }
          repo.storeDownloadManager.clearResult()
        }
      }
      else -> Unit
    }
  }

  val picker = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenMultipleDocuments()
  ) { uris ->
    if (uris.isEmpty()) return@rememberLauncherForActivityResult
    importing = true
    notice = null
    scope.launch {
      val messages = ArrayList<String>()
      var anyError = false
      for (uri in uris) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
          )
        }
        val result = repo.importBook(uri)
        messages.add(result.message)
        if (!result.ok) anyError = true
      }
      importing = false
      noticeError = anyError
      notice = messages.joinToString("\n")
    }
  }

  val launchImport = {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    picker.launch(arrayOf("text/*", "application/epub+zip", "application/octet-stream"))
  }

  LaunchedEffect(Unit) {
    repo.reloadLibrary()
    repo.syncOnLaunch()
  }
  val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val density = LocalDensity.current
  val gridState = rememberLazyGridState()
  val backdropSource = rememberGraphicsLayer()
  val backdropBlur = rememberGraphicsLayer()
  var headerHeightPx by remember { mutableIntStateOf(0) }
  val headerHeight = with(density) { headerHeightPx.toDp() }

  Box(
    Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 92.dp),
        state = gridState,
        modifier = Modifier
          .fillMaxSize()
          .moyuFrostedSource(backdropSource, palette.background) {
            gridState.firstVisibleItemIndex
            gridState.firstVisibleItemScrollOffset
            headerHeightPx
          },
        contentPadding = PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = headerHeight + 12.dp,
          bottom = MoyuTabBarBottomPadding + navBottom
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
      if (books.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          ContinueReadingCard(
            item = books.first(),
            hasUpdate = storeLinks[books.first().book.bookId]?.hasUpdate == true,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              openBook(books.first().book.bookId)
            }
          )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
          Row(
            Modifier
              .fillMaxWidth()
              .padding(top = 2.dp),
            verticalAlignment = Alignment.Bottom
          ) {
            Text(
              "全部书籍",
              style = MaterialTheme.typography.titleLarge,
              color = palette.label,
              modifier = Modifier.weight(1f)
            )
            Text(
              "${books.size} 本",
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel
            )
          }
        }
        itemsIndexed(books, key = { _, item -> item.book.bookId }) { _, item ->
          BookGridItem(
            item = item,
            hasUpdate = storeLinks[item.book.bookId]?.hasUpdate == true,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              openBook(item.book.bookId)
            }
          )
        }
      } else {
        item(span = { GridItemSpan(maxLineSpan) }) {
          EmptyLibrary(importing = importing, onImport = { launchImport() })
        }
      }
          }
        }

    MoyuFrostedHeader(
      sourceLayer = backdropSource,
      blurLayer = backdropBlur,
      onHeightChanged = { headerHeightPx = it },
      invalidate = {
        gridState.firstVisibleItemIndex
        gridState.firstVisibleItemScrollOffset
      },
      modifier = Modifier.align(Alignment.TopCenter)
    ) {
      Box(
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(top = 16.dp, bottom = 14.dp)
      ) {
        LibraryHeader(
          bookCount = books.size,
          importing = importing,
          hasUpdate = updateState.info != null,
          onImport = { launchImport() },
          onSettings = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onOpenSettings()
          }
        )
      }
      Box(
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(1.dp)
          .background(palette.hairline.copy(alpha = 0.7f))
      )
    }

    AnimatedVisibility(
      visible = importing,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = MoyuTabBarBottomPadding),
      enter = if (motion) {
        fadeIn() + slideInVertically { it / 2 } + scaleIn(initialScale = 0.96f)
      } else {
        fadeIn()
      },
      exit = fadeOut()
    ) {
      ImportingPill()
    }

    val activeUpdate = downloadState.isUpdate && (
      downloadState.phase == StoreDownloadPhase.Starting ||
        downloadState.phase == StoreDownloadPhase.Downloading ||
        downloadState.phase == StoreDownloadPhase.Importing
      )
    if (activeUpdate && updateTarget == null) {
      Box(
        Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = MoyuTabBarBottomPadding),
        contentAlignment = Alignment.Center
      ) {
        UpdatingPill(
          title = downloadState.title,
          progress = downloadState.progress
        )
      }
    }

    FloatingToast(
      message = if (importing) null else notice,
      onDismiss = { notice = null },
      isError = noticeError,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = MoyuTabBarBottomPadding)
    )
  }

  val sheetTarget = updateTarget ?: lastUpdateTarget
  MoyuSheet(
    visible = updateTarget != null,
    onDismiss = {
      val finished = downloadState.phase == StoreDownloadPhase.Done ||
        downloadState.phase == StoreDownloadPhase.Failed
      updateTarget = null
      if (finished) repo.storeDownloadManager.clearResult()
    }
  ) {
    if (sheetTarget != null) {
      LibraryUpdateSheet(
        link = sheetTarget,
        state = downloadState,
        onUpdate = { repo.storeDownloadManager.startUpdate(sheetTarget) },
        onCancel = { repo.storeDownloadManager.cancel() },
        onClose = {
          val finished = downloadState.phase == StoreDownloadPhase.Done ||
            downloadState.phase == StoreDownloadPhase.Failed
          updateTarget = null
          if (finished) repo.storeDownloadManager.clearResult()
        },
        onRead = { id ->
          if (downloadState.phase == StoreDownloadPhase.Done) {
            repo.storeDownloadManager.clearResult()
          }
          updateTarget = null
          onOpenBook(id)
        }
      )
    }
  }
}

@Composable
private fun LibraryHeader(
  bookCount: Int,
  importing: Boolean,
  hasUpdate: Boolean,
  onImport: () -> Unit,
  onSettings: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Bottom
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        "书架",
        style = MaterialTheme.typography.displaySmall,
        color = palette.label
      )
      Spacer(Modifier.height(4.dp))
      Text(
        if (bookCount > 0) "$bookCount 本书 · 本地阅读与进度同步" else "本地阅读 · 简洁无广告",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      MoyuCircleButton(
        icon = MoyuIcons.Import,
        contentDescription = "导入书籍",
        onClick = onImport,
        enabled = !importing
      )
      Box {
        MoyuCircleButton(
          icon = MoyuIcons.Sliders,
          contentDescription = "设置",
          onClick = onSettings
        )
        if (hasUpdate) {
          Box(
            Modifier
              .align(Alignment.TopEnd)
              .padding(top = 3.dp, end = 3.dp)
              .size(10.dp)
              .clip(CircleShape)
              .background(palette.error)
              .border(1.5.dp, palette.background, CircleShape)
          )
        }
      }
    }
  }
}

@Composable
private fun ContinueReadingCard(
  item: BookWithProgress,
  hasUpdate: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val progress = item.progress
  val fraction = progressFraction(item)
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
    Row(
      Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      BookCover(
        book = item.book,
        modifier = Modifier.width(86.dp)
      )
      Spacer(Modifier.width(16.dp))
      Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            if (progress != null) "继续阅读" else "开始阅读",
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent,
            fontWeight = FontWeight.SemiBold
          )
          if (hasUpdate) {
            Spacer(Modifier.width(7.dp))
            UpdateBadge("有新章节")
          }
        }
        Spacer(Modifier.height(5.dp))
        Text(
          item.book.title,
          style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 24.sp),
          color = palette.label,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        if (item.book.author.isNotBlank()) {
          Spacer(Modifier.height(2.dp))
          Text(
            item.book.author,
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(10.dp))
        if (progress != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              progress.chapterTitle.ifBlank { "第 ${progress.chapter + 1} 章" },
              style = MaterialTheme.typography.bodySmall,
              color = palette.secondaryLabel,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
              "${(fraction * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelMedium,
              color = palette.secondaryLabel
            )
          }
          Spacer(Modifier.height(6.dp))
          ThinProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth())
        } else {
          Text(
            "还没有阅读进度 · 共 ${item.book.totalChapters.coerceAtLeast(1)} 章",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Spacer(Modifier.height(12.dp))
        Box(
          Modifier
            .clip(CircleShape)
            .background(palette.accent)
            .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
          Text(
            if (progress != null) "继续阅读" else "开始阅读",
            style = MaterialTheme.typography.labelMedium,
            color = palette.onAccent,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }
  }
}

@Composable
private fun BookGridItem(
  item: BookWithProgress,
  hasUpdate: Boolean,
  onClick: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  val fraction = progressFraction(item)
  val percent = (fraction * 100).roundToInt()

  Column(
    Modifier
      .fillMaxWidth()
  ) {
    Box {
      BookCover(
        book = item.book,
        modifier = Modifier
          .fillMaxWidth()
          .pressScale(interaction)
          .clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick
          )
      )
      if (hasUpdate) {
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
          UpdateBadge("更新")
        }
      }
    }
    Spacer(Modifier.height(9.dp))
    Text(
      item.book.title,
      style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
      ),
      color = palette.label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    Text(
      text = item.book.author.ifBlank { "\u00A0" },
      style = MaterialTheme.typography.bodySmall,
      color = palette.secondaryLabel,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    Spacer(Modifier.height(7.dp))
    ThinProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth(), height = 2.5.dp)
    Spacer(Modifier.height(4.dp))
    Text(
      if (item.progress != null) {
        "$percent% · ${item.progress.chapterTitle.ifBlank { "第 ${item.progress.chapter + 1} 章" }}"
      } else {
        "未开始 · 共 ${item.book.totalChapters.coerceAtLeast(1)} 章"
      },
      style = MaterialTheme.typography.labelSmall,
      color = palette.secondaryLabel,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun EmptyLibrary(importing: Boolean, onImport: () -> Unit) {
  val palette = LocalMoyuPalette.current
  Column(
    Modifier
      .fillMaxWidth()
      .padding(top = 38.dp, bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    EmptyShelfArt()
    Spacer(Modifier.height(22.dp))
    Text(
      "书架还是空的",
      style = MaterialTheme.typography.titleLarge,
      color = palette.label
    )
    Spacer(Modifier.height(8.dp))
    Text(
      "把 TXT、EPUB 文件放到手机里，\n导入后就可以开始阅读并同步进度。",
      style = MaterialTheme.typography.bodyMedium,
      color = palette.secondaryLabel,
      textAlign = TextAlign.Center,
      lineHeight = 22.sp
    )
    Spacer(Modifier.height(22.dp))
    MoyuPrimaryButton(
      text = if (importing) "正在导入…" else "导入书籍",
      onClick = onImport,
      loading = importing,
      modifier = Modifier.width(190.dp)
    )
  }
}

private data class SampleCover(
  val x: Dp,
  val rotation: Float,
  val glyph: String,
  val top: Color,
  val bottom: Color,
  val accent: Color
)

@Composable
private fun EmptyShelfArt() {
  val covers = remember {
    listOf(
      SampleCover((-54).dp, -11f, "阅", Color(0xFFB3657A), Color(0xFF6B3A55), Color(0xFFFFD8BC)),
      SampleCover(54.dp, 11f, "书", Color(0xFF56806F), Color(0xFF234C44), Color(0xFFD0E9D8)),
      SampleCover(0.dp, 0f, "读", Color(0xFF55789A), Color(0xFF253C5E), Color(0xFFC3DDF5))
    )
  }
  Box(
    Modifier
      .width(250.dp)
      .height(196.dp),
    contentAlignment = Alignment.Center
  ) {
    covers.forEach { cover ->
      Box(
        Modifier
          .align(Alignment.Center)
          .offset(x = cover.x, y = 4.dp)
          .width(108.dp)
          .height(154.dp)
          .graphicsLayer {
            rotationZ = cover.rotation
            transformOrigin = TransformOrigin(0.5f, 0.62f)
          }
          .shadow(12.dp, RoundedCornerShape(12.dp), clip = false)
          .clip(RoundedCornerShape(12.dp))
          .background(Brush.linearGradient(listOf(cover.top, cover.bottom)))
          .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
      ) {
        Box(
          Modifier
            .align(Alignment.Center)
            .size(74.dp)
            .clip(CircleShape)
            .background(cover.accent.copy(alpha = 0.14f))
        )
        Text(
          text = cover.glyph,
          color = Color(0xFFFFFBF3),
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.SemiBold,
          fontSize = 40.sp,
          modifier = Modifier.align(Alignment.Center)
        )
        Text(
          text = "MOYU",
          color = Color(0xFFFFFBF3).copy(alpha = 0.6f),
          fontSize = 8.sp,
          letterSpacing = 1.6.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 12.dp)
        )
      }
    }
  }
}

@Composable
private fun ImportingPill() {
  val palette = LocalMoyuPalette.current
  Row(
    Modifier
      .shadow(if (palette.isDark) 0.dp else 8.dp, CircleShape, clip = false)
      .clip(CircleShape)
      .background(palette.elevated)
      .border(1.dp, palette.separator.copy(alpha = 0.7f), CircleShape)
      .padding(horizontal = 16.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    MoyuSpinner(size = 16.dp)
    Spacer(Modifier.width(9.dp))
    Text(
      "正在导入书籍…",
      style = MaterialTheme.typography.bodyMedium,
      color = palette.label
    )
  }
}

@Composable
private fun UpdateBadge(text: String) {
  val palette = LocalMoyuPalette.current
  Box(
    Modifier
      .shadow(if (palette.isDark) 0.dp else 3.dp, CircleShape, clip = false)
      .clip(CircleShape)
      .background(palette.accent)
      .padding(horizontal = 6.dp, vertical = 2.dp)
  ) {
    Text(
      text,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold
      ),
      color = palette.onAccent,
      maxLines = 1
    )
  }
}

@Composable
private fun UpdatingPill(title: String, progress: Float) {
  val palette = LocalMoyuPalette.current
  Row(
    Modifier
      .shadow(if (palette.isDark) 0.dp else 8.dp, CircleShape, clip = false)
      .clip(CircleShape)
      .background(palette.elevated)
      .border(1.dp, palette.separator.copy(alpha = 0.7f), CircleShape)
      .padding(horizontal = 16.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    MoyuSpinner(size = 16.dp)
    Spacer(Modifier.width(9.dp))
    Text(
      "正在更新${title.takeIf { it.isNotBlank() }?.let { "《$it》" } ?: ""} ${(progress * 100).roundToInt()}%",
      style = MaterialTheme.typography.bodyMedium,
      color = palette.label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun LibraryUpdateSheet(
  link: StoreBookLink,
  state: StoreDownloadState,
  onUpdate: () -> Unit,
  onCancel: () -> Unit,
  onClose: () -> Unit,
  onRead: (String) -> Unit
) {
  val palette = LocalMoyuPalette.current
  val haptic = LocalHapticFeedback.current
  val sameBook = state.bookId == link.storeBookId && state.isUpdate
  val active = state.phase == StoreDownloadPhase.Starting ||
    state.phase == StoreDownloadPhase.Downloading ||
    state.phase == StoreDownloadPhase.Importing

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        "有新章节",
        style = MaterialTheme.typography.labelSmall,
        color = palette.accent,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        link.title.ifBlank { "更新书籍" },
        style = MaterialTheme.typography.titleLarge,
        color = palette.label,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      if (link.author.isNotBlank()) {
        Text(
          link.author,
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    MoyuCircleButton(
      icon = MoyuIcons.Close,
      contentDescription = "关闭更新提示",
      onClick = onClose,
      size = 36.dp
    )
  }

  when {
    active && sameBook -> {
      Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            state.message.ifBlank { "正在更新…" },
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
          text = "取消更新",
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCancel()
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
    sameBook && state.phase == StoreDownloadPhase.Done && state.importedBookId != null -> {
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
              "已更新到最新",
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
            onClick = onClose,
            modifier = Modifier.weight(1f)
          )
          MoyuPrimaryButton(
            text = "开始阅读",
            onClick = {
              val bookId = state.importedBookId ?: return@MoyuPrimaryButton
              onRead(bookId)
            },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
    sameBook && state.phase == StoreDownloadPhase.Failed -> {
      Column(Modifier.fillMaxWidth()) {
        Text(
          state.error.ifBlank { state.message.ifBlank { "更新失败" } },
          style = MaterialTheme.typography.bodyMedium,
          color = palette.error,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          MoyuSecondaryButton(
            text = "关闭",
            onClick = onClose,
            modifier = Modifier.weight(1f)
          )
          MoyuPrimaryButton(
            text = "重新更新",
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onUpdate()
            },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
    else -> {
      Column(Modifier.fillMaxWidth()) {
        Text(
          if (link.remoteChapters > 0) {
            "上次下载时 ${link.remoteChapters} 章 · 书城已更新至 ${link.latestChapters.coerceAtLeast(1)} 章"
          } else {
            "书城已更新至 ${link.latestChapters.coerceAtLeast(1)} 章"
          },
          style = MaterialTheme.typography.bodyMedium,
          color = palette.label
        )
        Spacer(Modifier.height(4.dp))
        Text(
          "更新会重新下载整本 EPUB，并保留当前阅读进度。",
          style = MaterialTheme.typography.bodySmall,
          color = palette.secondaryLabel
        )
        Spacer(Modifier.height(14.dp))
        MoyuPrimaryButton(
          text = "更新到最新",
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onUpdate()
          },
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        MoyuSecondaryButton(
          text = "继续阅读",
          onClick = { onRead(link.localBookId) },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
  Spacer(Modifier.height(6.dp))
}

private fun progressFraction(item: BookWithProgress): Float {
  val progress = item.progress ?: return 0f
  val total = progress.totalChapters.coerceAtLeast(item.book.totalChapters).coerceAtLeast(1)
  return ((progress.chapter + progress.ratio) / total).toFloat().coerceIn(0f, 1f)
}
