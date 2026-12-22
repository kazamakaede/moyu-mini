package com.kazamakaede.moyureader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazamakaede.moyureader.data.ReaderRepository
import com.kazamakaede.moyureader.ui.components.FloatingToast
import com.kazamakaede.moyureader.ui.components.MoyuCard
import com.kazamakaede.moyureader.ui.components.MoyuCircleButton
import com.kazamakaede.moyureader.ui.components.MoyuIcons
import com.kazamakaede.moyureader.ui.components.MoyuPrimaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSecondaryButton
import com.kazamakaede.moyureader.ui.components.MoyuSpinner
import com.kazamakaede.moyureader.ui.components.SegmentedControl
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
  repo: ReaderRepository,
  themeMode: String,
  onThemeModeChange: (String) -> Unit,
  onBack: () -> Unit
) {
  val palette = LocalMoyuPalette.current
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val clipboard = LocalClipboardManager.current
  val settings = repo.settings
  val syncState by repo.syncManager.state.collectAsState()

  var serverUrl by remember { mutableStateOf(settings.serverUrl) }
  var deviceName by remember { mutableStateOf(settings.deviceName) }
  var syncCode by remember { mutableStateOf(settings.syncCode) }
  var activeAction by remember { mutableStateOf<String?>(null) }
  var notice by remember { mutableStateOf<String?>(null) }
  var noticeError by remember { mutableStateOf(false) }

  val busyNow = activeAction != null || syncState.status == "syncing"
  val statusText = when {
    !syncState.configured -> "未配置同步码"
    syncState.status == "syncing" -> "正在同步…"
    syncState.message.isNotBlank() -> syncState.message
    else -> "尚未同步"
  }
  val lastSyncText = syncState.lastSyncAt?.let {
    DateFormat.getDateTimeInstance().format(Date(it))
  } ?: "从未同步"
  val statusColor by animateColorAsState(
    targetValue = when {
      syncState.status == "ok" -> palette.success
      syncState.status == "error" -> palette.error
      syncState.status == "syncing" -> palette.accent
      else -> palette.tertiaryLabel
    },
    animationSpec = tween(200),
    label = "syncStatusColor"
  )
  val themeModes = listOf("light", "dark", "system")
  val themeLabels = listOf("浅色", "深色", "跟随系统")
  val themeIndex = themeModes.indexOf(themeMode).let { if (it >= 0) it else 2 }

  fun report(result: com.kazamakaede.moyureader.data.SyncActionResult) {
    noticeError = !result.ok
    notice = result.message
    if (result.ok) {
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  BackHandler {
    onBack()
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(palette.background)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(top = 4.dp, bottom = 10.dp)
    ) {
      Row(Modifier.fillMaxWidth()) {
        MoyuCircleButton(
          icon = MoyuIcons.Back,
          contentDescription = "返回",
          onClick = onBack,
          size = 42.dp
        )
      }
      Spacer(Modifier.height(4.dp))
      Text("设置", style = MaterialTheme.typography.displaySmall, color = palette.label)
      Spacer(Modifier.height(2.dp))
      Text(
        "外观与阅读进度同步",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel
      )

      Spacer(Modifier.height(8.dp))
      SectionLabel("外观")
      MoyuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
          SegmentedControl(
            options = themeLabels,
            selectedIndex = themeIndex,
            onSelect = { index -> onThemeModeChange(themeModes[index]) },
            modifier = Modifier.fillMaxWidth()
          )
        }
      }

      Spacer(Modifier.height(8.dp))
      SectionLabel("阅读进度同步")
      MoyuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
          SettingsField(
            label = "同步服务地址",
            value = serverUrl,
            onValueChange = { serverUrl = it },
            placeholder = "https://moyu.liaoym.cloud",
            keyboardType = KeyboardType.Uri
          )
          Spacer(Modifier.height(8.dp))
          SettingsField(
            label = "设备名称",
            value = deviceName,
            onValueChange = { deviceName = it },
            placeholder = "例如：我的 Android"
          )
          Spacer(Modifier.height(8.dp))
          SettingsField(
            label = "同步码",
            value = syncCode,
            onValueChange = { syncCode = it },
            placeholder = "粘贴同步码，或点击生成",
            trailing = {
              if (syncCode.isNotBlank()) {
                SmallPillAction("复制") {
                  clipboard.setText(AnnotatedString(syncCode.trim()))
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  noticeError = false
                  notice = "同步码已复制"
                }
              }
            }
          )
          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoyuSecondaryButton(
              text = "生成同步码",
              onClick = {
                activeAction = "create"
                notice = null
                scope.launch {
                  val result = repo.createSyncSpace(serverUrl.trim(), deviceName.trim())
                  if (result.ok) result.syncCode?.let { syncCode = it }
                  report(result)
                  activeAction = null
                }
              },
              enabled = !busyNow,
              loading = activeAction == "create",
              modifier = Modifier.weight(1f)
            )
            MoyuSecondaryButton(
              text = "保存",
              onClick = {
                activeAction = "save"
                notice = null
                scope.launch {
                  val result = repo.saveSyncSettings(
                    serverUrl.trim(),
                    deviceName.trim(),
                    syncCode.trim().ifEmpty { null }
                  )
                  report(result)
                  activeAction = null
                }
              },
              enabled = !busyNow,
              loading = activeAction == "save",
              modifier = Modifier.weight(1f)
            )
          }
          Spacer(Modifier.height(10.dp))
          MoyuPrimaryButton(
            text = if (activeAction == "sync" || syncState.status == "syncing") "同步中…" else "立即同步",
            onClick = {
              activeAction = "sync"
              notice = null
              scope.launch {
                val result = repo.syncNow()
                report(result)
                activeAction = null
              }
            },
            enabled = syncState.configured && activeAction == null,
            loading = activeAction == "sync" || syncState.status == "syncing",
            modifier = Modifier.fillMaxWidth()
          )
          Spacer(Modifier.height(12.dp))
          Box(
            Modifier
              .fillMaxWidth()
              .height(1.dp)
              .background(palette.separator.copy(alpha = 0.55f))
          )
          Spacer(Modifier.height(10.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (syncState.status == "syncing") {
              MoyuSpinner(size = 14.dp)
            } else {
              Box(
                Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(statusColor)
              )
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
              Text(
                statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                "上次同步：$lastSyncText",
                style = MaterialTheme.typography.bodySmall,
                color = palette.secondaryLabel
              )
            }
          }
        }
      }

      Spacer(Modifier.weight(1f))
      Text(
        "只同步阅读进度，不保存书籍文件。Windows 和 Android 填入同一个同步码即可配对；请勿把同步码发给他人。",
        style = MaterialTheme.typography.bodySmall,
        color = palette.secondaryLabel,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
      )
    }

    FloatingToast(
      message = notice,
      onDismiss = { notice = null },
      isError = noticeError,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 20.dp)
    )
  }
}

