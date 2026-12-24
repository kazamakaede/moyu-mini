package com.kazamakaede.moyureader.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
  ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
  ).apply {
    path(
      fill = null,
      stroke = SolidColor(Color.Black),
      strokeLineWidth = 1.8f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
      pathBuilder = block
    )
  }.build()

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
  moveTo(cx + r, cy)
  curveTo(cx + r, cy + r * 0.5523f, cx + r * 0.5523f, cy + r, cx, cy + r)
  curveTo(cx - r * 0.5523f, cy + r, cx - r, cy + r * 0.5523f, cx - r, cy)
  curveTo(cx - r, cy - r * 0.5523f, cx - r * 0.5523f, cy - r, cx, cy - r)
  curveTo(cx + r * 0.5523f, cy - r, cx + r, cy - r * 0.5523f, cx + r, cy)
  close()
}

private fun PathBuilder.roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
  moveTo(x + r, y)
  lineTo(x + w - r, y)
  quadTo(x + w, y, x + w, y + r)
  lineTo(x + w, y + h - r)
  quadTo(x + w, y + h, x + w - r, y + h)
  lineTo(x + r, y + h)
  quadTo(x, y + h, x, y + h - r)
  lineTo(x, y + r)
  quadTo(x, y, x + r, y)
  close()
}

object MoyuIcons {
  val Back: ImageVector by lazy {
    strokeIcon("Back") {
      moveTo(15f, 5f)
      lineTo(8f, 12f)
      lineTo(15f, 19f)
    }
  }

  val Next: ImageVector by lazy {
    strokeIcon("Next") {
      moveTo(9f, 5f)
      lineTo(16f, 12f)
      lineTo(9f, 19f)
    }
  }

  val Prev: ImageVector by lazy {
    strokeIcon("Prev") {
      moveTo(15f, 5f)
      lineTo(8f, 12f)
      lineTo(15f, 19f)
    }
  }

  val Import: ImageVector by lazy {
    strokeIcon("Import") {
      moveTo(12f, 4f)
      lineTo(12f, 15f)
      moveTo(7.5f, 10.5f)
      lineTo(12f, 15f)
      lineTo(16.5f, 10.5f)
      moveTo(5f, 20f)
      lineTo(19f, 20f)
    }
  }

  val Sliders: ImageVector by lazy {
    strokeIcon("Sliders") {
      moveTo(4f, 7f)
      lineTo(20f, 7f)
      moveTo(4f, 12f)
      lineTo(20f, 12f)
      moveTo(4f, 17f)
      lineTo(20f, 17f)
      circle(9f, 7f, 1.6f)
      circle(15f, 12f, 1.6f)
      circle(8f, 17f, 1.6f)
    }
  }

  val Toc: ImageVector by lazy {
    strokeIcon("Toc") {
      circle(5f, 7f, 0.9f)
      circle(5f, 12f, 0.9f)
      circle(5f, 17f, 0.9f)
      moveTo(9f, 7f)
      lineTo(20f, 7f)
      moveTo(9f, 12f)
      lineTo(20f, 12f)
      moveTo(9f, 17f)
      lineTo(20f, 17f)
    }
  }

  val Close: ImageVector by lazy {
    strokeIcon("Close") {
      moveTo(6f, 6f)
      lineTo(18f, 18f)
      moveTo(18f, 6f)
      lineTo(6f, 18f)
    }
  }

  val Check: ImageVector by lazy {
    strokeIcon("Check") {
      moveTo(5f, 12.5f)
      lineTo(10f, 17.5f)
      lineTo(19f, 7f)
    }
  }

  val Copy: ImageVector by lazy {
    strokeIcon("Copy") {
      roundRect(9f, 9f, 11f, 11f, 2.5f)
      moveTo(15f, 9f)
      lineTo(15f, 6.5f)
      quadTo(15f, 4f, 12.5f, 4f)
      lineTo(6.5f, 4f)
      quadTo(4f, 4f, 4f, 6.5f)
      lineTo(4f, 12.5f)
      quadTo(4f, 15f, 6.5f, 15f)
      lineTo(9f, 15f)
    }
  }

  val Plus: ImageVector by lazy {
    strokeIcon("Plus") {
      moveTo(12f, 5f)
      lineTo(12f, 19f)
      moveTo(5f, 12f)
      lineTo(19f, 12f)
    }
  }

  val Minus: ImageVector by lazy {
    strokeIcon("Minus") {
      moveTo(5f, 12f)
      lineTo(19f, 12f)
    }
  }

  val Shelf: ImageVector by lazy {
    strokeIcon("Shelf") {
      moveTo(4f, 19.5f)
      lineTo(20f, 19.5f)
      roundRect(5.5f, 6f, 3.8f, 13.5f, 1.1f)
      roundRect(11f, 4f, 3.8f, 15.5f, 1.1f)
      moveTo(17.2f, 6.2f)
      lineTo(20f, 5.5f)
      lineTo(21.6f, 18f)
      lineTo(19.3f, 18.6f)
    }
  }

  val Store: ImageVector by lazy {
    strokeIcon("Store") {
      moveTo(4f, 9.5f)
      lineTo(20f, 9.5f)
      moveTo(4f, 9.5f)
      lineTo(5.8f, 5f)
      lineTo(18.2f, 5f)
      lineTo(20f, 9.5f)
      moveTo(5.5f, 9.5f)
      lineTo(5.5f, 19.5f)
      lineTo(18.5f, 19.5f)
      lineTo(18.5f, 9.5f)
      moveTo(10f, 19.5f)
      lineTo(10f, 14.5f)
      lineTo(14f, 14.5f)
      lineTo(14f, 19.5f)
    }
  }

  val Search: ImageVector by lazy {
    strokeIcon("Search") {
      circle(10.6f, 10.6f, 5.8f)
      moveTo(15f, 15f)
      lineTo(19.8f, 19.8f)
    }
  }

  val Speaker: ImageVector by lazy {
    strokeIcon("Speaker") {
      moveTo(4f, 9.5f)
      lineTo(7.5f, 9.5f)
      lineTo(12f, 5.5f)
      lineTo(12f, 18.5f)
      lineTo(7.5f, 14.5f)
      lineTo(4f, 14.5f)
      close()
      moveTo(15f, 9f)
      quadTo(17.2f, 12f, 15f, 15f)
      moveTo(17.8f, 6.5f)
      quadTo(21.5f, 12f, 17.8f, 17.5f)
    }
  }
}
