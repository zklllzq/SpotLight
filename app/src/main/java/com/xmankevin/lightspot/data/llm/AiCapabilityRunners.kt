package com.xmankevin.lightspot.data.llm


import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileRunner
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchRunner
import com.xmankevin.lightspot.data.llm.articleinsight.ArticleInsightRunner
import com.xmankevin.lightspot.data.llm.briefbuilder.BriefBuilderRunner
import com.xmankevin.lightspot.data.llm.cognitivemap.CognitiveMapRunner
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryRunner
import com.xmankevin.lightspot.data.llm.homeaireview.HomeAiReviewRunner
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageRunner
import com.xmankevin.lightspot.data.llm.interestdrift.InterestDriftInsightRunner
import com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner
import com.xmankevin.lightspot.data.llm.podcast.PodcastRunner
import com.xmankevin.lightspot.data.llm.questionbox.QuestionBoxRunner
import com.xmankevin.lightspot.data.llm.topicclassify.TopicClassificationRunner
import com.xmankevin.lightspot.data.llm.topicdisagreement.TopicDisagreementRunner
import com.xmankevin.lightspot.data.llm.topicmissing.TopicMissingPerspectiveRunner
import com.xmankevin.lightspot.data.llm.topictimeline.TopicTimelineRunner
import com.xmankevin.lightspot.data.llm.topicwatchlist.TopicWatchlistAnalysisRunner
import com.xmankevin.lightspot.data.llm.translate.TranslationRunner
/**
 * 18 个 [com.xmankevin.lightspot.data.prefs.AiCapability] 的执行入口。
 * 调用方订这里，不订 [LlmTaskRouter] 的 generate/triage/translate/build。
 */
class AiCapabilityRunners(
    val profile: AiProfileRunner,
    val inboxTriage: InboxTriageRunner,
    val favoriteSummary: FavoriteSummaryRunner,
    val multiSummary: MultiSummaryRunner,
    val translation: TranslationRunner,
    val topicClassification: TopicClassificationRunner,
    val articleInsight: ArticleInsightRunner,
    val semanticSearch: SemanticSearchRunner,
    val podcast: PodcastRunner,
    val homeAiReview: HomeAiReviewRunner,
    val questionBox: QuestionBoxRunner,
    val topicTimeline: TopicTimelineRunner,
    val topicDisagreement: TopicDisagreementRunner,
    val topicMissingPerspective: TopicMissingPerspectiveRunner,
    val topicWatchlistAnalysis: TopicWatchlistAnalysisRunner,
    val briefBuilder: BriefBuilderRunner,
    val cognitiveMap: CognitiveMapRunner,
    val interestDrift: InterestDriftInsightRunner,
) {
    companion object {
        fun create(llm: LlmTaskRouter): AiCapabilityRunners = AiCapabilityRunners(
            profile = AiProfileRunner(llm),
            inboxTriage = InboxTriageRunner(llm),
            favoriteSummary = FavoriteSummaryRunner(llm),
            multiSummary = MultiSummaryRunner(llm),
            translation = TranslationRunner(llm),
            topicClassification = TopicClassificationRunner(llm),
            articleInsight = ArticleInsightRunner(llm),
            semanticSearch = SemanticSearchRunner(llm),
            podcast = PodcastRunner(llm),
            homeAiReview = HomeAiReviewRunner(llm),
            questionBox = QuestionBoxRunner(llm),
            topicTimeline = TopicTimelineRunner(llm),
            topicDisagreement = TopicDisagreementRunner(llm),
            topicMissingPerspective = TopicMissingPerspectiveRunner(llm),
            topicWatchlistAnalysis = TopicWatchlistAnalysisRunner(llm),
            briefBuilder = BriefBuilderRunner(llm),
            cognitiveMap = CognitiveMapRunner(llm),
            interestDrift = InterestDriftInsightRunner(llm),
        )
    }
}
