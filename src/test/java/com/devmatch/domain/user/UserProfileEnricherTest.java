package com.devmatch.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.infra.github.GithubActivityService;
import com.devmatch.infra.github.model.ActivitySnapshot;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

class UserProfileEnricherTest {

    @Test
    void enrichFromGithub_callsUpsertLanguages_andSkipsEmailWhenEmailIsReal() {
        UserService userService = mock(UserService.class);
        UserTechStackService userTechStackService = mock(UserTechStackService.class);
        GithubActivityService githubActivity = mock(GithubActivityService.class);

        User user = mock(User.class);
        lenient().when(user.getId()).thenReturn(1L);
        lenient().when(user.getGithubUsername()).thenReturn("alice");
        lenient().when(user.getEmail()).thenReturn("alice@example.com"); // real email, not noreply

        ActivitySnapshot snap = new ActivitySnapshot(10, 3, 5,
            Map.of("Java", 1000L, "Kotlin", 500L), Instant.now());
        when(githubActivity.snapshot("alice")).thenReturn(snap);

        UserProfileEnricher enricher = new UserProfileEnricher(
            userService, userTechStackService, githubActivity, Optional.empty());

        ActivitySnapshot out = enricher.enrichFromGithub(user);

        assertThat(out).isSameAs(snap);
        verify(userTechStackService).upsertFromGithubLanguages(eq(user), eq(snap.languageBytes()));
        verify(githubActivity, never()).fetchPrimaryEmail(anyLong(), anyString());
    }

    @Test
    void enrichFromGithub_whenNoreplyFallbackButNoAuthorizedClient_skipsEmail() {
        UserService userService = mock(UserService.class);
        UserTechStackService userTechStackService = mock(UserTechStackService.class);
        GithubActivityService githubActivity = mock(GithubActivityService.class);

        User user = mock(User.class);
        lenient().when(user.getId()).thenReturn(7L);
        lenient().when(user.getGithubUsername()).thenReturn("bob");
        lenient().when(user.getEmail()).thenReturn("bob@users.noreply.github.com");

        ActivitySnapshot snap = new ActivitySnapshot(0, 0, 0, Map.of(), Instant.now());
        when(githubActivity.snapshot(anyString())).thenReturn(snap);

        UserProfileEnricher enricher = new UserProfileEnricher(
            userService, userTechStackService, githubActivity, Optional.empty());

        SecurityContextHolder.clearContext();
        enricher.enrichFromGithub(user);

        verify(userTechStackService).upsertFromGithubLanguages(eq(user), eq(Map.of()));
        verify(githubActivity, never()).fetchPrimaryEmail(anyLong(), anyString());
    }

    @Test
    void enrichFromGithub_returnsNullForMissingUsername() {
        UserService userService = mock(UserService.class);
        UserTechStackService userTechStackService = mock(UserTechStackService.class);
        GithubActivityService githubActivity = mock(GithubActivityService.class);

        User user = mock(User.class);
        lenient().when(user.getGithubUsername()).thenReturn(null);

        UserProfileEnricher enricher = new UserProfileEnricher(
            userService, userTechStackService, githubActivity, Optional.empty());

        ActivitySnapshot out = enricher.enrichFromGithub(user);

        assertThat(out).isNull();
        verify(userTechStackService, times(0)).upsertFromGithubLanguages(any(), any());
    }
}
