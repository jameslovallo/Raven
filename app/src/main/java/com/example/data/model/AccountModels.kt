package com.example.data.model

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import java.util.UUID

enum class AccountCategory(
  val displayName: String,
  val sortOrder: Int,
  val isLiability: Boolean,
) {
  CHECKING("Checking", 0, false),
  SAVINGS("Savings", 1, false),
  CREDIT_CARDS("Credit Cards", 2, true),
  LOANS_MORTGAGE("Loans", 3, true),
  RETIREMENT("Retirement", 4, false),
}

enum class SyncProvider {
  MANUAL,
  PLAID,
  SIMPLEFIN,
  EXPERIAN,
  CUSTOM,
}

enum class ReminderFrequency(val displayName: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
}

data class InstitutionBrand(
  val id: String,
  val name: String,
  val shortCode: String,
  val defaultCategory: AccountCategory,
  val brandColorHex: Long,
  val accentColorHex: Long,
  val aliases: List<String> = emptyList(),
  val domain: String? = null,
)

data class LinkedConnection(
  val id: String = UUID.randomUUID().toString(),
  val provider: SyncProvider,
  val institutionId: String? = null,
  val providerInstitutionId: String? = null,
  val credential: String,
  val lastSyncedEpochMs: Long = System.currentTimeMillis(),
  /**
   * Legacy: provider account ids the user removed from Raven before accounts could be hidden. If the
   * provider returns one of these and it is not stored locally, it is re-added as a hidden account
   * (it was removed, so it must not reappear on the overview).
   */
  val excludedExternalAccountIds: List<String> = emptyList(),
  val permanentlyRemovedExternalAccountIds: List<String> = emptyList(),
)

sealed interface InstitutionDestination {
  data object None : InstitutionDestination

  data class App(val packageName: String) : InstitutionDestination

  data class Website(val url: String) : InstitutionDestination
}

data class InstitutionItem(
  val id: String,
  val name: String,
  val logoBase64: String? = null,
  val logoUrl: String? = null,
  val logoAssetName: String? = null,
  val destination: InstitutionDestination = InstitutionDestination.None,
)

/** A provider adapter's account data plus its institution metadata before persistence. */
data class ProviderAccountRecord(
  val account: AccountItem,
  val institution: InstitutionItem,
)

data class ScrapedFieldSpec(
  val pageUrl: String,
  val selector: String,
  val lastValueText: String? = null,
)

data class CustomScrapeMetadata(
  val label: ScrapedFieldSpec? = null,
  val balance: ScrapedFieldSpec? = null,
  val dueDate: ScrapedFieldSpec? = null,
)

data class AccountItem(
  val id: String = UUID.randomUUID().toString(),
  val institutionId: String,
  val accountLabel: String = "",
  val category: AccountCategory,
  val balanceCents: Long,
  val currency: String = "USD",
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
  /** Source-reported date, kept separate from Raven's own balance update timestamp. */
  val sourceReportedAtEpochMs: Long? = null,
  val provider: SyncProvider = SyncProvider.MANUAL,
  val connectionId: String? = null,
  val externalAccountId: String? = null,
  /** Hidden accounts stay in Raven (and keep syncing) but are left out of the overview and totals. */
  val isHidden: Boolean = false,
  /** Legacy day of month (1-31) to be reminded to check the balance, or null. */
  val paymentDayOfMonth: Int? = null,
  /** Anchor date (ISO YYYY-MM-DD) for balance review reminders. */
  val reminderAnchorDate: String? = null,
  /** Cadence (Daily, Weekly, Monthly) for balance review reminders. */
  val reminderFrequency: ReminderFrequency? = null,
  /** Per-field website scraping selectors and source page URLs for custom-scraped accounts. */
  val customScrape: CustomScrapeMetadata? = null,
)

fun customInstitutionId(institutionName: String): String {
  val slug =
    institutionName.lowercase(Locale.ROOT)
      .replace(Regex("[^a-z0-9]+"), "-")
      .trim('-')
      .take(50)
  return "custom-${slug.ifBlank { "institution" }}"
}

fun canonicalInstitutionId(institutionName: String): String =
  InstitutionCatalog.matchByInstitutionName(institutionName)?.id ?: customInstitutionId(institutionName)

