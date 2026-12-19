package com.chatvistra.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("chatvistra")
public record ChatvistraProperties(List<String> models, int historyLimit, Cors cors, Auth auth) {

	public record Cors(List<String> allowedOrigins) {
	}

	/**
	 * @param allowedEmails emails that may register; empty means anyone can
	 */
	public record Auth(List<String> allowedEmails) {
	}

	public String defaultModel() {
		return models.getFirst();
	}

	public List<String> allowedEmails() {
		return (auth == null || auth.allowedEmails() == null) ? List.of() : auth.allowedEmails();
	}

}
