package com.arrise.DAM_Prototype.group;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppGroupRepository extends JpaRepository<AppGroup, UUID> {

	Optional<AppGroup> findByName(String name);
}