data class CategoryGroup(
  val category: AccountCategory,
  val accounts: List<AccountItem>,
  val categorySumCents: Long,
)

/**
 * The four dashboard views shown in the summary grid and pager. Checking and savings share a single
 * Banking view while remaining distinct account categories underneath.
 */
enum class DashboardSection(
  val displayName: String,
  val shortDisplayName: String,
  val categories: List<AccountCategory>,
) {
  BANKING("Banking", "Banking", listOf(AccountCategory.CHECKING, AccountCategory.SAVINGS)),
  RETIREMENT("Retirement", "Retirement", listOf(AccountCategory.RETIREMENT)),
  CREDIT_CARDS("Credit Cards", "Credit Cards", listOf(AccountCategory.CREDIT_CARDS)),
  LOANS_MORTGAGE("Loans", "Loans", listOf(AccountCategory.LOANS_MORTGAGE)),
  ;

  fun totalCents(groupsByCategory: Map<AccountCategory, CategoryGroup>): Long =
    categories.sumOf { groupsByCategory[it]?.categorySumCents ?: 0L }
}

data class SyncMetadata(
  val localFolderUri: String? = null,
  val localFolderName: String? = null,
  val driveAuthorized: Boolean = false,
  val driveFileId: String? = null,
  val lastSyncedEpochMs: Long? = null,
  val hasPassphrase: Boolean = false,
)

