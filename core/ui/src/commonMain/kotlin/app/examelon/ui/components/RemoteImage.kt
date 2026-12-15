package app.examelon.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.decodeToImageBitmap

private val images = HttpClient()
private const val MAX_IMAGE_BYTES = 2_000_000
private const val LOAD_TIMEOUT_MS = 20_000L

private sealed interface Loaded {
    data object Loading : Loaded
    data object Failed : Loaded
    class Done(val bitmap: ImageBitmap) : Loaded
}

/** A picture from a web address (the content CDN). [description] is what a screen reader says. Shows a short message if it cannot load. */
@Composable
fun RemoteImage(url: String, description: String, modifier: Modifier = Modifier) {
    var loaded by remember(url) { mutableStateOf<Loaded>(Loaded.Loading) }
    LaunchedEffect(url) {
        // On the web a blocked or failed fetch is a JS error, which Kotlin/Wasm does not make an Exception: catch every Throwable.
        // The timeout makes sure the learner never waits on "Loading" for ever.
        loaded = try {
            withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                val response = images.get(url)
                val bytes = if (response.status.isSuccess()) response.bodyAsBytes() else null
                if (bytes == null || bytes.size > MAX_IMAGE_BYTES) Loaded.Failed else Loaded.Done(bytes.decodeToImageBitmap())
            } ?: Loaded.Failed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Loaded.Failed
        }
    }
    val shape = RoundedCornerShape(12.dp)
    when (val l = loaded) {
        is Loaded.Done -> Image(
            l.bitmap, null, modifier.fillMaxWidth().heightIn(max = 360.dp).clip(shape).semantics { contentDescription = description },
            contentScale = ContentScale.Fit,
        )
        Loaded.Loading -> Box(modifier.fillMaxWidth().heightIn(min = 160.dp), Alignment.Center) { Text("Loading the picture…", style = Examelon.type.caption, color = Examelon.colors.inkMuted) }
        Loaded.Failed -> Box(modifier.fillMaxWidth().heightIn(min = 80.dp), Alignment.Center) { Text("The picture could not be loaded. $description", style = Examelon.type.caption, color = Examelon.colors.inkMuted) }
    }
}
