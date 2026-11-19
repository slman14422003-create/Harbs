package com.salman.herbalencyclopedia.data.image

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.ImageRequest
import coil.request.Options
import okio.Buffer

@Immutable
class HerbImageData(val uri: String) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HerbImageData) return false
        return uri === other.uri || (uri.length == other.uri.length && uri == other.uri)
    }

    override fun hashCode(): Int = uri.hashCode()
}

class HerbImageDataKeyer : Keyer<HerbImageData> {
    override fun key(data: HerbImageData, options: Options): String =
        "herbimg:" + data.uri.hashCode() + ":" + data.uri.length
}

class HerbImageDataFetcher(private val data: HerbImageData, private val context: Context) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val raw = data.uri
        val comma = raw.indexOf(',')
        val header = raw.substring(5, comma)
        val mime = header.substringBefore(';').ifBlank { "image/jpeg" }
        val bytes = Base64.decode(raw.substring(comma + 1), Base64.DEFAULT)
        return SourceResult(
            source = ImageSource(Buffer().write(bytes), context),
            mimeType = mime,
            dataSource = DataSource.MEMORY
        )
    }

    class Factory : Fetcher.Factory<HerbImageData> {
        override fun create(data: HerbImageData, options: Options, imageLoader: ImageLoader): Fetcher =
            HerbImageDataFetcher(data, options.context)
    }
}

fun buildHerbImageRequest(context: Context, imageUrl: String): ImageRequest {
    val model: Any = if (imageUrl.startsWith("data:") && imageUrl.contains(";base64,")) HerbImageData(imageUrl) else imageUrl
    return ImageRequest.Builder(context).data(model).build()
}

@Composable
fun rememberHerbImageRequest(imageUrl: String): ImageRequest {
    val context = LocalContext.current
    return remember(imageUrl) { buildHerbImageRequest(context, imageUrl) }
}
