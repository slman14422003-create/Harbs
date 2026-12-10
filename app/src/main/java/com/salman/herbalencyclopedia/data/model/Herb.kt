package com.salman.herbalencyclopedia.data.model

import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.PropertyName

/**
 * Mirrors the "herbs" collection in Firestore, same schema used by the
 * original web app (js/firebase-sync.js) so both clients stay compatible.
 */
data class Herb @JvmOverloads constructor(
    @DocumentId
    val id: String = "",

    @get:PropertyName("name")
    @set:PropertyName("name")
    var name: String = "",

    @get:PropertyName("category_id")
    @set:PropertyName("category_id")
    var categoryId: String? = null,

    @get:PropertyName("benefits")
    @set:PropertyName("benefits")
    var benefits: String = "",

    @get:PropertyName("warnings")
    @set:PropertyName("warnings")
    var warnings: String = "",

    @get:PropertyName("harms")
    @set:PropertyName("harms")
    var harms: String = "",

    @get:PropertyName("usage")
    @set:PropertyName("usage")
    var usage: String = "",

    @get:PropertyName("notes")
    @set:PropertyName("notes")
    var notes: String = "",

    @get:PropertyName("image_url")
    @set:PropertyName("image_url")
    var imageUrl: String? = null,

    @get:PropertyName("scientific_name")
    @set:PropertyName("scientific_name")
    var scientificName: String = "",

    /** Real catalog metadata for the "herb of the season" shelf: subset of winter/spring/summer/autumn. */
    @get:PropertyName("seasons")
    @set:PropertyName("seasons")
    var seasons: List<String> = emptyList(),

    /** UI-only translation provenance + Arabic originals; never stored in Firestore. */
    @get:Exclude
    @set:Exclude
    var translation: TranslationInfo? = null
) {
    // Empty constructor already covered by default values (needed by Firestore).

    /** The same herb with every translated field restored to its Arabic original (keeps [translation]). */
    fun asOriginal(): Herb {
        val o = translation?.originals ?: return this
        return copy(
            name = o[TranslationInfo.F_NAME] ?: name, benefits = o[TranslationInfo.F_BENEFITS] ?: benefits,
            usage = o[TranslationInfo.F_USAGE] ?: usage, warnings = o[TranslationInfo.F_WARNINGS] ?: warnings,
            harms = o[TranslationInfo.F_HARMS] ?: harms, notes = o[TranslationInfo.F_NOTES] ?: notes
        )
    }
}
