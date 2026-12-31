package com.example.securemail.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securemail.R
import com.example.securemail.core.TrustLevel
import com.example.securemail.ui.theme.Amber
import com.example.securemail.ui.theme.AmberContainer
import com.example.securemail.ui.theme.Control
import com.example.securemail.ui.theme.Ink
import com.example.securemail.ui.theme.Muted
import com.example.securemail.ui.theme.Success
import com.example.securemail.ui.theme.SuccessContainer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val CardShape = RoundedCornerShape(22.dp)

private val AvatarColors = listOf(
  Color(0xFF2F3F63),
  Color(0xFF453764),
  Color(0xFF224A41),
  Color(0xFF4B3B2B),
  Color(0xFF3D3048),
  Color(0xFF254659),
  Color(0xFF4A3340),
  Color(0xFF344853),
)

@Composable
fun SecureCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = modifier,
      shape = CardShape,
      color = MaterialTheme.colorScheme.surface,
      border = border,
    ) { content() }
  } else {
    Surface(
      modifier = modifier,
      shape = CardShape,
      color = MaterialTheme.colorScheme.surface,
      border = border,
    ) { content() }
  }
}

@Composable
fun IconTile(
  iconRes: Int,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.primary,
  container: Color = MaterialTheme.colorScheme.surfaceVariant,
  iconSize: Dp = 20.dp,
  size: Dp = 40.dp,
  shape: Shape = RoundedCornerShape(14.dp),
) {
  Surface(modifier = modifier.size(size), shape = shape, color = container, contentColor = tint) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        modifier = Modifier.size(iconSize),
        tint = tint,
      )
    }
  }
}

