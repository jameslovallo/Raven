package com.example

import com.example.data.sync.HostedLinkOutcome
import com.example.data.sync.PlaidHostedLinkOptions
import com.example.data.sync.PlaidLinkTokenGetResponse
import com.example.data.sync.PlaidLinkTokenRequest
import com.example.data.sync.PlaidLinkTokenResponse
import com.example.data.sync.parseHostedLinkOutcome
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaidHostedLinkTest {
  private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

  private fun outcome(json: String) =
    parseHostedLinkOutcome(moshi.adapter(PlaidLinkTokenGetResponse::class.java).fromJson(json)!!)

  @Test
  fun `hosted link request includes an empty hosted_link object and no android package`() {
    val json =
      moshi
        .adapter(PlaidLinkTokenRequest::class.java)
        .toJson(
          PlaidLinkTokenRequest(
            clientId = "id",
            secret = "s",
            products = listOf("transactions"),
            optionalProducts = emptyList(),
            hostedLink = PlaidHostedLinkOptions(),
          )
        )
    assertTrue(json, json.contains("\"hosted_link\":{}"))
    assertFalse(json, json.contains("android_package_name"))
  }

  @Test
  fun `sdk request has no hosted_link`() {
    val json =
      moshi
        .adapter(PlaidLinkTokenRequest::class.java)
        .toJson(
          PlaidLinkTokenRequest(
            clientId = "id",
            secret = "s",
            products = listOf("transactions"),
            optionalProducts = emptyList(),
            androidPackageName = "com.example",
          )
        )
    assertFalse(json, json.contains("hosted_link"))
    assertTrue(json, json.contains("android_package_name"))
  }

  @Test
  fun `link token response exposes hosted_link_url when present`() {
    val adapter = moshi.adapter(PlaidLinkTokenResponse::class.java)
    assertEquals(
      "https://secure.plaid.com/hl/abc",
      adapter.fromJson("""{"link_token":"link-1","hosted_link_url":"https://secure.plaid.com/hl/abc"}""")!!.hostedLinkUrl,
    )
    assertNull(adapter.fromJson("""{"link_token":"link-1"}""")!!.hostedLinkUrl)
  }

  @Test
  fun `no sessions or unfinished sessions are pending`() {
    assertEquals(HostedLinkOutcome.Pending, outcome("""{"link_sessions":[]}"""))
    assertEquals(HostedLinkOutcome.Pending, outcome("""{}"""))
    assertEquals(
      HostedLinkOutcome.Pending,
      outcome("""{"link_sessions":[{"link_session_id":"a","events":[{"event_name":"OPEN"}]}]}"""),
    )
  }

  @Test
  fun `public token is read from results and institution is returned`() {
    val result =
      outcome(
        """{"link_sessions":[{"finished_at":"2026-12-06T22:00:00Z","results":{"item_add_results":[
          {"public_token":"public-prod-1","institution":{"institution_id":"ins_10","name":"American Express"}}]}}]}"""
      )
    assertEquals(HostedLinkOutcome.Success("public-prod-1", "ins_10", "American Express"), result)
  }

  @Test
  fun `falls back to on_success when results are missing`() {
    val result =
      outcome(
        """{"link_sessions":[{"finished_at":"x","on_success":{"public_token":"public-2",
          "metadata":{"institution":{"institution_id":"ins_1","name":"Chase"}}}}]}"""
      )
    assertEquals(HostedLinkOutcome.Success("public-2", "ins_1", "Chase"), result)
  }

  @Test
  fun `finished session without a public token is an exit`() {
    assertEquals(
      HostedLinkOutcome.Exited,
      outcome("""{"link_sessions":[{"finished_at":"2026-12-06T22:00:00Z","exit_reason":"user"}]}"""),
    )
  }
}
