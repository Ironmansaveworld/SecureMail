package com.example.securemail.data

import android.content.Context
import android.content.SharedPreferences
import com.example.securemail.core.SecureMailException
import com.example.securemail.net.RelayConfig

/**
 * Non-secret relay connection settings. The broker address is deliberately separate from
 * the encrypted vault: it is only a transport hint and never contains mail or keys.
 */
class RelaySettingsStore(
  private val preferences: SharedPreferences,
) {
  constructor(context: Context) : this(
    context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
  )

  fun load(): RelayConfig {
    val host = preferences.getString(KEY_HOST, null) ?: RelayConfig.DEFAULT_HOST
    val port = preferences.getInt(KEY_PORT, RelayConfig.DEFAULT_PORT)
    val tls = preferences.getBoolean(KEY_TLS, RelayConfig.DEFAULT_TLS)
    return runCatching { RelayConfig(host, port, tls).validated() }.getOrElse { RelayConfig() }
  }

  fun save(config: RelayConfig) {
    val safe = config.validated()
    val written = preferences.edit()
      .putString(KEY_HOST, safe.host)
      .putInt(KEY_PORT, safe.port)
      .putBoolean(KEY_TLS, safe.tls)
      .commit()
    if (!written) throw SecureMailException("中继设置保存失败")
  }

  companion object {
    const val PREFERENCES_NAME = "securemail_relay"
    const val KEY_HOST = "host"
    const val KEY_PORT = "port"
    const val KEY_TLS = "tls"
  }
}
