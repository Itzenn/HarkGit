package com.itzenn.harkgit.termux

import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Recibe la salida de Termux en tiempo real. Los scripts abren /dev/tcp/127.0.0.1/<puerto>
 * (bash lo soporta de forma nativa) y duplican su salida con tee hacia ese socket.
 */
object LiveLog {
    private val token = UUID.randomUUID().toString().replace("-", "").take(16)
    private val sinks = ConcurrentHashMap<String, (String) -> Unit>()
    private val counts = ConcurrentHashMap<String, Int>()

    /** Líneas recibidas en vivo por un canal. */
    fun received(channel: String): Int = counts[channel] ?: 0
    @Volatile private var server: ServerSocket? = null

    @Synchronized
    private fun ensure(): Int {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val s = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        server = s
        thread(name = "harkgit-livelog", isDaemon = true) {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { handle(c) }
            }
        }
        return s.localPort
    }

    private fun handle(c: Socket) {
        c.use { handleStream(it.getInputStream()) }
    }

    private fun handleStream(input: InputStream) {
        val header = readLine(input) ?: return
        val parts = header.split(' ')
        if (parts.size < 3 || parts[0] != "HG" || parts[1] != token) return
        val channel = parts[2]
        while (true) {
            val line = readLine(input) ?: break
            if (line.isNotBlank()) {
                counts.merge(channel, 1, Int::plus)
                sinks[channel]?.invoke(line)
            }
        }
    }

    /** Lee hasta \n o \r (npm y pkg usan \r para barras de progreso). */
    private fun readLine(input: InputStream): String? {
        val buf = java.io.ByteArrayOutputStream()
        var b = input.read()
        while (b >= 0) {
            if (b == '\n'.code || b == '\r'.code) {
                if (buf.size() > 0) return buf.toString("UTF-8")
            } else {
                buf.write(b)
                if (buf.size() > 4000) return buf.toString("UTF-8")
            }
            b = input.read()
        }
        return if (buf.size() == 0) null else buf.toString("UTF-8")
    }

    fun open(channel: String, sink: (String) -> Unit) { sinks[channel] = sink }
    fun close(channel: String) { sinks.remove(channel); counts.remove(channel) }

    /**
     * Prefijo bash que conecta la salida del script al socket. Si no se puede conectar,
     * el script sigue normal y la salida llega al final por RUN_COMMAND.
     */
    fun prelude(channel: String): String {
        val port = runCatching { ensure() }.getOrNull() ?: return ""
        return "if exec 3<>/dev/tcp/127.0.0.1/$port 2>/dev/null; then " +
            "printf 'HG %s %s\\n' $token $channel >&3; " +
            // Un socket no se puede abrir por /dev/fd/N en Android: se escribe con cat al fd 3 heredado.
            "HG_TP=; tee -p /dev/null </dev/null >/dev/null 2>&1 && HG_TP=-p; " +
            "exec > >(tee ${'$'}HG_TP >(cat >&3 2>/dev/null) 2>/dev/null) 2>&1; echo HG_LIVE; fi"
    }
}
