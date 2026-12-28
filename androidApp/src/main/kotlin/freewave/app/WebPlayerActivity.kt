package freewave.app

import t
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView

/** Okno z oficjalnym odtwarzaczem YouTube lub SoundCloud. */
class WebPlayerActivity: ComponentActivity() {
    private var web: WebView?=null
    override fun onCreate(state:Bundle?) {
        val bars=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars,bars)
        super.onCreate(state)
        val address=intent.getStringExtra("page").orEmpty()
        val page=Uri.parse(address)
        if(page.scheme!="https" || page.host !in setOf("www.youtube.com","w.soundcloud.com")) { finish(); return }
        setContent {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                TextButton({finish()}) { Text(t("Wróć do FreeWave"),color=Color(0xFFFF4D9E),fontWeight=FontWeight.SemiBold) }
                AndroidView(modifier=Modifier.fillMaxSize(),factory={ ctx ->
                    WebView(ctx).apply {
                        web=this
                        settings.javaScriptEnabled=true
                        settings.domStorageEnabled=true
                        settings.allowFileAccess=false
                        webChromeClient=WebChromeClient()
                        loadUrl(address,mapOf("Referer" to "https://$packageName/"))
                    }
                })
            }
        }
    }
    override fun onPause() { web?.evaluateJavascript("document.querySelector('video')?.pause()",null); web?.onPause(); super.onPause() }
    override fun onResume() { super.onResume(); web?.onResume() }
    override fun onDestroy() { web?.destroy(); web=null; super.onDestroy() }
}
