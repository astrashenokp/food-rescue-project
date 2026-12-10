package com.example.foodrescue.analysis;

import com.example.foodrescue.common.FoodCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;

@Service
public class FoodPhotoAnalysisServiceImpl implements FoodPhotoAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(FoodPhotoAnalysisServiceImpl.class);

    private static final String PROMPT = """
            Проаналізуйте фото партії їжі.
            category: PREPARED_MEAL, BAKERY, VEGETABLES або GROCERY.
            condition: GOOD, DOUBTFUL або UNFIT (за видимим станом).
            summary: власний короткий висновок до десяти слів.
            """;

    private static final Set<String> CONDITIONS = Set.of("GOOD", "DOUBTFUL", "UNFIT");

    static final FoodPhotoAnalysis FALLBACK = new FoodPhotoAnalysis(
            "UNCLASSIFIED", "UNKNOWN", "Автоматичний аналіз недоступний, потрібна перевірка людиною");

    private final ChatClient chatClient;
    private final AnalysisHistoryRepository repository;
    private final Clock clock;

    public FoodPhotoAnalysisServiceImpl(ChatClient chatClient, AnalysisHistoryRepository repository, Clock clock) {
        this.chatClient = chatClient;
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public AnalysisResponse analyze(String fileName, String contentType, Resource image) {
        Instant started = clock.instant();
        FoodPhotoAnalysis result;
        boolean fallback = false;
        try {
            result = chatClient.prompt()
                    .user(user -> user
                            .text(PROMPT)
                            .media(MimeType.valueOf(contentType), image))
                    .call()
                    .entity(FoodPhotoAnalysis.class);
            if (!isValidResult(result)) {
                log.warn("Модель повернула некоректний результат аналізу фото, збережено резервний результат");
                result = FALLBACK;
                fallback = true;
            }
        } catch (Exception e) {
            log.warn("Аналіз фото моделлю не вдався, збережено резервний результат: {}", e.getMessage());
            result = FALLBACK;
            fallback = true;
        }
        long processingTimeMs = Duration.between(started, clock.instant()).toMillis();
        AnalysisHistory saved = repository.save(new AnalysisHistory(
                fileName, contentType, result, fallback, processingTimeMs, clock.instant()));
        return AnalysisResponse.from(saved);
    }

    private boolean isValidResult(FoodPhotoAnalysis result) {
        return result != null
                && Arrays.stream(FoodCategory.values()).anyMatch(category -> category.name().equals(result.category()))
                && result.condition() != null && CONDITIONS.contains(result.condition())
                && result.summary() != null && !result.summary().isBlank();
    }

    @Override
    public Page<AnalysisResponse> history(Boolean fallback, Pageable pageable) {
        Page<AnalysisHistory> entries = fallback == null
                ? repository.findAll(pageable) : repository.findByFallback(fallback, pageable);
        return entries.map(AnalysisResponse::from);
    }
}
