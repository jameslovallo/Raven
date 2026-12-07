package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.data.model.InstitutionCatalog
import com.example.data.model.institutionIconUrl

@Composable
fun RavenEmblem(
  modifier: Modifier = Modifier,
  size: Dp = 28.dp,
  tint: Color = MaterialTheme.colorScheme.onSurface,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    fun x(px: Float) = ((px - 26f) / 56f) * w
    fun y(py: Float) = ((py - 26f) / 58f) * h

    val path =
      Path().apply {
        fillType = PathFillType.EvenOdd
        moveTo(x(55f), y(30f))
        cubicTo(x(60f), y(29f), x(64f), y(31f), x(67f), y(33f))
        lineTo(x(79f), y(36.5f))
        cubicTo(x(80f), y(37f), x(80f), y(38f), x(78.5f), y(38.5f))
        lineTo(x(68.5f), y(40f))
        cubicTo(x(69.5f), y(46f), x(68.5f), y(53.5f), x(64f), y(60f))
        cubicTo(x(60.5f), y(65f), x(55.5f), y(68.5f), x(50.5f), y(71f))
        lineTo(x(37f), y(81.5f))
        lineTo(x(33f), y(80f))
        lineTo(x(39.5f), y(70.5f))
        lineTo(x(30.5f), y(73.5f))
        lineTo(x(29f), y(70.5f))
        lineTo(x(40.5f), y(61f))
        cubicTo(x(41.5f), y(51.5f), x(44.5f), y(41.5f), x(49.5f), y(34f))
        cubicTo(x(51.2f), y(31.5f), x(53f), y(30.3f), x(55f), y(30f))
        close()

        addOval(
          androidx.compose.ui.geometry.Rect(
            left = x(60.2f),
            top = y(33.5f),
            right = x(63.4f),
            bottom = y(36.7f),
          )
        )
      }
    drawPath(path = path, color = tint)
  }
}

