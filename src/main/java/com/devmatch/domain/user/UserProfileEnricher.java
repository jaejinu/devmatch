package com.devmatch.domain.user;

import com.devmatch.infra.github.GithubActivityService;
import com.devmatch.infra.github.model.ActivitySnapshot;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * GitHub 활동 지표/언어/primary email 로 {@link User} 프로필을 보강한다.
 * - 언어 → UserTechStack 자동 태깅
 * - noreply fallback 이메일 → real primary email 로 교체 (per-user OAuth2 access token 필요)
 * - ActivitySnapshot 은 {@link GithubActivityService} 가 Redis 24h TTL 캐싱 담당.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserProfileEnricher {

    private static final String NOREPLY_EMAIL_SUFFIX = "@users.noreply.github.com";

    private final UserService userService;
    private final UserTechStackService userTechStackService;
    private final GithubActivityService githubActivityService;
    private final Optional<OAuth2AuthorizedClientService> authorizedClientService;

    @Transactional
    public ActivitySnapshot enrichFromGithub(User user) {
        if (user == null || user.getGithubUsername() == null || user.getGithubUsername().isBlank()) {
            log.warn("enrichFromGithub skipped: missing githubUsername");
            return null;
        }

        ActivitySnapshot snapshot = githubActivityService.snapshot(user.getGithubUsername());

        // 1) Language → UserTechStack auto tag
        userTechStackService.upsertFromGithubLanguages(user, snapshot.languageBytes());

        // 2) Email enrichment (P1 TODO)
        if (user.getEmail() != null && user.getEmail().endsWith(NOREPLY_EMAIL_SUFFIX)) {
            Optional<String> accessToken = currentOAuth2AccessToken();
            if (accessToken.isPresent()) {
                githubActivityService.fetchPrimaryEmail(user.getId(), accessToken.get())
                    .ifPresent(email -> userService.updateEmail(user.getId(), email));
            } else {
                log.debug("no OAuth2 access token in SecurityContext for userId={}; skip email enrichment",
                    user.getId());
            }
        }

        return snapshot;
    }

    /**
     * 현재 SecurityContext 의 OAuth2AuthorizedClient 에서 GitHub access token 추출.
     * JWT 로그인 세션일 때는 OAuth2 client 가 없으므로 empty.
     */
    private Optional<String> currentOAuth2AccessToken() {
        if (authorizedClientService.isEmpty()) {
            return Optional.empty();
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            return Optional.empty();
        }
        try {
            OAuth2AuthorizedClient client = authorizedClientService.get()
                .loadAuthorizedClient("github", auth.getName());
            if (client == null || client.getAccessToken() == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(client.getAccessToken().getTokenValue());
        } catch (Exception e) {
            log.debug("failed to load OAuth2AuthorizedClient: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
