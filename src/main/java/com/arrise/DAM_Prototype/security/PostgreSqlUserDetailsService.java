package com.arrise.DAM_Prototype.security;

import com.arrise.DAM_Prototype.group.AppGroup;
import com.arrise.DAM_Prototype.user.AppUser;
import com.arrise.DAM_Prototype.user.AppUserRepository;
import java.util.List;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class PostgreSqlUserDetailsService implements UserDetailsService {

	private final AppUserRepository appUserRepository;

	public PostgreSqlUserDetailsService(AppUserRepository appUserRepository) {
		this.appUserRepository = appUserRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		AppUser appUser = appUserRepository.findByUsername(username)
				.orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

		if (!appUser.isLocalLoginEnabled()) {
			throw new DisabledException("Local login is disabled for user: " + username);
		}
		if (!StringUtils.hasText(appUser.getPasswordHash())) {
			throw new DisabledException("Local password is not configured for user: " + username);
		}

		List<GrantedAuthority> authorities = appUser.getGroups().stream()
				.filter(AppGroup::isEnabled)
				.map(AppGroup::getName)
				.filter(StringUtils::hasText)
				.map(SimpleGrantedAuthority::new)
				.map(GrantedAuthority.class::cast)
				.toList();

		return User.withUsername(appUser.getUsername())
				.password(appUser.getPasswordHash())
				.authorities(authorities)
				.disabled(!appUser.isEnabled())
				.accountLocked(appUser.isLocked())
				.build();
	}
}
