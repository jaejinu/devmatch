package com.devmatch.domain.techstack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TechStackServiceTest {

    private final TechStackRepository repo = mock(TechStackRepository.class);
    private final TechStackQueryRepository qrepo = mock(TechStackQueryRepository.class);
    private final TechStackService service = new TechStackService(repo, qrepo);

    @Test
    void upsertByName_createsNewWhenMissing() {
        when(repo.findByNameIgnoreCase("Rust")).thenReturn(Optional.empty());
        when(repo.save(any(TechStack.class))).thenAnswer(inv -> inv.getArgument(0));

        TechStack out = service.upsertByName("Rust", TechCategory.LANGUAGE);

        assertThat(out.getName()).isEqualTo("Rust");
        assertThat(out.getCategory()).isEqualTo(TechCategory.LANGUAGE);
        verify(repo).save(any(TechStack.class));
    }

    @Test
    void upsertByName_returnsExistingWhenPresent() {
        TechStack existing = TechStackFactory.create("Java", TechCategory.LANGUAGE, null);
        when(repo.findByNameIgnoreCase("Java")).thenReturn(Optional.of(existing));

        TechStack out = service.upsertByName("Java", TechCategory.LANGUAGE);

        assertThat(out).isSameAs(existing);
        verify(repo, never()).save(any());
    }

    @Test
    void create_rejectsDuplicates() {
        when(repo.existsByName(anyString())).thenReturn(true);

        org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> service.create("Java", TechCategory.LANGUAGE, null))
            .hasMessageContaining("already exists");
    }
}
