package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.OrganizationLogic
import com.example.data.model.AccountItem
import com.example.data.model.CategoryGroup
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionCatalog
import com.example.data.model.InstitutionDestination
import com.example.data.model.InstitutionItem
import com.example.data.model.formatCurrencyCents
import com.example.ui.theme.RavenTonalRoles

@Composable
fun CategoryGroupSection(
  group: CategoryGroup,
  institutions: List<InstitutionItem>,
  onAccountClick: (AccountItem) -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onOpenManualBrowser: (String?) -> Unit,
  onOpenAppPicker: (List<String>, String, List<AppInfo>) -> Unit,
  onEditInstitution: (InstitutionItem) -> Unit = {},
) {
  AnimatedVisibility(
    visible = true,
    enter =
      fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
        slideInVertically(
          animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
        ) { it / 6 },
  ) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = group.category.displayName,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.alignByBaseline().testTag("category_header_${group.category.name}"),
        )
        Text(
          text = formatCurrencyCents(group.categorySumCents, wholeDollars = true),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.alignByBaseline().testTag("category_sum_${group.category.name}"),
        )
      }

      val institutionGroups = OrganizationLogic.groupCategoryAccountsByInstitution(group.accounts, institutions)
      val institutionsById = institutions.associateBy { it.id }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        institutionGroups.forEach { accounts ->
          InstitutionAccountsCard(
            accounts = accounts,
            institution =
              institutionsById[accounts.first().institutionId]
                ?: InstitutionItem(id = accounts.first().institutionId, name = "Institution"),
            onAccountClick = onAccountClick,
            onHandleInstitutionClick = onHandleInstitutionClick,
            onOpenManualBrowser = onOpenManualBrowser,
            onOpenAppPicker = onOpenAppPicker,
            onEditInstitution = onEditInstitution,
          )
        }
      }
    }
  }
}

@Composable
fun InstitutionAccountsCard(
  accounts: List<AccountItem>,
  institution: InstitutionItem,
  onAccountClick: (AccountItem) -> Unit,
  onHandleInstitutionClick: (List<String>, String, String?, (List<AppInfo>) -> Unit) -> Unit,
  onOpenManualBrowser: (String?) -> Unit,
  onOpenAppPicker: (List<String>, String, List<AppInfo>) -> Unit,
  onEditInstitution: (InstitutionItem) -> Unit = {},
) {
  val websiteDestination = institution.destination as? InstitutionDestination.Website
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = RavenTonalRoles.lowerSheetCard(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
            .testTag("institution_header_${institution.id}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(36.dp)
              .clickable {
                if (websiteDestination != null) {
                  onOpenManualBrowser(accounts.firstOrNull()?.id)
                } else {
                  val brand =
                    InstitutionCatalog.findById(institution.id)
                      ?: InstitutionCatalog.matchByInstitutionName(institution.name)
                  val accountIds = accounts.map { it.id }
                  onHandleInstitutionClick(
                    accountIds,
                    institution.name,
                    brand?.domain,
                  ) { apps ->
                    onOpenAppPicker(accountIds, institution.name, apps)
                  }
                }
              }
              .testTag("institution_logo_button_${institution.id}"),
          contentAlignment = Alignment.Center,
        ) {
          InstitutionLogo(
            institutionId = institution.id,
            institutionName = institution.name,
            linkedPackageName = (institution.destination as? InstitutionDestination.App)?.packageName,
            size = 30.dp,
            logoBase64 = institution.logoBase64,
            logoUrl = institution.logoUrl,
            logoAssetName = institution.logoAssetName,
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = institution.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier.weight(1f)
              .clickable { onEditInstitution(institution) }
              .testTag("institution_name_button_${institution.id}"),
        )
      }

      accounts.forEachIndexed { accountIndex, account ->
        val bottomPadding = if (accountIndex == accounts.lastIndex) 16.dp else 10.dp
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { onAccountClick(account) }
              .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding)
              .testTag("account_row_${account.id}"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = account.accountLabel.ifBlank { account.category.displayName },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text =
              formatCurrencyCents(
                cents = account.balanceCents,
                currencyCode = account.currency,
                showNegativeSign = account.category.isLiability,
              ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("account_balance_${account.id}"),
          )
        }

        if (accountIndex < accounts.lastIndex) {
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
          )
        }
      }
    }
  }
}

@Composable
fun CategoryEmptyCard(
  section: DashboardSection,
  showImportAction: Boolean,
  onAddClick: () -> Unit,
  onImportClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = RavenTonalRoles.lowerSheetCard(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = CircleShape,
        color = RavenTonalRoles.elevatedControl(),
        modifier = Modifier.size(56.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = section.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(26.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "No accounts in ${section.displayName}",
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Connect via Plaid or SimpleFIN, or add a balance manually.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(18.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onAddClick,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.testTag("empty_add_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.add_account_action))
        }
        if (showImportAction) {
          FilledTonalButton(
            onClick = onImportClick,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("empty_import_button"),
          ) {
            Text(stringResource(R.string.import_config_action))
          }
        }
      }
    }
  }
}
