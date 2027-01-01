package com.vakedit.core.network.di

import com.sun.net.httpserver.HttpServer
import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import com.vakedit.core.network.auth.TokenStorage
import com.vakedit.core.network.update.DesktopPlatformUpdateDelegate
import com.vakedit.core.network.update.PlatformUpdateDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module
import java.awt.Desktop
import java.io.File
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@Serializable
private data class DesktopTokenMap(val entries: Map<String, String> = emptyMap())

private class DesktopFileTokenStorage : TokenStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val storeFile: File by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
        val dir = when {
            os.contains("mac") -> File(home, "Library/Application Support/VakEdit")
            os.contains("win") -> File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: "$home/AppData/Roaming", "VakEdit")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "VakEdit")
        }
        dir.mkdirs()
        File(dir, "vakedit_cloud_session.json")
    }

    override fun read(key: String): String? = load().entries[key]

    override fun write(key: String, value: String?) {
        val current = load().entries.toMutableMap()
        if (value == null) current.remove(key) else current[key] = value
        runCatching {
            storeFile.writeText(json.encodeToString(DesktopTokenMap(current)))
        }
    }

    private fun load(): DesktopTokenMap {
        if (!storeFile.isFile) return DesktopTokenMap()
        return runCatching {
            json.decodeFromString<DesktopTokenMap>(storeFile.readText())
        }.getOrDefault(DesktopTokenMap())
    }
}

private class DesktopGoogleSignInLauncher(
    private val callbackBus: GoogleOAuthCallbackBus
) : GoogleSignInPort {
    override val authCallbackTickets: Flow<Result<String>> = callbackBus.tickets

    override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> = runCatching {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val executor = Executors.newSingleThreadExecutor()
        server.executor = executor
        val port = server.address.port
        val redirectUri = "http://127.0.0.1:$port/callback"
        val startUrl = "${apiBaseUrl.trimEnd('/')}/api/v1/auth/google/start?redirect_uri=" +
            URLEncoder.encode(redirectUri, StandardCharsets.UTF_8)

        server.createContext("/callback") { exchange ->
            val query = exchange.requestURI.rawQuery.orEmpty()
            val params = query.split('&')
                .mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null
                    else URLDecoder.decode(part.substring(0, idx), StandardCharsets.UTF_8) to
                        URLDecoder.decode(part.substring(idx + 1), StandardCharsets.UTF_8)
                }.toMap()

            val ticket = params["ticket"]
            val error = params["error"]
            val html = if (!ticket.isNullOrBlank()) {
                "<html><body><h2>VakEdit Sign-In Complete</h2><p>You can close this browser tab and return to VakEdit.</p></body></html>"
            } else {
                "<html><body><h2>VakEdit Sign-In Failed</h2><p>${error ?: "Unknown error"}</p></body></html>"
            }
            val bytes = html.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }

            if (!ticket.isNullOrBlank()) {
                callbackBus.emitTicket(ticket)
            } else {
                callbackBus.emitError(error ?: "Google Sign-In cancelled")
            }

            thread(isDaemon = true) {
                runCatching { Thread.sleep(400) }
                runCatching { server.stop(0) }
                runCatching { executor.shutdown() }
            }
        }
        server.start()

        thread(isDaemon = true) {
            runCatching { Thread.sleep(TimeUnit.MINUTES.toMillis(3)) }
            runCatching { server.stop(0) }
            runCatching { executor.shutdown() }
        }

        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(startUrl))
        } else {
            server.stop(0)
            executor.shutdown()
            error("Unable to open system browser for Google Sign-In")
        }
    }
}

private class DesktopNetworkConnectivityMonitor : NetworkConnectivityPort {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isOnline = MutableStateFlow(hasActiveInterface())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        scope.launch {
            while (isActive) {
                delay(5_000L)
                _isOnline.value = hasActiveInterface()
            }
        }
    }

    private fun hasActiveInterface(): Boolean = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
        interfaces.toList().any { iface ->
            iface.isUp && !iface.isLoopback && !iface.isVirtual &&
                iface.inetAddresses.toList().any { !it.isLoopbackAddress }
        }
    }.getOrDefault(true)
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { DesktopFileTokenStorage() }
    single<GoogleSignInPort> { DesktopGoogleSignInLauncher(get()) }
    single<NetworkConnectivityPort> { DesktopNetworkConnectivityMonitor() }
    single<PlatformUpdateDelegate> { DesktopPlatformUpdateDelegate() }
}
