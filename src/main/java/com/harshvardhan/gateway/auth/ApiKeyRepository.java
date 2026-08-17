package com.harshvardhan.gateway.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, UUID> {
    Optional<ApiKeyEntity> findByKeyIdAndActiveTrue(String keyId);
    boolean existsByKeyId(String keyId);
}
