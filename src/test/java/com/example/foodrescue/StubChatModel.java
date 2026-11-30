package com.example.foodrescue;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class StubChatModel implements ChatModel {

    private final AtomicReference<String> answer = new AtomicReference<>();
    private final AtomicReference<RuntimeException> failure = new AtomicReference<>();
    private final AtomicReference<Prompt> lastPrompt = new AtomicReference<>();

    public void reply(String json) {
        answer.set(json);
        failure.set(null);
    }

    public void fail(RuntimeException exception) {
        failure.set(exception);
    }

    public Prompt lastPrompt() {
        return lastPrompt.get();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        lastPrompt.set(prompt);
        RuntimeException exception = failure.get();
        if (exception != null) {
            throw exception;
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage(answer.get()))));
    }

    @Override
    public ChatOptions getOptions() {
        return ChatOptions.builder().build();
    }
}
