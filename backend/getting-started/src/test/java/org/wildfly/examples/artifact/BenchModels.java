package org.wildfly.examples.artifact;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Function;

/** Chat models for the bench, configured like the application, and their statistics. */
final class BenchModels {
    static final String DESCRIBER = "dev.langchain4j.cdi.plugin.describer-model.config.";
    static final String ANALYZER = "dev.langchain4j.cdi.plugin.artifact-analyzer.config.";

    private BenchModels() {}

    /** microprofile-config.properties, with system properties of the same names taking precedence. */
    static Properties loadConfig() throws IOException {
        final Properties config = new Properties();
        try (InputStream in = BenchModels.class.getClassLoader()
                .getResourceAsStream("META-INF/microprofile-config.properties")) {
            if (in != null) config.load(in);
        }
        for (String key : System.getProperties().stringPropertyNames()) {
            if (key.startsWith(DESCRIBER) || key.startsWith(ANALYZER))
                config.setProperty(key, System.getProperty(key));
        }
        return config;
    }

    /**
     * @param prefix {@link #DESCRIBER} or {@link #ANALYZER}: which entries of the config to use
     * @param json   structured output: AI services send the JSON schema of the return type,
     *               as in the application (supported-capabilities=RESPONSE_FORMAT_JSON_SCHEMA)
     */
    static ChatModel build(Properties config, String prefix, String model, ChatModelListener listener,
                           boolean log, boolean json) {
        final var builder = OllamaChatModel.builder()
                .baseUrl(config.getProperty(prefix + "base-url", "http://localhost:11434"))
                .modelName(model)
                .listeners(List.of(listener))
                .logRequests(log)
                .logResponses(log)
                // with think=false the model can still reason before the JSON; Ollama returns it apart
                // from the content, and langchain4j drops it unless asked to keep it
                .returnThinking(true);
        // -Dbench.jsonSchema=false: no schema sent to Ollama, langchain4j appends JSON format
        // instructions to the user message instead and parses the answer itself
        if (json && jsonSchema()) builder.supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA);

        set(config, prefix, "temperature", Double::valueOf, builder::temperature);
        set(config, prefix, "top-p", Double::valueOf, builder::topP);
        set(config, prefix, "top-k", Integer::valueOf, builder::topK);
        set(config, prefix, "num-ctx", Integer::valueOf, builder::numCtx);
        set(config, prefix, "num-predict", Integer::valueOf, builder::numPredict);
        set(config, prefix, "seed", Integer::valueOf, builder::seed);
        set(config, prefix, "repeat-penalty", Double::valueOf, builder::repeatPenalty);
        set(config, prefix, "think", Boolean::valueOf, builder::think);
        set(config, prefix, "timeout", Duration::parse, builder::timeout);

        return builder.build();
    }

    /** Whether analyzers get structured outputs (a JSON schema enforced by Ollama), as in the application. */
    static boolean jsonSchema() {
        return Boolean.parseBoolean(System.getProperty("bench.jsonSchema", "true"));
    }

    private static <T> void set(Properties config, String prefix, String key, Function<String, T> parse,
                                Consumer<T> setter) {
        final String value = config.getProperty(prefix + key);
        if (value != null && !value.isBlank()) setter.accept(parse.apply(value.trim()));
    }

    /** Problems visible in the statistics of one call sequence. */
    static List<String> warnings(Stats stats, Properties config, String prefix, boolean usesTools) {
        final List<String> warnings = new ArrayList<>();
        if (usesTools && stats.toolCalls == 0) warnings.add("no file read - description is made up");
        if (stats.toolCallAsText) warnings.add("tool call written as text");

        final String numCtx = config.getProperty(prefix + "num-ctx");
        if (numCtx != null && stats.peakInputTokens >= Integer.parseInt(numCtx.trim()) * 0.95)
            warnings.add("prompt hit num-ctx - context probably truncated");

        if (stats.cutOff) warnings.add("output hit num-predict - answer cut off");
        return warnings;
    }

    /** Collects what the model did; reset before a call sequence, copy after it. */
    static final class Stats implements ChatModelListener {
        int requests;
        int toolCalls;
        int peakInputTokens;
        int totalInputTokens;
        int totalOutputTokens;
        /** Responses with reasoning before the answer, not part of the returned text. */
        int reasoned;
        boolean toolCallAsText;
        boolean cutOff;

        void reset() {
            requests = toolCalls = peakInputTokens = totalInputTokens = totalOutputTokens = reasoned = 0;
            toolCallAsText = cutOff = false;
        }

        Stats copy() {
            final Stats s = new Stats();
            s.requests = requests;
            s.toolCalls = toolCalls;
            s.peakInputTokens = peakInputTokens;
            s.totalInputTokens = totalInputTokens;
            s.totalOutputTokens = totalOutputTokens;
            s.reasoned = reasoned;
            s.toolCallAsText = toolCallAsText;
            s.cutOff = cutOff;
            return s;
        }

        @Override
        public void onResponse(ChatModelResponseContext context) {
            requests++;
            if (context.chatResponse().finishReason() == FinishReason.LENGTH) cutOff = true;

            final TokenUsage usage = context.chatResponse().tokenUsage();
            if (usage != null) {
                if (usage.inputTokenCount() != null) {
                    peakInputTokens = Math.max(peakInputTokens, usage.inputTokenCount());
                    totalInputTokens += usage.inputTokenCount();
                }
                if (usage.outputTokenCount() != null)
                    totalOutputTokens += usage.outputTokenCount();
            }

            final AiMessage message = context.chatResponse().aiMessage();
            if (message.thinking() != null && !message.thinking().isBlank()) reasoned++;
            if (Boolean.getBoolean("bench.log")) print(usage, message);
            if (message.hasToolExecutionRequests()) {
                toolCalls += message.toolExecutionRequests().size();
            } else if (message.text() != null && message.text().contains("\"readFile\"")) {
                // the model wrote the call as plain text instead of a real tool call
                toolCallAsText = true;
            }
        }

        /**
         * The response as the model returned it, with whitespace made visible, next to its token count:
         * output tokens far above what the text needs mean the model generated something not shown.
         */
        private static void print(TokenUsage usage, AiMessage message) {
            final String text = message.text() == null ? "" : message.text();
            final String thinking = message.thinking() == null ? "" : message.thinking();
            System.out.printf("[response] output %s tok | text %d chars | thinking %d chars | %s%n",
                    usage == null ? "?" : usage.outputTokenCount(), text.length(), thinking.length(),
                    text.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t").replace(" ", "·"));
        }
    }
}
