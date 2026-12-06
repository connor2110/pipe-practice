package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Claude, through Anthropic's Java SDK, only when the server has an API key (ANTHROPIC_API_KEY,
 * in the git-ignored .env locally and the secret store when hosted: never in the repo, never sent
 * to the browser). Without one there is no AssistantModel, and the assistant is off while the rest
 * of the app works (PLAN.md release 6).
 */
@Configuration
class AssistantConfig {

    /** How long one request to Claude may take before it's given up (the SDK also retries twice). */
    private static final Duration TIMEOUT = Duration.ofSeconds(90);

    @Bean
    @ConditionalOnExpression("!'${ANTHROPIC_API_KEY:}'.isBlank()")
    AssistantModel claude(@Value("${ANTHROPIC_API_KEY}") String apiKey) {
        AnthropicClient client = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(TIMEOUT)
                .build();
        return params -> client.messages().create(params);
    }
}