object InstitutionCatalog {
  val institutions: List<InstitutionBrand> =
    listOf(
      // Credit Unions & Checking
      InstitutionBrand(
        id = "msufcu",
        name = "MSU Federal Credit Union",
        shortCode = "MSU",
        defaultCategory = AccountCategory.CHECKING,
        brandColorHex = 0xFF18453B,
        accentColorHex = 0xFFFFFFFF,
        aliases = listOf("michigan state", "msufcu", "msu federal"),
        domain = "msufcu.org",
      ),
      InstitutionBrand(
        id = "lake_trust",
        name = "Lake Trust Credit Union",
        shortCode = "LT",
        defaultCategory = AccountCategory.CHECKING,
        brandColorHex = 0xFF006B77,
        accentColorHex = 0xFFA6E3E9,
        aliases = listOf("lake trust", "laketrust", "lake trust credit"),
        domain = "laketrust.org",
      ),
      InstitutionBrand(
        id = "independent_bank",
        name = "Independent Bank",
        shortCode = "IB",
        defaultCategory = AccountCategory.CHECKING,
        brandColorHex = 0xFF00563F,
        accentColorHex = 0xFFFFFFFF,
        aliases = listOf("independent bank", "independentbank"),
        domain = "independentbank.com",
      ),
      InstitutionBrand("chase", "Chase", "CH", AccountCategory.CHECKING, 0xFF117ACA, 0xFFFFFFFF, domain = "chase.com"),
      InstitutionBrand(
        "bofa",
        "Bank of America",
        "BA",
        AccountCategory.CHECKING,
        0xFF012169,
        0xFFE31837,
        aliases = listOf("bank of america", "bofa"),
        domain = "bankofamerica.com",
      ),
      InstitutionBrand(
        "wells_fargo",
        "Wells Fargo",
        "WF",
        AccountCategory.CHECKING,
        0xFFD71E28,
        0xFFFFCD41,
        domain = "wellsfargo.com",
      ),
      InstitutionBrand("citi", "Citibank", "CT", AccountCategory.CHECKING, 0xFF003B70, 0xFFEE1C25, domain = "citi.com"),
      InstitutionBrand(
        "us_bank",
        "U.S. Bank",
        "US",
        AccountCategory.CHECKING,
        0xFF0C2074,
        0xFFD62B1F,
        aliases = listOf("u.s. bank", "us bank", "usbank"),
        domain = "usbank.com",
      ),

      // Savings
      InstitutionBrand("ally", "Ally Bank", "AL", AccountCategory.SAVINGS, 0xFF5D2170, 0xFFFFFFFF, domain = "ally.com"),
      InstitutionBrand("marcus", "Marcus", "MG", AccountCategory.SAVINGS, 0xFF1A1F2B, 0xFF7FA3D6, domain = "marcus.com"),
      InstitutionBrand("sofi", "SoFi", "SF", AccountCategory.SAVINGS, 0xFF00A2C7, 0xFFFFFFFF, domain = "sofi.com"),
      InstitutionBrand(
        "wealthfront_cash",
        "Wealthfront",
        "WF",
        AccountCategory.SAVINGS,
        0xFF4840BB,
        0xFFFFFFFF,
        domain = "wealthfront.com",
      ),

      // Credit Cards
      InstitutionBrand(
        id = "aaa_us_bank",
        name = "AAA Daily Advantage (U.S. Bank)",
        shortCode = "AAA",
        defaultCategory = AccountCategory.CREDIT_CARDS,
        brandColorHex = 0xFFC8102E,
        accentColorHex = 0xFFFFFFFF,
        aliases = listOf("aaa", "aaa credit card", "aaa daily", "aaa travel", "acg aaa"),
        domain = "usbank.com",
      ),
      InstitutionBrand(
        "amex",
        "American Express",
        "AX",
        AccountCategory.CREDIT_CARDS,
        0xFF006FCF,
        0xFFFFFFFF,
        aliases = listOf("amex", "american express"),
        domain = "americanexpress.com",
      ),
      InstitutionBrand(
        "capital_one",
        "Capital One",
        "C1",
        AccountCategory.CREDIT_CARDS,
        0xFF004977,
        0xFFD03027,
        domain = "capitalone.com",
      ),
      InstitutionBrand(
        "discover",
        "Discover",
        "DC",
        AccountCategory.CREDIT_CARDS,
        0xFF23232F,
        0xFFFF6000,
        domain = "discover.com",
      ),
      InstitutionBrand(
        "apple_card",
        "Apple Card",
        "AC",
        AccountCategory.CREDIT_CARDS,
        0xFF2C2C2E,
        0xFFF5F5F7,
        domain = "apple.com",
      ),
      InstitutionBrand("bilt", "Bilt Rewards", "BL", AccountCategory.CREDIT_CARDS, 0xFF111111, 0xFFE5E5EA, domain = "biltrewards.com"),

      // Student Loans & Mortgage
      InstitutionBrand(
        id = "aidvantage",
        name = "Aidvantage",
        shortCode = "AV",
        defaultCategory = AccountCategory.LOANS_MORTGAGE,
        brandColorHex = 0xFF0B3A63,
        accentColorHex = 0xFF4FD1C5,
        aliases = listOf("aidvantage"),
        domain = "aidvantage.com",
      ),
      InstitutionBrand(
        id = "uas",
        name = "UAS (University Accounting Service)",
        shortCode = "UAS",
        defaultCategory = AccountCategory.LOANS_MORTGAGE,
        brandColorHex = 0xFF2C3E6E,
        accentColorHex = 0xFFE2E8F0,
        aliases = listOf("uas", "university accounting"),
        domain = "uaservice.com",
      ),
      InstitutionBrand(
        id = "onity_mortgage",
        name = "Onity Mortgage",
        shortCode = "ON",
        defaultCategory = AccountCategory.LOANS_MORTGAGE,
        brandColorHex = 0xFF173F6F,
        accentColorHex = 0xFF4ECDC4,
        aliases = listOf("onity", "phh mortgage", "ocwen"),
        domain = "onitygroup.com",
      ),
      InstitutionBrand(
        id = "mohela",
        name = "MOHELA",
        shortCode = "MH",
        defaultCategory = AccountCategory.LOANS_MORTGAGE,
        brandColorHex = 0xFF1E4D7B,
        accentColorHex = 0xFFFFFFFF,
        aliases = listOf("mohela"),
        domain = "mohela.com",
      ),
      InstitutionBrand(
        id = "nelnet",
        name = "Nelnet",
        shortCode = "NN",
        defaultCategory = AccountCategory.LOANS_MORTGAGE,
        brandColorHex = 0xFF1B5E20,
        accentColorHex = 0xFFA5D6A7,
        aliases = listOf("nelnet"),
        domain = "nelnet.com",
      ),

      // Retirement & Long-Term Savings
      InstitutionBrand(
        id = "empower",
        name = "Empower Retirement",
        shortCode = "EM",
        defaultCategory = AccountCategory.RETIREMENT,
        brandColorHex = 0xFF004785,
        accentColorHex = 0xFF00B5E2,
        aliases = listOf("empower", "personal capital"),
        domain = "empower.com",
      ),
      InstitutionBrand("vanguard", "Vanguard", "VG", AccountCategory.RETIREMENT, 0xFF96151D, 0xFFFFFFFF, domain = "vanguard.com"),
      InstitutionBrand("fidelity", "Fidelity", "FD", AccountCategory.RETIREMENT, 0xFF367C2B, 0xFFFFFFFF, domain = "fidelity.com"),
      InstitutionBrand(
        "schwab",
        "Charles Schwab",
        "CS",
        AccountCategory.RETIREMENT,
        0xFF00A0DF,
        0xFFFFFFFF,
        aliases = listOf("schwab", "charles schwab"),
        domain = "schwab.com",
      ),
      InstitutionBrand("tiaa", "TIAA", "TI", AccountCategory.RETIREMENT, 0xFF005596, 0xFF8CC63F, domain = "tiaa.org"),
      InstitutionBrand("betterment", "Betterment", "BM", AccountCategory.RETIREMENT, 0xFF1E50D0, 0xFF66B2FF, domain = "betterment.com"),
      InstitutionBrand("merrill", "Merrill Edge", "ML", AccountCategory.RETIREMENT, 0xFF00539B, 0xFFE31837, domain = "ml.com"),
      InstitutionBrand("trowe", "T. Rowe Price", "TR", AccountCategory.RETIREMENT, 0xFF003E7E, 0xFF00A3E0, domain = "troweprice.com"),
    )

