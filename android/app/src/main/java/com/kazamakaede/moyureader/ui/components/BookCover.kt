package com.kazamakaede.moyureader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kazamakaede.moyureader.data.BookRecord

data class CoverPalette(
  val top: Color,
  val bottom: Color,
  val accent: Color,
  val text: Color = Color(0xFFFFFBF3)
)

private val CoverPalettes = listOf(
  CoverPalette(Color(0xFFB3657A), Color(0xFF6B3A55), Color(0xFFFFD8BC)),
  CoverPalette(Color(0xFF55789A), Color(0xFF253C5E), Color(0xFFC3DDF5)),
  CoverPalette(Color(0xFFB98A60), Color(0xFF6B4A34), Color(0xFFF8E4C8)),
  CoverPalette(Color(0xFF56806F), Color(0xFF234C44), Color(0xFFD0E9D8)),
  CoverPalette(Color(0xFF806392), Color(0xFF402F5C), Color(0xFFE9D9F7)),
  CoverPalette(Color(0xFFA96050), Color(0xFF5F302B), Color(0xFFFAD8C8)),
  CoverPalette(Color(0xFF43727D), Color(0xFF1F4054), Color(0xFFD0EBEE)),
  CoverPalette(Color(0xFF70748F), Color(0xFF363A52), Color(0xFFE0E1F4))
)

fun coverPaletteFor(bookId: String): CoverPalette {
  val hex = bookId.substringAfterLast(':')
  val numeric = if (hex.length >= 8) hex.substring(0, 8).toLongOrNull(16) else null
  val index = if (numeric != null) {
    Math.floorMod(numeric, CoverPalettes.size.toLong()).toInt()
  } else {
    Math.floorMod(bookId.hashCode().toLong(), CoverPalettes.size.toLong()).toInt()
  }
  return CoverPalettes[index]
}

@Composable
fun BookCover(
  book: BookRecord,
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 10.dp,
  showShadow: Boolean = true
) {
  val palette = coverPaletteFor(book.bookId)
  val shape = RoundedCornerShape(cornerRadius)
  BoxWithConstraints(
    modifier = modifier
      .aspectRatio(2f / 3f)
      .then(
        if (showShadow) Modifier.shadow(8.dp, shape, clip = false) else Modifier
      )
      .clip(shape)
      .background(Brush.linearGradient(listOf(palette.top, palette.bottom)))
      .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
  ) {
    val width = maxWidth
    val height = maxHeight
    Canvas(Modifier.matchParentSize()) {
      drawCircle(
        color = palette.accent.copy(alpha = 0.16f),
        radius = size.width * 0.62f,
        center = Offset(size.width * 0.96f, size.height * 0.12f)
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.06f),
        radius = size.width * 0.5f,
        center = Offset(size.width * 0.05f, size.height * 0.92f)
      )
      val sweep = Path().apply {
        moveTo(size.width * 0.55f, 0f)
        lineTo(size.width * 0.80f, 0f)
        lineTo(size.width * 0.34f, size.height)
        lineTo(size.width * 0.09f, size.height)
        close()
      }
      drawPath(sweep, color = Color.White.copy(alpha = 0.045f))
    }
    Box(
      Modifier
        .align(Alignment.CenterStart)
        .offset(x = width * 0.07f)
        .fillMaxHeight()
        .width(1.dp)
        .background(Color.White.copy(alpha = 0.22f))
    )
    Column(
      Modifier
        .fillMaxSize()
        .padding(horizontal = width * 0.11f, vertical = height * 0.09f)
    ) {
      Spacer(Modifier.weight(0.16f))
      Text(
        text = book.title,
        color = palette.text,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = (width.value * 0.118f).coerceIn(10f, 26f).sp,
        lineHeight = (width.value * 0.118f * 1.2f).coerceIn(12f, 31f).sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
      )
      if (book.author.isNotBlank()) {
        Spacer(Modifier.height(height * 0.035f))
        Text(
          text = book.author,
          color = palette.text.copy(alpha = 0.76f),
          fontSize = (width.value * 0.062f).coerceIn(7f, 11f).sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Spacer(Modifier.weight(1f))
      val formatTag = if (book.format == "epub") "EPUB" else "TXT"
      Box(
        Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(Color.White.copy(alpha = 0.14f))
          .padding(horizontal = 5.dp, vertical = 2.dp)
      ) {
        Text(
          text = formatTag,
          color = palette.text.copy(alpha = 0.86f),
          fontSize = (width.value * 0.05f).coerceIn(6f, 9f).sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.7.sp,
          maxLines = 1
        )
      }
    }
  }
}
