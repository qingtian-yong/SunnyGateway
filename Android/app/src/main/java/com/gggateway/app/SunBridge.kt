// QingTian integration, 2026-12-15. AGPL-3.0.
package com.gggateway.app

import android.content.Context
import android.content.Intent
import com.gggateway.gateway.Catalog
import com.gggateway.gateway.SunnyCatalog
import com.gggateway.gateway.GatewayPhase
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/** All start/stop calls are serialized on the gateway worker, never on the UI thread. */
object SunBridge {
    @Volatile private var count = 0
    @Volatile private var running: BridgeRuntime? = null
    @Volatile private var message = ""

    private fun enabled(c: Context) = c.getSharedPreferences("gateway", 0).getBoolean("google", false)
    private fun runtime(c: Context) = (c.applicationContext as BridgeApplication).runtime
    private fun signedIn(r: BridgeRuntime) = r.state.snapshot.accounts.any { it.enabled && it.signedIn && !it.loginRequired }

    @JvmStatic fun levels(model: String) =
        if (SunnyCatalog.hasEffort(model)) Catalog.fallbackThinkingLevels(model).map { it.lowercase() }
        else emptyList()

    @JvmStatic fun open(c: Context) {
        c.getSharedPreferences("gateway", 0).edit().putBoolean("google", true).apply()
        c.startActivity(Intent(c, MainActivity::class.java))
    }

    @JvmStatic fun status(c: Context): String {
        if (!enabled(c)) return "登录 Google"
        val r = runtime(c)
        if (!signedIn(r)) return "登录 Google"
        if (message.isNotEmpty()) return message
        if (r.gateway.phase.value != GatewayPhase.RUNNING) return "已登录 · 待启动"
        return "PG · $count 个模型"
    }

    @JvmStatic fun start(c: Context): String {
        message = ""
        if (!enabled(c)) return ""
        return try {
            val r = runtime(c)
            runBlocking { withTimeout(20000) { r.awaitInitialization() } }
            if (!signedIn(r)) return ""
            val cfg = r.state.snapshot.config
            check(!cfg.allowLan && !cfg.cloudflareTunnelEnabled && cfg.apiKey.isNotBlank())
            running = r
            runBlocking {
                withTimeout(20000) {
                    check(r.webViewSupportIssue.value == null)
                    r.signers.start()
                    r.gateway.start()
                    check(r.gateway.phase.value == GatewayPhase.RUNNING)
                    r.serviceRequested.value = true
                }
            }
            val port = requireNotNull(r.gateway.boundPort)
            val catalog = Catalog.merge(r.state.snapshot.accounts)
            val routes = SunnyCatalog.routes(catalog)
            count = catalog.entries.count { it.accountIds.isNotEmpty() }
            if (routes.isEmpty()) {
                message = "账号暂无可用模型"
                stop()
                return ""
            }
            buildString {
                append("    - name: \"sunny-google\"\n      base-url: \"http://127.0.0.1:$port/v1\"\n")
                append("      keys: [{api-key: ").append(JSONObject.quote(cfg.apiKey)).append("}]\n")
                append("      models:\n")
                for ((alias, model) in routes) {
                    append("        - name: \"$model\"\n")
                    if (alias != model) append("          alias: \"$alias\"\n")
                }
            }
        } catch (e: Exception) {
            message = "启动失败 · 检查 WebView 或 18087 端口"
            stop()
            ""
        }
    }

    @JvmStatic fun stop() {
        val r = running ?: return
        running = null
        r.serviceRequested.value = false
        runCatching { runBlocking { try { r.gateway.stop() } finally { r.signers.stop() } } }
    }
}
