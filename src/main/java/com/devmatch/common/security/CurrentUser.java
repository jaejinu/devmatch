package com.devmatch.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

/**
 * Controller 파라미터에 달아 현재 인증된 {@link AuthPrincipal} 을 주입받는 편의 어노테이션.
 *
 * <pre>
 *   @GetMapping("/me")
 *   public ApiResponse<?> me(@CurrentUser AuthPrincipal principal) { ... }
 * </pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@AuthenticationPrincipal
public @interface CurrentUser {
}