@Composable
fun InstitutionLogo(
  institutionId: String,
  institutionName: String,
  modifier: Modifier = Modifier,
  size: Dp = 44.dp,
  accessibilityLabel: String = institutionName,
  logoBase64: String? = null,
  logoUrl: String? = null,
  logoAssetName: String? = null,
  overrideImageModel: Any? = null,
  linkedPackageName: String? = null,
) {
  val context = LocalContext.current
  val brand = InstitutionCatalog.findById(institutionId)
  val bgColor = brand?.let { Color(it.brandColorHex) } ?: MaterialTheme.colorScheme.secondaryContainer
  val fgColor = brand?.let { Color(it.accentColorHex) } ?: MaterialTheme.colorScheme.onSecondaryContainer
  val shortCode =
    brand?.shortCode
      ?: institutionName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "IN" }

  val linkedAppBitmap = rememberAppIconBitmap(linkedPackageName, size)

  val plaidBitmap: ImageBitmap? =
    remember(logoBase64) {
      if (logoBase64.isNullOrBlank()) {
        null
      } else {
        runCatching {
          val bytes = Base64.decode(logoBase64, Base64.DEFAULT)
          BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
      }
    }

  val localAssetFile =
    com.example.data.sync.InstitutionAssetStore.resolveAssetFile(context, logoAssetName)
  val customImageModel = overrideImageModel ?: localAssetFile
  val remoteImageModel: Any? =
    remember(logoUrl, brand?.domain, institutionName) {
      logoUrl?.takeIf { it.isNotBlank() }
        ?: institutionIconUrl(brand?.domain)
        ?: institutionIconUrl(InstitutionCatalog.matchByInstitutionName(institutionName)?.domain)
    }
  val resolvedModel = customImageModel ?: remoteImageModel
  var remoteLoaded by remember(resolvedModel) { mutableStateOf(false) }
  var customImageFailed by remember(customImageModel) { mutableStateOf(false) }
  val showCustomImage = customImageModel != null && !customImageFailed
  val hasExternalImage =
    if (showCustomImage) remoteLoaded
    else linkedAppBitmap != null || plaidBitmap != null || remoteLoaded

  Box(
    modifier =
      modifier
        .size(size)
        .graphicsLayer {
          shape = CircleShape
          clip = true
        }
        .clip(CircleShape)
        .background(if (hasExternalImage) Color.Transparent else bgColor)
        .semantics { contentDescription = accessibilityLabel },
    contentAlignment = Alignment.Center,
  ) {
    if (showCustomImage) {
      AsyncImage(
        model =
          ImageRequest.Builder(context)
            .data(customImageModel)
            .size(CoilSize.ORIGINAL)
            .crossfade(true)
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        onSuccess = { remoteLoaded = true },
        onError = {
          remoteLoaded = false
          customImageFailed = true
        },
        modifier =
          Modifier.fillMaxSize()
            .then(
              if (remoteLoaded) Modifier.testTag("institution_logo_custom_image_loaded")
              else Modifier
            ),
      )
    } else if (linkedAppBitmap != null) {
      Image(
        bitmap = linkedAppBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (plaidBitmap != null) {
      Image(
        bitmap = plaidBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      if (!remoteLoaded) {
        FallbackInstitutionVector(
          institutionId = institutionId,
          shortCode = shortCode,
          bgColor = bgColor,
          fgColor = fgColor,
        )
      }
      if (remoteImageModel != null) {
        AsyncImage(
          model =
            ImageRequest.Builder(context)
              .data(remoteImageModel)
              .size(CoilSize.ORIGINAL)
              .crossfade(true)
              .build(),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          filterQuality = FilterQuality.High,
          onSuccess = { remoteLoaded = true },
          onError = { remoteLoaded = false },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun FallbackInstitutionVector(
  institutionId: String,
  shortCode: String,
  bgColor: Color,
  fgColor: Color,
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    when (institutionId) {
      "chase" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.58f)) {
          val s = this.size.width
          val t = s * 0.24f
          // Chase-style 4-wedge octagon ring
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(t, 0f),
            size = Size(s - t * 2f, t),
            cornerRadius = CornerRadius(2f, 2f),
          )
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(s - t, t),
            size = Size(t, s - t * 2f),
            cornerRadius = CornerRadius(2f, 2f),
          )
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(t, s - t),
            size = Size(s - t * 2f, t),
            cornerRadius = CornerRadius(2f, 2f),
          )
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(0f, t),
            size = Size(t, s - t * 2f),
            cornerRadius = CornerRadius(2f, 2f),
          )
        }
      }
      "vanguard" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.56f)) {
          val w = this.size.width
          val h = this.size.height
          val path =
            Path().apply {
              moveTo(w * 0.1f, h * 0.15f)
              lineTo(w * 0.5f, h * 0.88f)
              lineTo(w * 0.9f, h * 0.15f)
              lineTo(w * 0.72f, h * 0.15f)
              lineTo(w * 0.5f, h * 0.58f)
              lineTo(w * 0.28f, h * 0.15f)
              close()
            }
          drawPath(path, color = fgColor)
        }
      }
      "fidelity" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.58f)) {
          val w = this.size.width
          val h = this.size.height
          val tri =
            Path().apply {
              moveTo(w * 0.5f, h * 0.12f)
              lineTo(w * 0.88f, h * 0.82f)
              lineTo(w * 0.12f, h * 0.82f)
              close()
            }
          drawPath(tri, color = fgColor)
          drawCircle(color = bgColor, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.62f))
        }
      }
      "capital_one" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
          val w = this.size.width
          val h = this.size.height
          val arcPath =
            Path().apply {
              moveTo(w * 0.12f, h * 0.62f)
              quadraticTo(w * 0.52f, h * 0.12f, w * 0.9f, h * 0.45f)
            }
          drawPath(
            arcPath,
            color = fgColor,
            style = Stroke(width = w * 0.16f, cap = StrokeCap.Round),
          )
        }
      }
      "citi" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
          val w = this.size.width
          val h = this.size.height
          drawArc(
            color = fgColor,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, h * 0.18f),
            size = Size(w * 0.76f, h * 0.55f),
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round),
          )
          drawLine(
            color = Color.White,
            start = Offset(w * 0.22f, h * 0.68f),
            end = Offset(w * 0.78f, h * 0.68f),
            strokeWidth = w * 0.12f,
            cap = StrokeCap.Round,
          )
        }
      }
      "discover" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.55f)) {
          drawCircle(color = fgColor, radius = this.size.minDimension * 0.38f)
        }
      }
      "sofi" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.56f)) {
          val r = this.size.minDimension * 0.12f
          val xs = listOf(0.24f, 0.50f, 0.76f)
          val ys = listOf(0.35f, 0.65f)
          for (x in xs) {
            for (y in ys) {
              drawCircle(
                color = fgColor,
                radius = r,
                center = Offset(this.size.width * x, this.size.height * y),
              )
            }
          }
        }
      }
      "bofa" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.6f)) {
          val w = this.size.width
          val h = this.size.height
          drawLine(
            color = fgColor,
            start = Offset(w * 0.12f, h * 0.68f),
            end = Offset(w * 0.88f, h * 0.26f),
            strokeWidth = w * 0.13f,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = Color.White,
            start = Offset(w * 0.12f, h * 0.84f),
            end = Offset(w * 0.88f, h * 0.44f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round,
          )
        }
      }
      "apple_card" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.58f)) {
          val w = this.size.width
          val h = this.size.height
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(w * 0.1f, h * 0.2f),
            size = Size(w * 0.8f, h * 0.6f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = w * 0.09f),
          )
          drawRoundRect(
            color = fgColor,
            topLeft = Offset(w * 0.22f, h * 0.38f),
            size = Size(w * 0.22f, h * 0.16f),
            cornerRadius = CornerRadius(2f, 2f),
          )
        }
      }
      "msufcu" -> {
        Text(
          text = "MSU",
          color = fgColor,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.2.sp,
        )
      }
      "lake_trust" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.58f)) {
          val w = this.size.width
          val h = this.size.height
          val wave =
            Path().apply {
              moveTo(w * 0.1f, h * 0.6f)
              cubicTo(w * 0.35f, h * 0.3f, w * 0.65f, h * 0.85f, w * 0.9f, h * 0.48f)
            }
          drawPath(wave, color = fgColor, style = Stroke(width = w * 0.14f, cap = StrokeCap.Round))
        }
      }
      "aaa_us_bank" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.65f)) {
          val w = this.size.width
          val h = this.size.height
          drawOval(
            color = fgColor,
            topLeft = Offset(w * 0.06f, h * 0.24f),
            size = Size(w * 0.88f, h * 0.52f),
            style = Stroke(width = w * 0.1f),
          )
        }
      }
      "onity_mortgage" -> {
        Canvas(modifier = Modifier.fillMaxSize(0.56f)) {
          val w = this.size.width
          val h = this.size.height
          val roof =
            Path().apply {
              moveTo(w * 0.1f, h * 0.52f)
              lineTo(w * 0.5f, h * 0.18f)
              lineTo(w * 0.9f, h * 0.52f)
            }
          drawPath(roof, color = fgColor, style = Stroke(width = w * 0.14f, cap = StrokeCap.Round))
          drawCircle(color = Color.White, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.68f))
        }
      }
      else -> {
        Text(
          text = shortCode,
          color = fgColor,
          fontSize = if (shortCode.length >= 3) 12.sp else 14.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = (-0.5).sp,
        )
      }
    }
  }
}
