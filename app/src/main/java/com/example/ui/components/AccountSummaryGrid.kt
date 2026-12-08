package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountCategory
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.formatCurrencyCents
import com.example.ui.theme.RavenTonalRoles

val SummaryRowTop =
  listOf(
    DashboardSection.BANKING,
    DashboardSection.RETIREMENT,
  )

val SummaryRowBottom =
  listOf(
    DashboardSection.CREDIT_CARDS,
    DashboardSection.LOANS_MORTGAGE,
  )

val PagerSections = SummaryRowTop + SummaryRowBottom

fun DashboardSection.icon(): ImageVector {
  return when (this) {
    DashboardSection.BANKING -> Icons.Rounded.AccountBalance
    DashboardSection.RETIREMENT -> Icons.Rounded.Savings
    DashboardSection.CREDIT_CARDS -> Icons.Rounded.CreditCard
    DashboardSection.LOANS_MORTGAGE -> Icons.Rounded.HomeWork
  }
}

@Composable
fun AccountTypeSummaryGrid(
  groupByCategory: Map<AccountCategory, CategoryGroup>,
  onSelectSection: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().testTag("account_type_grid"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowTop.forEach { section ->
        val pageIndex = PagerSections.indexOf(section)
        SummaryTypeCard(
          section = section,
          sumCents = section.totalCents(groupByCategory),
          onClick = { onSelectSection(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SummaryRowBottom.forEach { section ->
        val pageIndex = PagerSections.indexOf(section)
        SummaryTypeCard(
          section = section,
          sumCents = section.totalCents(groupByCategory),
          onClick = { onSelectSection(pageIndex) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SummaryTypeCard(
  section: DashboardSection,
  sumCents: Long,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(20.dp)

  Surface(
    shape = shape,
    color = RavenTonalRoles.topBackdropCard(),
    modifier =
      modifier
        .clip(shape)
        .clickable(onClick = onClick)
        .testTag("account_type_card_${section.name}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = section.icon(),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = section.shortDisplayName,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = formatCurrencyCents(sumCents, wholeDollars = true),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("account_type_sum_${section.name}"),
      )
    }
  }
}
