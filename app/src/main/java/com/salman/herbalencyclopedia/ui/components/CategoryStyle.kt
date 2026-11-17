package com.salman.herbalencyclopedia.ui.components

import androidx.compose.ui.graphics.Color
import com.salman.herbalencyclopedia.data.model.Category

/** ألوان ثابتة لكل تصنيف: تُشتق من اسمه (كلمات دالّة) وإلا من معرّفه بشكل ثابت. */
private val fallbackAccents = listOf(
    Color(0xFF5B7A2B), Color(0xFFB5593C), Color(0xFFB8892B), Color(0xFF2F8F8A),
    Color(0xFF7E6BA8), Color(0xFF3E7CB1), Color(0xFF9A6B3E), Color(0xFFB5527A)
)

private val keywordAccents: List<Pair<List<String>, Color>> = listOf(
    listOf("مهدئ", "أعصاب", "نوم", "استرخ", "calm", "nerv", "sleep") to Color(0xFF7E6BA8),
    listOf("هضم", "معد", "digest", "stomach") to Color(0xFFC48A2C),
    listOf("تنفس", "صدر", "سعال", "respirat", "cough") to Color(0xFF2F8F8A),
    listOf("جلد", "بشرة", "skin") to Color(0xFFB5593C),
    listOf("قلب", "دور", "heart") to Color(0xFFB0413E),
    listOf("مناع", "immun") to Color(0xFF5B7A2B),
    listOf("ألم", "التهاب", "pain") to Color(0xFF9A6B3E),
    listOf("نساء", "حمل", "women") to Color(0xFFB5527A),
    listOf("وزن", "تخسيس", "weight") to Color(0xFF6B8E3A),
    listOf("طاقة", "نشاط", "energy") to Color(0xFFD08A1E),
    listOf("كلى", "بول", "kidney") to Color(0xFF3E7CB1),
    listOf("عظام", "مفاصل", "bone") to Color(0xFF8A7A5A),
    listOf("كبد", "سموم", "liver") to Color(0xFF7A8F2E)
)

val UncategorizedAccent = Color(0xFF8A8472)

fun categoryAccent(category: Category): Color {
    val key = (category.icon.orEmpty() + " " + category.name).lowercase()
    keywordAccents.firstOrNull { (words, _) -> words.any { key.contains(it) } }?.let { return it.second }
    val h = category.id.ifBlank { category.name }.hashCode()
    return fallbackAccents[Math.floorMod(h, fallbackAccents.size)]
}
