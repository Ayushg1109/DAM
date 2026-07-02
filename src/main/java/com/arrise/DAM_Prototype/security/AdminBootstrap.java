package com.arrise.DAM_Prototype.security;

import com.arrise.DAM_Prototype.group.AppGroup;
import com.arrise.DAM_Prototype.group.AppGroupRepository;
import com.arrise.DAM_Prototype.user.AppUser;
import com.arrise.DAM_Prototype.user.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Component
public class AdminBootstrap implements ApplicationRunner {

	private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

	private final AppUserRepository appUserRepository;
	private final AppGroupRepository appGroupRepository;
	private final PasswordEncoder passwordEncoder;
	private final String adminUsername;
	private final String adminPassword;

	public AdminBootstrap(
			AppUserRepository appUserRepository,
			AppGroupRepository appGroupRepository,
			PasswordEncoder passwordEncoder,
			@Value("${app.bootstrap.admin.username:}") String adminUsername,
			@Value("${app.bootstrap.admin.password:}") String adminPassword) {
		this.appUserRepository = appUserRepository;
		this.appGroupRepository = appGroupRepository;
		this.passwordEncoder = passwordEncoder;
		this.adminUsername = adminUsername;
		this.adminPassword = adminPassword;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (!StringUtils.hasText(adminUsername) || !StringUtils.hasText(adminPassword)) {
			return;
		}
		if (appUserRepository.findByUsername(adminUsername).isPresent()) {
			return;
		}

		AppGroup adminGroup = appGroupRepository.findByName(ADMIN_AUTHORITY)
				.orElseGet(() -> {
					AppGroup group = new AppGroup();
					group.setName(ADMIN_AUTHORITY);
					group.setDescription("Administrative access");
					return appGroupRepository.save(group);
				});

		AppUser admin = new AppUser();
		admin.setUsername(adminUsername);
		admin.setEmail(toBootstrapEmail(adminUsername));
		admin.setPasswordHash(passwordEncoder.encode(adminPassword));
		admin.setLocalLoginEnabled(true);
		admin.setEnabled(true);
		admin.setLocked(false);
		admin.getGroups().add(adminGroup);

		appUserRepository.save(admin);
	}

	private String toBootstrapEmail(String username) {
		if (username.contains("@")) {
			return username;
		}
		return username + "@local.admin";
	}
}
