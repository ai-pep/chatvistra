package com.chatvistra.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("chatvistra")
public record ChatvistraProperties(List<String> models, int historyLimit, Cors cors) {

	public record Cors(List<String> allowedOrigins) {
	}

	public String defaultModel() {
		return models.getFirst();
	}

}
