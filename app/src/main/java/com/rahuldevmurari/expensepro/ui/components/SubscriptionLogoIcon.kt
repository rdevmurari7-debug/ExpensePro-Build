package com.rahuldevmurari.expensepro.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.rahuldevmurari.expensepro.data.model.SubscriptionBrand
import com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog
import java.io.File

import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

/**
 * Single shared Coil ImageLoader for Subscription logos and receipt thumbnails
 * (20% heap memory cache, 50 MB persistent disk cache).
 */
object AppImageLoader {
    @Volatile
    private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(context.applicationContext)
                .memoryCache {
                    MemoryCache.Builder(context.applicationContext)
                        .maxSizePercent(0.20)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(context.applicationContext.cacheDir, "app_image_cache"))
                        .maxSizeBytes(50L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .crossfade(true)
                .build()
                .also { loader = it }
        }
    }
}

/**
 * Renders a crisp brand logo for a catalog [SubscriptionBrand] with persistent
 * offline disk caching and instant brand-colored initials fallback.
 */
@Composable
fun SubscriptionLogoIcon(
    brand: SubscriptionBrand,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    SubscriptionLogoIcon(
        name = brand.name,
        brandId = brand.id,
        brandDomain = brand.domain,
        customLogoLocalPath = "",
        customLogoCloudUrl = "",
        size = size,
        modifier = modifier
    )
}

/**
 * Renders an exact subscription logo inside a rounded-square white/neutral container
 * so dark logos stay crisp in Dark Mode.
 * Resolution order:
 *   1. Local compressed custom image (offline-first)
 *   2. Cloud custom logo URL
 *   3. Google S2 128px favicon (disk-cached)
 *   4. DuckDuckGo favicon fallback (disk-cached)
 *   5. Curated brand color + initials badge (instant placeholder, never blank)
 */
@Composable
fun SubscriptionLogoIcon(
    name: String,
    brandId: String = "",
    brandDomain: String = "",
    customLogoLocalPath: String = "",
    customLogoCloudUrl: String = "",
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(size, density) { with(density) { size.toPx().roundToInt().coerceAtLeast(32) } }
    val imageLoader = remember(context) { AppImageLoader.get(context) }

    val resolvedBrand = remember(brandId, name, brandDomain) {
        SubscriptionCatalog.findById(brandId)
            ?: SubscriptionCatalog.findByNameOrDomain(name, brandDomain)
    }

    val effectiveDomain = remember(brandDomain, resolvedBrand) {
        val explicit = SubscriptionCatalog.normalizeDomain(brandDomain)
        if (explicit.isNotBlank()) explicit else resolvedBrand?.domain.orEmpty()
    }

    val initials = remember(resolvedBrand, name) {
        resolvedBrand?.initials ?: SubscriptionCatalog.initialsFromName(name)
    }
    val badgeColor = remember(resolvedBrand, effectiveDomain, name) {
        Color(resolvedBrand?.brandColorHex ?: SubscriptionCatalog.colorForSeed(effectiveDomain.ifBlank { name }))
    }

    // Build ordered candidate models
    val localFile = remember(customLogoLocalPath) {
        if (customLogoLocalPath.isBlank()) null
        else File(customLogoLocalPath).takeIf { it.exists() && it.length() > 0L }
    }

    val candidates = remember(localFile, customLogoCloudUrl, effectiveDomain) {
        buildList<Any> {
            if (localFile != null) add(localFile)
            if (customLogoCloudUrl.isNotBlank()) add(customLogoCloudUrl)
            val googleUrl = SubscriptionCatalog.googleFaviconUrl(effectiveDomain)
            if (googleUrl.isNotBlank()) add(googleUrl)
            val ddgUrl = SubscriptionCatalog.duckDuckGoFaviconUrl(effectiveDomain)
            if (ddgUrl.isNotBlank()) add(ddgUrl)
        }
    }

    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    var imageLoaded by remember(candidates) { mutableIntStateOf(0) }

    val corner = (size.value * 0.26f).dp.coerceIn(8.dp, 16.dp)
    val fontSize = (size.value * 0.34f).sp

    val activeModel = candidates.getOrNull(candidateIndex)
    val isCustomPhoto = activeModel is File || (activeModel is String && activeModel == customLogoCloudUrl)

    Surface(
        color = if (activeModel != null && imageLoaded == 1) Color.White else badgeColor,
        shape = RoundedCornerShape(corner),
        border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.08f)),
        modifier = modifier.size(size)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // Always show crisp initials fallback underneath while loading or if all URLs fail
            if (imageLoaded != 1) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = fontSize,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            if (activeModel != null) {
                val request = remember(context, activeModel, targetPx) {
                    ImageRequest.Builder(context)
                        .data(activeModel)
                        .size(targetPx)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = "$name logo",
                    contentScale = if (isCustomPhoto) ContentScale.Crop else ContentScale.Fit,
                    onSuccess = { imageLoaded = 1 },
                    onError = {
                        if (candidateIndex + 1 < candidates.size) {
                            candidateIndex += 1
                            imageLoaded = 0
                        } else {
                            imageLoaded = -1
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(corner))
                        .padding(if (isCustomPhoto) 0.dp else (size.value * 0.14f).dp)
                )
            }
        }
    }
}
