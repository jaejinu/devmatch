package com.devmatch.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.user.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProjectDocumentTest {

    @Test
    void from_mapsCoreFields() {
        User host = User.createFromGithub("gh-1", "alice", "a@ex.com", null);
        setId(host, 42L);

        Project p = Project.create(host, "Shop", "ecom site",
            ProjectCategory.WEB, 4, null, Set.of(1L, 2L));
        setId(p, 7L);

        ProjectDocument doc = ProjectDocument.from(p, List.of("Spring", "Java"));

        assertThat(doc.getId()).isEqualTo(7L);
        assertThat(doc.getTitle()).isEqualTo("Shop");
        assertThat(doc.getDescription()).isEqualTo("ecom site");
        assertThat(doc.getCategory()).isEqualTo(ProjectCategory.WEB);
        assertThat(doc.getTechStackIds()).containsExactlyInAnyOrder(1L, 2L);
        assertThat(doc.getTechStackNames()).containsExactly("Spring", "Java");
        assertThat(doc.getHostId()).isEqualTo(42L);
    }

    @Test
    void from_nullProjectRejected() {
        assertThatThrownBy(() -> ProjectDocument.from(null, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void jacksonSerializable() throws Exception {
        ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        ProjectDocument doc = ProjectDocument.builder()
            .id(1L)
            .title("t")
            .description("d")
            .techStackIds(List.of(1L))
            .techStackNames(List.of("Spring"))
            .hostId(2L)
            .build();

        String json = mapper.writeValueAsString(doc);
        assertThat(json).contains("\"title\":\"t\"").contains("\"techStackNames\":[\"Spring\"]");
        ProjectDocument back = mapper.readValue(json, ProjectDocument.class);
        assertThat(back.getId()).isEqualTo(1L);
        assertThat(back.getTechStackNames()).containsExactly("Spring");
    }

    private static void setId(Object target, Long id) {
        try {
            java.lang.reflect.Field f = target.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(target, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
