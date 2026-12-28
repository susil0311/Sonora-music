package moe.susil.sonora.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.susil.sonora.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import moe.susil.sonora.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import moe.susil.sonora.data.web.QuietWebChromeClient

private fun isMusicPage(url: String?): Boolean {
    val uri = url?.let { android.net.Uri.parse(it) } ?: return false
    return uri.scheme == "https" && uri.host == "music.youtube.com" &&
        (uri.port == -1 || uri.port == 443)
}

// Inspect layout only on Music. Never inspect Google's credential form.
private const val LOGIN_FLAG = """(function () {
    const value = window.ytcfg.get('LOGGED_IN');
    return value === true || value === 'true' || value === 1 || value === '1';
})()"""

private const val MUSIC_LAYOUT = """
(function() {
    if (location.origin !== 'https://music.youtube.com' || document.readyState === 'loading') return 0;
    // 0 = unstyled, 1 = signed out, 2 = account ready, 3 = rendered but pending.
    const shown = selector => Array.from(document.querySelectorAll(selector)).some(node => {
        const rect = node.getBoundingClientRect();
        const style = getComputedStyle(node);
        return rect.width > 0 && rect.height > 0 && style.visibility === 'visible' &&
            style.opacity !== '0' && rect.bottom > 0 && rect.top < window.innerHeight;
    });
    if (!document.styleSheets.length) return 0;
    const avatar = shown('ytmusic-nav-bar ytmusic-settings-button-renderer, ytmusic-nav-bar #right-content img[src*="ggpht.com"], ytmusic-nav-bar img[src*="yt3."], ytmusic-nav-bar img[src*="googleusercontent.com"], ytmusic-settings-button-renderer #img, ytmusic-settings-button-renderer yt-img-shadow, ytmusic-nav-bar [aria-haspopup="menu"] img, ytmusic-mobile-topbar-renderer img[src*="yt3."]') ||
        shown('#avatar-btn, ytmusic-nav-bar #avatar, ytmusic-settings-button-renderer img, ytmusic-settings-button-renderer button, ytmusic-settings-button-renderer [role="button"], ytmusic-settings-button-renderer #avatar');
    if (!avatar && !shown('ytmusic-nav-bar, ytmusic-header-renderer, ytmusic-app-layout #content button, [role="banner"]')) return 0;
    if (!window.ytcfg || typeof window.ytcfg.get !== 'function') return 3;
    if (window.ytcfg.get('LOGGED_IN') === false) return 1;
    return $LOGIN_FLAG && avatar ? 2 : 3;
})()
"""

private const val MUSIC_ORIGIN = "https://music.youtube.com"

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin" +
        "?ltmpl=music&service=youtube&prompt=select_account" +
    "&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private const val TAG = "Sonora"

