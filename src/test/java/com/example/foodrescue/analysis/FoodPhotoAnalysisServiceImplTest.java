package com.example.foodrescue.analysis;

import com.example.foodrescue.StubChatModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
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

        AnalysisResponse saved = service.analyze(
                "croissant.jpg", "image/jpeg", new ByteArrayResource(new byte[]{1, 2, 3}));

        assertEquals(new FoodPhotoAnalysis("BAKERY", "GOOD", "Свіжий круасан"), saved.result());
        assertFalse(saved.fallback());
        assertEquals("croissant.jpg", saved.fileName());
        assertEquals("image/jpeg", saved.contentType());
        assertEquals(NOW, saved.createdAt());
        List<Media> media = chatModel.lastPrompt().getUserMessage().getMedia();
        assertEquals(1, media.size());
        assertEquals("image/jpeg", media.get(0).getMimeType().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"category\":\"FRUIT\",\"condition\":\"GOOD\",\"summary\":\"Банани\"}",
            "{\"category\":\"GROCERY\",\"condition\":\"FRESH\",\"summary\":\"Банани\"}",
            "{\"category\":\"GROCERY\",\"condition\":\"GOOD\",\"summary\":\" \"}",
            "{\"category\":null,\"condition\":\"GOOD\",\"summary\":\"Банани\"}",
            "{\"category\":\"GROCERY\",\"condition\":null,\"summary\":\"Банани\"}"
    })
    void analyze_WhenModelReturnsInvalidValues_ShouldSaveFallback(String json) {
        chatModel.reply(json);
        AnalysisResponse saved = service.analyze(
                "photo.jpg", "image/jpeg", new ByteArrayResource(new byte[]{1, 2, 3}));
        assertEquals(FoodPhotoAnalysisServiceImpl.FALLBACK, saved.result());
        assertTrue(saved.fallback());
    }

    @Test
    void analyze_WhenModelThrows_ShouldSaveFallback() {
        chatModel.fail(new IllegalStateException("model is unavailable"));

        AnalysisResponse saved = service.analyze(
                "croissant.jpg", "image/jpeg", new ByteArrayResource(new byte[]{1, 2, 3}));

        assertEquals(FoodPhotoAnalysisServiceImpl.FALLBACK, saved.result());
        assertTrue(saved.fallback());
    }
}
