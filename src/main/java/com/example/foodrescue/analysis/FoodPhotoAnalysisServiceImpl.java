package com.example.foodrescue.analysis;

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

@Service
public class FoodPhotoAnalysisServiceImpl implements FoodPhotoAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(FoodPhotoAnalysisServiceImpl.class);

    private static final String PROMPT = """
            Проаналізуйте фото партії їжі.
            category: PREPARED_MEAL, BAKERY, VEGETABLES або GROCERY.
            condition: GOOD, DOUBTFUL або UNFIT (за видимим станом).
            summary: власний короткий висновок до десяти слів.
            """;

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
    public AnalysisHistory analyze(String fileName, String contentType, Resource image) {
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
        } catch (Exception e) {
            log.warn("Аналіз фото моделлю не вдався, збережено резервний результат: {}", e.getMessage());
            result = FALLBACK;
            fallback = true;
        }
        long processingTimeMs = Duration.between(started, clock.instant()).toMillis();
        return repository.save(new AnalysisHistory(fileName, contentType, result, fallback, processingTimeMs, clock.instant()));
    }

    @Override
    public Page<AnalysisHistory> history(Boolean fallback, Pageable pageable) {
        return fallback == null ? repository.findAll(pageable) : repository.findByFallback(fallback, pageable);
    }
}