/**
 * In-app Google sign-in for YouTube Music, and the way to change which channel
 * it listens as.
 *
 * [WebSessionMode.SIGN_IN] loads the standard Google web login with
 * `continue=music.youtube.com`. The user authenticates directly against
 * accounts.google.com (2FA, passkeys etc. all work — it's the real page). When
 * Google redirects back to music.youtube.com the listener confirms the profile
 * shown by the live page. This deliberately leaves a multiple-channel account
 * enough time to choose its Personal or Brand identity before anything is
 * saved. The browser's local Google cookies are cleared on the way in without
 * visiting Google's logout endpoint, so adding an account cannot invalidate a
 * previously saved session.
 *
 * [WebSessionMode.SWITCH_CHANNEL] keeps those cookies and opens YouTube Music
 * itself, so the listener can use the avatar menu's own Accounts list — the one
 * screen that authoritatively knows which channels exist and which is which.
 * Nothing is taken automatically there: the session is read when they say so,
 * by raising [captureRequest].
 *
 * Either way what is read is the page's own `ytcfg`, not a guess made later
 * from a server-side fetch. The credential itself never passes through app code.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtMusicLoginScreen(
    mode: WebSessionMode,
    /** Cookie snapshot to install before opening an existing account's channel picker. */
    initialCookie: String? = null,
    onCaptured: (CapturedSession) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Raise to take the session from the page as it stands. Ignored at its
     * initial value, so arriving on the screen doesn't capture anything.
     */
    captureRequest: Int = 0,
    /** Told when a capture was asked for and there was no session to take. */
    onCaptureUnavailable: () -> Unit = {},
    /** True once a signed-in YouTube Music page is available for confirmation. */
    onPageReady: (Boolean) -> Unit = {},
    /** Display only the current hostname in the browser header. */
    onNavigation: (String?, Boolean) -> Unit = { _, _ -> },
    /** For a host that needs the WebView set up differently — the TV app, for its remote. */
    configureWebView: (WebView) -> Unit = {},
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnUnavailable by rememberUpdatedState(onCaptureUnavailable)
    val navigation by rememberUpdatedState(onNavigation)
    val currentOnPageReady by rememberUpdatedState(onPageReady)

    var generation by remember { mutableStateOf(0) }
    var waiting by remember { mutableStateOf(false) }
    var stalled by remember { mutableStateOf(false) }
    var retried by remember { mutableStateOf(false) }
    var retryProfile by remember { mutableStateOf(false) }
    var confirmedPage by remember { mutableStateOf(false) }

    LaunchedEffect(generation) {
        val view = webView ?: return@LaunchedEffect
        if ((!waiting && !retryProfile) || stalled) return@LaunchedEffect
        retryProfile = false
        val token = generation
        var layoutChecks = 0
        var accountChecks = 0
        while (if (waiting) layoutChecks < 40 else accountChecks < 30) {
            if (waiting) layoutChecks++ else accountChecks++
            kotlinx.coroutines.delay(if (waiting) 300L else 1_000L)
            if (token != generation) return@LaunchedEffect
            if (isMusicPage(view.url)) {
                val result = kotlinx.coroutines.CompletableDeferred<String?>()
                view.evaluateJavascript(MUSIC_LAYOUT) { result.complete(it) }
                val state = kotlinx.coroutines.withTimeoutOrNull(500L) { result.await() }
                if (token != generation) return@LaunchedEffect
                if (!isMusicPage(view.url)) continue
                if (state != "1" && state != "2" && state != "3") continue
                if (waiting) {
                    view.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    waiting = false
                    retried = false
                    navigation("music.youtube.com", false)
                }
                if (state == "1") continue
                if (state == "2") {
                    val session = CookieManager.getInstance().getCookie(MUSIC_ORIGIN)
                    if (session == null || !AuthStore.hasApiSid(session)) continue
                    confirmedPage = true
                    currentOnPageReady(true)
                    return@LaunchedEffect
                }
            }
        }
        if (token != generation) return@LaunchedEffect
        if (!waiting) {
            retryProfile = isMusicPage(view.url)
            return@LaunchedEffect
        }
        if (!isMusicPage(view.url)) {
            waiting = false
            return@LaunchedEffect
        }
        if (!retried && android.net.Uri.parse(view.url ?: "").path.orEmpty() in listOf("", "/")) {
            retried = true
            view.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            view.reload()
            generation++
        } else {
            view.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            stalled = true
            navigation("music.youtube.com", false)
        }
    }

    LaunchedEffect(captureRequest) {
        if (captureRequest == 0) return@LaunchedEffect
        val view = webView
        if (view == null || !confirmedPage || !isMusicPage(view.url)) currentOnUnavailable()
        else captureFrom(view, currentOnCaptured, currentOnUnavailable)
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                if (mode == WebSessionMode.SIGN_IN) {
                    BrowserSession.clearGoogleCookies()
                } else initialCookie?.let(BrowserSession::installGoogleCookies)
                WebView(context).apply {
                    if (mode == WebSessionMode.SIGN_IN) {
                        clearCache(true)
                        clearHistory()
                        clearFormData()
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    webChromeClient = QuietWebChromeClient()
                    configureWebView(this)

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            generation++
                            retryProfile = false
                            confirmedPage = false
                            stalled = false
                            waiting = isMusicPage(url)
                            if (!waiting) retried = false
                            if (!retried) view?.settings?.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                            currentOnPageReady(false)
                            navigation(url?.let { android.net.Uri.parse(it).host }, true)
                        }

                        private fun showRetry(request: android.webkit.WebResourceRequest) {
                            if (!request.isForMainFrame || !isMusicPage(request.url.toString())) return
                            generation++
                            waiting = true
                            stalled = true
                            confirmedPage = false
                            currentOnPageReady(false)
                            navigation("music.youtube.com", false)
                        }

                        override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError) = showRetry(request)

                        override fun onReceivedHttpError(view: WebView, request: android.webkit.WebResourceRequest,
                            errorResponse: android.webkit.WebResourceResponse) = showRetry(request)

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url != view?.url || waiting) return
                            navigation(url?.let { android.net.Uri.parse(it).host }, false)
                        }
                    }

                    webView = this
                    loadUrl(if (mode == WebSessionMode.SIGN_IN) LOGIN_URL else "$MUSIC_ORIGIN/")
                }
            },
        )
        if (retryProfile && !waiting && !stalled) {
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.profile_unavailable))
                    Button(onClick = { generation++ }) { Text(stringResource(R.string.retry)) }
                }
            }
        }
        if (waiting) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    if (stalled) {
                        Text(stringResource(R.string.music_login_stalled))
                        Button(onClick = {
                            retried = false
                            stalled = false
                            generation++
                            webView?.let { view ->
                                if (isMusicPage(view.url)) view.reload() else view.loadUrl("$MUSIC_ORIGIN/")
                            }
                        }, modifier = Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.retry)) }
                    } else {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.music_login_loading), Modifier.padding(top = 16.dp))
                    }
                }
            }
        }
    }
}

