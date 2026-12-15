package com.example.ui.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.manual.EXPERIAN_LOGIN_URL
import com.example.data.manual.ExperianAccountDraft
import com.example.data.manual.ExperianImportParser
import com.example.data.manual.ExperianScanResult
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.InstitutionItem
import com.example.data.model.canonicalInstitutionId
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ExperianAccountEditor(
  val institutionName: String,
  val accountLabel: String,
  val category: AccountCategory,
  val balanceInput: String,
  val sourceReportedAtEpochMs: Long?,
  val externalAccountId: String?,
  val rawInstitutionName: String,
  val selected: Boolean,
  val existingBalanceCents: Long?,
)

@Composable
fun ExperianImportScreen(
  existingAccounts: List<AccountItem>,
  institutions: List<InstitutionItem>,
  onClose: () -> Unit,
  onImport: (accounts: List<ExperianAccountDraft>) -> Unit,
) {
  val browserController = remember { InAppBrowserController() }
  val authController = rememberExperianAuthController(browserController)
  var isScanning by remember { mutableStateOf(false) }
  var scanMessage by remember { mutableStateOf<String?>(null) }
  var scanError by remember { mutableStateOf(false) }
  var editors by remember { mutableStateOf<List<ExperianAccountEditor>>(emptyList()) }

  fun scanReport() {
    val webView = browserController.webView
    val pageUrl = webView?.url
    if (
      webView == null ||
        !authController.isAuthenticated ||
        !ExperianImportParser.isExperianReportUrl(pageUrl)
    ) {
      scanMessage =
        if (!authController.isAuthenticated) "Sign in to Experian before scanning your credit report."
        else "Open your Experian credit report before scanning."
      scanError = true
      return
    }
    isScanning = true
    scanError = false
    scanMessage = "Scanning the visible report on this device…"
    runCatching {
      webView.evaluateJavascript(ExperianImportScripts.SCAN_REPORT) { encodedResult ->
        isScanning = false
        val result: ExperianScanResult = ExperianImportParser.parseJavascriptResult(encodedResult)
        val found = result.accounts
        if (result.error != null) {
          scanMessage = result.error
          scanError = true
        } else {
          editors =
            found.map { draft ->
              val institutionId = canonicalInstitutionId(draft.institutionName)
              val matchedInstitution = institutions.firstOrNull { it.id == institutionId }
              val matchedExisting =
                existingAccounts.firstOrNull { account ->
                  draft.externalAccountId != null && account.externalAccountId == draft.externalAccountId
                }
                  ?: existingAccounts.firstOrNull { account ->
                    account.category == draft.category &&
                      (account.externalAccountId == null || account.externalAccountId == draft.externalAccountId) &&
                      account.institutionId == institutionId
                  }
              ExperianAccountEditor(
                institutionName = matchedInstitution?.name ?: draft.institutionName,
                accountLabel =
                  matchedExisting?.accountLabel?.ifBlank { draft.accountLabel }
                    ?: draft.accountLabel,
                category = matchedExisting?.category ?: draft.category,
                balanceInput = String.format(Locale.US, "%.2f", draft.balanceCents / 100.0),
                sourceReportedAtEpochMs = draft.sourceReportedAtEpochMs,
                externalAccountId = matchedExisting?.externalAccountId ?: draft.externalAccountId,
                rawInstitutionName = draft.rawInstitutionName,
                selected = true,
                existingBalanceCents = matchedExisting?.balanceCents,
              )
            }
          val updateCount = editors.count { it.existingBalanceCents != null }
          val newCount = editors.size - updateCount
          scanMessage =
            when {
              updateCount > 0 && newCount > 0 ->
                "Found ${found.size} accounts ($newCount new, $updateCount existing). Review before syncing."
              updateCount > 0 ->
                "Found ${found.size} existing account${if (found.size == 1) "" else "s"}. Review before syncing."
              else ->
                "Found ${found.size} account${if (found.size == 1) "" else "s"}. Review before syncing."
            }
          scanError = false
        }
      }
    }.onFailure {
      isScanning = false
      scanMessage = "Could not scan this page. Try again after the report finishes loading."
      scanError = true
    }
  }

  val isOnReportUrl = ExperianImportParser.isExperianReportUrl(browserController.currentUrl)
  val canShowScan = authController.isAuthenticated && isOnReportUrl
  val canScan = canShowScan && !browserController.isLoading && !isScanning
  val validSelectedCount =
    editors.count { editor ->
      editor.selected &&
        editor.institutionName.isNotBlank() &&
        parseScrapedBalance(editor.balanceInput) != null
    }

  InAppBrowserView(
    initialUrl = EXPERIAN_LOGIN_URL,
    controller = browserController,
    onClose = onClose,
    compactWebView = editors.isNotEmpty(),
    webViewTag = "experian_import_webview",
    controlsTag = "experian_browser_controls",
    backTag = "experian_browser_back",
    forwardTag = "experian_browser_forward",
    reloadTag = "experian_browser_reload",
    closeTag = "experian_import_close",
    onPageStarted = { url ->
      scanMessage = null
      authController.handlePageStarted(url)
    },
    onPageFinished = { view, _ ->
      authController.inspectAuthAndNavigate(view)
    },
    onPageError = { _ ->
      scanMessage = "The page could not finish loading. Check your connection and reload."
      scanError = true
    },
    onUrlChanged = { view, url ->
      authController.handleUrlChanged(view, url)
    },
    onRenderProcessGone = {
      authController.dispose()
    },
    onLifecyclePause = { _ ->
      authController.clearAuthPoll()
    },
    onLifecycleResume = { view ->
      authController.handleLifecycleResume(view)
    },
    onDisposeBrowser = {
      authController.dispose()
    },
  ) {
    if (editors.isEmpty()) {
      scanMessage?.let { message ->
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (scanError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
      }
      if (canShowScan) {
        Button(
          onClick = ::scanReport,
          enabled = canScan,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .testTag("experian_scan"),
        ) {
          Text(if (isScanning) "Scanning…" else "Scan Experian report")
        }
      }
    } else {
      Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          scanMessage?.let { message ->
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (scanError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          editors.forEachIndexed { index, editor ->
            ScrapedAccountEditorCard(
              institutionName = editor.institutionName,
              onInstitutionNameChange = { value ->
                editors = editors.toMutableList().also { it[index] = editor.copy(institutionName = value) }
              },
              accountLabel = editor.accountLabel,
              onAccountLabelChange = { value ->
                editors = editors.toMutableList().also { it[index] = editor.copy(accountLabel = value) }
              },
              balanceInput = editor.balanceInput,
              onBalanceInputChange = { value ->
                editors = editors.toMutableList().also { it[index] = editor.copy(balanceInput = value) }
              },
              category = editor.category,
              onCategoryChange = { category ->
                editors = editors.toMutableList().also { it[index] = editor.copy(category = category) }
              },
              selected = editor.selected,
              onSelectedChange = { selected ->
                editors = editors.toMutableList().also { it[index] = editor.copy(selected = selected) }
              },
              existingBalanceCents = editor.existingBalanceCents,
              dateSubtitle =
                editor.sourceReportedAtEpochMs?.let { "Experian last reported ${formatReportedDate(it)}" }
                  ?: "Experian reported date not detected",
              index = index,
              tagPrefix = "experian",
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = ::scanReport,
            enabled = canScan,
            modifier = Modifier.weight(1f).testTag("experian_scan_again"),
          ) {
            Text("Scan again")
          }
          Button(
            onClick = {
              val accepted =
                editors.mapNotNull { editor ->
                  if (!editor.selected || editor.institutionName.isBlank()) return@mapNotNull null
                  val cents = parseScrapedBalance(editor.balanceInput) ?: return@mapNotNull null
                  ExperianAccountDraft(
                    institutionName = editor.institutionName.trim(),
                    category = editor.category,
                    balanceCents = cents,
                    sourceReportedAtEpochMs = editor.sourceReportedAtEpochMs,
                    accountLabel = editor.accountLabel.trim(),
                    externalAccountId = editor.externalAccountId,
                    rawInstitutionName = editor.rawInstitutionName,
                  )
                }
              if (accepted.isNotEmpty()) onImport(accepted)
            },
            enabled = validSelectedCount > 0,
            modifier = Modifier.weight(1f).testTag("experian_import_button"),
          ) {
            Text("Sync $validSelectedCount")
          }
        }
      }
    }
  }
}

private fun formatReportedDate(epochMs: Long): String =
  Instant.ofEpochMilli(epochMs)
    .atZone(ZoneOffset.UTC)
    .toLocalDate()
    .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))