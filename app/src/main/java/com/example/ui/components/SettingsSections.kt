package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OrganizationLogic
import com.example.core.SettingsOrganization
import com.example.data.manual.ExperianImportParser
import com.example.data.model.AccountItem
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
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = "Institutions",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = cardColor,
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (organizations.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(28.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No institutions connected",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
          organizations.forEachIndexed { index, org ->
            val providerName =
              when (org.provider) {
                SyncProvider.PLAID -> "Plaid"
                SyncProvider.SIMPLEFIN -> "SimpleFIN"
                SyncProvider.MANUAL ->
                  if (
                    accounts.any { account ->
                      account.id in org.accountIds &&
                        ExperianImportParser.isExperianReportUrl(account.manualSourceUrl)
                    }
                  ) {
                    "Experian"
                  } else {
                    "Custom"
                  }
              }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 12.dp)
                  .testTag("settings_org_row_${org.key}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(48.dp)
                    .clip(CircleShape)
                    .clickable { onEditInstitution(org) }
                    .testTag("org_logo_button_${org.key}"),
                contentAlignment = Alignment.Center,
              ) {
                InstitutionLogo(
                  institutionId = org.institutionId,
                  institutionName = org.institutionName,
                  size = 42.dp,
                  logoBase64 = org.logoBase64,
                  logoUrl = org.logoUrl,
                  logoAssetName = org.logoAssetName,
                  accessibilityLabel = "Edit ${org.institutionName}",
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(
                modifier =
                  Modifier.weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onEditInstitution(org) }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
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
                Text(
                  text = providerName,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = { onRemoveClick(org) },
                modifier = Modifier.testTag("delete_org_${org.key}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Remove ${org.institutionName}",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            org.accountIds.mapNotNull { accountId -> accounts.firstOrNull { it.id == accountId } }
              .forEach { account ->
                val accountName = account.accountLabel.ifBlank { account.category.displayName }
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 74.dp, end = 12.dp, top = 2.dp, bottom = 2.dp)
                      .testTag("settings_account_row_${account.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(
                    modifier =
                      Modifier.weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEditAccount(account) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                  ) {
                    Text(
                      text = accountName,
                      style = MaterialTheme.typography.bodyLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        if (account.isHidden) "${account.category.displayName} · Hidden"
                        else account.category.displayName,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = { onSetAccountHidden(account.id, !account.isHidden) },
                    modifier = Modifier.testTag("settings_account_visibility_${account.id}"),
                  ) {
                    Icon(
                      imageVector = if (account.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                      contentDescription =
                        if (account.isHidden) "Show $accountName" else "Hide $accountName",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            if (index < organizations.lastIndex) {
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

@Composable
fun CrossDeviceSyncSection(
  syncMetadata: SyncMetadata,
  isSyncing: Boolean,
  cardColor: Color,
  onChooseFolder: () -> Unit,
  onConnectDrive: () -> Unit,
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
            imageVector = if (hasDriveSync) Icons.Rounded.CloudDone else Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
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
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.width(14.dp))
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Not connected",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("sync_connection_status"),
            )
            Text(
              text = lastSyncLine,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("sync_last_sync_text"),
            )
          }
        }
      }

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
            imageVector = Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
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
            imageVector = Icons.Rounded.CloudQueue,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(14.dp))
          Text(
            text = "Google Drive",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(12.dp))
          FilledTonalButton(
            onClick = onConnectDrive,
            enabled = !isSyncing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("connect_drive_button"),
          ) {
            Text("Connect")
          }
        }
      }
    }
  }
}
