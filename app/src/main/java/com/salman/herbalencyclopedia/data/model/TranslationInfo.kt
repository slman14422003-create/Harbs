package com.salman.herbalencyclopedia.data.model

/**
 * Describes how the user-visible English text of a [Herb] / [Blend] was produced, and keeps the Arabic original so
 * the UI can always show it. Never persisted (Firestore ignores it via @Exclude on the owning property).
 *
 * @property machineFields fields whose English text is an unreviewed machine translation
 * @property originals field name -> original Arabic text, for every field that was translated
 */
data class TranslationInfo(
    val machineFields: Set<String>,
    val originals: Map<String, String>
) {
    val hasMachineText: Boolean get() = machineFields.isNotEmpty()

    /** True when a safety field (warnings / harms) is machine translated: needs the strong, unmissable notice. */
    val hasMachineSafetyText: Boolean get() = machineFields.any { it in SAFETY_FIELDS }

    companion object {
        const val F_NAME = "name"
        const val F_BENEFITS = "benefits"
        const val F_USAGE = "usage"
        const val F_WARNINGS = "warnings"
        const val F_HARMS = "harms"
        const val F_NOTES = "notes"
        val SAFETY_FIELDS = setOf(F_WARNINGS, F_HARMS)
    }
}
