package com.example

import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.DashboardSection
import com.example.data.model.InstitutionCatalog
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.computeTotalAssetsCents
import com.example.data.model.computeTotalDebtsCents
import com.example.data.model.formatCompactCurrencyCents
import com.example.data.model.formatCurrencyCents
import com.example.data.model.groupAccountsByCategory
import com.example.data.model.institutionIconUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RavenLogicTest {

  @Test
  fun `net balance subtracts credit cards and loans from assets`() {
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "msufcu",
          institutionName = "MSU Federal Credit Union",
          category = AccountCategory.CHECKING,
          balanceCents = 500_000L,
        ),
        AccountItem(
          id = "a2",
          institutionId = "aaa_us_bank",
          institutionName = "AAA Daily Advantage (U.S. Bank)",
          category = AccountCategory.CREDIT_CARDS,
          balanceCents = 150_000L,
        ),
        AccountItem(
          id = "a3",
          institutionId = "onity_mortgage",
          institutionName = "Onity Mortgage",
          category = AccountCategory.LOANS_MORTGAGE,
          balanceCents = 2_000_000L,
        ),
        AccountItem(
          id = "a4",
          institutionId = "empower",
          institutionName = "Empower Retirement",
          category = AccountCategory.RETIREMENT,
          balanceCents = 4_000_000L,
        ),
      )

    assertEquals(4_500_000L, computeTotalAssetsCents(accounts))
    assertEquals(2_150_000L, computeTotalDebtsCents(accounts))
    assertEquals(2_350_000L, computeNetBalanceCents(accounts))

    val grouped = groupAccountsByCategory(accounts)
    assertEquals(4, grouped.size)
    assertEquals(AccountCategory.LOANS_MORTGAGE, grouped[2].category)
    assertEquals(-2_000_000L, grouped[2].categorySumCents)
    assertEquals("-$20,000.00", formatCurrencyCents(grouped[2].categorySumCents))
  }

  @Test
  fun `dashboard sections combine checking and savings into banking`() {
    val accounts =
      listOf(
        AccountItem(
          id = "banking-checking",
          institutionId = "msufcu",
          institutionName = "MSU Federal Credit Union",
          category = AccountCategory.CHECKING,
          balanceCents = 500_000L,
        ),
        AccountItem(
          id = "banking-savings",
          institutionId = "ally",
          institutionName = "Ally Bank",
          category = AccountCategory.SAVINGS,
          balanceCents = 250_000L,
        ),
        AccountItem(
          id = "retirement",
          institutionId = "empower",
          institutionName = "Empower Retirement",
          category = AccountCategory.RETIREMENT,
          balanceCents = 4_000_000L,
        ),
      )
    val groups = groupAccountsByCategory(accounts).associateBy { it.category }

    assertEquals(
      listOf(AccountCategory.CHECKING, AccountCategory.SAVINGS),
      DashboardSection.BANKING.categories,
    )
    assertEquals(750_000L, DashboardSection.BANKING.totalCents(groups))
    assertEquals(4_000_000L, DashboardSection.RETIREMENT.totalCents(groups))
    assertEquals(
      listOf(
        DashboardSection.BANKING,
        DashboardSection.RETIREMENT,
        DashboardSection.CREDIT_CARDS,
        DashboardSection.LOANS_MORTGAGE,
      ),
      DashboardSection.entries,
    )
  }

  @Test
  fun `institution catalog matches requested credit unions, loan servicers, and retirement firms`() {
    assertEquals("msufcu", InstitutionCatalog.matchByInstitutionName("Michigan State University FCU")?.id)
    assertEquals("empower", InstitutionCatalog.matchByInstitutionName("Empower Retirement")?.id)
    assertEquals("aidvantage", InstitutionCatalog.matchByInstitutionName("Aidvantage Student Loans")?.id)
    assertEquals("lake_trust", InstitutionCatalog.matchByInstitutionName("Lake Trust Credit Union")?.id)
    assertEquals("uas", InstitutionCatalog.matchByInstitutionName("University Accounting Service")?.id)
    assertEquals("aaa_us_bank", InstitutionCatalog.matchByInstitutionName("AAA Daily Advantage")?.id)
    assertEquals("onity_mortgage", InstitutionCatalog.matchByInstitutionName("Onity Mortgage")?.id)
  }

  @Test
  fun `compact currency formatting fits capsule bottom nav across scales`() {
    assertEquals("$0", formatCompactCurrencyCents(0L))
    assertEquals("$42.50", formatCompactCurrencyCents(4_250L))
    assertEquals("$450", formatCompactCurrencyCents(45_000L))
    assertEquals("$4,250", formatCompactCurrencyCents(425_000L))
    assertEquals("$12.5k", formatCompactCurrencyCents(1_250_000L))
    assertEquals("-$142k", formatCompactCurrencyCents(-14_200_000L))
    assertEquals("$1.2M", formatCompactCurrencyCents(120_000_000L))
  }

  @Test
  fun `institutionIconUrl normalizes domains and homepage URLs`() {
    assertEquals(
      "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://www.msufcu.org&size=128",
      institutionIconUrl("https://www.msufcu.org/personal/checking"),
    )
    assertEquals(
      "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://empower.com&size=128",
      institutionIconUrl("empower.com"),
    )
    assertNull(institutionIconUrl("   "))
    assertNull(institutionIconUrl(null))
  }
}
