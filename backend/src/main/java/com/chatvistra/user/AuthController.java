package com.chatvistra.user;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration and the current user. Sign-in and sign-out are handled by Spring Security
 * at {@code POST /api/auth/login} and {@code POST /api/auth/logout}.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final UserService users;

	public AuthController(UserService users) {
		this.users = users;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public UserResponse register(@Valid @RequestBody RegisterRequest request) {
		return UserResponse.from(users.register(request.email(), request.password()));
	}

	@GetMapping("/me")
	public UserResponse me(@AuthenticationPrincipal AuthUser user) {
		return UserResponse.from(user);
	}

	// BCrypt only uses the first 72 bytes of a password.
	public record RegisterRequest(@NotBlank @Email @Size(max = 320) String email,
			@NotBlank @Size(min = 8, max = 72) String password) {
	}

	public record UserResponse(UUID id, String email) {

		static UserResponse from(AuthUser user) {
			return new UserResponse(user.id(), user.email());
		}

	}

}
