package ayx.viewer.data.models

import ayx.viewer.security.UrlValidator
import java.security.MessageDigest

/**
 * Generates permanent, deterministic, collision-resistant video IDs from
 * sourceId + canonical original URL. Never depends on list index or session order.
 */
object VideoIdGenerator {

    fun create(sourceId: String, originalUrl: String): String {
        val cleanSource = sourceId.trim().lowercase().ifBlank { "direct" }
        val canonical = UrlValidator.canonicalKey(originalUrl)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$cleanSource|$canonical".toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return "${cleanSource}_$digest"
    }
}
