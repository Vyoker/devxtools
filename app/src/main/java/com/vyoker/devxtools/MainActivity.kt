package com.vyoker.devxtools

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

/**
 * Devxtools v0.1.2 - meja kerja dev VyokerDEV dalam satu aplikasi.
 * Tab Muse dan GitHub adalah WebView yang tetap hidup (sesi tersimpan),
 * tab Termux adalah panel kendali native yang menjalankan perintah ke
 * aplikasi Termux asli lewat intent RUN_COMMAND dan menampilkan hasilnya.
 */
class MainActivity : Activity() {

    private data class WebService(
        val name: String,
        val url: String
    )

    private data class Project(
        val name: String,
        val folder: String
    )

    private enum class Purpose { NORMAL, PUSH_STATUS, SHELL_DETECT }

    companion object {
        private const val PREFS = "devxtools"
        private const val KEY_LAST_TAB = "last_tab"
        private const val KEY_PROJECTS = "projects_json"
        private const val KEY_SELECTED_PROJECT = "selected_project"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_SHELL = "shell_name"
        private const val KEY_SHELL_MANUAL = "shell_manual"
        private const val REQ_FILE = 1001
        private const val REQ_MEDIA = 1002
        private const val REQ_TERMUX_PERMISSION = 1003

        private const val TAB_MUSE = 0
        private const val TAB_TERMUX = 1
        private const val TAB_GITHUB = 2
        private const val TAB_COUNT = 3

        private const val TERMUX_PACKAGE = "com.termux"
        private const val TERMUX_PERMISSION = "com.termux.permission.RUN_COMMAND"
        private const val TERMUX_HOME = "/data/data/com.termux/files/home"
        private const val TERMUX_FISH = "/data/data/com.termux/files/usr/bin/fish"
        private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val TERMUX_ZSH = "/data/data/com.termux/files/usr/bin/zsh"
        private const val COMMAND_TIMEOUT_MS = 180_000L

        private val COL_BG = Color.parseColor("#050B14")
        private val COL_PANEL = Color.parseColor("#0B1626")
        private val COL_PANEL_LIGHT = Color.parseColor("#12233C")
        private val COL_CYAN = Color.parseColor("#22D3EE")
        private val COL_GOLD = Color.parseColor("#D4A94E")
        private val COL_GREEN = Color.parseColor("#3FB950")
        private val COL_RED = Color.parseColor("#F85149")
        private val COL_TEXT = Color.parseColor("#E6F4FF")
        private val COL_MUTED = Color.parseColor("#8AA3B8")
    }

    private lateinit var container: FrameLayout
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private var splash: FrameLayout? = null
    private var blankOverlay: FrameLayout? = null
    private lateinit var blankTitle: TextView
    private lateinit var blankMessage: TextView
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastConsole = Array(TAB_COUNT) { "" }
    private val lastError = Array(TAB_COUNT) { "" }
    private val lastHttp = Array(TAB_COUNT) { "" }

    private val webViews = arrayOfNulls<WebView>(TAB_COUNT)
    private var termuxPanel: ScrollView? = null
    private val tabRoots = mutableListOf<LinearLayout>()
    private val tabLabels = mutableListOf<TextView>()
    private var currentIndex = TAB_MUSE
    private var lastBackTime = 0L

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null
    private var popupWebView: WebView? = null

    // Keadaan panel Termux
    private val projects = mutableListOf<Project>()
    private var selectedProject = 0
    private var termuxStatusText: TextView? = null
    private var projectChipsRow: LinearLayout? = null
    private var shellChipsRow: LinearLayout? = null
    private var commandTitleText: TextView? = null
    private var shellName = "bash"
    private var shellManual = false
    private var shellDetectTried = false
    private var commandInput: EditText? = null
    private var outputText: TextView? = null
    private var runningBar: ProgressBar? = null
    private val termuxButtons = mutableListOf<TextView>()
    private var commandRunning = false
    private var nextExecutionId = 1000
    private var pendingExecutionId = -1
    private var pendingLabel = ""
    private var pendingPurpose = Purpose.NORMAL
    private var timeoutRunnable: Runnable? = null

    private fun webService(index: Int): WebService? = when (index) {
        TAB_MUSE -> WebService("Muse", "https://muse.ai")
        TAB_GITHUB -> WebService("GitHub", "https://github.com/Vyoker")
        else -> null
    }

    private fun tabName(index: Int): String = when (index) {
        TAB_MUSE -> "Muse"
        TAB_TERMUX -> "Termux"
        else -> "GitHub"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = COL_BG
        window.navigationBarColor = COL_BG

        CookieManager.getInstance().setAcceptCookie(true)
        loadProjects()

        TermuxResultService.listener = { result -> onTermuxResult(result) }

        setContentView(buildUi())

        val saved = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_LAST_TAB, TAB_MUSE)
        selectTab(saved.coerceIn(0, TAB_COUNT - 1))

