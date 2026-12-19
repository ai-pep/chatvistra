package com.chatvistra.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

	static final String SYSTEM_PROMPT = """
			You are Chatvistra, a helpful AI assistant.
			Answer clearly and concisely. Format answers in Markdown and use fenced code blocks with a language tag for code.
			""";

	@Bean
	ChatClient chatClient(ChatClient.Builder builder) {
		return builder.defaultSystem(SYSTEM_PROMPT).build();
	}

}
