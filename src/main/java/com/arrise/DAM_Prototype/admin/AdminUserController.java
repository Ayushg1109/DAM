package com.arrise.DAM_Prototype.admin;

import com.arrise.DAM_Prototype.group.AppGroup;
import com.arrise.DAM_Prototype.group.AppGroupRepository;
import com.arrise.DAM_Prototype.user.AppUser;
import com.arrise.DAM_Prototype.user.AppUserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/users")
@Transactional
public class AdminUserController {

	private static final int MIN_PASSWORD_LENGTH = 8;

	private final AppUserRepository appUserRepository;
	private final AppGroupRepository appGroupRepository;
	private final PasswordEncoder passwordEncoder;

	public AdminUserController(
			AppUserRepository appUserRepository,
			AppGroupRepository appGroupRepository,
			PasswordEncoder passwordEncoder) {
		this.appUserRepository = appUserRepository;
		this.appGroupRepository = appGroupRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@GetMapping
	@Transactional(readOnly = true)
	public List<UserResponse> listUsers() {
		return appUserRepository.findAll().stream()
				.sorted(Comparator.comparing(AppUser::getUsername))
				.map(UserResponse::from)
				.toList();
	}

	@PostMapping
	public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserCreateRequest request) {
		String username = normalizeRequired(request.username(), "Username is required");
		String email = normalizeEmail(request.email());
		boolean localLoginEnabled = request.localLoginEnabled() == null || request.localLoginEnabled();

		rejectDuplicateUsername(username, null);
		rejectDuplicateEmail(email, null);
		validatePasswordForCreate(request.password(), localLoginEnabled);

		AppUser user = new AppUser();
		user.setUsername(username);
		user.setEmail(email);
		user.setLocalLoginEnabled(localLoginEnabled);
		user.setEnabled(request.enabled() == null || request.enabled());
		user.setLocked(request.locked() != null && request.locked());
		if (StringUtils.hasText(request.password())) {
			user.setPasswordHash(passwordEncoder.encode(request.password()));
		}
		user.setGroups(loadGroups(request.groupIds()));

		AppUser saved = appUserRepository.save(user);
		return ResponseEntity
				.created(URI.create("/api/admin/users/" + saved.getId()))
				.body(UserResponse.from(saved));
	}

	@GetMapping("/{id}")
	@Transactional(readOnly = true)
	public UserResponse getUser(@PathVariable UUID id) {
		return UserResponse.from(findUser(id));
	}

	@PutMapping("/{id}")
	public UserResponse updateUser(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
		AppUser user = findUser(id);
		String username = normalizeRequired(request.username(), "Username is required");
		String email = normalizeEmail(request.email());

		rejectDuplicateUsername(username, id);
		rejectDuplicateEmail(email, id);
		validatePasswordForUpdate(request.password());

		user.setUsername(username);
		user.setEmail(email);
		if (request.localLoginEnabled() != null) {
			user.setLocalLoginEnabled(request.localLoginEnabled());
		}
		if (request.enabled() != null) {
			user.setEnabled(request.enabled());
		}
		if (request.locked() != null) {
			user.setLocked(request.locked());
		}
		if (StringUtils.hasText(request.password())) {
			user.setPasswordHash(passwordEncoder.encode(request.password()));
		}
		if (request.groupIds() != null) {
			user.setGroups(loadGroups(request.groupIds()));
		}

		return UserResponse.from(appUserRepository.save(user));
	}

	@PostMapping("/{id}/deactivate")
	public UserResponse deactivateUser(@PathVariable UUID id) {
		AppUser user = findUser(id);
		user.setEnabled(false);
		return UserResponse.from(appUserRepository.save(user));
	}

	private AppUser findUser(UUID id) {
		return appUserRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
	}

	private void rejectDuplicateUsername(String username, UUID currentId) {
		appUserRepository.findByUsername(username)
				.filter(existing -> currentId == null || !existing.getId().equals(currentId))
				.ifPresent(existing -> {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
				});
	}

	private void rejectDuplicateEmail(String email, UUID currentId) {
		appUserRepository.findByEmail(email)
				.filter(existing -> currentId == null || !existing.getId().equals(currentId))
				.ifPresent(existing -> {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
				});
	}

	private Set<AppGroup> loadGroups(Set<UUID> groupIds) {
		if (groupIds == null || groupIds.isEmpty()) {
			return new HashSet<>();
		}
		if (groupIds.stream().anyMatch(Objects::isNull)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Group IDs cannot contain null values");
		}

		Set<UUID> requestedIds = new HashSet<>(groupIds);
		List<AppGroup> groups = appGroupRepository.findAllById(requestedIds);
		if (groups.size() != requestedIds.size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more groups do not exist");
		}
		return new HashSet<>(groups);
	}

	private void validatePasswordForCreate(String password, boolean localLoginEnabled) {
		if (localLoginEnabled && !StringUtils.hasText(password)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required when local login is enabled");
		}
		validatePasswordForUpdate(password);
	}

	private void validatePasswordForUpdate(String password) {
		if (StringUtils.hasText(password) && password.length() < MIN_PASSWORD_LENGTH) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
		}
	}

	private String normalizeRequired(String value, String message) {
		String normalized = value == null ? null : value.trim();
		if (!StringUtils.hasText(normalized)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
		}
		return normalized;
	}

	private String normalizeEmail(String email) {
		return normalizeRequired(email, "Email is required").toLowerCase(Locale.ROOT);
	}

	public record UserCreateRequest(
			@NotBlank @Size(max = 100) String username,
			@NotBlank @Email @Size(max = 320) String email,
			@Size(max = 128) String password,
			Boolean localLoginEnabled,
			Boolean enabled,
			Boolean locked,
			Set<UUID> groupIds
	) {
	}

	public record UserUpdateRequest(
			@NotBlank @Size(max = 100) String username,
			@NotBlank @Email @Size(max = 320) String email,
			@Size(max = 128) String password,
			Boolean localLoginEnabled,
			Boolean enabled,
			Boolean locked,
			Set<UUID> groupIds
	) {
	}

	public record UserResponse(
			UUID id,
			String username,
			String email,
			boolean localLoginEnabled,
			boolean enabled,
			boolean locked,
			List<GroupSummary> groups
	) {

		static UserResponse from(AppUser user) {
			return new UserResponse(
					user.getId(),
					user.getUsername(),
					user.getEmail(),
					user.isLocalLoginEnabled(),
					user.isEnabled(),
					user.isLocked(),
					user.getGroups().stream()
							.sorted(Comparator.comparing(AppGroup::getName))
							.map(GroupSummary::from)
							.toList()
			);
		}
	}

	public record GroupSummary(UUID id, String name, boolean enabled) {

		static GroupSummary from(AppGroup group) {
			return new GroupSummary(group.getId(), group.getName(), group.isEnabled());
		}
	}
}
