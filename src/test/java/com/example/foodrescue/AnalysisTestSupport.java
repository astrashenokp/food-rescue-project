package com.example.foodrescue;

import com.example.foodrescue.analysis.AnalysisHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

public abstract class AnalysisTestSupport {

    protected static final String URL = "/api/v1/analyses";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected StubChatModel chatModel;

    @Autowired
    protected AnalysisHistoryRepository repository;

    @BeforeEach
    void resetAnalysis() {
        repository.deleteAll();
        chatModel.reply("""
                {"category": "BAKERY", "condition": "GOOD", "summary": "Свіжий круасан"}
                """);
    }

    protected ResultActions upload(String name, String contentType, byte[] content) throws Exception {
        return mvc.perform(multipart(URL).file(new MockMultipartFile("file", name, contentType, content)));
    }
}
