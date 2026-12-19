package com.chatvistra.user;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import com.chatvistra.config.ChatvistraProperties;
import com.chatvistra.conversation.ConversationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class UserService implements UserDetailsService {

	private final AppUserRepository users;

	private final ConversationRepository conversations;

	private final PasswordEncoder passwordEncoder;

	private final List<String> allowedEmails;

	public UserService(AppUserRepository users, ConversationRepository conversations, PasswordEncoder passwordEncoder,
			ChatvistraProperties properties) {
		this.users = users;
		this.conversations = conversations;
		this.passwordEncoder = passwordEncoder;
		this.allowedEmails = properties.allowedEmails().stream().map(UserService::normalize).toList();
	}

	public AuthUser register(String email, String password) {
		String normalized = normalize(email);
		if (!allowedEmails.isEmpty() && !allowedEmails.contains(normalized)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Registration is not open for this email.");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long.");
		}
		if (users.existsByEmail(normalized)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
		}
		boolean firstUser = users.count() == 0;
		AppUser user = users.saveAndFlush(new AppUser(normalized, passwordEncoder.encode(password)));
		if (firstUser) {
			// Chats saved before login existed belong to whoever set the app up.
			conversations.claimUnowned(user.getId());
		}
		return new AuthUser(user.getId(), user.getEmail(), null);
	}

	@Override
	@Transactional(readOnly = true)
	public AuthUser loadUserByUsername(String email) {
		return users.findByEmail(normalize(email))
			.map(user -> new AuthUser(user.getId(), user.getEmail(), user.getPasswordHash()))
			.orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
	}

	static String normalize(String email) {
		return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
	}

}