        mainHandler.postDelayed({
            splash?.animate()?.alpha(0f)?.setDuration(350)?.withEndAction {
                splash?.visibility = View.GONE
                splash = null
            }?.start()
        }, 900)
    }

    override fun onResume() {
        super.onResume()
        refreshTermuxStatus()
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COL_BG)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COL_PANEL)
            setPadding(dp(14), dp(8), dp(6), dp(8))
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(TextView(this).apply {
            text = "DEVXTOOLS"
            textSize = 18f
            setTextColor(COL_TEXT)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.18f
        })
        statusText = TextView(this).apply {
            text = "MENYIAPKAN MEJA KERJA"
            textSize = 10f
            setTextColor(COL_CYAN)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
        }
        titleBox.addView(statusText)
        topBar.addView(titleBox)

        topBar.addView(TextView(this).apply {
            text = "⋮"
            textSize = 24f
            setTextColor(COL_GOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener { showMenu() }
        })
        root.addView(topBar)

        root.addView(View(this).apply {
            setBackgroundColor(COL_GOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(COL_CYAN)
            progressBackgroundTintList = ColorStateList.valueOf(COL_PANEL)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3))
            visibility = View.INVISIBLE
        }
        root.addView(progressBar)

        container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setBackgroundColor(COL_BG)
        }
        root.addView(container)
        splash = buildSplash()
        container.addView(splash)
        blankOverlay = buildBlankOverlay()
        container.addView(blankOverlay)

        root.addView(View(this).apply {
            setBackgroundColor(COL_PANEL_LIGHT)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(COL_PANEL)
            setPadding(dp(4), dp(6), dp(4), dp(8))
        }
        bottomBar.addView(buildTab(TAB_MUSE, "M", "Muse", Color.parseColor("#7C5CFF")))
        bottomBar.addView(buildTab(TAB_TERMUX, ">_", "Termux", COL_GREEN))
        bottomBar.addView(buildTab(TAB_GITHUB, "G", "GitHub", Color.parseColor("#E6EDF3")))
        root.addView(bottomBar)

        return root
    }

    private fun buildSplash(): FrameLayout {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(COL_BG)
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        center.addView(TextView(this).apply {
            text = ">_"
            textSize = 44f
            setTextColor(COL_GREEN)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        })
        center.addView(TextView(this).apply {
            text = "DEVXTOOLS"
            textSize = 34f
            setTextColor(COL_TEXT)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.24f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })
        center.addView(TextView(this).apply {
            text = "MUSE  •  TERMUX  •  GITHUB"
            textSize = 10f
            setTextColor(COL_GOLD)
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(22))
        })
        center.addView(ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(COL_CYAN)
        })
        frame.addView(center)
        return frame
    }

    private fun buildTab(index: Int, monogram: String, label: String, color: Int): LinearLayout {
        val tab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(2), dp(5), dp(2), dp(5))
            setOnClickListener { selectTab(index) }
        }
        tab.addView(TextView(this).apply {
            text = monogram
            textSize = 13f
            setTextColor(color)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COL_BG)
                setStroke(dp(2), color)
            }
        })
        val labelView = TextView(this).apply {
            text = label
            textSize = 10f
            setTextColor(COL_MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
            maxLines = 1
        }
        tab.addView(labelView)
        tabRoots.add(tab)
        tabLabels.add(labelView)
        return tab
    }

    private fun refreshTabStyles() {
        tabRoots.forEachIndexed { index, tab ->
            val selected = index == currentIndex
            tab.background = if (selected) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(COL_PANEL_LIGHT)
                }
            } else {
                null
            }
            tabLabels[index].setTextColor(if (selected) COL_TEXT else COL_MUTED)
        }
    }

    private fun selectTab(index: Int) {
        currentIndex = index
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_LAST_TAB, index).apply()

        webViews.forEach { it?.visibility = View.GONE }
        termuxPanel?.visibility = View.GONE
        hideBlankOverlay()
        progressBar.visibility = View.INVISIBLE

        if (index == TAB_TERMUX) {
            val panel = getOrCreateTermuxPanel()
            panel.visibility = View.VISIBLE
            statusText.text = if (commandRunning) {
                "TERMUX • PERINTAH BERJALAN"
            } else {
                "TERMUX • PANEL KENDALI"
            }
            refreshTermuxStatus()
            maybeAutoDetectShell()
        } else {
            val webView = getOrCreateWebView(index)
            webView.visibility = View.VISIBLE
            statusText.text = "${tabName(index).uppercase()} • ONLINE"
        }
        splash?.bringToFront()
        refreshTabStyles()
    }

    // ------------------------------------------------------- Panel kosong

    private fun buildBlankOverlay(): FrameLayout {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(242, 5, 11, 20))
            isClickable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(COL_PANEL)
                setStroke(dp(1), COL_PANEL_LIGHT)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                leftMargin = dp(24)
                rightMargin = dp(24)
            }
        }
        blankTitle = TextView(this).apply {
            text = "Halaman kosong"
            textSize = 20f
            setTextColor(COL_TEXT)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        blankMessage = TextView(this).apply {
            text = "Layanan selesai dimuat tetapi tidak menampilkan apa pun."
            textSize = 13f
            setTextColor(COL_MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        }
        panel.addView(blankTitle)
        panel.addView(blankMessage)
        panel.addView(actionButton("Muat ulang", true) {
            hideBlankOverlay()
            webViews[currentIndex]?.reload()
        })
        panel.addView(actionButton("Hapus sesi tab ini", false) {
            hideBlankOverlay()
            confirmClearSession()
        })
        panel.addView(actionButton("Buka di browser", false) { openExternal() })
        panel.addView(actionButton("Diagnosa", false) { showDiagnostics(currentIndex) })
        frame.addView(panel)
        return frame
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(if (primary) COL_BG else COL_CYAN)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(if (primary) COL_CYAN else COL_PANEL_LIGHT)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener { action() }
        }
    }

    private fun hideBlankOverlay() {
        blankOverlay?.visibility = View.GONE
    }

    private fun scheduleBlankCheck(index: Int) {
        mainHandler.postDelayed({
            if (index != currentIndex) return@postDelayed
            val webView = webViews[index] ?: return@postDelayed
            val service = webService(index) ?: return@postDelayed
            webView.evaluateJavascript(
                "(function(){return document.body ? document.body.innerText.trim().length : 0})()"
            ) { result ->
                if (index != currentIndex) return@evaluateJavascript
                val textLength = result?.trim('"')?.toIntOrNull() ?: 0
                if (textLength < 20) {
                    blankTitle.text = "${service.name} tidak tampil"
                    blankMessage.text =
                        "Halaman ${webView.url ?: service.url} selesai dimuat, " +
                            "tetapi isinya kosong. Coba muat ulang atau hapus sesi. " +
                            "Kalau tetap kosong, buka Diagnosa dan kirim isinya."
                    blankOverlay?.visibility = View.VISIBLE
                    blankOverlay?.bringToFront()
                    statusText.text = "${service.name.uppercase()} • HALAMAN KOSONG"
                } else {
                    hideBlankOverlay()
                }
            }
        }, 4500)
    }

    // ------------------------------------------------------------ WebView

    private fun getOrCreateWebView(index: Int): WebView {
        webViews[index]?.let { return it }
        val service = webService(index)!!
        val webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(COL_BG)
        }
        configureWebView(webView, index)
        container.addView(webView, 0)
        webViews[index] = webView
        webView.loadUrl(service.url)
        return webView
    }

    private fun configureWebView(webView: WebView, index: Int) {
        val service = webService(index)!!
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            builtInZoomControls = false
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean = handleUrl(index, request.url.toString())

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                handleUrl(index, url)

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (index == currentIndex) {
                    hideBlankOverlay()
                    progressBar.visibility = View.VISIBLE
                    statusText.text = "${service.name.uppercase()} • MEMUAT"
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                CookieManager.getInstance().flush()
                if (index == currentIndex) {
                    progressBar.visibility = View.INVISIBLE
                    statusText.text = "${service.name.uppercase()} • ONLINE"
                }
                scheduleBlankCheck(index)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                lastError[index] = "${error.errorCode} ${error.description} @ ${request.url}"
                if (request.isForMainFrame && index == currentIndex) {
                    progressBar.visibility = View.INVISIBLE
                    statusText.text = "${service.name.uppercase()} • GAGAL MEMUAT"
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                if (request.isForMainFrame) {
                    lastHttp[index] =
                        "HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase} @ ${request.url}"
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                lastError[index] = "Renderer WebView berhenti (crash=${detail.didCrash()})"
                if (index == currentIndex) {
                    toast("Halaman ${service.name} dimuat ulang")
                }
                view.reload()
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                lastConsole[index] =
                    "${consoleMessage.messageLevel()} ${consoleMessage.message()} " +
                        "(${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                return true
            }

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (index == currentIndex) {
                    progressBar.progress = newProgress
                    progressBar.visibility =
                        if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
                }
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    startActivityForResult(params.createIntent(), REQ_FILE)
                    true
                } catch (e: Exception) {
                    filePathCallback = null
                    toast("Tidak ada aplikasi pemilih file")
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                handlePermissionRequest(request)
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                val popup = WebView(this@MainActivity)
                popup.settings.javaScriptEnabled = true
                popup.settings.domStorageEnabled = true
                CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true)
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        popupView: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val popupUrl = request.url.toString()
                        val scheme = Uri.parse(popupUrl).scheme?.lowercase()
                        if (scheme == "http" || scheme == "https") {
                            view.loadUrl(popupUrl)
                        } else {
                            handleUrl(index, popupUrl)
                        }
                        popupView.destroy()
                        if (popupWebView === popupView) popupWebView = null
                        return true
                    }
                }
                popupWebView = popup
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onJsAlert(
                view: WebView, url: String, message: String, result: JsResult
            ): Boolean {
                AlertDialog.Builder(this@MainActivity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(service.name)
                    .setMessage(message)
                    .setPositiveButton("OK") { _, _ -> result.confirm() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsConfirm(
                view: WebView, url: String, message: String, result: JsResult
            ): Boolean {
                AlertDialog.Builder(this@MainActivity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(service.name)
                    .setMessage(message)
                    .setPositiveButton("OK") { _, _ -> result.confirm() }
                    .setNegativeButton("Batal") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsPrompt(
                view: WebView, url: String, message: String,
                defaultValue: String?, result: JsPromptResult
            ): Boolean {
                val input = EditText(this@MainActivity).apply {
                    setText(defaultValue ?: "")
                }
                AlertDialog.Builder(this@MainActivity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(service.name)
                    .setMessage(message)
                    .setView(input)
                    .setPositiveButton("OK") { _, _ -> result.confirm(input.text.toString()) }
                    .setNegativeButton("Batal") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }
        }

        webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(url, userAgent, contentDisposition, mimeType)
        })
    }

    private fun handleUrl(index: Int, url: String): Boolean {
        val scheme = Uri.parse(url).scheme?.lowercase() ?: return false
        if (scheme == "http" || scheme == "https" || scheme == "about" ||
            scheme == "data" || scheme == "blob"
        ) {
            return false
        }
        if (scheme == "tel" || scheme == "mailto" || scheme == "sms") {
            return try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                true
            } catch (e: Exception) {
                toast("Tidak bisa membuka tautan ini")
                true
            }
        }
        // Anti-redirect: scheme aplikasi native (intent://, github://,
        // market://, dan sejenisnya) tidak dibuka keluar dari tab.
        val fallback = try {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                .getStringExtra("browser_fallback_url")
        } catch (ignored: Exception) {
            null
        }
        lastError[index] = "Redirect aplikasi diblokir: $scheme"
        if (fallback != null) {
            webViews[index]?.loadUrl(fallback)
        } else if (index == currentIndex) {
            statusText.text = "${tabName(index).uppercase()} • TETAP DI WEB"
        }
        return true
    }

    // -------------------------------------------------------- Panel Termux

    private fun getOrCreateTermuxPanel(): ScrollView {
        termuxPanel?.let { return it }
        val scroll = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(COL_BG)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(20))
        }
        scroll.addView(content)

        // Kartu status koneksi
        val statusCard = card()
        statusCard.addView(sectionTitle("KONEKSI TERMUX"))
        termuxStatusText = TextView(this).apply {
            textSize = 13f
            setTextColor(COL_TEXT)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(6), 0, dp(10))
        }
        statusCard.addView(termuxStatusText)
        val statusButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        statusButtons.addView(smallButton("Panduan Setup", true) { showSetupGuide() })
        statusButtons.addView(smallButton("Minta Izin", false) { requestTermuxPermission() })
        statusButtons.addView(smallButton("Buka Termux", false) { openTermuxApp() })
        statusCard.addView(statusButtons)
        content.addView(statusCard)

        // Pilihan proyek
        content.addView(sectionTitle("PROYEK").apply {
            setPadding(dp(2), dp(16), 0, dp(8))
        })
        val chipsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        projectChipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipsScroll.addView(projectChipsRow)
        content.addView(chipsScroll)
        refreshProjectChips()

        val projectButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        projectButtons.addView(smallButton("Tambah Proyek", false) { showAddProject() })
        projectButtons.addView(smallButton("Hapus Proyek Ini", false) { confirmDeleteProject() })
        content.addView(projectButtons)

        // Pilihan shell Termux (tidak semua orang memakai fish)
        content.addView(sectionTitle("SHELL TERMUX").apply {
            setPadding(dp(2), dp(16), 0, dp(8))
        })
        shellChipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        content.addView(shellChipsRow)
        refreshShellChips()

        // Tombol git
        content.addView(sectionTitle("GIT").apply {
            setPadding(dp(2), dp(16), 0, dp(8))
        })
        val gitButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        gitButtons.addView(termuxActionButton("Status", false) {
            runInProject("git -c color.ui=never status --short --branch", "git status")
        })
        gitButtons.addView(termuxActionButton("Pull", false) {
            runInProject("git -c color.ui=never pull", "git pull")
        })
        gitButtons.addView(termuxActionButton("Push", true) { startPushFlow() })
        content.addView(gitButtons)

        // Perintah bebas
        commandTitleText = sectionTitle("PERINTAH BEBAS (${shellName.uppercase()})").apply {
            setPadding(dp(2), dp(16), 0, dp(8))
        }
        content.addView(commandTitleText)
        commandInput = EditText(this).apply {
            hint = "mis. git log --oneline -5"
            setHintTextColor(COL_MUTED)
            setTextColor(COL_TEXT)
            textSize = 14f
            typeface = Typeface.MONOSPACE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(false)
            minLines = 1
            maxLines = 3
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(COL_PANEL)
                setStroke(dp(1), COL_PANEL_LIGHT)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        content.addView(commandInput)
        val commandButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        commandButtons.addView(termuxActionButton("Jalankan", true) {
            val command = commandInput?.text?.toString()?.trim().orEmpty()
            if (command.isEmpty()) {
                toast("Isi perintah dulu")
            } else {
                saveHistory(command)
                runInProject(command, command)
            }
        })
        commandButtons.addView(smallButton("Riwayat", false) { showHistory() })
        content.addView(commandButtons)

        // Output
        val outputHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(16), 0, dp(8))
        }
        outputHeader.addView(sectionTitle("OUTPUT").apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(2), 0, 0, 0)
        })
        runningBar = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(COL_GREEN)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
            visibility = View.GONE
        }
        outputHeader.addView(runningBar)
        content.addView(outputHeader)

        val outputCard = card()
        outputText = TextView(this).apply {
            text = "Belum ada perintah dijalankan.\nPilih proyek, lalu tekan Status untuk tes koneksi."
            textSize = 12.5f
            setTextColor(COL_TEXT)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.15f)
        }
        outputCard.addView(outputText)
        content.addView(outputCard)

        val outputButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        outputButtons.addView(smallButton("Salin Output", false) {
            val text = outputText?.text?.toString().orEmpty()
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("output Devxtools", text))
            toast("Output disalin")
        })
        outputButtons.addView(smallButton("Bersihkan", false) {
            outputText?.text = ""
        })
        content.addView(outputButtons)

        content.addView(TextView(this).apply {
            text = "Perintah interaktif (editor, prompt kata sandi, OpenCode) " +
                "tetap lewat tombol Buka Termux. Output tampil setelah perintah selesai."
            textSize = 11.5f
            setTextColor(COL_MUTED)
            setPadding(dp(2), dp(14), dp(2), 0)
        })

        container.addView(scroll, 0)
        termuxPanel = scroll
        refreshTermuxStatus()
        return scroll
    }

    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(COL_PANEL)
                setStroke(dp(1), COL_PANEL_LIGHT)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(COL_GOLD)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
        }
    }

    private fun smallButton(label: String, primary: Boolean, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(if (primary) COL_BG else COL_CYAN)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(if (primary) COL_CYAN else COL_PANEL_LIGHT)
            }
            layoutParams = LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ).apply { rightMargin = dp(8) }
            setOnClickListener { action() }
        }
    }

    private fun termuxActionButton(label: String, primary: Boolean, action: () -> Unit): TextView {
        val button = smallButton(label, primary, action)
        termuxButtons.add(button)
        return button
    }

    private fun refreshShellChips() {
        val row = shellChipsRow ?: return
        row.removeAllViews()
        listOf("bash", "fish", "zsh").forEach { shell ->
            val selected = shell == shellName
            row.addView(TextView(this).apply {
                text = shell
                textSize = 13f
                setTextColor(if (selected) COL_BG else COL_TEXT)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(9), dp(18), dp(9))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(if (selected) COL_GREEN else COL_PANEL)
                    setStroke(dp(1), if (selected) COL_GREEN else COL_PANEL_LIGHT)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8) }
                setOnClickListener {
                    shellName = shell
                    shellManual = true
                    getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_SHELL, shell)
                        .putBoolean(KEY_SHELL_MANUAL, true).apply()
                    refreshShellChips()
                    commandTitleText?.text = "PERINTAH BEBAS (${shell.uppercase()})"
                    refreshTermuxStatus()
                }
            })
        }
    }

    private fun refreshProjectChips() {
        val row = projectChipsRow ?: return
        row.removeAllViews()
        if (projects.isEmpty()) {
            row.addView(TextView(this).apply {
                text = "Belum ada proyek. Ketuk Tambah Proyek, isi folder proyekmu di home Termux."
                textSize = 13f
                setTextColor(COL_MUTED)
                setPadding(dp(2), dp(4), dp(2), dp(4))
            })
            return
        }
        projects.forEachIndexed { index, project ->
            val selected = index == selectedProject
            row.addView(TextView(this).apply {
                text = project.name
                textSize = 13f
                setTextColor(if (selected) COL_BG else COL_TEXT)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(9), dp(14), dp(9))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(if (selected) COL_GREEN else COL_PANEL)
                    setStroke(dp(1), if (selected) COL_GREEN else COL_PANEL_LIGHT)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(8) }
                setOnClickListener {
                    selectedProject = index
                    getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt(KEY_SELECTED_PROJECT, index).apply()
                    refreshProjectChips()
                }
            })
        }
    }

    private fun currentProject(): Project? = projects.getOrNull(selectedProject)

    private fun refreshTermuxStatus() {
        val view = termuxStatusText ?: return
        val termuxVersion = try {
            packageManager.getPackageInfo(TERMUX_PACKAGE, 0).versionName
        } catch (e: Exception) {
            null
        }
        val permissionGranted = checkSelfPermission(TERMUX_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED
        view.text = buildString {
            if (termuxVersion != null) {
                append("Termux terpasang: v$termuxVersion\n")
            } else {
                append("Termux TIDAK terpasang\n")
            }
            append(
                if (permissionGranted) {
                    "Izin RUN_COMMAND: diberikan"
                } else {
                    "Izin RUN_COMMAND: BELUM diberikan"
                }
            )
            append("\nShell: $shellName")
            currentProject()?.let {
                append("\nProyek aktif: ${it.name} (~/").append(it.folder).append(")")
            }
        }
        view.setTextColor(
            if (termuxVersion != null && permissionGranted) COL_TEXT else COL_RED
        )
    }

    private fun requestTermuxPermission() {
        if (checkSelfPermission(TERMUX_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            toast("Izin sudah diberikan")
            refreshTermuxStatus()
            return
        }
        requestPermissions(arrayOf(TERMUX_PERMISSION), REQ_TERMUX_PERMISSION)
        // Sebagian perangkat hanya mengizinkan lewat Pengaturan,
        // jadi beri jalan pintasnya juga.
        mainHandler.postDelayed({
            if (checkSelfPermission(TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Izin belum diberikan")
                    .setMessage(
                        "Buka Pengaturan > Aplikasi > Devxtools > Izin > " +
                            "Izin tambahan > Run commands in Termux environment, lalu izinkan."
                    )
                    .setPositiveButton("Buka Pengaturan") { _, _ -> openAppSettings() }
                    .setNegativeButton("Nanti", null)
                    .show()
            }
        }, 1200)
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            toast("Tidak bisa membuka Pengaturan")
        }
    }

    private fun openTermuxApp() {
        val intent = packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
        if (intent == null) {
            toast("Termux tidak terpasang")
        } else {
            startActivity(intent)
        }
    }

    private fun showSetupGuide() {
        val setupCommand = if (shellName == "fish") {
            "mkdir -p ~/.termux; grep -qx 'allow-external-apps=true' " +
                "~/.termux/termux.properties 2>/dev/null; or echo 'allow-external-apps=true' " +
                ">> ~/.termux/termux.properties; cat ~/.termux/termux.properties"
        } else {
            "mkdir -p ~/.termux; grep -qx 'allow-external-apps=true' " +
                "~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' " +
                ">> ~/.termux/termux.properties; cat ~/.termux/termux.properties"
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Setup Termux (sekali saja)")
            .setMessage(
                "1. Di Termux ($shellName), jalankan perintah ini:\n\n$setupCommand\n\n" +
                    "2. Tutup Termux sepenuhnya lalu buka lagi.\n\n" +
                    "3. Di Devxtools tekan Minta Izin, atau lewat Pengaturan > " +
                    "Aplikasi > Devxtools > Izin > Izin tambahan > " +
                    "Run commands in Termux environment.\n\n" +
                    "4. Kembali ke sini dan tekan Status untuk tes.\n\n" +
                    "Keamanan: izin ini hanya berikan ke Devxtools, " +
                    "jangan ke aplikasi lain."
            )
            .setPositiveButton("Salin Perintah") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("setup Termux", setupCommand))
                toast("Perintah setup disalin, tempel di Termux")
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    // ------------------------------------------------- Eksekusi ke Termux

    private fun projectWorkdir(project: Project): String {
        val folder = project.folder.trim()
        return when {
            folder.startsWith("/") -> folder
            folder.startsWith("~/") -> TERMUX_HOME + folder.substring(1)
            folder == "~" -> TERMUX_HOME
            else -> "$TERMUX_HOME/$folder"
        }
    }

    private fun runInProject(command: String, label: String, purpose: Purpose = Purpose.NORMAL) {
        val project = currentProject()
        if (project == null) {
            toast("Belum ada proyek, tambah dulu")
            return
        }
        runTermuxCommand(command, projectWorkdir(project), label, purpose)
    }

    private fun maybeAutoDetectShell() {
        // Deteksi shell login Termux lewat symlink ~/.termux/shell (diatur chsh).
        // Hanya sekali per sesi, dan tidak menimpa pilihan manual pengguna.
        if (shellManual || shellDetectTried || commandRunning) return
        if (checkSelfPermission(TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) return
        shellDetectTried = true
        runTermuxCommand(
            "s=\$(readlink ~/.termux/shell 2>/dev/null); " +
                "[ -z \"\$s\" ] && s=\"\$SHELL\"; basename \"\$s\"",
            TERMUX_HOME,
            "deteksi shell",
            Purpose.SHELL_DETECT,
            forceShell = "bash"
        )
    }

    private fun runTermuxCommand(
        command: String,
        workdir: String,
        label: String,
        purpose: Purpose,
        forceShell: String? = null
    ) {
        val effectiveShell = forceShell ?: shellName
        if (commandRunning) {
            toast("Perintah sebelumnya masih berjalan")
            return
        }
        val termuxInstalled = try {
            packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            true
        } catch (e: Exception) {
            false
        }
        if (!termuxInstalled) {
            setOutput("Termux tidak terpasang di perangkat ini.")
            return
        }
        if (checkSelfPermission(TERMUX_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            setOutput(
                "Izin RUN_COMMAND belum diberikan.\n" +
                    "Tekan Minta Izin, lalu ikuti Panduan Setup."
            )
            requestTermuxPermission()
            return
        }

        val executionId = nextExecutionId++
        pendingExecutionId = executionId
        pendingLabel = label
        pendingPurpose = purpose
        setRunning(true)
        setOutput("$ $label\nMenjalankan di Termux...")

        val resultIntent = Intent(this, TermuxResultService::class.java).apply {
            putExtra(TermuxResultService.EXTRA_EXECUTION_ID, executionId)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Termux mengisi bundle hasil ke intent ini, jadi harus mutable.
            flags = flags or PendingIntent.FLAG_MUTABLE
        }
        val pendingIntent = PendingIntent.getService(this, executionId, resultIntent, flags)

        val intent = Intent().apply {
            setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
            action = "com.termux.RUN_COMMAND"
            putExtra(
                "com.termux.RUN_COMMAND_PATH",
                when (effectiveShell) {
                    "fish" -> TERMUX_FISH
                    "zsh" -> TERMUX_ZSH
                    else -> TERMUX_BASH
                }
            )
            putExtra(
                "com.termux.RUN_COMMAND_ARGUMENTS",
                when (effectiveShell) {
                    "fish" -> arrayOf("--no-config", "-c", command)
                    "zsh" -> arrayOf("-f", "-c", command)
                    else -> arrayOf("--noprofile", "--norc", "-c", command)
                }
            )
            putExtra("com.termux.RUN_COMMAND_WORKDIR", workdir)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "Devxtools: $label")
            putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pendingIntent)
        }

        try {
            startService(intent)
        } catch (e: Exception) {
            setRunning(false)
            pendingExecutionId = -1
            setOutput(
                "Gagal mengirim perintah ke Termux: ${e.message}\n\n" +
                    "Cek Panduan Setup: allow-external-apps=true dan izin RUN_COMMAND."
            )
            return
        }

        val timeout = Runnable {
            if (pendingExecutionId == executionId) {
                setRunning(false)
                pendingExecutionId = -1
                setOutput(
                    "$ $label\n\nBelum ada hasil setelah 3 menit. Perintah mungkin " +
                        "masih berjalan di Termux, atau setup belum lengkap " +
                        "(allow-external-apps / izin). Cek Termux asli dan Panduan Setup."
                )
                if (currentIndex == TAB_TERMUX) {
                    statusText.text = "TERMUX • TIDAK ADA HASIL"
                }
            }
        }
        timeoutRunnable = timeout
        mainHandler.postDelayed(timeout, COMMAND_TIMEOUT_MS)
    }

    private fun onTermuxResult(result: TermuxResultService.Result) {
        if (result.executionId != pendingExecutionId) return
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        pendingExecutionId = -1
        setRunning(false)

        val purpose = pendingPurpose
        pendingPurpose = Purpose.NORMAL
        val label = pendingLabel

        if (purpose == Purpose.SHELL_DETECT) {
            val detected = stripAnsi(result.stdout).trim().lowercase()
                .lines().firstOrNull()?.trim()
                ?.takeIf { it in listOf("bash", "fish", "zsh") } ?: "bash"
            if (!shellManual) {
                shellName = detected
                getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_SHELL, detected).apply()
                refreshShellChips()
                commandTitleText?.text = "PERINTAH BEBAS (${detected.uppercase()})"
            }
            setOutput(
                "Shell Termux terdeteksi otomatis: $detected.\n" +
                    "Bisa diganti kapan saja lewat chip SHELL TERMUX."
            )
            if (currentIndex == TAB_TERMUX) {
                statusText.text = "TERMUX • PANEL KENDALI"
            }
            refreshTermuxStatus()
            return
        }

        val body = buildString {
            append("$ ").append(label).append("\n\n")
            if (result.stdout.isNotBlank()) {
                append(stripAnsi(result.stdout).trimEnd()).append("\n")
            }
            if (result.stderr.isNotBlank()) {
                append(stripAnsi(result.stderr).trimEnd()).append("\n")
            }
            if (result.err != -1 && result.errmsg.isNotBlank()) {
                append("\n[Termux] ").append(stripAnsi(result.errmsg).trim()).append("\n")
            }
            append("\n[exit ").append(result.exitCode).append("]")
            if (result.exitCode == 0 && result.err == -1) {
                append(" selesai")
            } else {
                append(" gagal / perlu dicek")
            }
        }
        setOutput(body)
        if (currentIndex == TAB_TERMUX) {
            statusText.text = if (result.exitCode == 0 && result.err == -1) {
                "TERMUX • SELESAI"
            } else {
                "TERMUX • PERINTAH GAGAL"
            }
        }
        refreshTermuxStatus()

        if (purpose == Purpose.PUSH_STATUS && result.exitCode == 0 && result.err == -1) {
            showPushConfirm(stripAnsi(result.stdout))
        }
    }

    private fun stripAnsi(text: String): String {
        return text
            .replace(Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]"), "")
            .replace(Regex("\u001B\\][^\u0007\u001B]*(\u0007|\u001B\\\\)"), "")
            .replace(Regex("\u001B[@-Z\\-_]"), "")
            .replace("\r", "")
    }

    private fun setRunning(running: Boolean) {
        commandRunning = running
        runningBar?.visibility = if (running) View.VISIBLE else View.GONE
        termuxButtons.forEach { button ->
            button.isEnabled = !running
            button.alpha = if (running) 0.45f else 1f
        }
        if (running && currentIndex == TAB_TERMUX) {
            statusText.text = "TERMUX • PERINTAH BERJALAN"
        }
    }

    private fun setOutput(text: String) {
        outputText?.text = text
    }

    // ------------------------------------------------------------ Push git

    private fun startPushFlow() {
        runInProject(
            "git -c color.ui=never status --short --branch",
            "git status (sebelum push)",
            Purpose.PUSH_STATUS
        )
    }

    private fun showPushConfirm(statusOutput: String) {
        val project = currentProject() ?: return
        val changedLines = statusOutput.lines()
            .filter { it.isNotBlank() && !it.startsWith("##") }
        if (changedLines.isEmpty()) {
            AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Tidak ada perubahan")
                .setMessage(
                    "Folder ${project.name} bersih, tidak ada file yang berubah.\n\n$statusOutput"
                )
                .setPositiveButton("Tutup", null)
                .show()
            return
        }
        val input = EditText(this).apply {
            hint = "Pesan commit, mis. Update v0.1 : catatan"
            setTextColor(Color.BLACK)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(TextView(this@MainActivity).apply {
                text = "File yang akan ikut ter-commit di ${project.name}:\n\n" +
                    changedLines.joinToString("\n") +
                    "\n\nPeriksa daftar ini. File yang tidak seharusnya ikut " +
                    "(ZIP, panduan push) batalkan dulu dan bersihkan di Termux."
                textSize = 13f
            })
            addView(input)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Push ${project.name}")
            .setView(container)
            .setPositiveButton("Add + Commit + Push") { _, _ ->
                val message = input.text.toString().trim()
                if (message.isEmpty()) {
                    toast("Pesan commit kosong, push dibatalkan")
                } else {
                    val escaped = message.replace("\\", "\\\\").replace("'", "\\'")
                    val chain = if (shellName == "fish") "; and " else " && "
                    runInProject(
                        "git -c color.ui=never add -A" + chain +
                            "git -c color.ui=never commit -m '$escaped'" + chain +
                            "git -c color.ui=never push origin main",
                        "git add + commit + push"
                    )
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ------------------------------------------------------ Proyek & riwayat

    private fun loadProjects() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_PROJECTS, null)
        // Pengguna lama (v0.1.1) memakai fish; instal baru mulai dari bash,
        // shell bawaan Termux. Pilihan bisa diganti lewat chip SHELL TERMUX.
        shellName = prefs.getString(KEY_SHELL, if (json != null) "fish" else "bash")
            ?.takeIf { it in listOf("bash", "fish", "zsh") } ?: "bash"
        shellManual = prefs.getBoolean(KEY_SHELL_MANUAL, false)
        projects.clear()
        if (json != null) {
            try {
                val array = JSONArray(json)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    projects.add(Project(item.getString("name"), item.getString("folder")))
                }
            } catch (ignored: Exception) {
                projects.clear()
            }
        }
        // Bersihkan daftar bawaan v0.1.1 yang berisi proyek pribadi pembuatnya,
        // supaya pengguna baru mulai dari daftar kosong dan menambah proyeknya sendiri.
        val legacyDefaults = listOf("zona-penyintas", "routercloud", "vyarc")
        if (projects.map { it.folder } == legacyDefaults) {
            projects.clear()
            saveProjects()
        }
        selectedProject = if (projects.isEmpty()) 0
        else prefs.getInt(KEY_SELECTED_PROJECT, 0).coerceIn(0, projects.size - 1)
    }

    private fun saveProjects() {
        val array = JSONArray()
        projects.forEach { project ->
            array.put(JSONObject().apply {
                put("name", project.name)
                put("folder", project.folder)
            })
        }
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROJECTS, array.toString()).apply()
    }

    private fun showAddProject() {
        val nameInput = EditText(this).apply {
            hint = "Nama tampil, mis. devxtools"
            setTextColor(Color.BLACK)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val folderInput = EditText(this).apply {
            hint = "Folder di home Termux, mis. devxtools"
            setTextColor(Color.BLACK)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(nameInput)
            addView(folderInput)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Tambah Proyek")
            .setView(container)
            .setPositiveButton("Tambah") { _, _ ->
                val folder = folderInput.text.toString().trim()
                val name = nameInput.text.toString().trim().ifEmpty { folder }
                if (folder.isEmpty()) {
                    toast("Folder kosong")
                } else {
                    projects.add(Project(name, folder))
                    selectedProject = projects.size - 1
                    saveProjects()
                    getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt(KEY_SELECTED_PROJECT, selectedProject).apply()
                    refreshProjectChips()
                    refreshTermuxStatus()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteProject() {
        val project = currentProject() ?: return
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Hapus proyek ${project.name}?")
            .setMessage("Hanya dari daftar Devxtools. Folder aslinya di Termux tidak disentuh.")
            .setPositiveButton("Hapus") { _, _ ->
                projects.removeAt(selectedProject)
                selectedProject = if (projects.isEmpty()) 0
                else selectedProject.coerceIn(0, projects.size - 1)
                saveProjects()
                refreshProjectChips()
                refreshTermuxStatus()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun loadHistory(): MutableList<String> {
        val json = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null) ?: return mutableListOf()
        val list = mutableListOf<String>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                list.add(array.getString(i))
            }
        } catch (ignored: Exception) {
            // Riwayat rusak diabaikan, mulai dari kosong.
        }
        return list
    }

    private fun saveHistory(command: String) {
        val history = loadHistory()
        history.remove(command)
        history.add(0, command)
        val trimmed = history.take(20)
        val array = JSONArray()
        trimmed.forEach { array.put(it) }
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    private fun showHistory() {
        val history = loadHistory()
        if (history.isEmpty()) {
            toast("Riwayat masih kosong")
            return
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Riwayat Perintah")
            .setItems(history.toTypedArray()) { _, which ->
                commandInput?.setText(history[which])
                commandInput?.setSelection(history[which].length)
            }
            .show()
    }

    // --------------------------------------------------------------- Menu

    private fun showMenu() {
        if (currentIndex == TAB_TERMUX) {
            val items = arrayOf(
                "Panduan Setup Termux",
                "Minta Izin RUN_COMMAND",
                "Buka Termux Asli",
                "Tentang Devxtools"
            )
            AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Devxtools • Termux")
                .setItems(items) { _, which ->
                    when (which) {
                        0 -> showSetupGuide()
                        1 -> requestTermuxPermission()
                        2 -> openTermuxApp()
                        3 -> showAbout()
                    }
                }
                .show()
            return
        }
        val service = webService(currentIndex) ?: return
        val items = arrayOf(
            "Muat ulang ${service.name}",
            "Buka di browser",
            "Hapus sesi ${service.name}",
            "Diagnosa",
            "Tentang Devxtools"
        )
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Devxtools • ${service.name}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> webViews[currentIndex]?.reload()
                    1 -> openExternal()
                    2 -> confirmClearSession()
                    3 -> showDiagnostics(currentIndex)
                    4 -> showAbout()
                }
            }
            .show()
    }

    private fun openExternal() {
        val service = webService(currentIndex) ?: return
        val url = webViews[currentIndex]?.url ?: service.url
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("Tidak ada browser untuk membuka tautan")
        }
    }

    private fun confirmClearSession() {
        val service = webService(currentIndex) ?: return
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Hapus sesi ${service.name}?")
            .setMessage(
                "Cookie dan data situs ${service.name} di Devxtools akan dihapus. " +
                    "Kamu harus login lagi di tab ini. Tab lain tidak terpengaruh."
            )
            .setPositiveButton("Hapus") { _, _ -> clearSession(currentIndex) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun clearSession(index: Int) {
        val service = webService(index) ?: return
        val webView = webViews[index]
        webView?.clearCache(true)
        webView?.clearHistory()
        webView?.clearFormData()

        val cookieManager = CookieManager.getInstance()
        val host = URI(service.url).host ?: ""
        val cookieHeader = cookieManager.getCookie(service.url)
        if (!cookieHeader.isNullOrEmpty()) {
            cookieHeader.split(";").forEach { part ->
                val name = part.trim().substringBefore("=")
                if (name.isNotEmpty()) {
                    val expired = "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
                    cookieManager.setCookie(service.url, expired)
                    cookieManager.setCookie("https://$host", "$expired; Domain=$host")
                    cookieManager.setCookie("https://$host", "$expired; Domain=.$host")
                }
            }
        }
        cookieManager.flush()
        WebStorage.getInstance().deleteOrigin("https://$host")

        toast("Sesi ${service.name} dihapus")
        webView?.loadUrl(service.url)
    }

    private fun showDiagnostics(index: Int) {
        val service = webService(index) ?: return
        val webView = webViews[index]
        val webViewVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WebView.getCurrentWebViewPackage()?.versionName ?: "tidak diketahui"
        } else {
            "tidak diketahui"
        }
        val message = buildString {
            append("Layanan: ${service.name}\n")
            append("URL aktif: ${webView?.url ?: "-"}\n")
            append("Judul: ${webView?.title ?: "-"}\n")
            append("Versi WebView: $webViewVersion\n")
            append("User-agent: ${webView?.settings?.userAgentString ?: "-"}\n\n")
            append("Error terakhir: ${lastError[index].ifEmpty { "-" }}\n\n")
            append("HTTP terakhir: ${lastHttp[index].ifEmpty { "-" }}\n\n")
            append("Console terakhir: ${lastConsole[index].ifEmpty { "-" }}")
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Diagnosa ${service.name}")
            .setMessage(message)
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Devxtools v0.1.2")
            .setMessage(
                "Meja kerja dev VyokerDEV: Muse, Termux, dan GitHub " +
                    "dalam satu aplikasi.\n\n" +
                    "Tab Termux menjalankan perintah ke aplikasi Termux asli " +
                    "lewat intent RUN_COMMAND resmi. Devxtools tidak menyimpan " +
                    "kata sandi dan tidak menyuntik script ke halaman mana pun."
            )
            .setPositiveButton("Tutup", null)
            .show()
    }

    // ----------------------------------------------------------- Download

    private fun startDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        if (url.startsWith("blob:") || url.startsWith("data:")) {
            toast("Unduhan jenis ini belum bisa di Devxtools, coba buka di browser")
            return
        }
        try {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent ?: "")
                CookieManager.getInstance().getCookie(url)?.let {
                    addRequestHeader("Cookie", it)
                }
                setTitle(fileName)
                setDescription("Mengunduh dari Devxtools")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            toast("Mengunduh $fileName")
        } catch (e: Exception) {
            toast("Gagal memulai unduhan")
        }
    }

    // ----------------------------------------------------------- Izin media

    private fun handlePermissionRequest(request: PermissionRequest) {
        val needed = mutableListOf<String>()
        request.resources.forEach { resource ->
            when (resource) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                        PackageManager.PERMISSION_GRANTED
                    ) needed.add(Manifest.permission.RECORD_AUDIO)
                PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    if (checkSelfPermission(Manifest.permission.CAMERA) !=
                        PackageManager.PERMISSION_GRANTED
                    ) needed.add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            request.grant(request.resources)
        } else {
            pendingPermission?.deny()
            pendingPermission = request
            requestPermissions(needed.toTypedArray(), REQ_MEDIA)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQ_MEDIA -> {
                val request = pendingPermission
                pendingPermission = null
                if (request != null) {
                    if (grantResults.isNotEmpty() &&
                        grantResults.all { it == PackageManager.PERMISSION_GRANTED }
                    ) {
                        request.grant(request.resources)
                    } else {
                        request.deny()
                        toast("Izin mikrofon/kamera ditolak")
                    }
                }
            }
            REQ_TERMUX_PERMISSION -> {
                refreshTermuxStatus()
                if (grantResults.isNotEmpty() &&
                    grantResults.all { it == PackageManager.PERMISSION_GRANTED }
                ) {
                    toast("Izin Termux diberikan")
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE) {
            val callback = filePathCallback
            filePathCallback = null
            if (callback == null) return
            val results = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            callback.onReceiveValue(results)
        }
    }

    // -------------------------------------------------------------- Sistem

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (currentIndex != TAB_TERMUX) {
            val webView = webViews[currentIndex]
            if (webView != null && webView.canGoBack()) {
                webView.goBack()
                return
            }
        }
        val now = System.currentTimeMillis()
        if (now - lastBackTime < 2000) {
            super.onBackPressed()
        } else {
            lastBackTime = now
            toast("Tekan sekali lagi untuk keluar dari Devxtools")
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        TermuxResultService.listener = null
        popupWebView?.destroy()
        webViews.forEach { it?.destroy() }
        super.onDestroy()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
