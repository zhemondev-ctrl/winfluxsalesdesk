package space.trendflux.winflux.agent

import org.json.JSONObject
import java.util.UUID

// A timeout leaves the draft's id intact for a safe retry.
internal data class InventoryEntry(
    val title: String = "",
    val area: String = "",
    val kind: PropertyKind = PropertyKind.APARTMENT,
    val size: String = "",
    val price: String = "",
    private val id: String = UUID.randomUUID().toString(),
) {
    val sizeValue get() = decimalInput(size, 10)
    val priceValue get() = decimalInput(price, 14)

    fun payload(org: String): JSONObject? {
        if (title.trim().length !in 1..150 || area.trim().length !in 1..150) return null
        // PostgREST converts text to numeric. Android JSON number encoding can lose cents.
        return JSONObject()
            .put("p_org", org)
            .put("p_id", id)
            .put("p_title", title.trim())
            .put("p_area", area.trim())
            .put("p_kind", kind.name.lowercase())
            .put("p_size_sqft", sizeValue ?: return null)
            .put("p_asking_bdt", priceValue ?: return null)
    }
}

private val decimalPattern = Regex("""[0-9]+(?:\.[0-9]{1,2})?""")

private fun decimalInput(input: String, integerDigits: Int): String? {
    val ascii = buildString {
        for (c in input.trim()) append(c.digitToIntOrNull()?.digitToChar() ?: c)
    }
    if (!decimalPattern.matches(ascii) || ascii.substringBefore('.').length > integerDigits) return null
    return ascii.takeIf { it.toBigDecimal().signum() > 0 }
}

internal val pipelineStages = listOf(
    "new", "assigned", "contacted", "qualified", "visit", "proposal", "closed", "lost"
)

// Assignment and verified sales are separate workflows. Never offer them as simple stage edits.
internal fun managerTransitions(stage: String): List<String> = when (stage) {
    "new", "proposal" -> listOf("lost")
    "assigned" -> listOf("contacted", "lost")
    "contacted" -> listOf("qualified", "lost")
    "qualified" -> listOf("visit", "lost")
    "visit" -> listOf("proposal", "lost")
    else -> emptyList()
}
