package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.model.Herb

/**
 * Test fixture, NOT production data: the repository ships no catalog dump, so this extends the 12 herbs of
 * [SemoTestData] with entries (oregano, rosemary, a warning-bearing sage) that the Arabic search suite needs.
 * Wording follows the encyclopedia's field style (short Arabic clauses separated by "،"). The medical content here
 * only exercises the retrieval/safety mechanics; it is not medical advice.
 */
object SearchFixtures {
    private val sage = SemoTestData.herbs.first { it.name == "الميرمية" }

    val herbs: List<Herb> = SemoTestData.herbs.map {
        if (it.id == sage.id) it.copy(
            warnings = "لا تناسب الحامل والمرضع، قد ترفع ضغط الدم عند الإفراط",
            scientificName = "Salvia officinalis"
        ) else if (it.name == "البابونج") it.copy(scientificName = "Matricaria chamomilla")
        else it
    } + listOf(
        Herb(
            id = "h12", name = "الأوريجانو",
            benefits = "يساعد على الهضم، يخفف السعال واحتقان الصدر",
            usage = "يُضاف مجففاً إلى الطعام أو يُنقع في ماء ساخن",
            warnings = "يُحذر منه للحامل بكميات كبيرة، قد يتداخل مع أدوية السيولة",
            harms = "قد يهيج المعدة", scientificName = "Origanum vulgare"
        ),
        Herb(
            id = "h13", name = "إكليل الجبل",
            benefits = "ينشط الذاكرة والتركيز، يساعد على الهضم",
            usage = "يُنقع في ماء ساخن أو يُضاف إلى الطعام",
            warnings = "لا يناسب الحامل بكميات علاجية، يُحذر منه لمرضى الصرع",
            harms = "قد يرفع ضغط الدم عند بعض الأشخاص", scientificName = "Salvia rosmarinus"
        )
    )

    fun byName(name: String): Herb = herbs.first { it.name == name }
}
