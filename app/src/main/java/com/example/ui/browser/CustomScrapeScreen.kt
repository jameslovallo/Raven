package com.example.ui.browser

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.manual.CurrencyParser
import com.example.data.manual.CustomAccountDraft
import com.example.data.manual.CustomScrapeParser
import com.example.data.manual.PickedPageElement
import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.CustomScrapeMetadata
import com.example.data.model.InstitutionCatalog
import com.example.data.model.ScrapedFieldSpec
import com.example.ui.screens.CustomInstitutionConfig
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class CustomSelectionStep(val stepNumber: Int, val prompt: String) {
  ACCOUNT_NAME(1, "Tap the name of the account"),
  CURRENT_BALANCE(2, "Tap the current balance"),
  DUE_DATE(3, "Tap the due date"),
}

private data class CustomScrapeEditor(
  val institutionName: String,
  val accountLabel: String,
  val category: AccountCategory,
  val balanceInput: String,
  val dueDate: LocalDate?,
  val customScrape: CustomScrapeMetadata,
  val selected: Boolean = true,
  val existingAccountId: String? = null,
  val existingBalanceCents: Long? = null,
)

@Composable
fun CustomScrapeScreen(
  institutionConfig: CustomInstitutionConfig,
  existingTargetAccount: AccountItem? = null,
  onClose: () -> Unit,
  onSaveAccounts: (institutionName: String, drafts: List<CustomAccountDraft>) -> Unit,
) {
  val browserController = remember { InAppBrowserController() }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val isResyncMode = existingTargetAccount != null

  val initialUrl =
    remember(existingTargetAccount, institutionConfig) {
      existingTargetAccount?.customScrape?.balance?.pageUrl
        ?: existingTargetAccount?.customScrape?.dueDate?.pageUrl
        ?: institutionConfig.websiteUrl
    }

  var selectionStep by remember { mutableStateOf<CustomSelectionStep?>(null) }
  var isBrowsingDuringSelection by remember { mutableStateOf(false) }
  var pickedName by remember { mutableStateOf<PickedPageElement?>(null) }
  var pickedBalance by remember { mutableStateOf<PickedPageElement?>(null) }
  var pickedBalanceCents by remember { mutableStateOf<Long?>(null) }
  var stepMessage by remember { mutableStateOf<String?>(null) }
  var stepError by remember { mutableStateOf(false) }
  var editors by remember { mutableStateOf<List<CustomScrapeEditor>>(emptyList()) }

  // Re-sync automatic extraction state
  var extractedBalanceCents by remember(existingTargetAccount?.id) { mutableStateOf<Long?>(null) }
  var extractedBalanceText by remember(existingTargetAccount?.id) { mutableStateOf<String?>(null) }
  var extractedDueDate by remember(existingTargetAccount?.id) { mutableStateOf<LocalDate?>(null) }
  var extractedDueDateText by remember(existingTargetAccount?.id) { mutableStateOf<String?>(null) }
  var autoNavigatedToDuePage by remember(existingTargetAccount?.id) { mutableStateOf(false) }
  var resyncFinished by remember(existingTargetAccount?.id) { mutableStateOf(false) }
  var resyncPollCount by remember(existingTargetAccount?.id) { mutableIntStateOf(0) }
  var resyncPollRunnable by remember { mutableStateOf<Runnable?>(null) }

  fun clearResyncPoll() {
    resyncPollRunnable?.let { mainHandler.removeCallbacks(it) }
    resyncPollRunnable = null
  }

  DisposableEffect(Unit) {
    onDispose {
      clearResyncPoll()
      mainHandler.removeCallbacksAndMessages(null)
    }
  }

  fun startAccountSelection() {
    clearResyncPoll()
    pickedName = null
    pickedBalance = null
    pickedBalanceCents = null
    stepError = false
    stepMessage = null
    isBrowsingDuringSelection = false
    selectionStep = CustomSelectionStep.ACCOUNT_NAME
    browserController.evaluateJavascript(CustomScrapeScripts.ENABLE_PICKER)
  }

  fun cancelAccountSelection() {
    selectionStep = null
    isBrowsingDuringSelection = false
    stepError = false
    stepMessage = null
    browserController.evaluateJavascript(CustomScrapeScripts.DISABLE_PICKER)
  }

  fun finishCapturedAccount(dueElement: PickedPageElement?, dueDate: LocalDate?) {
    val labelSpec =
      pickedName?.let {
        ScrapedFieldSpec(pageUrl = it.pageUrl, selector = it.selector, lastValueText = it.text)
      }
        ?: existingTargetAccount?.customScrape?.label
    val balanceSpec =
      pickedBalance?.let {
        ScrapedFieldSpec(pageUrl = it.pageUrl, selector = it.selector, lastValueText = it.text)
      }
        ?: existingTargetAccount?.customScrape?.balance
    val dueSpec =
      dueElement?.let {
        ScrapedFieldSpec(pageUrl = it.pageUrl, selector = it.selector, lastValueText = it.text)
      }

    val resolvedLabel =
      pickedName?.text?.trim()?.takeIf { it.isNotEmpty() }
        ?: existingTargetAccount?.accountLabel
        ?: "Account"
    val cents = pickedBalanceCents ?: existingTargetAccount?.balanceCents ?: 0L
    val inferredCategory =
      existingTargetAccount?.category
        ?: inferCustomCategory(resolvedLabel, institutionConfig.institutionName)

    val newEditor =
      CustomScrapeEditor(
        institutionName = institutionConfig.institutionName,
        accountLabel = resolvedLabel,
        category = inferredCategory,
        balanceInput = String.format(Locale.US, "%.2f", cents / 100.0),
        dueDate = dueDate,
        customScrape =
          CustomScrapeMetadata(
            label = labelSpec,
            balance = balanceSpec,
            dueDate = dueSpec,
          ),
        selected = true,
        existingAccountId = existingTargetAccount?.id,
        existingBalanceCents = existingTargetAccount?.balanceCents,
      )

    editors =
      if (existingTargetAccount != null) {
        listOf(newEditor)
      } else {
        editors + newEditor
      }

    selectionStep = null
    isBrowsingDuringSelection = false
    stepError = false
    stepMessage =
      if (existingTargetAccount != null) {
        "Captured updated details. Review before syncing."
      } else {
        "Added ${newEditor.accountLabel}. Tap Add another or Sync ${editors.size}."
      }
    browserController.evaluateJavascript(CustomScrapeScripts.DISABLE_PICKER)
  }

  fun handlePickedElement(rawJson: String) {
    val currentStep = selectionStep ?: return
    if (isBrowsingDuringSelection) return
    val picked = CustomScrapeParser.parsePickerPayload(rawJson) ?: return
    when (currentStep) {
      CustomSelectionStep.ACCOUNT_NAME -> {
        pickedName = picked
        stepError = false
        stepMessage = "Account: ${picked.text}"
        selectionStep = CustomSelectionStep.CURRENT_BALANCE
      }
      CustomSelectionStep.CURRENT_BALANCE -> {
        val parsed = CurrencyParser.parse(picked.text)
        if (parsed == null || parsed.cents == Long.MIN_VALUE) {
          stepError = true
          stepMessage = "Could not read a balance from \"${picked.text}\". Tap the dollar amount."
          return
        }
        pickedBalance = picked
        pickedBalanceCents = abs(parsed.cents)
        stepError = false
        stepMessage = "Balance: ${picked.text}"
        selectionStep = CustomSelectionStep.DUE_DATE
      }
      CustomSelectionStep.DUE_DATE -> {
        val parsedDate = CustomScrapeParser.parseDueDate(picked.text)
        if (parsedDate == null) {
          stepError = true
          stepMessage = "Could not read a date from \"${picked.text}\". Tap a due date or tap Skip."
          return
        }
        finishCapturedAccount(dueElement = picked, dueDate = parsedDate)
      }
    }
  }

  fun buildResyncEditor(
    target: AccountItem,
    balanceCents: Long?,
    balanceText: String?,
    dueDate: LocalDate?,
    dueDateText: String?,
  ): CustomScrapeEditor {
    val meta = target.customScrape ?: CustomScrapeMetadata()
    val updatedMeta =
      meta.copy(
        balance = meta.balance?.copy(lastValueText = balanceText ?: meta.balance.lastValueText),
        dueDate = meta.dueDate?.copy(lastValueText = dueDateText ?: meta.dueDate.lastValueText),
      )
    val resolvedCents = balanceCents ?: target.balanceCents
    return CustomScrapeEditor(
      institutionName = institutionConfig.institutionName,
      accountLabel = target.accountLabel.ifBlank { target.category.displayName },
      category = target.category,
      balanceInput = String.format(Locale.US, "%.2f", resolvedCents / 100.0),
      dueDate = dueDate,
      customScrape = updatedMeta,
      selected = true,
      existingAccountId = target.id,
      existingBalanceCents = target.balanceCents,
    )
  }

  fun runAutomaticResyncCheck(attempt: Int = 0) {
    val target = existingTargetAccount ?: return
    val scrape = target.customScrape ?: return
    if (selectionStep != null) return
    val currentUrl = browserController.currentUrl
    val balanceSpec = scrape.balance
    val dueSpec = scrape.dueDate
    val onBalancePage = balanceSpec != null && CustomScrapeParser.isSameScrapePage(currentUrl, balanceSpec.pageUrl)
    val onDuePage = dueSpec != null && CustomScrapeParser.isSameScrapePage(currentUrl, dueSpec.pageUrl)
    if (!onBalancePage && !onDuePage) {
      return
    }

    val selBalance = if (onBalancePage && extractedBalanceCents == null) balanceSpec.selector else null
    val selDue = if (onDuePage && extractedDueDate == null) dueSpec.selector else null
    if (selBalance == null && selDue == null) return

    browserController.evaluateJavascript(
      CustomScrapeScripts.extractFields(selBalance, selDue)
    ) { encoded ->
      val extracted = CustomScrapeParser.parseExtractResult(encoded)
      if (extracted != null) {
        if (selBalance != null && extracted.balanceText != null) {
          val parsed = CurrencyParser.parse(extracted.balanceText)
          if (parsed != null && parsed.cents != Long.MIN_VALUE) {
            extractedBalanceCents = abs(parsed.cents)
            extractedBalanceText = extracted.balanceText
          }
        }
        if (selDue != null && extracted.dueDateText != null) {
          val parsedDate = CustomScrapeParser.parseDueDate(extracted.dueDateText)
          if (parsedDate != null) {
            extractedDueDate = parsedDate
            extractedDueDateText = extracted.dueDateText
          }
        }
      }

      val hasBalance = balanceSpec == null || extractedBalanceCents != null
      val dueLivesOnDifferentPage =
        dueSpec != null &&
          balanceSpec != null &&
          !CustomScrapeParser.isSameScrapePage(balanceSpec.pageUrl, dueSpec.pageUrl)

      if (hasBalance && dueLivesOnDifferentPage && extractedDueDate == null && !autoNavigatedToDuePage) {
        autoNavigatedToDuePage = true
        resyncPollCount = 0
        browserController.loadUrl(dueSpec.pageUrl)
        return@evaluateJavascript
      }

      val readyToPrompt =
        hasBalance && (dueSpec == null || extractedDueDate != null || (!dueLivesOnDifferentPage && attempt >= 2) || attempt >= 5)
      if (readyToPrompt && (extractedBalanceCents != null || extractedDueDate != null)) {
        clearResyncPoll()
        resyncFinished = true
        val editor =
          buildResyncEditor(
            target = target,
            balanceCents = extractedBalanceCents,
            balanceText = extractedBalanceText,
            dueDate = extractedDueDate,
            dueDateText = extractedDueDateText,
          )
        editors = listOf(editor)
        stepError = false
        stepMessage = "Found updated details for ${editor.accountLabel}. Review before syncing."
      } else if (attempt < 6) {
        clearResyncPoll()
        resyncPollCount = attempt + 1
        val runnable = Runnable { runAutomaticResyncCheck(attempt + 1) }
        resyncPollRunnable = runnable
        mainHandler.postDelayed(runnable, 900L)
      }
    }
  }

  val validSelectedCount =
    editors.count { editor ->
      editor.selected &&
        editor.institutionName.isNotBlank() &&
        parseScrapedBalance(editor.balanceInput) != null
    }

  InAppBrowserView(
    initialUrl = initialUrl,
    controller = browserController,
    onClose = onClose,
    compactWebView = editors.isNotEmpty() && selectionStep == null,
    webViewTag = "custom_scrape_webview",
    controlsTag = "custom_scrape_browser_controls",
    backTag = "custom_scrape_browser_back",
    forwardTag = "custom_scrape_browser_forward",
    reloadTag = "custom_scrape_browser_reload",
    closeTag = "custom_scrape_close",
    onConfigureWebView = { webView ->
      @SuppressLint("JavascriptInterface")
      val bridge =
        object {
          @JavascriptInterface
          fun onElementPicked(rawJson: String) {
            mainHandler.post { handlePickedElement(rawJson) }
          }
        }
      webView.addJavascriptInterface(bridge, "RavenCustomPicker")
    },
    onPageStarted = { _ ->
      clearResyncPoll()
    },
    onPageFinished = { _, _ ->
      if (selectionStep != null && !isBrowsingDuringSelection) {
        browserController.evaluateJavascript(CustomScrapeScripts.ENABLE_PICKER)
      } else if (isResyncMode && !resyncFinished && editors.isEmpty() && selectionStep == null) {
        runAutomaticResyncCheck(0)
      }
    },
    onUrlChanged = { _, _ ->
      if (selectionStep != null && !isBrowsingDuringSelection) {
        browserController.evaluateJavascript(CustomScrapeScripts.ENABLE_PICKER)
      } else if (isResyncMode && !resyncFinished && editors.isEmpty() && selectionStep == null) {
        runAutomaticResyncCheck(0)
      }
    },
    onPageError = { _ ->
      stepError = true
      stepMessage = "The page could not finish loading. Check your connection and reload."
    },
    onRenderProcessGone = {
      clearResyncPoll()
      mainHandler.removeCallbacksAndMessages(null)
    },
    onLifecyclePause = { _ ->
      clearResyncPoll()
    },
    onLifecycleResume = { _ ->
      if (selectionStep != null && !isBrowsingDuringSelection) {
        browserController.evaluateJavascript(CustomScrapeScripts.ENABLE_PICKER)
      } else if (isResyncMode && !resyncFinished && editors.isEmpty() && selectionStep == null) {
        runAutomaticResyncCheck(0)
      }
    },
    onDisposeBrowser = {
      clearResyncPoll()
      mainHandler.removeCallbacksAndMessages(null)
    },
    topBanner =
      selectionStep?.let { currentStep ->
        {
          CustomSelectionGuideBar(
            step = currentStep,
            isBrowsing = isBrowsingDuringSelection,
            statusMessage = stepMessage,
            isError = stepError,
            onToggleBrowse = {
              isBrowsingDuringSelection = !isBrowsingDuringSelection
              browserController.evaluateJavascript(
                if (isBrowsingDuringSelection) CustomScrapeScripts.DISABLE_PICKER
                else CustomScrapeScripts.ENABLE_PICKER
              )
            },
            onSkipDueDate = { finishCapturedAccount(dueElement = null, dueDate = null) },
            onCancel = ::cancelAccountSelection,
          )
        }
      },
  ) {
    if (selectionStep != null) {
      // Guided bar at top keeps the bottom area unobstructed for interacting with page elements.
    } else if (editors.isEmpty()) {
      val hintText =
        stepMessage
          ?: if (isResyncMode) {
            "Sign in to update balance and due date automatically, or set up accounts manually."
          } else {
            null
          }
      hintText?.let { message ->
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (stepError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isResyncMode && existingTargetAccount.customScrape != null) {
          OutlinedButton(
            onClick = {
              resyncFinished = false
              extractedBalanceCents = null
              extractedDueDate = null
              autoNavigatedToDuePage = false
              runAutomaticResyncCheck(0)
            },
            modifier = Modifier.weight(1f).testTag("custom_resync_scan_button"),
          ) {
            Text("Scan page")
          }
        }
        Button(
          onClick = ::startAccountSelection,
          enabled = !browserController.isLoading,
          modifier = Modifier.weight(1f).testTag("custom_setup_accounts_button"),
        ) {
          Text("Setup accounts")
        }
      }
    } else {
      Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          stepMessage?.let { message ->
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (stepError) MaterialTheme.colorScheme.error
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
                editor.dueDate?.let { "Due date ${formatDueDate(it)}" } ?: "Due date not set",
              index = index,
              tagPrefix = "custom_scrape",
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              if (isResyncMode) {
                editors = emptyList()
                resyncFinished = false
                extractedBalanceCents = null
                extractedDueDate = null
                autoNavigatedToDuePage = false
                runAutomaticResyncCheck(0)
              } else {
                startAccountSelection()
              }
            },
            modifier =
              Modifier.weight(1f)
                .testTag(if (isResyncMode) "custom_scan_again_button" else "custom_add_another_account_button"),
          ) {
            Text(if (isResyncMode) "Scan again" else "Add another")
          }
          Button(
            onClick = {
              val primaryInstitution =
                editors.firstOrNull { it.selected && it.institutionName.isNotBlank() }?.institutionName?.trim()
                  ?: institutionConfig.institutionName
              val drafts =
                editors.mapNotNull { editor ->
                  if (!editor.selected || editor.institutionName.isBlank()) return@mapNotNull null
                  val cents = parseScrapedBalance(editor.balanceInput) ?: return@mapNotNull null
                  CustomAccountDraft(
                    institutionName = editor.institutionName.trim(),
                    websiteUrl = institutionConfig.websiteUrl,
                    accountLabel = editor.accountLabel.trim(),
                    category = editor.category,
                    balanceCents = cents,
                    dueDate = editor.dueDate,
                    customScrape = editor.customScrape,
                    existingAccountId = editor.existingAccountId,
                  )
                }
              if (drafts.isNotEmpty()) {
                onSaveAccounts(primaryInstitution, drafts)
              }
            },
            enabled = validSelectedCount > 0,
            modifier = Modifier.weight(1f).testTag("custom_sync_accounts_button"),
          ) {
            Text("Sync $validSelectedCount")
          }
        }
      }
    }
  }
}

