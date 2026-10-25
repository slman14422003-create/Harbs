package com.salman.herbalencyclopedia.data.ai

import android.content.Context
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmManager
import com.salman.herbalencyclopedia.data.ai.local.LocalRephraser
import com.salman.herbalencyclopedia.data.ai.local.RephraseValidator
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.search.GroundedPoint
import com.salman.herbalencyclopedia.data.search.Grounding
import com.salman.herbalencyclopedia.data.search.HybridSearch
import com.salman.herbalencyclopedia.data.search.NameSuggester
import com.salman.herbalencyclopedia.data.search.SearchTuning
import com.salman.herbalencyclopedia.data.search.SourceRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.salman.herbalencyclopedia.data.model.WebHerb

/**
 * مسار سيمو الكامل في مكان واحد (كان مدفوناً داخل دالة sendMessage في شاشة الدردشة).
 * الشاشة تعرض فقط؛ كل القرارات هنا بالترتيب:
 *
 *  ١) السياق: عشبة مرفقة / مذكورة بالاسم / متابعة لآخر موضوع / عام.
 *  ٢) الجواب المحلي من الموسوعة (دائماً أولاً، وهو الضمان بلا نت).
 *  ٣) هل المحلي قوي؟  قوي ← النموذج المحلي يعيد صياغته (إن كان جاهزاً)
 *                      ضعيف ← يذهب للإنترنت.
 *  ٤) الإنترنت (ضعيف فقط): Gemini يفهم السؤال ← يبحث عن العشبة (google_search) ← صياغة محلية.
 *  ٥) ملاذ: ويكيبيديا + النموذج المحلي، وآخر ملاذ معرفة النموذج العامة (موسومة بوضوح).
 *  ٦) تدقيق أخير + تنسيق + مصادر + اقتراحات أسماء.
 *
 * الأسئلة الحساسة (أزمات نفسية) والحالات المدرَّبة تبقى محلية دائماً ولا تدخل ٣-٥.
 */
object SemoPipeline {

    enum class Route { SAFETY_OR_INSTANT, LOCAL_AI, LOCAL_TEXT, LOCAL_UNDERSTOOD, WEB_GEMINI, WEB_FALLBACK }

    class Request(
        val question: String,
        val showThinkingBubble: Boolean,
        val attached: List<Herb>,
        val allHerbs: List<Herb>,
        val blends: List<Blend>,
        val focusHerbs: List<Herb>,
        val priorTurns: List<OnlineAssistant.ChatTurn>,
        val context: Context,
        val ecoMode: Boolean
    )

