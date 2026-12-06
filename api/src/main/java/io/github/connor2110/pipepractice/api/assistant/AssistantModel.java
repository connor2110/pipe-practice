package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;

/**
 * Claude, as the assistant asks it one step of a conversation (one Messages API request). One
 * method, so tests can stand in for Claude with scripted replies, and with no API key there is no
 * model at all and the assistant is off (AssistantConfig).
 */
@FunctionalInterface
public interface AssistantModel {

    Message send(MessageCreateParams params);
}