/**
 * Takes the session from [view], if it is holding one.
 *
 * @return whether there was one to take. False means the cookie jar has no
 *   signing secret in it yet — the page is mid-login, or is not a YouTube page
 *   at all — and the caller should leave the screen open rather than saving
 *   something that cannot sign a request. See [AuthStore.hasApiSid].
 */
private fun captureFrom(
    view: WebView,
    onCaptured: (CapturedSession) -> Unit,
    onUnavailable: () -> Unit,
) {
    val cookies = CookieManager.getInstance().getCookie(MUSIC_ORIGIN)
    if (cookies == null || !AuthStore.hasApiSid(cookies)) {
        onUnavailable()
        return
    }
    // Flushed here rather than left to the WebView's own schedule: the screen
    // is usually closing in the next frame, and a cookie jar written after
    // that is a jar the next sign-in reads instead of this one.
    CookieManager.getInstance().flush()

    view.evaluateJavascript(YTCFG_PROBE) { raw ->
        val config = raw.parseConfig()
        val loggedIn = config?.get("loggedIn").let {
            it is JsonPrimitive && it.content == "true"
        }
        if (config == null || !loggedIn) {
            Log.w(TAG, "confirmation requested before the page exposed a signed-in identity")
            onUnavailable()
            return@evaluateJavascript
        }
        val pageId = config.string("pageId")
        onCaptured(
            CapturedSession(
                cookie = cookies,
                // A delegated identity is the most specific answer the live
                // page can give. Otherwise normalise its DATASYNC_ID.
                dataSyncId = pageId ?: normalizeDataSyncId(config.string("dataSyncId")),
                pageId = pageId,
                authUser = config.string("authUser"),
                visitorData = config.string("visitorData"),
                clientVersion = config.string("clientVersion"),
                loggedIn = true,
            ),
        )
    }
}

/**
 * The identity of the page as the page itself has it.
 *
 * Returns an object rather than a string so the WebView serialises it — a
 * probe that stringified its own result would come back double-encoded. A page
 * without `ytcfg` (an error page, a redirect that hasn't landed) returns null,
 * which is a fine answer and not an error.
 */
