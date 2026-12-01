package project.illit.smedia.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Primary
@Service
@RequiredArgsConstructor
public class DatabaseTokenBlacklistService implements TokenBlacklistService {

    private final RevokedTokenRepository revokedTokenRepository;

    @Override
    public void blacklist(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank() || expiresAt == null) {
            return;
        }
        if (expiresAt.isAfter(Instant.now())) {
            revokedTokenRepository.save(new RevokedToken(jti.trim(), expiresAt));
        }
    }

    @Override
    public boolean isBlacklisted(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        return revokedTokenRepository.existsByJtiAndExpiresAtAfter(jti.trim(), Instant.now());
    }

    @Scheduled(fixedRate = 3_600_000L)
    public void purgeExpiredTokens() {
        revokedTokenRepository.deleteExpired(Instant.now());
    }
}