@Composable
private fun SectionLabel(text: String) {
  val palette = LocalMoyuPalette.current
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = palette.secondaryLabel,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
  )
}

@Composable
private fun SettingsField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  keyboardType: KeyboardType = KeyboardType.Text,
  trailing: (@Composable () -> Unit)? = null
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
    Row(verticalAlignment = Alignment.CenterVertically) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.weight(1f),
        singleLine = true,
        textStyle = TextStyle(
          color = palette.label,
          fontSize = 15.sp,
          lineHeight = 20.sp
        ),
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        decorationBox = { innerTextField ->
          Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
              Text(
                text = placeholder,
                color = palette.tertiaryLabel,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            innerTextField()
          }
        }
      )
      if (trailing != null) {
        Spacer(Modifier.width(8.dp))
        trailing()
      }
    }
  }
}

@Composable
private fun SmallPillAction(label: String, onClick: () -> Unit) {
  val palette = LocalMoyuPalette.current
  val interaction = remember { MutableInteractionSource() }
  Box(
    Modifier
      .pressScale(interaction)
      .clip(CircleShape)
      .background(palette.card)
      .border(1.dp, palette.hairline, CircleShape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick
      )
      .padding(horizontal = 11.dp, vertical = 5.dp)
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = palette.accent,
      fontWeight = FontWeight.SemiBold
    )
  }
}
