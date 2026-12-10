package com.salman.herbalencyclopedia.data.ai

import android.content.Context
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.search.Grounding
import com.salman.herbalencyclopedia.data.search.HybridSearch
import com.salman.herbalencyclopedia.data.search.NameSuggester
import com.salman.herbalencyclopedia.data.search.SourceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline-only Semo pipeline. Every answer is built from the bundled encyclopedia.
 * No network call, no downloadable model.
 *
 * 1. Context: attached herb, herb named in the question, follow-up on the last topic, or general.
 * 2. Population list questions (pregnancy, nursing, children) are answered from the encyclopedia only.
 * 3. Local answer from HerbAssistant, then a final verification and formatting pass.
 */
object SemoPipeline {

    private const val MAX_QUESTION_CHARS = 500

    enum class Route { SAFETY_OR_INSTANT, LOCAL_TEXT }

    class Request(
        val question: String,
        val showThinkingBubble: Boolean,
        val attached: List<Herb>,
        val allHerbs: List<Herb>,
        val blends: List<Blend>,
        val focusHerbs: List<Herb>,
        val context: Context? = null
    )

    class Hooks(
        val onUnanswered: (String) -> Unit = {}
    )

    class Result(
        val reply: HerbAssistant.AssistantReply,
        val shaped: SemoReplyPolicy.Shaped,
        val sources: List<SourceRef>,
        val suggestions: List<String>,
        val focusHerbs: List<Herb>,
        val route: Route
    )

    private val refusalMarkers = listOf("\u0644\u0645 \u0623\u062c\u062f", "\u0644\u0633\u062a \u0645\u062a\u0623\u0643\u062f", "\u0645\u0639\u0644\u0648\u0645\u0627\u062a \u0643\u0627\u0641\u064a\u0629", "\u0644\u0627 \u062a\u062a\u0648\u0641\u0631", "\u0644\u0627 \u0623\u0645\u0644\u0643 \u0645\u0639\u0644\u0648\u0645\u0627\u062a")
        .map { normalize(it) }

    internal fun isRefusalReply(text: String): Boolean {
        val n = normalize(text)
        return refusalMarkers.any { n.contains(it) }
    }

    internal fun isInsufficientReply(text: String): Boolean {
        if (isRefusalReply(text)) return true
        val n = normalize(text)
        return (n.contains("\u0644\u0627 \u062a\u0648\u062c\u062f") || n.contains("\u0644\u0627 \u064a\u0648\u062c\u062f")) &&
            n.contains("\u0645\u0633\u062c\u0644")
    }

    suspend fun run(r: Request, h: Hooks): Result {
        // Input validation: bounded length so pathological input cannot stall the pipeline.
        val question = r.question.trim().take(MAX_QUESTION_CHARS)
        val showThinkingBubble = r.showThinkingBubble
        val attached = r.attached
        val allHerbs = r.allHerbs
        val blends = r.blends
        var focusHerbs = r.focusHerbs

        val mentioned = withContext(Dispatchers.Default) { HerbAssistant.relevantHerbs(question, allHerbs) }
        val explicitHerbs = (attached + mentioned).distinct()
        val hasExplicitHerb = explicitHerbs.isNotEmpty()

        val useFollowUp = showThinkingBubble && !hasExplicitHerb && focusHerbs.isNotEmpty() &&
            withContext(Dispatchers.Default) { HerbAssistant.isFollowUpQuestion(question) }

        val contextHerbs: List<Herb>
        val contextBlends: List<Blend>
        val allowCompare: Boolean
        when {
            hasExplicitHerb -> { contextHerbs = explicitHerbs; contextBlends = emptyList(); allowCompare = true }
            useFollowUp -> { contextHerbs = focusHerbs; contextBlends = emptyList(); allowCompare = true }
            else -> { contextHerbs = allHerbs; contextBlends = blends; allowCompare = false }
        }

        if (showThinkingBubble) {
            focusHerbs = when {
                hasExplicitHerb -> contextHerbs
                useFollowUp -> focusHerbs
                else -> emptyList()
            }
        }

        // Population safety (pregnancy, breastfeeding, children) runs BEFORE any trained/learned match.
        if (showThinkingBubble && !hasExplicitHerb && !useFollowUp && allHerbs.isNotEmpty()) {
            val group = withContext(Dispatchers.Default) { PopulationSafety.detect(question) }
            if (group != null) {
                val text = withContext(Dispatchers.Default) { PopulationSafety.answer(group, allHerbs) }
                val populationReply = withContext(Dispatchers.Default) {
                    HerbAssistant.verifyReply(question, HerbAssistant.AssistantReply(text, false))
                }
                return Result(
                    populationReply,
                    SemoReplyPolicy.shape(populationReply.text),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    Route.LOCAL_TEXT
                )
            }
        }

        var reply = withContext(Dispatchers.Default) {
            HerbAssistant.answerDetailed(question, contextHerbs, allowCompare, contextBlends)
        }

        var weakLocal = false
        if (showThinkingBubble && !hasExplicitHerb && !useFollowUp) {
            weakLocal = withContext(Dispatchers.Default) {
                if (HerbAssistant.hasTrainedMatch(question) || HerbAssistant.isSafetyCritical(question)) {
                    false
                } else {
                    !HerbAssistant.isLocalAnswerStrong(
                        HerbAssistant.localSearchStrength(question, allHerbs, blends)
                    )
                }
            }
        }

        val safetyCritical = withContext(Dispatchers.Default) {
            HerbAssistant.isSafetyCritical(question) || HerbAssistant.hasTrainedMatch(question)
        }
        val structuredCompare = allowCompare &&
            withContext(Dispatchers.Default) { HerbAssistant.isComparisonQuestion(question, contextHerbs) }

        var finalGrounding = Grounding.EMPTY
        if (showThinkingBubble && !safetyCritical && !structuredCompare) {
            finalGrounding = withContext(Dispatchers.Default) {
                HybridSearch.rank(question, allHerbs, if (hasExplicitHerb || useFollowUp) contextHerbs else null)
            }
        }

        reply = withContext(Dispatchers.Default) { HerbAssistant.verifyReply(question, reply) }

        if (weakLocal) h.onUnanswered(question)

        val shaped = if (showThinkingBubble && !safetyCritical) {
            SemoReplyPolicy.shape(reply.text)
        } else {
            SemoReplyPolicy.Shaped(reply.text, null)
        }
        val refusal = isRefusalReply(reply.text)
        val replySources = if (showThinkingBubble && !safetyCritical && !refusal && !finalGrounding.isEmpty) {
            finalGrounding.sources()
        } else emptyList()
        val nameSuggestions = if (weakLocal && !hasExplicitHerb) {
            withContext(Dispatchers.Default) { NameSuggester.suggest(question, allHerbs, 3) }
        } else emptyList()

        val route = if (safetyCritical) Route.SAFETY_OR_INSTANT else Route.LOCAL_TEXT
        return Result(reply, shaped, replySources, nameSuggestions, focusHerbs, route)
    }
}
