package com.pandora6ix.app.ui.contracts

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.pandora6ix.app.ui.components.PandoraTopBar
import com.pandora6ix.app.ui.theme.PandoraSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

@Composable
internal fun ContractPdfPreview(name: String, load: suspend () -> ByteArray, onBack: () -> Unit) {
    val cache = LocalContext.current.cacheDir
    var index by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        PandoraTopBar("附件预览", subtitle = name, onBack = onBack)
        ContractLoad(load) { bytes ->
            key(index) {
                ContractLoad({ renderPage(cache, bytes, index) }) { page ->
                    Column(Modifier.fillMaxSize().padding(PandoraSpacing.space12)) {
                        PdfPageImage(page.bitmap, "第 ${index + 1} 页", Modifier.weight(1f))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { index-- }, enabled = index > 0) { Text("上一页") }
                            Text("${index + 1} / ${page.total}")
                            TextButton(onClick = { index++ }, enabled = index + 1 < page.total) { Text("下一页") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageImage(bitmap: Bitmap, description: String, modifier: Modifier) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { scale, pan, _ ->
        zoom = (zoom * scale).coerceIn(1f, 4f)
        val fit = minOf(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height)
        val maxX = ((bitmap.width * fit * zoom - viewport.width) / 2).coerceAtLeast(0f)
        val maxY = ((bitmap.height * fit * zoom - viewport.height) / 2).coerceAtLeast(0f)
        offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
    }
    Box(
        modifier.fillMaxWidth().onSizeChanged { viewport = it }.clipToBounds()
            .background(androidx.compose.ui.graphics.Color.White).transformable(transform)
    ) {
        Image(
            remember(bitmap) { bitmap.asImageBitmap() }, description,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            }
        )
    }
}

private data class RenderedPage(val bitmap: Bitmap, val total: Int)

private suspend fun renderPage(cache: File, bytes: ByteArray, index: Int): RenderedPage =
    withContext(Dispatchers.IO) {
        val file = File.createTempFile("contract-preview-", ".pdf", cache)
        try {
            file.writeBytes(bytes)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            // Android keeps the open descriptor valid after unlinking the private temp file.
            file.delete()
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (error: Exception) {
                descriptor.close()
                throw IOException("无法预览此 PDF，可下载后查看", error)
            }
            renderer.use {
                if (index !in 0 until it.pageCount) throw IOException("PDF 中没有此页")
                it.openPage(index).use { page ->
                    val scale = 2048f / maxOf(page.width, page.height, 1)
                    val width = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val height = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    RenderedPage(bitmap, it.pageCount)
                }
            }
        } finally {
            file.delete()
        }
    }
