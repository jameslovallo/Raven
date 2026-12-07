package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DashboardSection
import com.example.ui.theme.RavenTonalRoles
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CapsulePagerBottomNav(
  selectedIndex: Int,
  pagerState: PagerState,
  onSelectSection: (Int) -> Unit,
  onAddClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = CircleShape,
        color = RavenTonalRoles.elevatedControl(),
        shadowElevation = 4.dp,
        modifier = Modifier.weight(1f).testTag("bottom_capsule_nav"),
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
          val tabCount = PagerSections.size
          val slotWidth = maxWidth / tabCount
          val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }

          Box(
            modifier =
              Modifier.offset {
                  val fractionalPage =
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                      .coerceIn(0f, (tabCount - 1).toFloat())
                  IntOffset((slotWidthPx * fractionalPage).roundToInt(), 0)
                }
                .width(slotWidth)
                .height(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
          )

          TabRow(
            selectedTabIndex = selectedIndex,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = {},
            divider = {},
            modifier = Modifier.fillMaxWidth(),
          ) {
            PagerSections.forEachIndexed { index, section ->
              Tab(
                selected = selectedIndex == index,
                onClick = { onSelectSection(index) },
                modifier =
                  Modifier.height(48.dp)
                    .clip(CircleShape)
                    .testTag("nav_category_${section.name}"),
              ) {
                PagerTabIcon(
                  section = section,
                  index = index,
                  pagerState = pagerState,
                )
              }
            }
          }
        }
      }

      FloatingActionButton(
        onClick = onAddClick,
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
        modifier = Modifier.size(56.dp).testTag("add_account_nav_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.cd_add_account),
          modifier = Modifier.size(24.dp),
        )
      }
    }
  }
}

@Composable
private fun PagerTabIcon(
  section: DashboardSection,
  index: Int,
  pagerState: PagerState,
) {
  val fractionalPage =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
      .coerceIn(0f, (PagerSections.size - 1).toFloat())
  val distance = abs(fractionalPage - index).coerceIn(0f, 1f)
  val tint =
    lerp(
      MaterialTheme.colorScheme.onSecondaryContainer,
      MaterialTheme.colorScheme.onSurfaceVariant,
      distance,
    )

  Icon(
    imageVector = section.icon(),
    contentDescription = section.displayName,
    tint = tint,
    modifier = Modifier.size(20.dp),
  )
}