private const val YTCFG_PROBE = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var get = function (key) {
      var value = window.ytcfg.get(key);
      return (value === undefined || value === null || value === '') ? null : String(value);
    };
    return {
      loggedIn: String($LOGIN_FLAG),
      pageId: get('DELEGATED_SESSION_ID'),
      dataSyncId: get('DATASYNC_ID'),
      authUser: get('SESSION_INDEX'),
      visitorData: get('VISITOR_DATA'),
      clientVersion: get('INNERTUBE_CLIENT_VERSION')
    };
  } catch (e) {
    return null;
  }
})()
"""

private val json = Json { ignoreUnknownKeys = true }

/** The probe's result, or null for anything that isn't the object it promises. */
private fun String?.parseConfig(): JsonObject? =
    this?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

@Composable
internal fun MusicLoginPage(
    mode: WebSessionMode, initialCookie: String?, captureRequest: Int,
    ready: Boolean, failed: Boolean, checking: Boolean,
    close: () -> Unit, confirm: () -> Unit,
    onCaptured: (CapturedSession) -> Unit, onPageReady: (Boolean) -> Unit,
    onCaptureUnavailable: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var help by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var browser by remember { mutableStateOf<WebView?>(null) }
    var shown by remember { mutableStateOf(false) }
    val available = remember {
        android.os.Build.VERSION.SDK_INT < 26 || runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false)
    }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        shown = true
    }
    androidx.activity.compose.BackHandler {
        val page = browser
        if (!checking && !ready && page != null && page.canGoBack()) page.goBack() else close()
    }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = close, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close))
                }
                Surface(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .then(if (loading && available) Modifier.musicLoadingEdge() else Modifier),
                    shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer,
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_onboarding_youtube_music), null, Modifier.size(24.dp))
                        Column(Modifier.padding(start = 10.dp)) {
                            Text("YouTube Music", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            host?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                FilledTonalIconButton(onClick = { help = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Info, stringResource(R.string.music_login_help))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                if (!available) Text(stringResource(R.string.music_login_browser), Modifier.padding(24.dp))
                else if (shown) YtMusicLoginScreen(
                    mode = mode, initialCookie = initialCookie, onCaptured = onCaptured,
                    captureRequest = captureRequest, onPageReady = onPageReady,
                    onCaptureUnavailable = onCaptureUnavailable,
                    onNavigation = { label, busy -> host = label; loading = busy },
                    configureWebView = { browser = it },
                )
            }
            if (ready) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(if (failed) R.string.profile_unavailable else R.string.switch_profile_hint),
                        color = if (failed) colors.error else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 6.dp))
                    Button(onClick = confirm, enabled = !checking, shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                        Text(stringResource(if (checking) R.string.checking else R.string.use_this_profile))
                    }
                }
            }
        }
    }
    if (help) AlertDialog(
        onDismissRequest = { help = false },
        icon = { Image(painterResource(R.drawable.ic_onboarding_youtube_music), null, Modifier.size(40.dp)) },
        title = { Text("YouTube Music") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mode == WebSessionMode.SIGN_IN) Text(stringResource(R.string.music_login_intro))
                Text(stringResource(R.string.music_login_channel))
            }
        },
        confirmButton = { TextButton(onClick = { help = false }) { Text(stringResource(R.string.done)) } },
    )
}

@Composable
private fun Modifier.musicLoadingEdge(): Modifier {
    val reduce = moe.susil.sonora.ui.onboarding.rememberOnboardingReduceMotion()
    val phase = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(reduce) {
        if (!reduce) phase.animateTo(1f, androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1450, easing = androidx.compose.animation.core.LinearEasing),
        ))
    }
    val red = Color(0xFFFF354A)
    return drawWithContent {
        drawContent()
        val x = (phase.value * 2f - .5f) * size.width
        val brush = if (reduce) androidx.compose.ui.graphics.SolidColor(red) else Brush.horizontalGradient(
            listOf(red.copy(alpha = .12f), red, red.copy(alpha = .12f)), x - size.width / 2, x + size.width / 2)
        drawRoundRect(brush, cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),
            style = Stroke(2.dp.toPx()))
    }
}
