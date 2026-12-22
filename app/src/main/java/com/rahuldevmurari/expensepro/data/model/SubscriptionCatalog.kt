package com.rahuldevmurari.expensepro.data.model

import androidx.annotation.StringRes
import com.rahuldevmurari.expensepro.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class SubscriptionCategory(val key: String, @StringRes val labelRes: Int) {
    OTT_VIDEO("OTT & Video", R.string.sub_cat_ott_video),
    MUSIC("Music", R.string.sub_cat_music),
    AI_CLOUD("AI & Cloud", R.string.sub_cat_ai_cloud),
    TELECOM_DTH("Telecom & DTH", R.string.sub_cat_telecom_dth),
    FOOD_SHOPPING("Food & Shopping", R.string.sub_cat_food_shopping),
    WORK_LEARNING("Work & Learning", R.string.sub_cat_work_learning),
    GAMING_OTHERS("Gaming & Others", R.string.sub_cat_gaming_others)
}

data class SubscriptionBrand(
    val id: String,
    val name: String,
    val domain: String,
    val category: SubscriptionCategory,
    val initials: String,
    val brandColorHex: Long,
    val defaultCycleMonths: Int = 1
)

/**
 * Pre-built catalog of 48 popular Indian and global subscription services,
 * grouped by category with domains for crisp cached favicon loading and
 * curated brand colors + initials as instant offline placeholders.
 */
object SubscriptionCatalog {

