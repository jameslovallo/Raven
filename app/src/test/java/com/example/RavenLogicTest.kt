package com.example

import com.example.data.model.AccountCategory
import com.example.data.model.AccountItem
import com.example.data.model.computeNetBalanceCents
import com.example.data.model.formatCurrencyCents
import com.example.data.model.groupAccountsByCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class RavenLogicTest {

  @Test
  fun `net balance subtracts credit card liabilities from asset totals`() {
    val accounts =
      listOf(
        AccountItem(
          id = "a1",
          institutionId = "chase",
          institutionName = "Chase",
          category = AccountCategory.CHECKING,
          balanceCents = 500_000L,
        ),
        AccountItem(
          id = "a2",
          institutionId = "ally",
          institutionName = "Ally Bank",
          category = AccountCategory.SAVINGS,
          balanceCents = 1_200_000L,
        ),
        AccountItem(
          id = "a3",
          institutionId = "amex",
          institutionName = "American Express",
          category = AccountCategory.CREDIT_CARDS,
          balanceCents = 150_000L,
        ),
        AccountItem(
          id = "a4",
          institutionId = "vanguard",
          institutionName = "Vanguard",
          category = AccountCategory.RETIREMENT,
          balanceCents = 4_000_000L,
        ),
      )

    assertEquals(5_550_000L, computeNetBalanceCents(accounts))

    val grouped = groupAccountsByCategory(accounts)
    assertEquals(4, grouped.size)
    assertEquals(AccountCategory.CHECKING, grouped[0].category)
    assertEquals(500_000L, grouped[0].categorySumCents)
    assertEquals(AccountCategory.CREDIT_CARDS, grouped[2].category)
    assertEquals(-150_000L, grouped[2].categorySumCents)
    assertEquals("-$1,500.00", formatCurrencyCents(grouped[2].categorySumCents))
  }
}
