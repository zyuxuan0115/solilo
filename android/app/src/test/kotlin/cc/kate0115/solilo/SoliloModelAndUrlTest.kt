package cc.kate0115.solilo

import cc.kate0115.solilo.data.ApiEndpoints
import cc.kate0115.solilo.data.rewriteMediaUrlForDevice
import cc.kate0115.solilo.model.DeliveryStatus
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.Post
import cc.kate0115.solilo.model.SoliloVisibility
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SoliloModelAndUrlTest {
  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun rewritesLocalhostMediaUrlToEmulatorHost() {
    val raw = "http://localhost:8787/apps/solilo/api/media/med_123.jpg?u=uid_1&sig=abcd"
    val rewritten = rewriteMediaUrlForDevice(raw, ApiEndpoints.EMULATOR_LOCAL_API)
    assertEquals(
      "http://10.0.2.2:8787/apps/solilo/api/media/med_123.jpg?u=uid_1&sig=abcd",
      rewritten,
    )
  }

  @Test
  fun preservesProductionMediaUrlUnchanged() {
    val prod = "https://kate0115.cc/apps/solilo/api/media/med_123.jpg?u=uid_1&sig=abcd"
    assertEquals(prod, rewriteMediaUrlForDevice(prod, ApiEndpoints.PRODUCTION_API))
  }

  @Test
  fun parsesBackendPostJsonContract() {
    val payload = """
      {
        "id": "pst_abc",
        "content": "与 Web 共用同一账号的时间线",
        "contentWarning": null,
        "visibility": "public",
        "fediverseVisibility": "public",
        "media": [],
        "deliveries": [
          {
            "accountId": "misskey_misskey.io_1",
            "platform": "misskey",
            "acct": "@kate@misskey.io",
            "status": "failed",
            "remotePostId": null,
            "remoteUrl": null,
            "error": "无法连接到实例服务器",
            "deliveredAt": null
          }
        ],
        "createdAt": "2026-11-25T20:00:00.000Z",
        "updatedAt": "2026-11-25T20:00:00.000Z"
      }
    """.trimIndent()

    val parsed = json.decodeFromString<Post>(payload)
    assertEquals("pst_abc", parsed.id)
    assertEquals(SoliloVisibility.PUBLIC, parsed.visibility)
    assertEquals(1, parsed.deliveries.size)
    assertEquals(FediversePlatform.MISSKEY, parsed.deliveries[0].platform)
    assertEquals(DeliveryStatus.FAILED, parsed.deliveries[0].status)
  }
}
