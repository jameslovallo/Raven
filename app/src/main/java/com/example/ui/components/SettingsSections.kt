package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.OrganizationLogic
import com.example.core.SettingsOrganization
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionDestination
import com.example.data.model.SyncMetadata
import com.example.data.model.SyncProvider

@Composable
fun InstitutionsSection(
  organizations: List<SettingsOrganization>,
  accounts: List<AccountItem>,
  cardColor: Color,
  onEditInstitution: (SettingsOrganization) -> Unit,
  onEditAccount: (AccountItem) -> Unit,
  onSetAccountHidden: (String, Boolean) -> Unit,
  onRemoveClick: (SettingsOrganization) -> Unit,
  onOpenProviderFlow: (SyncProvider) -> Unit = {},
) {
  val organizationsByProvider = organizations.groupBy { it.provider }
  val providerSections = buildList {
    add(SyncProvider.PLAID)
    add(SyncProvider.SIMPLEFIN)
    add(SyncProvider.EXPERIAN)
    add(SyncProvider.CUSTOM)
    if (!organizationsByProvider[SyncProvider.MANUAL].isNullOrEmpty()) {
      add(SyncProvider.MANUAL)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(
      text = "Accounts",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
    )

    providerSections.forEach { provider ->
      val providerTitle =
        when (provider) {
          SyncProvider.PLAID -> "Plaid"
          SyncProvider.SIMPLEFIN -> "SimpleFIN"
          SyncProvider.EXPERIAN -> "Experian"
          SyncProvider.CUSTOM -> "Custom"
          SyncProvider.MANUAL -> "Legacy manual"
        }
      val providerOrgs = organizationsByProvider[provider].orEmpty()

      Column(
        modifier = Modifier.fillMaxWidth().testTag("settings_provider_group_${provider.name}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = providerTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("settings_provider_heading_${provider.name}"),
          )
          if (provider != SyncProvider.MANUAL) {
            if (providerOrgs.isEmpty()) {
              FilledTonalButton(
                onClick = { onOpenProviderFlow(provider) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag("settings_provider_get_started_${provider.name}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Get started",
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            } else {
              FilledTonalButton(
                onClick = { onOpenProviderFlow(provider) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag("settings_provider_sync_${provider.name}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Sync,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Sync",
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }

        if (providerOrgs.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = cardColor,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
              providerOrgs.forEachIndexed { index, org ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)
                      .testTag("settings_org_row_${org.key}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier =
                      Modifier.size(44.dp)
                        .clip(CircleShape)
                        .clickable { onEditInstitution(org) }
                        .testTag("org_logo_button_${org.key}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    InstitutionLogo(
                      institutionId = org.institutionId,
                      institutionName = org.institutionName,
                      linkedPackageName =
                        (org.destination as? InstitutionDestination.App)?.packageName,
                      size = 38.dp,
                      logoBase64 = org.logoBase64,
                      logoUrl = org.logoUrl,
                      logoAssetName = org.logoAssetName,
                      accessibilityLabel = "Edit ${org.institutionName}",
                    )
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEditInstitution(org) }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("org_name_button_${org.key}"),
                  ) {
                    Text(
                      text = org.institutionName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = { onRemoveClick(org) },
                    modifier = Modifier.size(34.dp).testTag("delete_org_${org.key}"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Remove ${org.institutionName}",
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                org.accountIds
                  .mapNotNull { accountId -> accounts.firstOrNull { it.id == accountId } }
                  .forEach { account ->
                    val accountName = account.accountLabel.ifBlank { account.category.displayName }
                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .padding(start = 70.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
                          .testTag("settings_account_row_${account.id}"),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Box(
                        modifier =
                          Modifier.weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEditAccount(account) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                      ) {
                        Text(
                          text = accountName,
                          style = MaterialTheme.typography.bodyLarge,
                          color =
                            if (account.isHidden) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      IconButton(
                        onClick = { onSetAccountHidden(account.id, !account.isHidden) },
                        modifier =
                          Modifier.size(34.dp).testTag("settings_account_visibility_${account.id}"),
                      ) {
                        Icon(
                          imageVector =
                            if (account.isHidden) Icons.Rounded.VisibilityOff
                            else Icons.Rounded.Visibility,
                          contentDescription =
                            if (account.isHidden) "Show $accountName" else "Hide $accountName",
                          tint =
                            if (account.isHidden) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                  }
                if (index < providerOrgs.lastIndex) {
                  HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun CrossDeviceSyncSection(
  syncMetadata: SyncMetadata,
  isSyncing: Boolean,
  cardColor: Color,
  onChooseFolder: () -> Unit,
  onUnlinkLocalFolder: () -> Unit,
  onDisconnectDrive: () -> Unit,
) {
  val hasLocalSync = syncMetadata.localFolderUri != null
  val hasDriveSync = syncMetadata.driveAuthorized
  val hasConfiguredSync = hasLocalSync || hasDriveSync
  val lastSyncLabel = OrganizationLogic.formatLastSyncTimestamp(syncMetadata.lastSyncedEpochMs)
  val lastSyncLine = if (isSyncing) "Syncing..." else "Last sync: $lastSyncLabel"

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = "Cross-device sync",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
    )

    if (hasConfiguredSync) {
      val activeTitle =
        when {
          hasDriveSync && hasLocalSync -> "Google Drive & Local folder"
          hasDriveSync -> "Google Drive"
          else -> "Local folder"
        }
      val statusLine =
        if (hasLocalSync && !syncMetadata.localFolderName.isNullOrBlank()) {
          "Connected · ${syncMetadata.localFolderName}"
        } else {
          "Connected"
        }

      Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardColor,
        modifier = Modifier.fillMaxWidth().testTag("active_sync_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_mirror_stack),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = activeTitle,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = statusLine,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("sync_connection_status"),
            )
            Text(
              text = lastSyncLine,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("sync_last_sync_text"),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          OutlinedButton(
            onClick = {
              if (hasLocalSync) onUnlinkLocalFolder()
              if (hasDriveSync) onDisconnectDrive()
            },
            enabled = !isSyncing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("remove_sync_button"),
          ) {
            Text("Remove")
          }
        }
      }
    } else {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardColor,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_mirror_stack),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.width(14.dp))
          Text(
            text = "Local folder",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(12.dp))
          FilledTonalButton(
            onClick = onChooseFolder,
            enabled = !isSyncing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("choose_folder_button"),
          ) {
            Text("Choose folder")
          }
        }
      }
    }
  }
}
