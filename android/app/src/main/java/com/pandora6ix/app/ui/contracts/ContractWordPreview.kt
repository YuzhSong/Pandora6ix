package com.pandora6ix.app.ui.contracts

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.pandora6ix.app.data.ApiClient
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.theme.*
import kotlinx.serialization.Serializable

@Serializable private data class WordPreviewContent(val html:String)

@Composable
internal fun ContractWordPreview(api:ApiClient,id:String,title:String,onBack:()->Unit) {
    BackHandler(onBack=onBack)
    var view by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) { onDispose { view?.apply { stopLoading();loadUrl("about:blank");destroy() } } }
    Column(Modifier.fillMaxSize()) {
        PandoraTopBar(title,onBack=onBack)
        ContractLoad({api.get("/employment-contracts/$id/word-preview",WordPreviewContent.serializer())}) { content ->
            AndroidView(modifier=Modifier.fillMaxSize(),factory={context ->
                WebView(context).apply {
                    settings.javaScriptEnabled=false
                    settings.allowFileAccess=false
                    settings.allowContentAccess=false
                    settings.blockNetworkLoads=true
                    webViewClient=object:WebViewClient() {
                        override fun shouldOverrideUrlLoading(view:WebView?,request:android.webkit.WebResourceRequest?)=true
                    }
                    view=this
                    loadDataWithBaseURL(null,content.html,"text/html","UTF-8",null)
                }
            })
        }
    }
}
