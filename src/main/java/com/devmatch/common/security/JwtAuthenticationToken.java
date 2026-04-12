package com.devmatch.common.security;

import java.util.Collection;
import java.util.stream.Collectors;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * JWT 인증이 성공한 요청에 대해 SecurityContext 에 설정되는 토큰.
 * principal 은 {@link AuthPrincipal}, credentials 는 저장하지 않는다.
 */
public class JwtAuthenticationToken extends AbstractAuthenticationToken {

    private final AuthPrincipal principal;

    public JwtAuthenticationToken(AuthPrincipal principal) {
        super(toAuthorities(principal));
        this.principal = principal;
        super.setAuthenticated(true);
    }

    private static Collection<GrantedAuthority> toAuthorities(AuthPrincipal principal) {
        return principal.roles().stream()
            .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r))
            .collect(Collectors.toSet());
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public AuthPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        return String.valueOf(principal.userId());
    }
}
