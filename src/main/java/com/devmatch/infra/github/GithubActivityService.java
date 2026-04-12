package com.devmatch.infra.github;

import com.devmatch.infra.github.model.ActivitySnapshot;
import java.util.Optional;

public interface GithubActivityService {

    /**
     * 해당 GitHub 로그인 사용자의 활동 스냅샷을 가져온다. Redis 캐시가 있으면 그대로 반환,
     * miss 시 API 호출 후 24h TTL 로 캐싱.
     */
    ActivitySnapshot snapshot(String githubUsername);

    /**
     * per-user OAuth2 access token 을 이용해 {@code /user/emails} 를 호출, primary & verified 인
     * 이메일을 반환한다. token 이 없거나 호출 실패 시 {@link Optional#empty()}.
     */
    Optional<String> fetchPrimaryEmail(Long userId, String accessToken);
}
