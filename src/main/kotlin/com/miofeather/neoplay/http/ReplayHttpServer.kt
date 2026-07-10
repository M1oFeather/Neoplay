package com.miofeather.neoplay.http

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.viewer.ReplayViewers
import net.minecraft.server.MinecraftServer
import java.io.IOException
import java.net.BindException
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.io.path.extension
import kotlin.io.path.fileSize
import kotlin.io.path.isReadable
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

object ReplayHttpServer {
    private const val DOWNLOAD_PREFIX = "/replay/download/"
    private const val PLAYER_PREFIX = "player/"
    private const val CHUNK_PREFIX = "chunk/"
    private const val CMAGIC_PREFIX = "cmagic/"

    private val packRegex = Regex("""^/replay/packs/(\d+)/([0-9a-f]{5,40})$""")

    private var httpServer: HttpServer? = null
    private var executor: ExecutorService? = null
    private var boundPort: Int = -1

    fun start(server: MinecraftServer) {
        if (ServerReplay.config.replayHttpPort < 0) {
            ServerReplay.logger.info("Neoplay HTTP server is disabled")
            return
        }

        this.stop()

        val requestedPort = this.resolvePort(server)
        val httpServer = try {
            this.createServer(requestedPort)
        } catch (e: BindException) {
            if (ServerReplay.config.replayHttpPort == 0) {
                ServerReplay.logger.warn(
                    "Could not bind Neoplay HTTP server to ${requestedPort}; falling back to an ephemeral port",
                    e
                )
                this.createServer(0)
            } else {
                ServerReplay.logger.error("Could not bind Neoplay HTTP server to configured port ${requestedPort}", e)
                return
            }
        } catch (e: IOException) {
            ServerReplay.logger.error("Could not start Neoplay HTTP server on port ${requestedPort}", e)
            return
        }

        httpServer.createContext("/") { this.handle(it) }
        val executor = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "Neoplay HTTP Server").apply {
                isDaemon = true
            }
        }
        httpServer.executor = executor
        httpServer.start()

        this.httpServer = httpServer
        this.executor = executor
        this.boundPort = httpServer.address.port
        ServerReplay.logger.info("Started Neoplay HTTP server on port ${this.boundPort}")
    }

    fun stop() {
        this.httpServer?.stop(0)
        this.executor?.shutdownNow()
        this.httpServer = null
        this.executor = null
        this.boundPort = -1
    }

    fun createUrl(server: MinecraftServer, path: String): String {
        val ip = ServerReplay.config.replayServerIp ?: "127.0.0.1"
        val port = if (this.boundPort > 0) this.boundPort else this.resolvePort(server)
        return "http://${ip}:${port}${path}"
    }

    fun isRunning(): Boolean {
        return this.httpServer != null && this.boundPort > 0
    }

    private fun createServer(port: Int): HttpServer {
        return HttpServer.create(InetSocketAddress(port), 16)
    }

    private fun resolvePort(server: MinecraftServer): Int {
        val configured = ServerReplay.config.replayHttpPort
        return if (configured == 0) server.port + 1 else configured
    }

    private fun handle(exchange: HttpExchange) {
        try {
            if (exchange.requestMethod != "GET" && exchange.requestMethod != "HEAD") {
                exchange.sendText(405, "Method Not Allowed")
                return
            }

            val rawPath = exchange.requestURI.rawPath
            when {
                rawPath.startsWith(DOWNLOAD_PREFIX) -> this.handleReplayDownload(exchange, rawPath)
                this.packRegex.matches(rawPath) -> this.handlePackDownload(exchange, rawPath)
                else -> exchange.sendText(404, "Not Found")
            }
        } catch (e: Exception) {
            ServerReplay.logger.error("Failed to handle Neoplay HTTP request ${exchange.requestURI}", e)
            exchange.sendText(500, "Internal Server Error")
        } finally {
            exchange.close()
        }
    }

    private fun handleReplayDownload(exchange: HttpExchange, rawPath: String) {
        if (!ServerReplay.config.allowDownloadingReplays) {
            exchange.sendText(403, "Forbidden")
            return
        }

        val path = URLDecoder.decode(rawPath.removePrefix(DOWNLOAD_PREFIX), StandardCharsets.UTF_8)
        val root = when {
            path.startsWith(PLAYER_PREFIX) -> ServerReplay.config.playerRecordingPath
            path.startsWith(CHUNK_PREFIX) -> ServerReplay.config.chunkRecordingPath
            path.startsWith(CMAGIC_PREFIX) -> ServerReplay.config.cmagicCompat.recordingPath
            else -> {
                exchange.sendText(404, "Not Found")
                return
            }
        }
        val relative = path
            .removePrefix(PLAYER_PREFIX)
            .removePrefix(CHUNK_PREFIX)
            .removePrefix(CMAGIC_PREFIX)
        val file = root.resolve(relative).normalize()
        val normalizedRoot = root.normalize()

        if (
            !file.startsWith(normalizedRoot) ||
            file.extension !in DOWNLOADABLE_REPLAY_EXTENSIONS ||
            !file.isRegularFile() ||
            !file.isReadable()
        ) {
            exchange.sendText(404, "Not Found")
            return
        }

        exchange.responseHeaders.add("Content-Type", "application/octet-stream")
        exchange.responseHeaders.add("Content-Disposition", "attachment; filename=\"${file.name}\"")
        exchange.sendFile(file)
    }

    private fun handlePackDownload(exchange: HttpExchange, rawPath: String) {
        val match = this.packRegex.find(rawPath)
        if (match == null) {
            exchange.sendText(404, "Not Found")
            return
        }

        val identity = match.groups[1]!!.value.toInt()
        val hash = match.groups[2]!!.value
        val viewer = ReplayViewers.viewers().find { System.identityHashCode(it) == identity }
        val stream = viewer?.getResourcePack(hash)
        if (stream == null) {
            exchange.sendText(404, "Not Found")
            return
        }

        stream.use {
            exchange.responseHeaders.add("Content-Type", "application/octet-stream")
            exchange.sendResponseHeaders(200, 0)
            if (exchange.requestMethod != "HEAD") {
                it.copyTo(exchange.responseBody)
            }
        }
    }

    private fun HttpExchange.sendFile(file: Path) {
        val size = file.fileSize()
        this.sendResponseHeaders(200, if (this.requestMethod == "HEAD") -1 else size)
        if (this.requestMethod != "HEAD") {
            file.toFile().inputStream().use { input ->
                input.copyTo(this.responseBody)
            }
        }
    }

    private fun HttpExchange.sendText(status: Int, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        this.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
        this.sendResponseHeaders(status, if (this.requestMethod == "HEAD") -1 else bytes.size.toLong())
        if (this.requestMethod != "HEAD") {
            this.responseBody.write(bytes)
        }
    }

    private val DOWNLOADABLE_REPLAY_EXTENSIONS = setOf("mcpr", "zip")
}
