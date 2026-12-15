package com.knucklescan.desktop

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

// Self-hosted web companion: lists a folder of PDFs, searches their text,
// and serves downloads. Single user, no accounts: your machine, your files.
fun serve(dir: File, port: Int) {
    val server = HttpServer.create(InetSocketAddress(port), 0)
    server.createContext("/") { exchange ->
        val query = queryParam(exchange.requestURI.rawQuery, "q").orEmpty()
        val docs = indexDir(dir)
        val hits = if (query.isBlank()) docs else search(docs, query)
        val rows = hits.joinToString("") { doc ->
            val name = esc(doc.file.name)
            val snippet = esc(doc.text.take(160).replace(Regex("\\s+"), " "))
            "<li><b>$name</b> <a href=\"/file?name=${urlEncode(doc.file.name)}\">download</a> " +
                "<a href=\"/text?name=${urlEncode(doc.file.name)}\">text</a><br><small>$snippet</small></li>"
        }
        val html = "<!doctype html><html><head><meta charset=utf-8>" +
            "<title>knucklescan</title>" +
            "<style>body{background:#fff;color:#111;font-family:sans-serif;max-width:40em;margin:auto;padding:1em}" +
            "a{color:#111}input{border:1px solid #111;padding:.4em}button{background:#111;color:#fff;border:0;padding:.4em 1em}</style>" +
            "</head><body><h1>knucklescan</h1>" +
            "<form><input name=q value=\"${esc(query)}\" placeholder=\"search text\">" +
            "<button>Search</button></form><p>${hits.size} documents</p><ul>$rows</ul></body></html>"
        send(exchange, 200, "text/html; charset=utf-8", html.toByteArray())
    }
    server.createContext("/text") { exchange ->
        val name = queryParam(exchange.requestURI.rawQuery, "name").orEmpty()
        val file = File(dir, name).canonicalFile
        if (!file.path.startsWith(dir.canonicalPath) || !file.isFile) {
            send(exchange, 404, "text/plain", "not found".toByteArray())
        } else {
            send(exchange, 200, "text/plain; charset=utf-8", readText(file).toByteArray())
        }
    }
    server.createContext("/file") { exchange ->
        val name = queryParam(exchange.requestURI.rawQuery, "name").orEmpty()
        val file = File(dir, name).canonicalFile
        if (!file.path.startsWith(dir.canonicalPath) || !file.isFile) {
            send(exchange, 404, "text/plain", "not found".toByteArray())
        } else {
            exchange.responseHeaders.add("Content-Type", "application/pdf")
            exchange.responseHeaders.add("Content-Disposition", "attachment; filename=\"$name\"")
            exchange.sendResponseHeaders(200, file.length())
            file.inputStream().use { it.copyTo(exchange.responseBody) }
            exchange.responseBody.close()
        }
    }
    server.executor = null
    server.start()
    println("knucklescan serving ${dir.absolutePath} on http://localhost:$port/ (Ctrl+C to stop)")
}

private fun queryParam(query: String?, key: String): String? {
    if (query == null) return null
    for (pair in query.split("&")) {
        val i = pair.indexOf('=')
        if (i > 0 && pair.substring(0, i) == key) {
            return URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8)
        }
    }
    return null
}

private fun esc(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun urlEncode(text: String): String =
    java.net.URLEncoder.encode(text, StandardCharsets.UTF_8)

private fun send(exchange: com.sun.net.httpserver.HttpExchange, code: Int, mime: String, body: ByteArray) {
    exchange.responseHeaders.add("Content-Type", mime)
    exchange.sendResponseHeaders(code, body.size.toLong())
    exchange.responseBody.use { it.write(body) }
}
