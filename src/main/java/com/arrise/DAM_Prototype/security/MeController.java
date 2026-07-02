package com.arrise.DAM_Prototype.security;

import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

	@GetMapping("/api/me")
	public Map<String, Object> me(Authentication authentication) {
		return Map.of(
				"username", authentication.getName(),
				"authorities", authentication.getAuthorities().stream()
						.map(GrantedAuthority::getAuthority)
						.toList()
		);
	}
}
