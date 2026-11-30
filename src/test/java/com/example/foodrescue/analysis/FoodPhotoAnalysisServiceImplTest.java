package com.example.foodrescue.analysis;

import com.example.foodrescue.StubChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class FoodPhotoAnalysisServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");

    @Mock
    private AnalysisHistoryRepository repository;

    private StubChatModel chatModel;

    private FoodPhotoAnalysisServiceImpl service;

    @BeforeEach
    void setUp() {
        chatModel = new StubChatModel();
        service = new FoodPhotoAnalysisServiceImpl(
                ChatClient.builder(chatModel).build(), repository, Clock.fixed(NOW, ZoneOffset.UTC));
        given(repository.save(any(AnalysisHistory.class))).willAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void analyze_WhenModelReturnsJson_ShouldMapToRecordAndSendImage() {
        chatModel.reply("""
                {"category": "BAKERY", "condition": "GOOD", "summary": "Свіжий круасан"}
                """);

        AnalysisHistory saved = service.analyze(
                "croissant.jpg", "image/jpeg", new ByteArrayResource(new byte[] {1, 2, 3}));

        assertEquals(new FoodPhotoAnalysis("BAKERY", "GOOD", "Свіжий круасан"), saved.getResult());
        assertFalse(saved.isFallback());
        assertEquals("croissant.jpg", saved.getFileName());
        assertEquals("image/jpeg", saved.getContentType());
        assertEquals(NOW, saved.getCreatedAt());
        List<Media> media = chatModel.lastPrompt().getUserMessage().getMedia();
        assertEquals(1, media.size());
        assertEquals("image/jpeg", media.get(0).getMimeType().toString());
    }

    @Test
    void analyze_WhenModelThrows_ShouldSaveFallback() {
        chatModel.fail(new IllegalStateException("model is unavailable"));

        AnalysisHistory saved = service.analyze(
                "croissant.jpg", "image/jpeg", new ByteArrayResource(new byte[] {1, 2, 3}));

        assertEquals(FoodPhotoAnalysisServiceImpl.FALLBACK, saved.getResult());
        assertTrue(saved.isFallback());
    }
}