    val brands: List<SubscriptionBrand> = listOf(
        // OTT & Video (12)
        SubscriptionBrand("jiohotstar", "JioHotstar", "jiohotstar.com", SubscriptionCategory.OTT_VIDEO, "JH", 0xFF0C52D4, 3),
        SubscriptionBrand("netflix", "Netflix", "netflix.com", SubscriptionCategory.OTT_VIDEO, "N", 0xFFE50914, 1),
        SubscriptionBrand("prime_video", "Amazon Prime Video", "primevideo.com", SubscriptionCategory.OTT_VIDEO, "PV", 0xFF00A8E1, 12),
        SubscriptionBrand("sonyliv", "SonyLIV", "sonyliv.com", SubscriptionCategory.OTT_VIDEO, "SL", 0xFF1F2937, 12),
        SubscriptionBrand("zee5", "ZEE5", "zee5.com", SubscriptionCategory.OTT_VIDEO, "Z5", 0xFF8230C6, 12),
        SubscriptionBrand("youtube_premium", "YouTube Premium", "youtube.com", SubscriptionCategory.OTT_VIDEO, "YT", 0xFFFF0000, 1),
        SubscriptionBrand("apple_tv", "Apple TV+", "tv.apple.com", SubscriptionCategory.OTT_VIDEO, "TV", 0xFF111827, 1),
        SubscriptionBrand("fancode", "FanCode", "fancode.com", SubscriptionCategory.OTT_VIDEO, "FC", 0xFFEA580C, 1),
        SubscriptionBrand("crunchyroll", "Crunchyroll", "crunchyroll.com", SubscriptionCategory.OTT_VIDEO, "CR", 0xFFF47521, 1),
        SubscriptionBrand("hoichoi", "Hoichoi", "hoichoi.tv", SubscriptionCategory.OTT_VIDEO, "HC", 0xFFDC2626, 12),
        SubscriptionBrand("sunnxt", "Sun NXT", "sunnxt.com", SubscriptionCategory.OTT_VIDEO, "SN", 0xFFD97706, 12),
        SubscriptionBrand("lionsgate_play", "Lionsgate Play", "lionsgateplay.com", SubscriptionCategory.OTT_VIDEO, "LP", 0xFF1D4ED8, 12),

        // Music (6)
        SubscriptionBrand("spotify", "Spotify", "spotify.com", SubscriptionCategory.MUSIC, "SP", 0xFF1DB954, 1),
        SubscriptionBrand("youtube_music", "YouTube Music", "music.youtube.com", SubscriptionCategory.MUSIC, "YM", 0xFFFF0033, 1),
        SubscriptionBrand("jiosaavn", "JioSaavn", "jiosaavn.com", SubscriptionCategory.MUSIC, "JS", 0xFF0D9488, 1),
        SubscriptionBrand("apple_music", "Apple Music", "music.apple.com", SubscriptionCategory.MUSIC, "AM", 0xFFFA243C, 1),
        SubscriptionBrand("amazon_music", "Amazon Music", "music.amazon.in", SubscriptionCategory.MUSIC, "AZ", 0xFF2563EB, 1),
        SubscriptionBrand("gaana", "Gaana", "gaana.com", SubscriptionCategory.MUSIC, "GN", 0xFFE11D48, 1),

        // AI & Cloud (8)
        SubscriptionBrand("chatgpt_plus", "ChatGPT Plus", "openai.com", SubscriptionCategory.AI_CLOUD, "CG", 0xFF10A37F, 1),
        SubscriptionBrand("google_one", "Google One", "one.google.com", SubscriptionCategory.AI_CLOUD, "G1", 0xFF4285F4, 1),
        SubscriptionBrand("google_ai_pro", "Google AI Pro", "gemini.google.com", SubscriptionCategory.AI_CLOUD, "AI", 0xFF6366F1, 1),
        SubscriptionBrand("icloud_plus", "iCloud+", "icloud.com", SubscriptionCategory.AI_CLOUD, "iC", 0xFF0284C7, 1),
        SubscriptionBrand("microsoft_365", "Microsoft 365", "microsoft.com", SubscriptionCategory.AI_CLOUD, "M3", 0xFF0078D4, 12),
        SubscriptionBrand("canva_pro", "Canva Pro", "canva.com", SubscriptionCategory.AI_CLOUD, "CV", 0xFF00C4CC, 12),
        SubscriptionBrand("adobe_cc", "Adobe Creative Cloud", "adobe.com", SubscriptionCategory.AI_CLOUD, "AD", 0xFFFF0000, 1),
        SubscriptionBrand("dropbox", "Dropbox", "dropbox.com", SubscriptionCategory.AI_CLOUD, "DB", 0xFF0061FF, 12),

        // Telecom, Broadband & DTH (6)
        SubscriptionBrand("jio_fiber", "JioFiber / Jio", "jio.com", SubscriptionCategory.TELECOM_DTH, "JF", 0xFF0A2885, 1),
        SubscriptionBrand("airtel", "Airtel / Airtel Black", "airtel.in", SubscriptionCategory.TELECOM_DTH, "AT", 0xFFE40000, 1),
        SubscriptionBrand("vi", "Vi", "myvi.in", SubscriptionCategory.TELECOM_DTH, "Vi", 0xFFEE2737, 1),
        SubscriptionBrand("tata_play", "Tata Play", "tataplay.com", SubscriptionCategory.TELECOM_DTH, "TP", 0xFFDB2777, 1),
        SubscriptionBrand("act_fibernet", "ACT Fibernet", "actcorp.in", SubscriptionCategory.TELECOM_DTH, "AC", 0xFFDC2626, 1),
        SubscriptionBrand("bsnl", "BSNL", "bsnl.co.in", SubscriptionCategory.TELECOM_DTH, "BS", 0xFF0369A1, 1),

        // Food, Shopping & Fitness (5)
        SubscriptionBrand("swiggy_one", "Swiggy One", "swiggy.com", SubscriptionCategory.FOOD_SHOPPING, "SW", 0xFFFC8019, 3),
        SubscriptionBrand("zomato_gold", "Zomato Gold", "zomato.com", SubscriptionCategory.FOOD_SHOPPING, "ZM", 0xFFE23744, 3),
        SubscriptionBrand("amazon_prime", "Amazon Prime", "amazon.in", SubscriptionCategory.FOOD_SHOPPING, "AP", 0xFF059669, 12),
        SubscriptionBrand("lenskart_gold", "Lenskart Gold", "lenskart.com", SubscriptionCategory.FOOD_SHOPPING, "LK", 0xFF00BAC6, 12),
        SubscriptionBrand("cult_fit", "Cult.fit", "cult.fit", SubscriptionCategory.FOOD_SHOPPING, "CF", 0xFF111827, 12),

        // Work & Learning (5)
        SubscriptionBrand("linkedin_premium", "LinkedIn Premium", "linkedin.com", SubscriptionCategory.WORK_LEARNING, "in", 0xFF0A66C2, 1),
        SubscriptionBrand("tradingview", "TradingView", "tradingview.com", SubscriptionCategory.WORK_LEARNING, "TV", 0xFF1E293B, 1),
        SubscriptionBrand("notion", "Notion", "notion.so", SubscriptionCategory.WORK_LEARNING, "NT", 0xFF18181B, 1),
        SubscriptionBrand("duolingo", "Duolingo Super", "duolingo.com", SubscriptionCategory.WORK_LEARNING, "DL", 0xFF58CC02, 12),
        SubscriptionBrand("coursera", "Coursera Plus", "coursera.org", SubscriptionCategory.WORK_LEARNING, "CS", 0xFF0056D2, 12),

        // Gaming, Social & Others (6)
        SubscriptionBrand("playstation_plus", "PlayStation Plus", "playstation.com", SubscriptionCategory.GAMING_OTHERS, "PS", 0xFF003791, 12),
        SubscriptionBrand("xbox_game_pass", "Xbox Game Pass", "xbox.com", SubscriptionCategory.GAMING_OTHERS, "XB", 0xFF107C10, 1),
        SubscriptionBrand("google_play_pass", "Google Play Pass", "play.google.com", SubscriptionCategory.GAMING_OTHERS, "PP", 0xFF34A853, 1),
        SubscriptionBrand("telegram_premium", "Telegram Premium", "telegram.org", SubscriptionCategory.GAMING_OTHERS, "TG", 0xFF26A5E4, 1),
        SubscriptionBrand("x_premium", "X Premium", "x.com", SubscriptionCategory.GAMING_OTHERS, "X", 0xFF0F172A, 1),
        SubscriptionBrand("times_prime", "Times Prime", "timesprime.com", SubscriptionCategory.GAMING_OTHERS, "TM", 0xFF111827, 12)
    )

