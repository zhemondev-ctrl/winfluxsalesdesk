package space.trendflux.winflux.agent

enum class PropertyKind(val english: String, val bengali: String) {
    APARTMENT("Apartment", "ফ্ল্যাট"), PLOT("Plot", "প্লট"), COMMERCIAL("Commercial", "বাণিজ্যিক")
}

data class PropertyDraft(
    val id: String, val title: String, val area: String, val kind: PropertyKind,
    val sizeSqft: Long, val askingBdt: Long
)

fun propertyDraftValid(title: String, area: String, size: Long?, price: Long?): Boolean =
    title.trim().length in 1..100 && area.trim().length in 1..100 &&
        size != null && size in 1L..100000000L && price != null && price in 1L..1000000000000L

fun matchProperties(
    inventory: List<PropertyDraft>, area: String, maxBudget: Long?, kind: PropertyKind?
): List<PropertyDraft> = inventory.filter {
    (area.isBlank() || it.area.contains(area.trim(), ignoreCase = true)) &&
        (maxBudget == null || it.askingBdt <= maxBudget) && (kind == null || it.kind == kind)
}.sortedWith(compareBy<PropertyDraft> { it.askingBdt }.thenBy { it.title })

fun listingDraft(property: PropertyDraft, bengali: Boolean): String = if (bengali)
    "${property.title} — ${property.area}\nধরন: ${property.kind.bengali}\nআয়তন: ${property.sizeSqft} বর্গফুট\nচাওয়া মূল্য: BDT ${property.askingBdt}\nপ্রকাশের আগে সব তথ্য ও প্রাপ্যতা যাচাই করুন।"
else "${property.title} — ${property.area}\nType: ${property.kind.english}\nSize: ${property.sizeSqft} sq ft\nAsking price: BDT ${property.askingBdt}\nVerify all facts and availability before publishing."
