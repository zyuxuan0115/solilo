package cc.kate0115.solilo.data

import android.content.Context
import cc.kate0115.solilo.model.ThemePreference
import java.net.URI

object ApiEndpoints {
  const val EMULATOR_LOCAL_API = "http://10.0.2.2:8787/apps/solilo/api"
  const val PRODUCTION_API = "https://kate0115.cc/apps/solilo/api"
}

/**
 * When `web/api` runs locally with PUBLIC_API_URL=http://localhost:8787, signed media URLs point to
 * `localhost` / `127.0.0.1`. On an Android emulator or LAN phone, rewrite loopback hosts to match
 * the configured [apiBaseUrl] authority so photos uploaded on Web or Android render on both.
 */
fun rewriteMediaUrlForDevice(rawUrl: String, apiBaseUrl: String): String {
  return try {
    val mediaUri = URI(rawUrl)
    val host = mediaUri.host?.lowercase() ?: return rawUrl
    if (host != "localhost" && host != "127.0.0.1") {
      return rawUrl
    }
    val apiUri = URI(apiBaseUrl.trim())
    val targetScheme = apiUri.scheme ?: mediaUri.scheme
    val targetHost = apiUri.host ?: return rawUrl
    val targetPort = apiUri.port
    URI(
      targetScheme,
      mediaUri.userInfo,
      targetHost,
      targetPort,
      mediaUri.path,
      mediaUri.query,
      mediaUri.fragment,
    ).toString()
  } catch (_: Exception) {
    rawUrl
  }
}

fun derivePublicSiteOrigin(apiBaseUrl: String): String {
  return try {
    val uri = URI(apiBaseUrl.trim())
    val scheme = uri.scheme ?: "https"
    val host = uri.host ?: "kate0115.cc"
    if (host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1") {
      "https://kate0115.cc"
    } else if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
      "$scheme://$host:${uri.port}"
    } else {
      "$scheme://$host"
    }
  } catch (_: Exception) {
    "https://kate0115.cc"
  }
}

class AppPreferences(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("solilo_prefs", Context.MODE_PRIVATE)

  fun getApiBaseUrl(): String {
    val saved = prefs.getString(KEY_API_BASE_URL, null)?.trim()
    return if (saved.isNullOrEmpty()) ApiEndpoints.EMULATOR_LOCAL_API else saved.trimEnd('/')
  }

  fun setApiBaseUrl(url: String) {
    val normalized = url.trim().trimEnd('/')
    prefs.edit().putString(KEY_API_BASE_URL, normalized.ifEmpty { ApiEndpoints.EMULATOR_LOCAL_API }).apply()
  }

  fun getThemePreference(): ThemePreference =
    ThemePreference.fromStorage(prefs.getString(KEY_THEME, null))

  fun setThemePreference(pref: ThemePreference) {
    prefs.edit().putString(KEY_THEME, pref.storageValue).apply()
  }

  fun getSandboxJson(): String? = prefs.getString(KEY_SANDBOX_JSON, null)

  fun setSandboxJson(raw: String) {
    prefs.edit().putString(KEY_SANDBOX_JSON, raw).apply()
  }

  companion object {
    private const val KEY_API_BASE_URL = "api_base_url"
    private const val KEY_THEME = "theme_preference"
    private const val KEY_SANDBOX_JSON = "sandbox_state_v1"
  }
}