    private val brandsById: Map<String, SubscriptionBrand> = brands.associateBy { it.id }

    private val fallbackPalette = listOf(
        0xFF2563EB, 0xFF10B981, 0xFF7C3AED, 0xFFDB2777,
        0xFFEA580C, 0xFF0891B2, 0xFF4F46E5, 0xFF059669
    )

    fun findById(brandId: String?): SubscriptionBrand? {
        if (brandId.isNullOrBlank()) return null
        return brandsById[brandId.trim()]
    }

    fun findByNameOrDomain(name: String, domain: String = ""): SubscriptionBrand? {
        val cleanDomain = normalizeDomain(domain)
        if (cleanDomain.isNotBlank()) {
            brands.firstOrNull { it.domain.equals(cleanDomain, ignoreCase = true) }?.let { return it }
        }
        val lower = name.trim().lowercase(Locale.US)
        if (lower.isBlank()) return null
        // Exact match first, then contains match for legacy entries like "Netflix Premium"
        brands.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { return it }
        return brands.firstOrNull { brand ->
            val brandBase = brand.name.lowercase(Locale.US).substringBefore(" / ").substringBefore(" ")
            (brandBase.length >= 3 && lower.contains(brandBase)) ||
                lower.contains(brand.name.lowercase(Locale.US))
        }
    }

    fun normalizeDomain(raw: String): String {
        val cleaned = raw.trim()
            .lowercase(Locale.US)
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
        return if (cleaned.contains(".") && !cleaned.contains(" ")) cleaned else ""
    }

    fun googleFaviconUrl(domain: String): String {
        val d = normalizeDomain(domain)
        return if (d.isNotBlank()) "https://www.google.com/s2/favicons?domain=$d&sz=128" else ""
    }

    fun duckDuckGoFaviconUrl(domain: String): String {
        val d = normalizeDomain(domain)
        return if (d.isNotBlank()) "https://icons.duckduckgo.com/ip3/$d.ico" else ""
    }

    fun initialsFromName(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            words.isEmpty() -> "S"
            words.size == 1 -> words[0].take(2).uppercase(Locale.US)
            else -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        }
    }

    fun colorForSeed(seed: String): Long {
        if (seed.isBlank()) return fallbackPalette.first()
        return fallbackPalette[abs(seed.hashCode()) % fallbackPalette.size]
    }

    fun cycleLabelFor(cycleMonths: Int, customDays: Int): String {
        return when {
            customDays > 0 -> "$customDays Days"
            cycleMonths == 1 -> "Monthly"
            cycleMonths == 3 -> "Quarterly"
            cycleMonths == 6 -> "Half-Yearly"
            cycleMonths == 12 -> "Yearly"
            cycleMonths > 1 -> "$cycleMonths Months"
            else -> "Monthly"
        }
    }

    fun computeMonthlyEquivalent(amount: Double, cycleMonths: Int, customDays: Int): Double {
        if (amount <= 0.0) return 0.0
        return when {
            customDays > 0 -> amount * (30.0 / customDays.toDouble())
            cycleMonths > 0 -> amount / cycleMonths.toDouble()
            else -> amount
        }
    }

    fun computeNextRenewalDate(startDateIso: String, cycleMonths: Int, customDays: Int): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val baseDate = runCatching { sdf.parse(startDateIso.trim()) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply {
            time = baseDate
            if (customDays > 0) {
                add(Calendar.DAY_OF_YEAR, customDays)
            } else {
                add(Calendar.MONTH, cycleMonths.coerceAtLeast(1))
            }
        }
        return sdf.format(cal.time)
    }

    fun formatCycleBadge(amount: Double, cycleMonths: Int, customDays: Int): String {
        return when {
            customDays > 0 -> "${customDays}d"
            cycleMonths == 1 -> "/mo"
            cycleMonths == 3 -> "/3m"
            cycleMonths == 6 -> "/6m"
            cycleMonths == 12 -> "/yr"
            else -> "/${cycleMonths}m"
        }
    }
}
