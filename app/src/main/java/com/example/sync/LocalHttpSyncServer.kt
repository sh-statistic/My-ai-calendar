package com.example.sync

import com.example.data.AppRepository
import com.example.data.EventEntity
import com.example.data.NoteEntity
import com.example.data.SyncData
import com.example.data.TaskEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class LocalHttpSyncServer(
    private val repository: AppRepository,
    private val port: Int = 8080,
    private val onLog: (String) -> Unit = {}
) {
    companion object {
        private const val MAX_BODY_BYTES = 20 * 1024 * 1024 // 20 MB

        private fun generateAuthToken(): String {
            return String.format(Locale.US, "%06d", SecureRandom().nextInt(1_000_000))
        }
    }

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    var authToken: String = generateAuthToken()
        private set

    var isRunning: Boolean = false
        private set

    fun start(onStarted: (Boolean, String?) -> Unit) {
        if (isRunning) {
            onStarted(true, null)
            return
        }

        try {
            authToken = generateAuthToken()
            serverSocket = ServerSocket(port)
            isRunning = true
            onLog("سرور محلی روی پورت $port راه‌اندازی شد (کد اتصال: $authToken)")
            onStarted(true, null)

            serverJob = scope.launch {
                while (isActive && !serverSocket!!.isClosed) {
                    try {
                        val clientSocket = serverSocket!!.accept()
                        launch {
                            handleClient(clientSocket)
                        }
                    } catch (e: Exception) {
                        if (!isActive) break
                    }
                }
            }
        } catch (e: Exception) {
            isRunning = false
            onLog("خطا در اجرای سرور: ${e.localizedMessage}")
            onStarted(false, e.localizedMessage)
        }
    }

    fun stop() {
        val wasRunning = isRunning || serverSocket != null || serverJob?.isActive == true
        isRunning = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverJob?.cancel()
        serverSocket = null
        if (wasRunning) {
            onLog("سرور محلی متوقف شد")
        }
    }

    private fun readHeaderLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(StandardCharsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) {
                break
            }
            if (b != '\r'.code) {
                baos.write(b)
            }
        }
        return baos.toString(StandardCharsets.ISO_8859_1.name())
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                val rawInput = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()

                val requestLine = readHeaderLine(rawInput) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return

                val method = parts[0].uppercase()
                val rawTarget = parts[1]
                val rawPath = rawTarget.substringBefore("?")
                val queryString = rawTarget.substringAfter("?", "")
                val path = if (rawPath.startsWith("//")) rawPath.replace(Regex("^/+"), "/") else rawPath
                val clientIp = s.inetAddress?.hostAddress ?: "دستگاه ناشناس"

                var contentLength = 0
                var acceptsHtml = false
                var requestOrigin: String? = null
                var headerToken: String? = null
                var requestHost: String? = null
                var line: String?
                while (readHeaderLine(rawInput).also { line = it } != null) {
                    if (line.isNullOrEmpty()) break
                    val currentLine = line!!
                    val colonIdx = currentLine.indexOf(':')
                    if (colonIdx <= 0) continue
                    val headerName = currentLine.substring(0, colonIdx).trim().lowercase()
                    val headerVal = currentLine.substring(colonIdx + 1).trim()
                    when (headerName) {
                        "content-length" -> contentLength = headerVal.toIntOrNull() ?: -1
                        "accept" -> if (headerVal.lowercase().contains("text/html")) acceptsHtml = true
                        "origin" -> requestOrigin = headerVal
                        "x-sync-token" -> headerToken = headerVal
                        "authorization" -> if (headerVal.startsWith("Bearer ", ignoreCase = true)) {
                            headerToken = headerVal.substring(7).trim()
                        }
                        "host" -> requestHost = headerVal
                    }
                }

                val allowedOrigin = resolveAllowedOrigin(requestOrigin)

                if (method == "OPTIONS") {
                    sendResponse(output, 204, "No Content", "", "text/plain", allowedOrigin)
                    return
                }

                if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                    sendResponse(
                        output, 413, "Payload Too Large",
                        JSONObject().put("error", "حجم درخواست بیش از حد مجاز است").toString(),
                        "application/json", allowedOrigin
                    )
                    return
                }

                val body = if (contentLength > 0) {
                    val bodyBytes = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val count = rawInput.read(bodyBytes, readTotal, contentLength - readTotal)
                        if (count == -1) break
                        readTotal += count
                    }
                    String(bodyBytes, 0, readTotal, StandardCharsets.UTF_8)
                } else ""

                val queryToken = extractQueryParam(queryString, "token")
                val providedToken = headerToken ?: queryToken
                val isAuthenticated = isValidToken(providedToken)

                if (path == "/api/status") {
                    val statusJson = JSONObject().apply {
                        put("status", "online")
                        put("app", "همگام")
                        put("version", "1.1.0")
                        put("requiresAuth", true)
                        put("authenticated", isAuthenticated)
                        if (isAuthenticated) {
                            put("eventsCount", repository.allActiveEvents.first().size)
                            put("tasksCount", repository.allActiveTasks.first().size)
                            put("notesCount", repository.allActiveNotes.first().size)
                        }
                        put("timestamp", System.currentTimeMillis())
                    }
                    onLog("بررسی وضعیت اتصال (پینگ) از $clientIp - وضعیت سرور: آنلاین")
                    sendResponse(output, 200, "OK", statusJson.toString(), "application/json", allowedOrigin)
                    return
                }

                if (path == "/extension/manifest.json") {
                    val manifestJson = """
                    {
                      "manifest_version": 3,
                      "name": "همگام - تقویم و همگام‌سازی آفلاین",
                      "version": "1.0",
                      "description": "ویجت تقویم خورشیدی و همگام‌سازی محلی و بلوتوث با گوشی",
                      "action": {
                        "default_popup": "popup.html",
                        "default_icon": "icon.png"
                      },
                      "permissions": ["storage"]
                    }
                    """.trimIndent()
                    sendResponse(output, 200, "OK", manifestJson, "application/json", allowedOrigin)
                    return
                }

                if (!isAuthenticated) {
                    onLog("درخواست بدون کد اتصال معتبر از $clientIp رد شد ($path)")
                    if (acceptsHtml) {
                        sendResponse(
                            output, 401, "Unauthorized",
                            "<html dir='rtl'><body style='font-family:sans-serif;padding:24px'><h3>دسترسی غیرمجاز (401)</h3><p>برای اتصال به سرور همگام، کد اتصال ۶ رقمی نمایش‌داده‌شده در برنامه را وارد کنید یا QR Code را اسکن نمایید.</p></body></html>",
                            "text/html", allowedOrigin
                        )
                    } else {
                        sendResponse(
                            output, 401, "Unauthorized",
                            JSONObject().put("error", "کد اتصال (Token) نامعتبر یا ارسال نشده است").toString(),
                            "application/json", allowedOrigin
                        )
                    }
                    return
                }

                when {
                    com.example.BuildConfig.ENABLE_QR_CODE && path == "/qr.svg" -> {
                        val host = requestHost ?: "127.0.0.1:$port"
                        val qrData = "http://$host/?token=$authToken"
                        val svg = generateQrSvg(qrData)
                        sendResponse(output, 200, "OK", svg, "image/svg+xml", allowedOrigin)
                    }

                    // Chrome Extension / Web Dashboard Widget Page
                    (path == "/" && acceptsHtml) || path == "/widget" || path == "/extension/popup.html" -> {
                        val events = repository.allActiveEvents.first()
                        val tasks = repository.allActiveTasks.first()
                        val notes = repository.allActiveNotes.first()
                        val html = generateWebWidgetHtml(events, tasks, notes, port)
                        onLog("ارائه صفحه وب ویجت تقویم به $clientIp")
                        sendResponse(output, 200, "OK", html, "text/html", allowedOrigin)
                    }

                    path == "/" -> {
                        val statusJson = JSONObject().apply {
                            put("status", "online")
                            put("app", "همگام")
                            put("version", "1.1.0")
                            put("authenticated", true)
                            put("timestamp", System.currentTimeMillis())
                        }
                        sendResponse(output, 200, "OK", statusJson.toString(), "application/json", allowedOrigin)
                    }

                    method == "GET" && path == "/api/sync" -> {
                        val fullData = repository.getFullSyncData("Android-Server")
                        onLog("ارسال کل داده‌ها به افزونه مرورگر ($clientIp)")
                        sendResponse(output, 200, "OK", fullData.toJsonString(), "application/json", allowedOrigin)
                    }

                    method == "POST" && path == "/api/sync" -> {
                        val remoteSyncData = SyncData.fromJsonString(body)
                        val inEvents = remoteSyncData.events.size
                        val inTasks = remoteSyncData.tasks.size
                        val inNotes = remoteSyncData.notes.size
                        onLog("دریافت داده‌های همگام‌سازی از $clientIp ($inEvents رویداد، $inTasks کار، $inNotes یادداشت)")
                        val merged = repository.mergeSyncData(remoteSyncData, "افزونه کروم ($clientIp)")
                        onLog("همگام‌سازی و ادغام با ${remoteSyncData.deviceId} با موفقیت انجام شد ✓")
                        sendResponse(output, 200, "OK", merged.toJsonString(), "application/json", allowedOrigin)
                    }

                    method == "POST" && path == "/api/events" -> {
                        val obj = JSONObject(body)
                        val event = EventEntity(
                            title = obj.getString("title"),
                            description = obj.optString("description", ""),
                            persianDate = obj.optString("persianDate", ""),
                            gregorianDate = obj.optString("gregorianDate", ""),
                            startTime = obj.optString("startTime", ""),
                            endTime = obj.optString("endTime", ""),
                            category = obj.optString("category", "کاری"),
                            colorHex = obj.optString("colorHex", "#F59E0B")
                        )
                        repository.insertEvent(event)
                        onLog("رویداد جدید از افزونه افزوده شد: ${event.title}")
                        sendResponse(output, 201, "Created", JSONObject().put("success", true).toString(), "application/json", allowedOrigin)
                    }

                    method == "POST" && path == "/api/tasks" -> {
                        val obj = JSONObject(body)
                        val task = TaskEntity(
                            title = obj.getString("title"),
                            isCompleted = obj.optBoolean("isCompleted", false),
                            persianDueDate = obj.optString("persianDueDate", ""),
                            priority = obj.optString("priority", "متوسط")
                        )
                        repository.insertTask(task)
                        onLog("وظیفه جدید از افزونه افزوده شد: ${task.title}")
                        sendResponse(output, 201, "Created", JSONObject().put("success", true).toString(), "application/json", allowedOrigin)
                    }

                    method == "POST" && path == "/api/notes" -> {
                        val obj = JSONObject(body)
                        val note = NoteEntity(
                            title = obj.optString("title", "یادداشت جدید"),
                            content = obj.getString("content"),
                            persianDate = obj.optString("persianDate", ""),
                            colorHex = obj.optString("colorHex", "#FEF3C7")
                        )
                        repository.insertNote(note)
                        onLog("یادداشت جدید از افزونه افزوده شد: ${note.title}")
                        sendResponse(output, 201, "Created", JSONObject().put("success", true).toString(), "application/json", allowedOrigin)
                    }

                    else -> {
                        sendResponse(output, 404, "Not Found", "{\"error\":\"Route not found\"}", "application/json", allowedOrigin)
                    }
                }
            } catch (e: Exception) {
                try {
                    sendResponse(
                        s.getOutputStream(), 500, "Internal Server Error",
                        JSONObject().put("error", "خطای داخلی سرور").toString(),
                        "application/json", null
                    )
                } catch (_: Exception) {}
            }
        }
    }

    private fun extractQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split("&").firstNotNullOfOrNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == key) {
                URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
            } else null
        }
    }

    private fun isValidToken(provided: String?): Boolean {
        if (provided.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            authToken.toByteArray(StandardCharsets.UTF_8),
            provided.trim().toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun resolveAllowedOrigin(origin: String?): String? {
        if (origin.isNullOrBlank()) return null
        val lower = origin.lowercase(Locale.US)
        val allowed = lower.startsWith("chrome-extension://") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://192.168.") ||
            lower.startsWith("http://10.") ||
            Regex("^http://172\\.(1[6-9]|2\\d|3[0-1])\\..*").matches(lower)
        return if (allowed) origin else null
    }

    private fun generateQrSvg(content: String): String {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 37, 37)
        val w = matrix.width
        val h = matrix.height
        val sb = StringBuilder()
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $w $h\" shape-rendering=\"crispEdges\">")
        sb.append("<rect width=\"100%\" height=\"100%\" fill=\"#ffffff\"/>")
        sb.append("<path d=\"")
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (matrix.get(x, y)) {
                    sb.append("M${x},${y}h1v1h-1z")
                }
            }
        }
        sb.append("\" fill=\"#000000\"/></svg>")
        return sb.toString()
    }

    private fun sendResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        body: String,
        contentType: String,
        allowedOrigin: String?
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = StringBuilder()
            .append("HTTP/1.1 $statusCode $statusText\r\n")
            .append("Content-Type: $contentType; charset=utf-8\r\n")
            .append("Content-Length: ${bytes.size}\r\n")
            .append("X-Content-Type-Options: nosniff\r\n")
        if (allowedOrigin != null) {
            header
                .append("Access-Control-Allow-Origin: $allowedOrigin\r\n")
                .append("Vary: Origin\r\n")
                .append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                .append("Access-Control-Allow-Headers: Content-Type, Authorization, X-Sync-Token\r\n")
                .append("Access-Control-Allow-Private-Network: true\r\n")
                .append("Access-Control-Max-Age: 86400\r\n")
        }
        header
            .append("Connection: close\r\n")
            .append("\r\n")

        output.write(header.toString().toByteArray(StandardCharsets.UTF_8))
        if (bytes.isNotEmpty()) {
            output.write(bytes)
        }
        output.flush()
    }

    private fun generateWebWidgetHtml(
        events: List<EventEntity>,
        tasks: List<TaskEntity>,
        notes: List<NoteEntity>,
        port: Int
    ): String {
        val eventsJson = JSONObject().apply {
            put("events", org.json.JSONArray(events.map { e ->
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("description", e.description)
                    put("persianDate", e.persianDate)
                    put("category", e.category)
                    put("startTime", e.startTime)
                    put("endTime", e.endTime)
                }
            }))
        }.getJSONArray("events").toString()

        val tasksJson = JSONObject().apply {
            put("tasks", org.json.JSONArray(tasks.map { t ->
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("isCompleted", t.isCompleted)
                    put("persianDueDate", t.persianDueDate)
                    put("priority", t.priority)
                }
            }))
        }.getJSONArray("tasks").toString()

        val notesJson = JSONObject().apply {
            put("notes", org.json.JSONArray(notes.map { n ->
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("content", n.content)
                    put("colorHex", n.colorHex)
                    put("isPinned", n.isPinned)
                }
            }))
        }.getJSONArray("notes").toString()

        val safeEventsJson = eventsJson.replace("</", "<\\/")
        val safeTasksJson = tasksJson.replace("</", "<\\/")
        val safeNotesJson = notesJson.replace("</", "<\\/")
        val qrCardHtml = if (com.example.BuildConfig.ENABLE_QR_CODE) {
            """
            <!-- QR Code Pairing Card -->
            <div class="card">
              <div class="card-title">
                <span>📱 اتصال فوری با بارکد (QR Code)</span>
                <span class="badge">آفلاین</span>
              </div>
              <p style="font-size: 13px; color: var(--text-muted);">کد زیر را با گوشی خود یا سایر دستگاه‌ها اسکن کنید تا در یک ثانیه همگام‌سازی برقرار شود:</p>
              <div class="qr-container">
                <img class="qr-img" id="qrImg" alt="QR Code">
                <code id="serverAddress" style="font-weight: bold; color: var(--primary); font-size: 14px;"></code>
              </div>
            </div>
            """.trimIndent()
        } else {
            ""
        }
        val qrScriptLine = if (com.example.BuildConfig.ENABLE_QR_CODE) {
            "const addrEl = document.getElementById('serverAddress'); if (addrEl) addrEl.innerText = window.location.origin;\n            const qrEl = document.getElementById('qrImg'); if (qrEl) qrEl.src = '/qr.svg?token=' + encodeURIComponent(authToken);"
        } else {
            ""
        }

        return """
        <!DOCTYPE html>
        <html lang="fa" dir="rtl">
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <title>همگام - ویجت تقویم و همگام‌سازی گوگل کروم</title>
          <style>
            :root {
              --primary: #D97706;
              --primary-dark: #B45309;
              --primary-light: #FEF3C7;
              --bg: #F8FAFC;
              --card-bg: #FFFFFF;
              --text: #1E293B;
              --text-muted: #64748B;
              --border: #E2E8F0;
              --success: #16A34A;
              --error: #DC2626;
            }
            * { box-sizing: border-box; margin: 0; padding: 0; font-family: system-ui, -apple-system, sans-serif; }
            body { background: var(--bg); color: var(--text); padding: 16px; max-width: 900px; margin: 0 auto; }
            .header { display: flex; justify-content: space-between; align-items: center; background: var(--card-bg); padding: 14px 20px; border-radius: 16px; border: 1px solid var(--border); box-shadow: 0 2px 8px rgba(0,0,0,0.04); margin-bottom: 16px; }
            .logo { display: flex; align-items: center; gap: 10px; font-size: 20px; font-weight: bold; color: var(--primary); }
            .sync-bar { display: flex; gap: 10px; }
            .btn { background: var(--primary); color: white; border: none; padding: 8px 16px; border-radius: 10px; cursor: pointer; font-size: 13px; font-weight: 600; display: inline-flex; align-items: center; gap: 6px; transition: all 0.2s; }
            .btn:hover { background: var(--primary-dark); }
            .btn-outline { background: transparent; border: 1px solid var(--primary); color: var(--primary); }
            .btn-outline:hover { background: var(--primary-light); }
            .btn-blue { background: #2563EB; }
            .btn-blue:hover { background: #1D4ED8; }
            .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
            @media (max-width: 768px) { .grid { grid-template-columns: 1fr; } }
            .card { background: var(--card-bg); border-radius: 16px; border: 1px solid var(--border); padding: 18px; box-shadow: 0 2px 8px rgba(0,0,0,0.04); }
            .card-title { font-size: 16px; font-weight: bold; margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center; }
            .list-item { background: #F1F5F9; border-radius: 10px; padding: 10px 14px; margin-bottom: 8px; display: flex; justify-content: space-between; align-items: center; }
            .badge { font-size: 11px; padding: 2px 8px; border-radius: 20px; background: var(--primary-light); color: var(--primary-dark); font-weight: bold; }
            .qr-container { display: flex; flex-direction: column; align-items: center; padding: 16px; background: #FFF; border-radius: 12px; border: 1px dashed var(--primary); margin-top: 12px; text-align: center; }
            .qr-img { width: 170px; height: 170px; margin-bottom: 10px; border-radius: 8px; }
            .status-tag { display: inline-block; width: 10px; height: 10px; border-radius: 50%; background: #10B981; margin-left: 6px; }
            .log-box { background: #0F172A; color: #38BDF8; padding: 12px; border-radius: 10px; font-family: monospace; font-size: 12px; height: 120px; overflow-y: auto; direction: ltr; text-align: left; }
          </style>
        </head>
        <body>
          <div class="header">
            <div class="logo">
              <span>☀️ همگام</span>
              <span style="font-size: 12px; color: var(--text-muted);">ویجت اختصاصی گوگل کروم</span>
            </div>
            <div class="sync-bar">
              <button class="btn" onclick="syncData()">🔄 همگام‌سازی وای‌فای</button>
            </div>
          </div>

          <div style="background: #FEF3C7; border: 1px solid #F59E0B; border-radius: 12px; padding: 12px 16px; margin-bottom: 16px; font-size: 13px; color: #92400E; line-height: 1.6;">
            💡 <strong>راهنما:</strong> شما اکنون به سرور گوشی متصل هستید. برای ذخیره دائمی و استفاده آفلاین از رویدادها، وظایف و یادداشت‌ها روی لپ‌تاپ (حتی وقتی گوشی خاموش است یا هات‌اسپات قطع شده)، کافی است <strong>افزونه کروم «همگام»</strong> را در لپ‌تاپ باز کنید و دکمه <strong>همگام‌سازی</strong> را بزنید تا داده‌ها در حافظه محلی مرورگر ذخیره شوند.
          </div>

          <div class="grid">
            $qrCardHtml

            <!-- Chrome Extension & Wi-Fi Info -->
            <div class="card">
              <div class="card-title">
                <span>⚡ اتصال افزونه مرورگر و شبکه محلی</span>
                <span class="badge"><span class="status-tag"></span>سرور فعال</span>
              </div>
              <p style="font-size: 13px; color: var(--text-muted); line-height: 22px;">
                این ویجت داده‌های تقویم، کارهای روزانه و یادداشت‌ها را مستقیماً از طریق شبکه محلی Wi-Fi / هات‌اسپات با گوشی همراه مبادله می‌کند.
              </p>
              <div style="margin-top: 14px; display: flex; gap: 8px;">
                <button class="btn btn-outline" onclick="addNewTask()">+ افزودن کار سریع</button>
                <button class="btn btn-outline" onclick="addNewNote()">+ افزودن یادداشت</button>
              </div>
              <div style="margin-top: 14px;">
                <p style="font-size: 12px; font-weight: bold; margin-bottom: 6px;">گزارش زنده فعالیت:</p>
                <div class="log-box" id="logBox">[OK] Server listening on local port $port<br>[READY] Ready for local Wi-Fi synchronization.</div>
              </div>
            </div>

            <!-- Events List -->
            <div class="card">
              <div class="card-title">
                <span>📅 رویدادهای تقویم خورشیدی</span>
                <span class="badge" id="eventsBadge">0</span>
              </div>
              <div id="eventsList"></div>
            </div>

            <!-- Tasks & Notes List -->
            <div class="card">
              <div class="card-title">
                <span>✓ چک‌لیست وظایف و یادداشت‌ها</span>
                <span class="badge" id="tasksBadge">0</span>
              </div>
              <div id="tasksList"></div>
              <div id="notesList" style="margin-top: 12px;"></div>
            </div>
          </div>

          <script>
            const urlParams = new URLSearchParams(window.location.search);
            const authToken = urlParams.get('token') || '';
            let currentHost = window.location.host;
            let currentUrl = window.location.origin + (authToken ? ('/?token=' + encodeURIComponent(authToken)) : '');
            $qrScriptLine

            let eventsData = $safeEventsJson;
            let tasksData = $safeTasksJson;
            let notesData = $safeNotesJson;

            function escapeHtml(str) {
              return String(str ?? '').replace(/[&<>"']/g, function(c) {
                return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];
              });
            }

            function safeColor(hex) {
              return /^#[0-9a-fA-F]{3,8}$/.test(String(hex || '')) ? hex : '#FEF3C7';
            }

            function log(msg) {
              const box = document.getElementById('logBox');
              box.innerHTML += '<br>' + escapeHtml(msg);
              box.scrollTop = box.scrollHeight;
            }

            function render() {
              document.getElementById('eventsBadge').innerText = eventsData.length;
              document.getElementById('tasksBadge').innerText = tasksData.length + ' کار / ' + notesData.length + ' یادداشت';

              const elEvents = document.getElementById('eventsList');
              elEvents.innerHTML = eventsData.length ? eventsData.map(e =>
                '<div class="list-item"><div><strong>' + escapeHtml(e.title) + '</strong><br><small style="color:var(--text-muted);">' + escapeHtml(e.persianDate || 'امروز') + ' ' + (e.startTime ? ('ساعت ' + escapeHtml(e.startTime)) : '') + '</small></div><span class="badge">' + escapeHtml(e.category || 'عمومی') + '</span></div>'
              ).join('') : '<p style="color:var(--text-muted); font-size:13px;">رویدادی ثبت نشده است.</p>';

              const elTasks = document.getElementById('tasksList');
              elTasks.innerHTML = tasksData.length ? tasksData.map(t =>
                '<div class="list-item"><div><strong>' + (t.isCompleted ? '✓ ' : '○ ') + escapeHtml(t.title) + '</strong><br><small style="color:var(--text-muted);">' + escapeHtml(t.persianDueDate || '') + '</small></div><span class="badge">' + escapeHtml(t.priority) + '</span></div>'
              ).join('') : '<p style="color:var(--text-muted); font-size:13px;">وظیفه‌ای ثبت نشده است.</p>';

              const elNotes = document.getElementById('notesList');
              elNotes.innerHTML = notesData.length ? '<p style="font-size:13px; font-weight:bold; margin-bottom:6px;">یادداشت‌ها:</p>' + notesData.map(n =>
                '<div class="list-item" style="background:' + safeColor(n.colorHex) + '"><div><strong>' + escapeHtml(n.title) + '</strong><br><small>' + escapeHtml(n.content) + '</small></div></div>'
              ).join('') : '';
            }

            render();

            async function syncData() {
              log('[SYNC] Starting Wi-Fi local synchronization...');
              try {
                const res = await fetch('/api/sync', { headers: { 'X-Sync-Token': authToken } });
                if (res.ok) {
                  const data = await res.json();
                  eventsData = data.events || [];
                  tasksData = data.tasks || [];
                  notesData = data.notes || [];
                  render();
                  log('[SUCCESS] Synced ' + eventsData.length + ' events, ' + tasksData.length + ' tasks, ' + notesData.length + ' notes.');
                  alert('اطلاعات گوشی با موفقیت در این تب به‌روزرسانی شد!\n\n💡 برای ذخیره دائمی و نمایش در ویجت‌های پس‌زمینه لپ‌تاپ:\nلطفاً یک تب جدید (New Tab) در کروم باز کرده و روی دکمه «🔄 همگام‌سازی با گوشی» کلیک کنید.');
                }
              } catch (err) {
                log('[ERROR] Sync failed: ' + err.message);
              }
            }

            async function addNewTask() {
              const title = prompt('عنوان کار جدید را وارد کنید:');
              if (!title) return;
              const res = await fetch('/api/tasks', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', 'X-Sync-Token': authToken },
                body: JSON.stringify({ title: title, isCompleted: false, priority: 'متوسط' })
              });
              if (res.ok) syncData();
            }

            async function addNewNote() {
              const title = prompt('عنوان یادداشت:');
              const content = prompt('متن یادداشت:');
              if (!content) return;
              const res = await fetch('/api/notes', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', 'X-Sync-Token': authToken },
                body: JSON.stringify({ title: title || 'یادداشت جدید', content: content, colorHex: '#FEF3C7' })
              });
              if (res.ok) syncData();
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }
}
