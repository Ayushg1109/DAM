package com.arrise.DAM_Prototype.admin;

import com.arrise.DAM_Prototype.group.AppGroup;
import com.arrise.DAM_Prototype.group.AppGroupRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/groups")
@Transactional
public class AdminGroupController {

	private final AppGroupRepository appGroupRepository;

	public AdminGroupController(AppGroupRepository appGroupRepository) {
		this.appGroupRepository = appGroupRepository;
	}

	@GetMapping
	@Transactional(readOnly = true)
	public List<GroupResponse> listGroups() {
		return appGroupRepository.findAll().stream()
				.sorted(Comparator.comparing(AppGroup::getName))
				.map(GroupResponse::from)
				.toList();
	}

	@PostMapping
	public ResponseEntity<GroupResponse> createGroup(@Valid @RequestBody GroupCreateRequest request) {
		String name = normalize(request.name());
		rejectDuplicateName(name, null);

		AppGroup group = new AppGroup();
		group.setName(name);
		group.setDescription(normalizeNullable(request.description()));
		group.setEnabled(request.enabled() == null || request.enabled());

		AppGroup saved = appGroupRepository.save(group);
		return ResponseEntity
				.created(URI.create("/api/admin/groups/" + saved.getId()))
				.body(GroupResponse.from(saved));
	}

	@GetMapping("/{id}")
	@Transactional(readOnly = true)
	public GroupResponse getGroup(@PathVariable UUID id) {
		return GroupResponse.from(findGroup(id));
	}

	@PutMapping("/{id}")
	public GroupResponse updateGroup(@PathVariable UUID id, @Valid @RequestBody GroupUpdateRequest request) {
		AppGroup group = findGroup(id);
		String name = normalize(request.name());
		rejectDuplicateName(name, id);

		group.setName(name);
		group.setDescription(normalizeNullable(request.description()));
		if (request.enabled() != null) {
			group.setEnabled(request.enabled());
		}

		return GroupResponse.from(appGroupRepository.save(group));
	}

	@PostMapping("/{id}/deactivate")
	public GroupResponse deactivateGroup(@PathVariable UUID id) {
		AppGroup group = findGroup(id);
		group.setEnabled(false);
		return GroupResponse.from(appGroupRepository.save(group));
	}

	private AppGroup findGroup(UUID id) {
		return appGroupRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
	}

	private void rejectDuplicateName(String name, UUID currentId) {
		appGroupRepository.findByName(name)
				.filter(existing -> currentId == null || !existing.getId().equals(currentId))
				.ifPresent(existing -> {
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Group name already exists");
				});
	}

	private String normalize(String value) {
		return value == null ? null : value.trim();
	}

	private String normalizeNullable(String value) {
		String normalized = normalize(value);
		return normalized == null || normalized.isEmpty() ? null : normalized;
	}

	public record GroupCreateRequest(
			@NotBlank @Size(max = 100) String name,
			@Size(max = 500) String description,
			Boolean enabled
	) {
	}

	public record GroupUpdateRequest(
			@NotBlank @Size(max = 100) String name,
			@Size(max = 500) String description,
			Boolean enabled
	) {
	}

	public record GroupResponse(UUID id, String name, String description, boolean enabled) {

		static GroupResponse from(AppGroup group) {
			return new GroupResponse(
					group.getId(),
					group.getName(),
					group.getDescription(),
					group.isEnabled()
			);
		}
	}
}
