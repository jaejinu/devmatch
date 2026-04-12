package com.devmatch.infra.oauth;

import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserFactory;
import com.devmatch.domain.user.UserRepository;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GitHub OAuth2 userinfo 를 받아 User 엔티티를 upsert 하고,
 * 내부 PK ({@code userId}) 를 attributes 에 실어 {@link OAuth2SuccessHandler} 로 전달한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    static final String USER_ID_ATTR = "userId";
    private static final String NAME_ATTR = "id";

    private final UserRepository userRepository;
    private final DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = delegate.loadUser(userRequest);
        Map<String, Object> attrs = oAuth2User.getAttributes();

        Object idRaw = attrs.get("id");
        if (idRaw == null) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user_info",
                "GitHub user response missing 'id' attribute", null));
        }
        String githubId = String.valueOf(idRaw);

        User user = userRepository.findByGithubId(githubId)
            .orElseGet(() -> {
                User created = UserFactory.fromGithub(attrs);
                User saved = userRepository.save(created);
                log.info("Registered new user via GitHub OAuth: userId={}, githubId={}",
                    saved.getId(), githubId);
                return saved;
            });

        Map<String, Object> enrichedAttrs = new HashMap<>(attrs);
        enrichedAttrs.put(USER_ID_ATTR, user.getId());

        return new DefaultOAuth2User(oAuth2User.getAuthorities(), enrichedAttrs, NAME_ATTR);
    }
}
