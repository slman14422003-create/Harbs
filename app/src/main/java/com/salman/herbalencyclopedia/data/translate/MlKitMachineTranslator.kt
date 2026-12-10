package com.salman.herbalencyclopedia.data.translate

import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

/**
 * On-device translation (Google ML Kit). The language model (about 30 MB per language) is downloaded once by ML Kit
 * itself; afterwards translating needs no network. If the model cannot be downloaded (offline on first use) the call
 * returns null so the UI keeps showing the original text; the failure is logged, never hidden.
 */
class MlKitMachineTranslator : MachineTranslator {

    private val translators = ConcurrentHashMap<String, Translator>()
    private val gate = Semaphore(2)

    override suspend fun translate(text: String, sourceLang: String, targetLang: String): String? {
        val source = TranslateLanguage.fromLanguageTag(sourceLang) ?: return null
        val target = TranslateLanguage.fromLanguageTag(targetLang) ?: return null
        val translator = translators.getOrPut("$source>$target") {
            Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
            )
        }
        return try {
            gate.withPermit {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                translator.translate(text).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "on-device translation unavailable ($source>$target): ${e.message}")
            null
        }
    }

    private companion object { const val TAG = "MlKitTranslator" }
}
