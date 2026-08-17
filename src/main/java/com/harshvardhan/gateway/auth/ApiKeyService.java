package com.harshvardhan.gateway.auth;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ApiKeyService implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyService.class);

    private final ApiKeyRepository apiKeyRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * Reads gateway.auth.seed-keys ("keyId:secret:owner,keyId2:secret2:owner2")
     * and inserts any that don't exist yet, so a fresh docker-compose environment
     * is immediately callable without a separate provisioning step.
     */
    @org.springframework.beans.factory.annotation.Value("${gateway.auth.seed-keys:}")
    private String seedKeys;

    @Override
    public void afterPropertiesSet() {
        if (seedKeys == null || seedKeys.isBlank()) {
            return;
        }
        for (String entry : seedKeys.split(",")) {
            String[] parts = entry.trim().split(":");
            if (parts.length != 3) {
                continue;
            }
            String keyId = parts[0];
            String secret = parts[1];
            String owner = parts[2];
            if (!apiKeyRepository.existsByKeyId(keyId)) {
                ApiKeyEntity entity = new ApiKeyEntity();
                entity.setKeyId(keyId);
                entity.setSecretHash(passwordEncoder.encode(secret));
                entity.setOwner(owner);
                apiKeyRepository.save(entity);
                log.info("Seeded API key '{}' for owner '{}'", keyId, owner);
            }
        }
    }

    public Optional<AuthPrincipal> authenticate(String keyId, String secret) {
        return apiKeyRepository.findByKeyIdAndActiveTrue(keyId)
                .filter(entity -> passwordEncoder.matches(secret, entity.getSecretHash()))
                .map(entity -> new AuthPrincipal(entity.getKeyId(), entity.getOwner()));
    }
}