@Composable
private fun CustomSelectionGuideBar(
  step: CustomSelectionStep,
  isBrowsing: Boolean,
  statusMessage: String?,
  isError: Boolean,
  onToggleBrowse: () -> Unit,
  onSkipDueDate: () -> Unit,
  onCancel: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("custom_selection_guide_bar"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Step ${step.stepNumber} of 3",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              if (isBrowsing) "Navigate to the page, then tap Resume"
              else step.prompt,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("custom_selection_prompt_text"),
          )
        }
        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
        TextButton(
          onClick = onToggleBrowse,
          modifier = Modifier.testTag("custom_selection_browse_toggle"),
        ) {
          Text(if (isBrowsing) "Resume" else "Browse")
        }
        if (step == CustomSelectionStep.DUE_DATE) {
          TextButton(
            onClick = onSkipDueDate,
            modifier = Modifier.testTag("custom_selection_skip_due_date"),
          ) {
            Text("Skip")
          }
        }
        TextButton(
          onClick = onCancel,
          modifier = Modifier.testTag("custom_selection_cancel"),
        ) {
          Text("Cancel")
        }
      }
      statusMessage?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
        )
      }
    }
  }
}

private fun inferCustomCategory(accountLabel: String, institutionName: String): AccountCategory {
  val lower = "$accountLabel $institutionName".lowercase(Locale.ROOT)
  val brandCategory = InstitutionCatalog.matchByInstitutionName(institutionName)?.defaultCategory
  return when {
    "checking" in lower -> AccountCategory.CHECKING
    "saving" in lower || "money market" in lower || "high yield" in lower -> AccountCategory.SAVINGS
    "401" in lower || "ira" in lower || "retire" in lower || "pension" in lower || "brokerage" in lower ->
      AccountCategory.RETIREMENT
    "mortgage" in lower || "auto loan" in lower || "student" in lower || "loan" in lower || "heloc" in lower ->
      AccountCategory.LOANS_MORTGAGE
    "credit" in lower || "card" in lower || "visa" in lower || "mastercard" in lower || "amex" in lower ->
      AccountCategory.CREDIT_CARDS
    brandCategory != null -> brandCategory
    else -> AccountCategory.CHECKING
  }
}

private fun formatDueDate(date: LocalDate): String =
  date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