  fun findById(id: String): InstitutionBrand? = institutions.firstOrNull { it.id == id }

  fun matchByInstitutionName(name: String): InstitutionBrand? {
    val normalized = name.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
    if (normalized.isEmpty()) return null
    val compactQuery = normalized.filter { it.isLetterOrDigit() }

    return institutions
      .mapNotNull { brand ->
        val score = matchScore(normalized, compactQuery, brand)
        if (score > 0) brand to score else null
      }
      .maxByOrNull { it.second }
      ?.first
  }

  private fun matchScore(
    normalizedQuery: String,
    compactQuery: String,
    brand: InstitutionBrand,
  ): Int {
    val brandLower = brand.name.lowercase(Locale.US)
    val candidates = (listOf(brandLower) + brand.aliases.map { it.lowercase(Locale.US) }).distinct()

    if (candidates.any { it == normalizedQuery }) return 100_000
    val brandCompact = brandLower.filter { it.isLetterOrDigit() }
    if (compactQuery.length >= 5 && compactQuery == brandCompact) return 90_000

    var best = 0
    if (normalizedQuery.length >= 3 && brandLower.contains(normalizedQuery)) {
      best = maxOf(best, 20_000 + normalizedQuery.length)
    }

    for (candidate in candidates) {
      if (containsBoundaryTerm(normalizedQuery, candidate)) {
        best = maxOf(best, 1_000 + candidate.length * 100)
      }
      val candidateCompact = candidate.filter { it.isLetterOrDigit() }
      if (candidateCompact.length >= 6 && compactQuery.contains(candidateCompact)) {
        best = maxOf(best, 800 + candidateCompact.length * 100)
      }
    }

    // Co-branded products (e.g. "AAA Daily Advantage (U.S. Bank)") should outrank generic parent banks
    // when both the product brand and parent bank appear in an Experian string like "US BANK/ACG AAA".
    if (best > 0 && brandLower.contains("(")) {
      val parentPart = brandLower.substringAfter("(").substringBefore(")").trim()
      val parentCompact = parentPart.filter { it.isLetterOrDigit() }
      if (
        (parentPart.length >= 4 && containsBoundaryTerm(normalizedQuery, parentPart)) ||
          (parentCompact.length >= 6 && compactQuery.contains(parentCompact))
      ) {
        best += 5_000
      }
    }
    return best
  }

