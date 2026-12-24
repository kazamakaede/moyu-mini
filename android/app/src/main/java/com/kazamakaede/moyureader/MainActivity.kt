package com.kazamakaede.moyureader

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.kazamakaede.moyureader.data.AppUpdateInfo
import com.kazamakaede.moyureader.data.ReaderRepository
import com.kazamakaede.moyureader.data.formatUpdateSize
import com.kazamakaede.moyureader.ui.LibraryScreen
import com.kazamakaede.moyureader.ui.LocalMotionEnabled
import com.kazamakaede.moyureader.ui.LocalMoyuPalette
import com.kazamakaede.moyureader.ui.MoyuTheme
import com.kazamakaede.moyureader.ui.ReaderScreen
import com.kazamakaede.moyureader.ui.SettingsScreen
import com.kazamakaede.moyureader.ui.StoreScreen
import com.kazamakaede.moyureader.ui.components.FloatingToast
import com.kazamakaede.moyureader.ui.components.MoyuPrimaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSecondaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSheet
import com.kazamakaede.moyureader.ui.components.MoyuSpinner
import com.kazamakaede.moyureader.ui.components.MoyuTabBar
import com.kazamakaede.moyureader.ui.components.MoyuTabBarBottomPadding
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class MainActivity : ComponentActivity() {
  private val importRequests = Channel<Uri>(Channel.UNLIMITED)
  private val readerPageTurns = MutableSharedFlow<Int>(extraBufferCapacity = 8)

  @Volatile
  private var readerActive = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isNavigationBarContrastEnforced = false
    }
    handleImportIntent(intent)
    val repository = (application as MoyuReaderApplication).repository
    setContent {
      var themeMode by remember { mutableStateOf(repository.settings.themeMode) }
      MoyuTheme(themeMode) {
        val palette = LocalMoyuPalette.current
        val context = LocalContext.current
        val view = LocalView.current
        SideEffect {
          val window = (context as? Activity)?.window ?: return@SideEffect
          val controller = WindowCompat.getInsetsController(window, view)
          controller.isAppearanceLightStatusBars = !palette.isDark
          controller.isAppearanceLightNavigationBars = !palette.isDark
        }
        MoyuAppContent(
          repository = repository,
          themeMode = themeMode,
          onChangeTheme = { mode ->
            repository.settings.themeMode = mode
            themeMode = mode
          },
          importRequests = importRequests,
          readerPageTurns = readerPageTurns,
          onReaderActiveChange = { readerActive = it }
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleImportIntent(intent)
  }

  private fun handleImportIntent(intent: Intent?) {
    if (intent?.action == Intent.ACTION_VIEW) {
      intent.data?.let { importRequests.trySend(it) }
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (
      readerActive &&
      (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
    ) {
      if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
        readerPageTurns.tryEmit(
          if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1
        )
      }
      return true
    }
    return super.dispatchKeyEvent(event)
  }
}

@Composable
private fun MoyuAppContent(
  repository: ReaderRepository,
  themeMode: String,
  onChangeTheme: (String) -> Unit,
  importRequests: Channel<Uri>,
  readerPageTurns: SharedFlow<Int>,
  onReaderActiveChange: (Boolean) -> Unit
) {
  val context = LocalContext.current
  val palette = LocalMoyuPalette.current
  var screen by rememberSaveable { mutableStateOf("library") }
  var currentBookId by rememberSaveable { mutableStateOf<String?>(null) }
  var storeOverlayVisible by remember { mutableStateOf(false) }
  var libraryOverlayVisible by remember { mutableStateOf(false) }
  var externalImporting by remember { mutableStateOf(false) }
  var externalNotice by remember { mutableStateOf<String?>(null) }
  var externalNoticeError by remember { mutableStateOf(false) }
  val updateState by repository.updater.state.collectAsState()
  val updatePrompt by repository.updater.prompt.collectAsState()
  var lastUpdatePrompt by remember { mutableStateOf<AppUpdateInfo?>(null) }
  val motion = LocalMotionEnabled.current
  val readerVisible = screen == "reader" && currentBookId != null

  SideEffect { onReaderActiveChange(readerVisible) }
  DisposableEffect(Unit) {
    onDispose { onReaderActiveChange(false) }
  }

  LaunchedEffect(Unit) {
    delay(1500)
    repository.updater.checkForUpdate(manual = false)
  }

  LaunchedEffect(updatePrompt) {
    if (updatePrompt != null) lastUpdatePrompt = updatePrompt
  }

  LaunchedEffect(updatePrompt, screen) {
    if (updatePrompt != null && (screen == "settings" || screen == "reader")) {
      repository.updater.dismissPrompt()
    }
  }

  LaunchedEffect(Unit) {
    for (uri in importRequests) {
      externalImporting = true
      externalNotice = null
      externalNoticeError = false
      val result = repository.importExternalBook(uri)
      externalImporting = false
      if (result.ok && result.bookId != null) {
        storeOverlayVisible = false
        libraryOverlayVisible = false
        currentBookId = result.bookId
        screen = "reader"
      } else {
        storeOverlayVisible = false
        libraryOverlayVisible = false
        screen = "library"
        externalNoticeError = true
        externalNotice = result.message
      }
    }
  }

  LaunchedEffect(screen) {
    if (screen != "reader") {
      val window = (context as? Activity)?.window ?: return@LaunchedEffect
      WindowCompat.getInsetsController(window, window.decorView)
        .show(WindowInsetsCompat.Type.systemBars())
    }
  }
  val slideSpec: FiniteAnimationSpec<IntOffset> =
    if (motion) spring(dampingRatio = 0.9f, stiffness = 360f) else tween(120)
  val fadeSpec: FiniteAnimationSpec<Float> =
    if (motion) spring(dampingRatio = 1f, stiffness = 420f) else tween(120)

  Box(
    Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    AnimatedContent(
      targetState = screen,
      modifier = Modifier.fillMaxSize(),
      transitionSpec = {
        val switchingTab =
          (initialState == "library" || initialState == "store") &&
            (targetState == "library" || targetState == "store")
        if (switchingTab) {
          val toStore = targetState == "store"
          val tabSlide: FiniteAnimationSpec<IntOffset> =
            if (motion) spring(dampingRatio = 0.88f, stiffness = 300f) else tween(120)
          val tabFadeIn: FiniteAnimationSpec<Float> =
            if (motion) spring(dampingRatio = 1f, stiffness = 320f) else tween(120)
          val enter =
            slideInHorizontally(animationSpec = tabSlide) { width ->
              if (toStore) (width * 0.12f).toInt() else -(width * 0.12f).toInt()
            } +
              fadeIn(animationSpec = tabFadeIn)
          val exit =
            slideOutHorizontally(animationSpec = tabSlide) { width ->
              if (toStore) -(width * 0.05f).toInt() else (width * 0.05f).toInt()
            } +
              fadeOut(animationSpec = tween(if (motion) 180 else 90))
          enter togetherWith exit
        } else {
          val forward = targetState == "reader" || targetState == "settings"
          val enter =
            slideInHorizontally(animationSpec = slideSpec) { width ->
              if (forward) (width * 0.2f).toInt() else -(width * 0.12f).toInt()
            } +
              fadeIn(animationSpec = fadeSpec) +
              scaleIn(initialScale = 0.985f, animationSpec = fadeSpec)
          val exit =
            slideOutHorizontally(animationSpec = slideSpec) { width ->
              if (forward) -(width * 0.12f).toInt() else (width * 0.2f).toInt()
            } +
              fadeOut(animationSpec = tween(if (motion) 180 else 100))
          enter togetherWith exit
        }
      },
      label = "moyuScreenTransition"
    ) { target ->
      when (target) {
        "reader" -> {
          val bookId = currentBookId
          if (bookId == null) {
            LibraryScreen(
              repo = repository,
              onOpenBook = { id ->
                currentBookId = id
                screen = "reader"
              },
              onOpenSettings = { screen = "settings" },
              onOverlayVisibilityChange = { libraryOverlayVisible = it }
            )
          } else {
            ReaderScreen(
              repo = repository,
              bookId = bookId,
              pageTurns = readerPageTurns,
              onThemeModeChange = onChangeTheme,
              onBack = {
                repository.refreshLibrary()
                screen = "library"
              }
            )
          }
        }
        "store" -> StoreScreen(
          repo = repository,
          onOpenBook = { id ->
            storeOverlayVisible = false
            currentBookId = id
            screen = "reader"
          },
          onOverlayVisibilityChange = { storeOverlayVisible = it }
        )
        "settings" -> SettingsScreen(
          repo = repository,
          themeMode = themeMode,
          onThemeModeChange = onChangeTheme,
          onBack = { screen = "library" }
        )
        else -> LibraryScreen(
          repo = repository,
          onOpenBook = { id ->
            currentBookId = id
            screen = "reader"
          },
          onOpenSettings = { screen = "settings" },
          onOverlayVisibilityChange = { libraryOverlayVisible = it }
        )
      }
    }

    val showTabBar = (screen == "library" || screen == "store") &&
      !(screen == "store" && storeOverlayVisible) &&
      !(screen == "library" && libraryOverlayVisible)
    AnimatedVisibility(
      visible = showTabBar,
      modifier = Modifier.align(Alignment.BottomCenter),
      enter = fadeIn(tween(if (motion) 180 else 100)) +
        slideInVertically(
          animationSpec = if (motion) spring(dampingRatio = 0.9f, stiffness = 360f) else tween(120)
        ) { it / 2 },
      exit = fadeOut(tween(if (motion) 140 else 80)) +
        slideOutVertically(tween(if (motion) 180 else 100)) { it / 3 }
    ) {
      MoyuTabBar(
        selected = screen,
        onSelect = { screen = it }
      )
    }

    if (externalImporting) {
      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = 100.dp)
          .clip(CircleShape)
          .background(palette.elevated)
          .border(1.dp, palette.separator.copy(alpha = 0.7f), CircleShape)
          .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        MoyuSpinner(size = 16.dp)
        Spacer(Modifier.width(9.dp))
        Text(
          "正在导入文件…",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.label
        )
      }
    }

    FloatingToast(
      message = externalNotice,
      onDismiss = { externalNotice = null },
      isError = externalNoticeError,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = MoyuTabBarBottomPadding)
    )

    val showUpdatePrompt = updatePrompt != null &&
      (screen == "library" || screen == "store") &&
      !storeOverlayVisible &&
      !libraryOverlayVisible
    MoyuSheet(
      visible = showUpdatePrompt,
      onDismiss = { repository.updater.dismissPrompt() }
    ) {
      val info = lastUpdatePrompt
      if (info != null) {
        Column(Modifier.fillMaxWidth()) {
          Text(
            "发现新版本",
            style = MaterialTheme.typography.labelLarge,
            color = palette.secondaryLabel
          )
          Spacer(Modifier.height(6.dp))
          Text(
            "v${info.versionName}",
            style = MaterialTheme.typography.titleLarge,
            color = palette.label
          )
          Spacer(Modifier.height(6.dp))
          Text(
            "当前版本 v${updateState.currentVersionName} · 安装包 ${formatUpdateSize(info.size)}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryLabel
          )
          if (info.notes.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
              "更新内容",
              style = MaterialTheme.typography.labelSmall,
              color = palette.secondaryLabel,
              fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Column(
              Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .verticalScroll(rememberScrollState())
            ) {
              info.notes.forEachIndexed { index, note ->
                if (index > 0) Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Top) {
                  Box(
                    Modifier
                      .padding(top = 6.dp)
                      .size(4.dp)
                      .clip(CircleShape)
                      .background(palette.tertiaryLabel)
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.label
                  )
                }
              }
            }
          }
          Spacer(Modifier.height(18.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoyuSecondaryButton(
              text = "稍后",
              onClick = { repository.updater.dismissPrompt() },
              modifier = Modifier.weight(1f)
            )
            MoyuPrimaryButton(
              text = "立即更新",
              onClick = {
                repository.updater.dismissPrompt()
                storeOverlayVisible = false
                libraryOverlayVisible = false
                screen = "settings"
                repository.updater.downloadUpdate()
              },
              modifier = Modifier.weight(1f)
            )
          }
        }
      }
    }
  }
}
