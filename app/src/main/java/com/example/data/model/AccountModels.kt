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
  RETIREMENT("Retirement", 3, false),
}

data class InstitutionBrand(
  val id: String,
  val name: String,
  val shortCode: String,
  val defaultCategory: AccountCategory,
  val brandColorHex: Long,
  val accentColorHex: Long,
)

data class AccountItem(
  val id: String = UUID.randomUUID().toString(),
  val institutionId: String,
  val institutionName: String,
  val accountLabel: String = "",
  val category: AccountCategory,
  val balanceCents: Long,
  val currency: String = "USD",
  val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

data class CategoryGroup(
  val category: AccountCategory,
  val accounts: List<AccountItem>,
  val categorySumCents: Long,
)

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
      // Checking & Everyday Banking
      InstitutionBrand("chase", "Chase", "CH", AccountCategory.CHECKING, 0xFF117ACA, 0xFFFFFFFF),
      InstitutionBrand("bofa", "Bank of America", "BA", AccountCategory.CHECKING, 0xFF012169, 0xFFE31837),
      InstitutionBrand("wells_fargo", "Wells Fargo", "WF", AccountCategory.CHECKING, 0xFFD71E28, 0xFFFFCD41),
      InstitutionBrand("citi", "Citibank", "CT", AccountCategory.CHECKING, 0xFF003B70, 0xFFEE1C25),
      InstitutionBrand("us_bank", "U.S. Bank", "US", AccountCategory.CHECKING, 0xFF0C2074, 0xFFD62B1F),

      // Savings & Cash Management
      InstitutionBrand("ally", "Ally Bank", "AL", AccountCategory.SAVINGS, 0xFF5D2170, 0xFFFFFFFF),
      InstitutionBrand("marcus", "Marcus", "MG", AccountCategory.SAVINGS, 0xFF1A1F2B, 0xFF7FA3D6),
      InstitutionBrand("sofi", "SoFi", "SF", AccountCategory.SAVINGS, 0xFF00A2C7, 0xFFFFFFFF),
      InstitutionBrand("wealthfront_cash", "Wealthfront Cash", "WF", AccountCategory.SAVINGS, 0xFF4840BB, 0xFFFFFFFF),

      // Credit Cards
      InstitutionBrand("amex", "American Express", "AX", AccountCategory.CREDIT_CARDS, 0xFF006FCF, 0xFFFFFFFF),
      InstitutionBrand("capital_one", "Capital One", "C1", AccountCategory.CREDIT_CARDS, 0xFF004977, 0xFFD03027),
      InstitutionBrand("discover", "Discover", "DC", AccountCategory.CREDIT_CARDS, 0xFF23232F, 0xFFFF6000),
      InstitutionBrand("apple_card", "Apple Card", "AC", AccountCategory.CREDIT_CARDS, 0xFF2C2C2E, 0xFFF5F5F7),
      InstitutionBrand("bilt", "Bilt Rewards", "BL", AccountCategory.CREDIT_CARDS, 0xFF111111, 0xFFE5E5EA),
      InstitutionBrand("barclays", "Barclays", "BC", AccountCategory.CREDIT_CARDS, 0xFF00AEEF, 0xFFFFFFFF),

      // Retirement & Long-Term Savings
      InstitutionBrand("vanguard", "Vanguard", "VG", AccountCategory.RETIREMENT, 0xFF96151D, 0xFFFFFFFF),
      InstitutionBrand("fidelity", "Fidelity", "FD", AccountCategory.RETIREMENT, 0xFF367C2B, 0xFFFFFFFF),
      InstitutionBrand("schwab", "Charles Schwab", "CS", AccountCategory.RETIREMENT, 0xFF00A0DF, 0xFFFFFFFF),
      InstitutionBrand("empower", "Empower", "EM", AccountCategory.RETIREMENT, 0xFF004785, 0xFF00B5E2),
      InstitutionBrand("tiaa", "TIAA", "TI", AccountCategory.RETIREMENT, 0xFF005596, 0xFF8CC63F),
      InstitutionBrand("betterment", "Betterment", "BM", AccountCategory.RETIREMENT, 0xFF1E50D0, 0xFF66B2FF),
      InstitutionBrand("merrill", "Merrill Edge", "ML", AccountCategory.RETIREMENT, 0xFF00539B, 0xFFE31837),
      InstitutionBrand("trowe", "T. Rowe Price", "TR", AccountCategory.RETIREMENT, 0xFF003E7E, 0xFF00A3E0),
    )

  fun findById(id: String): InstitutionBrand? = institutions.firstOrNull { it.id == id }
}

fun formatCurrencyCents(
  cents: Long,
  currencyCode: String = "USD",
  showNegativeSign: Boolean = false,
): String {
  val format = NumberFormat.getCurrencyInstance(Locale.US)
  runCatching { format.currency = Currency.getInstance(currencyCode) }
  val absoluteDollars = kotlin.math.abs(cents) / 100.0
  val formatted = format.format(absoluteDollars)
  return when {
    cents < 0 || (showNegativeSign && cents > 0) -> "-$formatted"
    else -> formatted
  }
}

fun computeNetBalanceCents(accounts: List<AccountItem>): Long {
  return accounts.sumOf { item ->
    if (item.category.isLiability) -kotlin.math.abs(item.balanceCents) else item.balanceCents
  }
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
