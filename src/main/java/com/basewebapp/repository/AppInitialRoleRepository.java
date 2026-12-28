package com.basewebapp.repository;

import com.basewebapp.domain.AppInitialRole;
import org.springframework.data.jpa.repository.JpaRepository;

/** Ruoli iniziali già creati (B9b). */
public interface AppInitialRoleRepository extends JpaRepository<AppInitialRole, String> {}
