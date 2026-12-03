package tv.movielinkbd.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.FrameLayout
import android.widget.Toast

class MainActivity : Activity() {

    private val homeUrl = "https://movielinkbd.tv/"

    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var lastBackPress = 0L

    // TV রিমোটে ফোকাস দেখার জন্য CSS
    private val focusCss = """
        (function(){
          var s=document.createElement('style');
          s.innerHTML='a:focus,button:focus,input:focus,select:focus,textarea:focus,[tabindex]:focus{'+
          'outline:4px solid #E50914 !important;outline-offset:3px !important;border-radius:6px;}'+
          'html{scroll-behavior:smooth;}';
          document.head.appendChild(s);
        })();
    """.trimIndent()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = immersiveFlags()

        root = FrameLayout(this)
        webView = WebView(this)
        root.addView(webView, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)

        webView.apply {
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
            setBackgroundColor(0xFF000000.toInt())
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            webViewClient = TvWebViewClient()
            webChromeClient = TvChromeClient()
        }

        if (savedInstanceState != null) webView.restoreState(savedInstanceState)
        else webView.loadUrl(homeUrl)
    }

    private fun immersiveFlags() = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)

    inner class TvWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val scheme = request.url.scheme ?: return true
            // tel:, intent:, market: ইত্যাদি ব্লক; http/https app-এর ভেতরেই খুলবে
            return scheme != "http" && scheme != "https"
        }

        override fun onPageFinished(view: WebView, url: String?) {
            view.evaluateJavascript(focusCss, null)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
                val html = """
                    <html><body style="background:#141414;color:#fff;font-family:sans-serif;
                    display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;margin:0">
                    <h1>ইন্টারনেট সংযোগ সমস্যা</h1>
                    <p>সংযোগ ঠিক করে রিমোটের OK চাপুন</p>
                    <a href="$homeUrl" style="padding:16px 32px;background:#E50914;color:#fff;
                    text-decoration:none;border-radius:8px;font-size:24px">আবার চেষ্টা করুন</a>
                    </body></html>
                """.trimIndent()
                view.loadDataWithBaseURL(homeUrl, html, "text/html", "UTF-8", null)
            }
        }
    }

    inner class TvChromeClient : WebChromeClient() {
        // ভিডিও ফুলস্ক্রিন
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            customView = view
            customCallback = callback
            webView.visibility = View.GONE
            root.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            view.requestFocus()
        }

        override fun onHideCustomView() {
            customView?.let { root.removeView(it) }
            customView = null
            customCallback?.onCustomViewHidden()
            customCallback = null
            webView.visibility = View.VISIBLE
            webView.requestFocus()
        }
    }

    // রিমোট কন্ট্রোল: মিডিয়া কী
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                runJs("var v=document.querySelector('video'); if(v){ if(v.paused) v.play(); else v.pause(); }")
                return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                runJs("var v=document.querySelector('video'); if(v) v.currentTime+=10;")
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                runJs("var v=document.querySelector('video'); if(v) v.currentTime-=10;")
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                webView.loadUrl(homeUrl)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun runJs(js: String) = webView.evaluateJavascript("(function(){ $js })();", null)

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            customView != null -> webView.webChromeClient?.onHideCustomView()
            webView.canGoBack() -> webView.goBack()
            System.currentTimeMillis() - lastBackPress < 2000 -> super.onBackPressed()
            else -> {
                lastBackPress = System.currentTimeMillis()
                Toast.makeText(this, "বের হতে আবার Back চাপুন", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = immersiveFlags()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() { super.onPause(); webView.onPause() }
    override fun onResume() { super.onResume(); webView.onResume() }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