    class Hooks(
        val onPartial: (String) -> Unit = {},
        val onLocalFailed: () -> Unit = {},
        val onWebHerbLearned: (WebHerb) -> Unit = {},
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

    private const val MAX_LOCAL_POINTS = 10
    private const val FIELD_BENEFITS = "\u0627\u0644\u0641\u0648\u0627\u0626\u062f"
    private const val FIELD_USAGE = "\u0627\u0644\u0627\u0633\u062a\u062e\u062f\u0627\u0645"

    private fun coverHerbs(
        points: List<GroundedPoint>,
        herbs: List<Herb>,
        question: String,
        limit: Int
    ): List<GroundedPoint> {
        if (herbs.isEmpty()) return points
        val present = points.map { it.herbId }.toHashSet()
        val missing = herbs.filter { it.id !in present }
        if (missing.isEmpty()) return points
        val fields = HerbAssistant.intentFields(question).ifEmpty { setOf(FIELD_BENEFITS, FIELD_USAGE) }
        val extra = ArrayList<GroundedPoint>()
        for (herb in missing) {
            HerbAssistant.searchPoints(herb)
                .filter { it.first in fields }
                .take(2)
                .forEach { extra += GroundedPoint(herb.id, herb.name, it.first, it.second, 0.0) }
        }
        return points.take((limit - extra.size).coerceAtLeast(1)) + extra
    }


    private val refusalMarkers = listOf("لم أجد", "لست متأكد", "معلومات كافية", "لا تتوفر", "لا أملك معلومات")
        .map { normalize(it) }

    /** رفض صريح: لا يحمل الرد معلومة مفيدة، فيُستبدل بجواب الإنترنت. */
    internal fun isRefusalReply(text: String): Boolean {
        val n = normalize(text)
        return refusalMarkers.any { n.contains(it) }
    }

    /** الجواب ناقص: رفض، أو «لا توجد تحذيرات/معلومات مسجّلة» (غياب تسجيل لا غياب خطر). */
    internal fun isInsufficientReply(text: String): Boolean {
        if (isRefusalReply(text)) return true
        val n = normalize(text)
        return (n.contains("لا توجد") || n.contains("لا يوجد")) && n.contains("مسجل")
    }

    private suspend fun <T> safeWeb(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }

    suspend fun run(r: Request, h: Hooks): Result {
        val question = r.question
        val showThinkingBubble = r.showThinkingBubble
        val attached = r.attached
        val allHerbs = r.allHerbs
        val blends = r.blends
        val priorTurns = r.priorTurns
        val context = r.context
        val ecoMode = r.ecoMode
        var focusHerbs = r.focusHerbs

            val effectiveQuestion = question

            val mentioned = withContext(Dispatchers.Default) { HerbAssistant.relevantHerbs(effectiveQuestion, allHerbs) }
            val explicitHerbs = (attached + mentioned).distinct()
            val hasExplicitHerb = explicitHerbs.isNotEmpty()

            // سؤال متابعة قصير دون ذكر العشبة ("طيب شو أضرارها؟") يعيد استخدام آخر عشبة تحدّثنا عنها.
            val useFollowUp = showThinkingBubble && !hasExplicitHerb && focusHerbs.isNotEmpty() &&
                withContext(Dispatchers.Default) { HerbAssistant.isFollowUpQuestion(effectiveQuestion) }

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

            // سؤال قائمة عن فئة (حمل/رضاعة/أطفال) بلا عشبة محدّدة: يُجاب من الموسوعة حصراً،
            // ولا يُرسل أبداً لويكيبيديا أو لبحث الإنترنت (كان يرجع مقال «إجهاض»).
            if (showThinkingBubble && !hasExplicitHerb && !useFollowUp && allHerbs.isNotEmpty() &&
                !withContext(Dispatchers.Default) { HerbAssistant.hasTrainedMatch(effectiveQuestion) }
            ) {
                val group = withContext(Dispatchers.Default) { PopulationSafety.detect(effectiveQuestion) }
                if (group != null) {
                    var text = withContext(Dispatchers.Default) { PopulationSafety.answer(group, allHerbs) }
                    var route = Route.LOCAL_TEXT
                    // الموسوعة لا تغطي الفئة كفاية، أو سيمو المحلي لا يعمل: نمرّر السؤال لسيمو الأونلاين (Gemini + بحث).
                    val covered = withContext(Dispatchers.Default) { PopulationSafety.coverage(group, allHerbs) }
                    if (covered < PopulationSafety.MIN_LOCAL_COVERAGE && AiConfig.onlineEnabled &&
                        AiConfig.onlineApiKey.isNotBlank() &&
                        withContext(Dispatchers.IO) { hasActiveInternetConnection(context) }
                    ) {
                        val online = safeWeb {
                            OnlineAssistant.answerPopulationList(
                                question, group.title, if (covered > 0) text else ""
                            )
                        }
                        if (online != null && online.text.isNotBlank()) {
                            text = (if (covered > 0) text + "\n\n" else "") +
                                "🌐 تكملة من الإنترنت (مصادر طبية، غير مراجَعة من المطوّر):\n" + online.text
                            route = Route.WEB_GEMINI
                        }
                    }
                    val populationReply = withContext(Dispatchers.Default) {
                        HerbAssistant.verifyReply(question, HerbAssistant.AssistantReply(text, false))
                    }
                    return Result(
                        populationReply,
                        SemoReplyPolicy.shape(populationReply.text),
                        emptyList(),
                        emptyList(),
                        emptyList(),
                        route
                    )
                }
            }

            var groundQuestion = effectiveQuestion
            var groundRestrict: List<Herb>? =
                if (hasExplicitHerb || useFollowUp) contextHerbs else null

            // الجواب المحلي أولاً (من الموسوعة مباشرة).
            var reply = withContext(Dispatchers.Default) {
                HerbAssistant.answerDetailed(effectiveQuestion, contextHerbs, allowCompare, contextBlends)
            }

            // هل العشبة غير موجودة محلياً؟ (لا اسم عشبة ولا متابعة، والتطابق ضعيف أو السؤال يبدو استعلام عشبة)
            var weakLocal = false
            var shouldSearchWeb = false
            if (showThinkingBubble && !hasExplicitHerb && !useFollowUp) {
                val flags = withContext(Dispatchers.Default) {
                    if (HerbAssistant.hasTrainedMatch(effectiveQuestion) || HerbAssistant.isSafetyCritical(question)) {
                        false to false
                    } else {
                        val strong = HerbAssistant.isLocalAnswerStrong(
                            HerbAssistant.localSearchStrength(effectiveQuestion, allHerbs, blends)
                        )
                        (!strong) to (!strong || HerbAssistant.looksLikeHerbLookup(effectiveQuestion))
                    }
                }
                weakLocal = flags.first
                shouldSearchWeb = flags.second
            }

            val safetyCritical = withContext(Dispatchers.Default) {
                HerbAssistant.isSafetyCritical(question) || HerbAssistant.hasTrainedMatch(effectiveQuestion)
            }
            val compareMode = allowCompare && contextHerbs.size >= 2
            val structuredCompare = allowCompare &&
                withContext(Dispatchers.Default) { HerbAssistant.isComparisonQuestion(effectiveQuestion, contextHerbs) }
            val localAiUsable = showThinkingBubble && !safetyCritical && !structuredCompare &&
                LocalLlmManager.isUsable(context, ecoMode)
            var localAnswered = false
            var localTried = false
            var finalGrounding = Grounding.EMPTY
            if (localAiUsable) {
                try {
                    val coverageHerbs = groundRestrict.orEmpty()
                    val pointLimit = (8 + 2 * (coverageHerbs.size - 1).coerceAtLeast(0)).coerceAtMost(MAX_LOCAL_POINTS)
                    finalGrounding = withContext(Dispatchers.Default) {
                        HybridSearch.rank(groundQuestion, allHerbs, groundRestrict, pointLimit)
                    }
                    val readPoints = withContext(Dispatchers.Default) {
                        coverHerbs(finalGrounding.points, coverageHerbs, groundQuestion, pointLimit)
                    }
                    val groundedOk = readPoints.isNotEmpty() &&
                        (!weakLocal || finalGrounding.bestScore >= SearchTuning.onlineExpandThreshold)
                    if (groundedOk) {
                        localTried = true
                        val localText = LocalRephraser.rephrase(groundQuestion, readPoints) { partial ->
                            if (partial.isNotBlank()) h.onPartial(partial)
                        }
                        if (localText != null) {
                            reply = HerbAssistant.AssistantReply(localText, false)
                            localAnswered = true
                        } else if (reply.text.contains("\u0644\u0645 \u0623\u062c\u062f") || reply.text.contains("\u0644\u0633\u062a \u0645\u062a\u0623\u0643\u062f")) {
                            reply = HerbAssistant.AssistantReply(LocalRephraser.formatFallback(readPoints), false)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    LocalLlmManager.release()
                }
                if (localTried && !localAnswered) h.onLocalFailed()
            }

            var answeredFromWeb = false
            var understoodLocally = false
            var forcedSuggestions: List<String> = emptyList()
            if (!localAnswered && shouldSearchWeb && AiConfig.onlineEnabled && AiConfig.onlineApiKey.isNotBlank() &&
                withContext(Dispatchers.IO) { hasActiveInternetConnection(context) }
            ) {
                val known = allHerbs.map { it.name }

                // الخطوة ٢ — فهم السؤال أولاً: تحويل العامية/الأخطاء/الأسماء البديلة إلى أسماء دقيقة
                // من الموسوعة وصياغة قياسية، ثم الجواب دائماً من نصوص الموسوعة محلياً.
                val earlyGrounding = withContext(Dispatchers.Default) {
                    HybridSearch.rank(effectiveQuestion, allHerbs, groundRestrict)
                }
                val understood = if (earlyGrounding.bestScore < SearchTuning.onlineExpandThreshold) {
                    withContext(Dispatchers.IO) { safeWeb { OnlineAssistant.understandQuestion(question, known) } }
                } else null
                if (understood != null) {
                    val matchedHerbs = understood.herbs.mapNotNull { m ->
                        val s = m.trim()
                        allHerbs.firstOrNull { it.name.trim().equals(s, ignoreCase = true) }
                            ?: s.takeIf { it.length >= 3 }?.let { part -> allHerbs.firstOrNull { it.name.contains(part, ignoreCase = true) } }
                    }.distinctBy { it.id }.take(3)
                    val rewritten = understood.rewritten.ifBlank { question }
                    if (matchedHerbs.isNotEmpty()) {
                        focusHerbs = matchedHerbs
                        reply = withContext(Dispatchers.Default) {
                            HerbAssistant.answerDetailed(rewritten, matchedHerbs, matchedHerbs.size > 1, emptyList())
                        }
                        groundQuestion = rewritten
                        groundRestrict = matchedHerbs
                        understoodLocally = true
                    } else if (weakLocal && rewritten != question) {
                        val strength = withContext(Dispatchers.Default) {
                            HerbAssistant.localSearchStrength(rewritten, allHerbs, blends)
                        }
                        if (HerbAssistant.isLocalAnswerStrong(strength)) {
                            reply = withContext(Dispatchers.Default) {
                                HerbAssistant.answerDetailed(rewritten, allHerbs, false, blends)
                            }
                            groundQuestion = rewritten
                            groundRestrict = null
                            understoodLocally = true
                        }
                    }
                }

              if (!understoodLocally) {
                val lookup = withContext(Dispatchers.IO) { safeWeb { OnlineAssistant.lookupHerb(question, known) } }
                when (lookup) {
                    is OnlineAssistant.WebLookup.Found -> {
                        val matched = lookup.existingMatch?.let { m ->
                            allHerbs.firstOrNull { it.name.trim().equals(m.trim(), ignoreCase = true) }
                        }
                        if (matched != null) {
                            forcedSuggestions = listOf(matched.name)
                            reply = HerbAssistant.AssistantReply(
                                "لم أجد «${lookup.herb.name}» في الموسوعة. الأقرب بحسب البحث هو «${matched.name}»، لكن لا أريد الجزم بأنهما نفس النبات. اضغط على الاسم أدناه إن كنت تقصده.",
                                false
                            )
                            answeredFromWeb = true
                        } else {
                            val learned = lookup.herb
                            val asHerb = learned.toHerb()
                            if (asHerb != null) {
                                h.onWebHerbLearned(learned)
                                focusHerbs = listOf(asHerb)
                                val fromWebHerb = withContext(Dispatchers.Default) {
                                    HerbAssistant.answerDetailed(question, listOf(asHerb), true, emptyList())
                                }
                                // الصياغة: إن كان النموذج المحلي جاهزاً يعيد صياغة ما جُمع من الإنترنت.
                                val webPoints = withContext(Dispatchers.Default) {
                                    val fields = HerbAssistant.intentFields(question).ifEmpty { setOf("الفوائد") }
                                    HerbAssistant.searchPoints(asHerb)
                                        .filter { it.first in fields }
                                        .map { GroundedPoint(asHerb.id, asHerb.name, it.first, it.second, 1.0) }
                                }
                                val phrased = if (webPoints.isNotEmpty() && !compareMode && !safetyCritical &&
                                    LocalLlmManager.isUsable(context, ecoMode)
                                ) {
                                    try {
                                        LocalRephraser.rephrase(question, webPoints)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Throwable) {
                                        null
                                    }
                                } else null
                                reply = HerbAssistant.AssistantReply(
                                    "🌐 لم أجد «${learned.name}» في الموسوعة، فبحثت عنها في الإنترنت وحفظتها " +
                                        "عندي (بانتظار مراجعة المطوّر):\n\n" + (phrased ?: fromWebHerb.text),
                                    false
                                )
                                answeredFromWeb = true
                            }
                        }
                    }
                    OnlineAssistant.WebLookup.NotHerb -> {
                        // ليست عشبة محدّدة. إن كان الجواب المحلي ضعيفاً فقط: Gemini يجيب من أقرب أعشاب الموسوعة.
                        if (weakLocal) {
                            val generalGrounding = withContext(Dispatchers.Default) {
                                HybridSearch.rank(effectiveQuestion, allHerbs, null)
                            }
                            if (!generalGrounding.isEmpty) {
                                val general = safeWeb { OnlineAssistant.answerGrounded(question, generalGrounding.points, priorTurns) }
                                if (general != null && general.text.isNotBlank() &&
                                    RephraseValidator.validate(general.text, generalGrounding.points).ok
                                ) {
                                    reply = general
                                    answeredFromWeb = true
                                }
                            }
                        }
                    }
                    null -> Unit // فشل الاتصال: يبقى الجواب المحلي بلا أي رسالة خطأ.
                }
              }
            }

            var usedFallback = false
            // ═══ ملاذ عند فشل Gemini/غياب المفتاح: عشبة غير موجودة بالموسوعة ═══
            // ١) جمع معلومات من ويكيبيديا العربية (بلا مفتاح) ثم صياغتها بالنموذج المحلي إن توفر.
            // ٢) بلا إنترنت: جواب قصير من معرفة النموذج المحلي العامة، موسوم بوضوح أنه غير موثّق.
            if (showThinkingBubble && !safetyCritical && !compareMode && !localAnswered && !answeredFromWeb &&
                !understoodLocally && weakLocal && shouldSearchWeb &&
                withContext(Dispatchers.Default) { HerbAssistant.looksLikeHerbLookup(effectiveQuestion) } &&
                WebGather.candidateName(effectiveQuestion) != null
            ) {
                val netOk = withContext(Dispatchers.IO) { hasActiveInternetConnection(context) }
                val localUsable = LocalLlmManager.isUsable(context, ecoMode)
                var fallbackText: String? = null
                try {
                    if (netOk) {
                        val gathered = WebGather.gather(effectiveQuestion)
                        if (gathered.isNotEmpty()) {
                            val phrased = if (localUsable) LocalRephraser.rephrase(effectiveQuestion, gathered) else null
                            fallbackText = "🌐 لم أجد هذه العشبة في الموسوعة، فبحثت عنها في الإنترنت (ويكيبيديا العربية). " +
                                "معلومات عامة غير طبية ولم تُراجَع:\n\n" + (phrased ?: LocalRephraser.formatFallback(gathered))
                        }
                    }
                    if (fallbackText == null && localUsable) {
                        val own = LocalRephraser.answerFromKnowledge(effectiveQuestion)
                        if (own != null) {
                            fallbackText = "⚠️ لم أجد هذه العشبة في الموسوعة ولا يتوفر إنترنت للتحقق. " +
                                "هذا من معرفة النموذج المحلي العامة وقد يكون غير دقيق، فلا تعتمد عليه طبياً:\n\n" + own
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    LocalLlmManager.release()
                }
                if (fallbackText != null) {
                    usedFallback = true
                    reply = HerbAssistant.AssistantReply(SemoReplyPolicy.appendNotice(fallbackText), false)
                }
            }

            // سؤال لم نجد له جواباً لا محلياً ولا عبر الإنترنت: يُسجَّل للمطوّر ليعرف ما ينقص الموسوعة.
            // الخطوة ٣ — تدقيق أخير على أي رد (تنبيه طبي للحالات الحساسة) قبل عرضه.
            if (showThinkingBubble && !safetyCritical && !structuredCompare && !answeredFromWeb && !localAnswered) {
                if (finalGrounding.isEmpty) {
                    finalGrounding = withContext(Dispatchers.Default) {
                        HybridSearch.rank(groundQuestion, allHerbs, groundRestrict)
                    }
                }
                val groundedEnough = !finalGrounding.isEmpty && (!weakLocal || understoodLocally || localTried)
                if (groundedEnough && AiConfig.onlineEnabled && AiConfig.onlineApiKey.isNotBlank() &&
                    withContext(Dispatchers.IO) { hasActiveInternetConnection(context) }
                ) {
                    val points = coverHerbs(finalGrounding.points, groundRestrict.orEmpty(), groundQuestion, MAX_LOCAL_POINTS)
                    val online = safeWeb { OnlineAssistant.answerGrounded(groundQuestion, points, priorTurns) }
                    if (online != null && online.text.isNotBlank() &&
                        RephraseValidator.validate(online.text, points).ok
                    ) {
                        reply = online
                    }
                }
            }

            // ═══ تمرير عام لسيمو الأونلاين (Gemini + بحث) لأي سؤال لم تكفِ فيه الموسوعة ═══
            // الحالات الحساسة (أزمات نفسية) والجواب المدرَّب تبقى محلية دائماً.
            var escalatedOnline = false
            if (showThinkingBubble && !safetyCritical && !answeredFromWeb && !localAnswered && !usedFallback &&
                isInsufficientReply(reply.text) &&
                AiConfig.onlineEnabled && AiConfig.onlineApiKey.isNotBlank() &&
                withContext(Dispatchers.IO) { hasActiveInternetConnection(context) }
            ) {
                val ctxHerbs = if (hasExplicitHerb || useFollowUp) contextHerbs.take(3) else emptyList()
                val online = safeWeb { OnlineAssistant.answerWithSearch(question, ctxHerbs, priorTurns) }
                if (online != null && online.text.isNotBlank()) {
                    val pureRefusal = isRefusalReply(reply.text)
                    val tag = "🌐 لم تكفِ الموسوعة، فبحثت في الإنترنت (مصادر طبية، غير مراجَعة من المطوّر):\n"
                    reply = HerbAssistant.AssistantReply(
                        if (pureRefusal) tag + online.text else reply.text.trimEnd() + "\n\n" + tag + online.text,
                        false
                    )
                    answeredFromWeb = true
                    escalatedOnline = true
                }
            }

            reply = withContext(Dispatchers.Default) { HerbAssistant.verifyReply(question, reply) }

            if (weakLocal && !answeredFromWeb && !understoodLocally) h.onUnanswered(question)

            val shaped = if (showThinkingBubble && !safetyCritical) {
                SemoReplyPolicy.shape(reply.text)
            } else {
                SemoReplyPolicy.Shaped(reply.text, null)
            }
            val refusal = reply.text.contains("لم أجد") || reply.text.contains("لست متأكد")
            val replySources = if (showThinkingBubble && !safetyCritical && !refusal && !escalatedOnline && !finalGrounding.isEmpty) {
                finalGrounding.sources()
            } else emptyList()
            val nameSuggestions = if (forcedSuggestions.isNotEmpty()) forcedSuggestions else if (weakLocal && !answeredFromWeb && !understoodLocally && !hasExplicitHerb) {
                withContext(Dispatchers.Default) { NameSuggester.suggest(question, allHerbs, 3) }
            } else emptyList()

        val route = when {
            safetyCritical -> Route.SAFETY_OR_INSTANT
            localAnswered -> Route.LOCAL_AI
            answeredFromWeb -> Route.WEB_GEMINI
            usedFallback -> Route.WEB_FALLBACK
            understoodLocally -> Route.LOCAL_UNDERSTOOD
            else -> Route.LOCAL_TEXT
        }
        return Result(reply, shaped, replySources, nameSuggestions, focusHerbs, route)
    }
}
