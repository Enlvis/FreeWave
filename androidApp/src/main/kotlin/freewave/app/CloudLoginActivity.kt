package freewave.app

import t
import CloudLogin
import cloudCookie
import cloudPage
import cloudToken
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private val places=listOf("https://soundcloud.com","https://www.soundcloud.com","https://m.soundcloud.com","https://secure.soundcloud.com")

/** Logowanie na stronie SoundCloud, tak jak w MetroWave. Hasło zna tylko strona, a aplikacja bierze z niej ciasteczko sesji. */
class CloudLoginActivity:ComponentActivity() {
    private var web:WebView?=null
    private var failed by mutableStateOf(false)
    private var loading by mutableStateOf(true)
    private val clock=Handler(Looper.getMainLooper())
    private val look=object:Runnable { override fun run() { read(); clock.postDelayed(this,700) } }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state:Bundle?) {
        val bars=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars,bars)
        super.onCreate(state)
        // Na zrzutach i w podglądzie ostatnich aplikacji nie widać hasła.
        //TEST window.setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            BackHandler { val page=web; if(page?.canGoBack()==true) page.goBack() else finish() }
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton({finish()}) { Text(t("Wróć do FreeWave"),color=Color(0xFFFF4D9E),fontWeight=FontWeight.SemiBold) }
                    if(loading) CircularProgressIndicator(Modifier.padding(start=8.dp).size(18.dp),color=Color(0xFFFF4D9E),strokeWidth=2.dp)
                }
                if(failed) Column(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp)) {
                    Text(t("Nie można otworzyć strony logowania."),color=Color.White)
                    TextButton({ open() }) { Text(t("Spróbuj ponownie"),color=Color(0xFFFF4D9E)) }
                }
                AndroidView(modifier=Modifier.fillMaxSize(),factory={ ctx -> WebView(ctx).apply {
                    web=this
                    settings.javaScriptEnabled=true
                    settings.domStorageEnabled=true
                    settings.allowFileAccess=false
                    settings.allowContentAccess=false
                    settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    CookieManager.getInstance().setAcceptCookie(true)
                    webChromeClient=WebChromeClient()
                    webViewClient=object:WebViewClient() {
                        override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=request.isForMainFrame && !cloudPage("${request.url}")
                        override fun onPageStarted(view:WebView,url:String?,icon:Bitmap?) {
                            loading=true; failed=false
                            if(url!=null && !cloudPage(url)) { view.stopLoading(); loading=false; failed=true }
                        }
                        override fun onPageFinished(view:WebView,url:String?) { loading=false }
                        override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError) { if(request.isForMainFrame) { loading=false; failed=true } }
                    }
                    open()
                } })
            }
        }
    }
    /** Ciasteczko z poprzedniego razu od razu zalogowałoby stare konto, więc najpierw znika. */
    private fun open() { failed=false; loading=true; forget { web?.loadUrl(CloudLogin) } }
    private fun forget(done:()->Unit) {
        val jar=CookieManager.getInstance()
        places.forEach(WebStorage.getInstance()::deleteOrigin)
        val old=places.flatMap { place -> jar.getCookie(place).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.flatMap { name ->
            listOf(place to "$name=; Max-Age=0; Path=/; Secure",place to "$name=; Max-Age=0; Path=/; Secure; Domain=.soundcloud.com")
        } }
        var left=old.size
        if(left==0) return done()
        for((place,cookie) in old) jar.setCookie(place,cookie) { if(--left==0) done() }
    }
    private fun read() {
        val page=web ?: return
        val address=page.url?.takeIf(::cloudPage) ?: return
        val jar=CookieManager.getInstance()
        val found=cloudCookie(jar.getCookie(address)).ifEmpty { cloudCookie(jar.getCookie(CloudLogin)) }
        if(found.isNotEmpty()) finish(found)
    }
    private fun finish(token:String) {
        clock.removeCallbacks(look)
        if(cloudToken(token).isEmpty()) return
        setResult(RESULT_OK,Intent().putExtra("token",token))
        forget { finish() }
    }
    override fun onResume() { super.onResume(); clock.postDelayed(look,700) }
    override fun onPause() { clock.removeCallbacks(look); super.onPause() }
    override fun onDestroy() { web?.destroy(); web=null; super.onDestroy() }
}
