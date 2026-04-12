package com.devmatch.domain.user;

import java.util.Map;

/**
 * OAuth2 attribute 맵 → {@link User} 변환 헬퍼.
 * email 이 private 인 GitHub 계정을 위해 fallback 이메일을 생성한다.
 *
 * TODO(P2): {@code /user/emails} 추가 호출로 실제 primary 이메일 enrichment.
 */
public final class UserFactory {

    private UserFactory() {
    }

    public static User fromGithub(Map<String, Object> attributes) {
        String githubId = String.valueOf(attributes.get("id"));
        String login = stringAttr(attributes, "login");
        String email = stringAttr(attributes, "email");
        String avatarUrl = stringAttr(attributes, "avatar_url");

        if (email == null || email.isBlank()) {
            // GitHub private-email 관행 — 사용자가 public email 을 공개하지 않은 경우.
            email = login + "@users.noreply.github.com";
        }

        return User.createFromGithub(githubId, login, email, avatarUrl);
    }

    private static String stringAttr(Map<String, Object> attrs, String key) {
        Object v = attrs.get(key);
        return v == null ? null : v.toString();
    }
}