@Composable
fun StatusPill(
  text: String,
  contentColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
  iconRes: Int? = null,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = containerColor,
    contentColor = contentColor,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (iconRes != null) {
        Icon(
          painter = painterResource(iconRes),
          contentDescription = null,
          modifier = Modifier.size(12.dp),
          tint = contentColor,
        )
        Spacer(modifier = Modifier.width(3.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun TrustBadge(trust: TrustLevel, modifier: Modifier = Modifier) {
  when (trust) {
    TrustLevel.VERIFIED -> StatusPill(
      text = "已核验",
      contentColor = Success,
      containerColor = SuccessContainer,
      modifier = modifier,
      iconRes = R.drawable.ic_verified,
    )

    TrustLevel.LOCAL -> StatusPill(
      text = "本机身份",
      contentColor = MaterialTheme.colorScheme.primary,
      containerColor = MaterialTheme.colorScheme.surfaceVariant,
      modifier = modifier,
      iconRes = R.drawable.ic_key,
    )

    TrustLevel.TOFU -> StatusPill(
      text = "首次信任",
      contentColor = Amber,
      containerColor = AmberContainer,
      modifier = modifier,
      iconRes = R.drawable.ic_warning,
    )
  }
}

@Composable
fun Avatar(
  name: String,
  email: String,
  modifier: Modifier = Modifier,
  size: Dp = 44.dp,
) {
  val paletteIndex = (email.hashCode() and Int.MAX_VALUE) % AvatarColors.size
  val initial = name.trim().take(1).ifEmpty { email.take(1) }.uppercase(Locale.ROOT)
  Surface(
    modifier = modifier.size(size),
    shape = CircleShape,
    color = AvatarColors[paletteIndex],
    contentColor = Color(0xFFE9EEFF),
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
        text = initial,
        fontSize = (size.value * 0.38f).sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 40.dp) {
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(size * 0.32f),
    color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.primary,
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Icon(
        painter = painterResource(R.drawable.ic_shield),
        contentDescription = "密邮",
        modifier = Modifier.size(size * 0.58f),
        tint = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
fun PrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  iconRes: Int? = null,
) {
  Button(
    onClick = onClick,
    modifier = modifier.height(52.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
      disabledContentColor = Muted,
    ),
    elevation = null,
    contentPadding = PaddingValues(horizontal = 20.dp),
  ) {
    if (iconRes != null) {
      Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
  }
}

@Composable
fun SecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  iconRes: Int? = null,
) {
  OutlinedButton(
    onClick = onClick,
    modifier = modifier.height(48.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    colors = ButtonDefaults.outlinedButtonColors(
      contentColor = MaterialTheme.colorScheme.onSurface,
      disabledContentColor = Muted,
    ),
    contentPadding = PaddingValues(horizontal = 18.dp),
  ) {
    if (iconRes != null) {
      Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(17.dp))
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(text = text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
  }
}

@Composable
fun PillActionButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  iconRes: Int? = null,
  containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  contentColor: Color = MaterialTheme.colorScheme.primary,
) {
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = containerColor,
    contentColor = contentColor,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (iconRes != null) {
        Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(5.dp))
      }
      Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
  action: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp, lineHeight = 27.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
      )
      if (subtitle != null) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (action != null) {
      Spacer(modifier = Modifier.width(12.dp))
      action()
    }
  }
}

@Composable
fun SecureTopBar(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  trailing: @Composable RowScope.() -> Unit = {},
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (onBack != null) {
      Surface(
        onClick = onBack,
        modifier = Modifier.size(40.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = "返回",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 24.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle != null) {
        Spacer(modifier = Modifier.height(1.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    trailing()
  }
}

@Composable
fun MonoBlock(
  text: String,
  modifier: Modifier = Modifier,
  fontSize: Int = 12,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF12161C),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(12.dp),
      fontFamily = FontFamily.Monospace,
      fontSize = fontSize.sp,
      lineHeight = (fontSize + 5).sp,
      color = Color(0xFFC9D5F2),
    )
  }
}

@Composable
fun InfoRow(
  iconRes: Int,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.primary,
) {
  Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
    IconTile(
      iconRes = iconRes,
      size = 34.dp,
      iconSize = 17.dp,
      tint = tint,
      container = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(11.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun SubtleDivider(modifier: Modifier = Modifier) {
  HorizontalDivider(modifier = modifier, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun secureTextFieldColors(): TextFieldColors {
  val colors = MaterialTheme.colorScheme
  return OutlinedTextFieldDefaults.colors(
    focusedTextColor = colors.onSurface,
    unfocusedTextColor = colors.onSurface,
    focusedContainerColor = Ink,
    unfocusedContainerColor = Ink,
    cursorColor = colors.primary,
    focusedBorderColor = colors.primary,
    unfocusedBorderColor = colors.outline,
    focusedLabelColor = colors.primary,
    unfocusedLabelColor = Muted,
    focusedPlaceholderColor = Muted,
    unfocusedPlaceholderColor = Muted,
    focusedSupportingTextColor = Muted,
    unfocusedSupportingTextColor = Muted,
    errorSupportingTextColor = colors.error,
    errorBorderColor = colors.error,
    errorLabelColor = colors.error,
  )
}

fun copyToClipboard(context: Context, label: String, text: String) {
  val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun snippet(text: String, maxLength: Int = 96): String {
  val compact = text.replace(Regex("\\s+"), " ").trim()
  if (compact.length <= maxLength) return compact
  return compact.take(maxLength - 1).trimEnd() + "…"
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
private val monthDayFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
private val yearMonthDayFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
private val fullFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)

fun formatShortTimestamp(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
  val zone = ZoneId.systemDefault()
  val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
  val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
  val date = moment.toLocalDate()
  return when {
    date == today -> "今天 ${moment.format(timeFormatter)}"
    date == today.minusDays(1) -> "昨天 ${moment.format(timeFormatter)}"
    date.year == today.year -> moment.format(monthDayFormatter)
    else -> moment.format(yearMonthDayFormatter)
  }
}

fun formatFullTimestamp(epochMillis: Long): String =
  Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(fullFormatter)

/** Exposed for the compact vertical layout used above. */
@Composable
fun VerticalSpacer(height: Dp) {
  Spacer(modifier = Modifier.height(height))
}

@Composable
fun RowScope.HelpText(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    modifier = modifier,
    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
    color = Muted,
  )
}