  private fun containsBoundaryTerm(haystack: String, needle: String): Boolean {
    if (needle.isEmpty()) return false
    var index = haystack.indexOf(needle)
    while (index >= 0) {
      val beforeOk = index == 0 || !haystack[index - 1].isLetterOrDigit()
      val afterIdx = index + needle.length
      val afterOk = afterIdx >= haystack.length || !haystack[afterIdx].isLetterOrDigit()
      if (beforeOk && afterOk) return true
      index = haystack.indexOf(needle, index + 1)
    }
    return false
  }
}

fun institutionIconUrl(domainOrUrl: String?): String? {
  val raw = domainOrUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
  val host =
    raw
      .removePrefix("https://")
      .removePrefix("http://")
      .substringBefore('/')
      .substringBefore('?')
      .trim()
      .lowercase(Locale.US)
  if (host.isEmpty() || !host.contains('.')) return null
  return "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://$host&size=256"
}

fun formatCurrencyCents(
  cents: Long,
  currencyCode: String = "USD",
  showNegativeSign: Boolean = false,
  wholeDollars: Boolean = false,
): String {
  val format = NumberFormat.getCurrencyInstance(Locale.US)
  runCatching { format.currency = Currency.getInstance(currencyCode) }
  if (wholeDollars) {
    format.maximumFractionDigits = 0
    format.minimumFractionDigits = 0
  }
  val absoluteDollars =
    if (wholeDollars) {
      kotlin.math.round(kotlin.math.abs(cents) / 100.0)
    } else {
      kotlin.math.abs(cents) / 100.0
    }
  val formatted = format.format(absoluteDollars)
  return when {
    cents < 0 || (showNegativeSign && cents > 0) -> "-$formatted"
    else -> formatted
  }
}

fun formatCompactCurrencyCents(cents: Long): String {
  if (cents == 0L) return "$0"
  val sign = if (cents < 0) "-" else ""
  val absCents = kotlin.math.abs(cents)
  val absDollars = absCents / 100.0
  return when {
    absCents < 10_000L && absCents % 100L != 0L ->
      String.format(Locale.US, "%s$%.2f", sign, absDollars)
    absCents < 100_000L ->
      String.format(Locale.US, "%s$%.0f", sign, absDollars)
    absCents < 1_000_000L ->
      String.format(Locale.US, "%s$%,d", sign, kotlin.math.round(absDollars).toLong())
    absCents < 10_000_000L -> {
      val k = absDollars / 1_000.0
      val text = String.format(Locale.US, "%.1f", k).removeSuffix(".0")
      "${sign}$${text}k"
    }
    absCents < 100_000_000L ->
      String.format(Locale.US, "%s$%.0fk", sign, absDollars / 1_000.0)
    else -> {
      val m = absDollars / 1_000_000.0
      val text = String.format(Locale.US, "%.1f", m).removeSuffix(".0")
      "${sign}$${text}M"
    }
  }
}

/** Accounts shown on the overview. Hidden accounts are excluded from lists, category sums and totals. */
fun List<AccountItem>.visibleOnly(): List<AccountItem> = filterNot { it.isHidden }

fun computeTotalAssetsCents(accounts: List<AccountItem>): Long {
  return accounts
    .filterNot { it.category.isLiability }
    .sumOf { kotlin.math.abs(it.balanceCents) }
}

fun computeTotalDebtsCents(accounts: List<AccountItem>): Long {
  return accounts
    .filter { it.category.isLiability }
    .sumOf { kotlin.math.abs(it.balanceCents) }
}

fun computeNetBalanceCents(accounts: List<AccountItem>): Long {
  return computeTotalAssetsCents(accounts) - computeTotalDebtsCents(accounts)
}

fun groupAccountsByCategory(accounts: List<AccountItem>): List<CategoryGroup> {
  return accounts
    .groupBy { it.category }
    .entries
    .sortedBy { it.key.sortOrder }
    .map { (category, items) ->
      val sum =
        items.sumOf { item ->
          if (category.isLiability) -kotlin.math.abs(item.balanceCents) else item.balanceCents
        }
      CategoryGroup(
        category = category,
        accounts = items.sortedByDescending { kotlin.math.abs(it.balanceCents) },
        categorySumCents = sum,
      )
    }
}
