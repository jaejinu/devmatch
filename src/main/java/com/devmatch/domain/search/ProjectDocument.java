package com.devmatch.domain.search;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectStatus;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.Setting;

/**
 * Elasticsearch document for full-text search of projects.
 * Mapping is declaratively expressed via annotations + an analyzer settings file
 * so {@link com.devmatch.infra.search.ElasticsearchIndexInitializer} can create
 * the index automatically on application boot.
 */
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PUBLIC)
@AllArgsConstructor
@Document(indexName = "#{@searchIndexNames.projects()}", createIndex = false)
@Setting(settingPath = "elasticsearch/analyzer-settings.json")
public class ProjectDocument {

    @Id
    private Long id;

    @Field(type = FieldType.Text, analyzer = "ngram_korean", searchAnalyzer = "ngram_korean")
    private String title;

    @Field(type = FieldType.Text, analyzer = "ngram_korean", searchAnalyzer = "ngram_korean")
    private String description;

    @Field(type = FieldType.Keyword)
    private ProjectStatus status;

    @Field(type = FieldType.Keyword)
    private ProjectCategory category;

    @Field(type = FieldType.Long)
    private List<Long> techStackIds;

    @Field(type = FieldType.Keyword)
    private List<String> techStackNames;

    @Field(type = FieldType.Long)
    private Long hostId;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private Instant createdAt;

    /**
     * Build a document out of a persisted {@link Project} aggregate plus the
     * resolved tech stack names (resolved outside the domain to avoid circular deps).
     */
    public static ProjectDocument from(Project project, List<String> techStackNames) {
        if (project == null) {
            throw new IllegalArgumentException("project must not be null");
        }
        return ProjectDocument.builder()
            .id(project.getId())
            .title(project.getTitle())
            .description(project.getDescription())
            .status(project.getStatus())
            .category(project.getCategory())
            .techStackIds(project.getTechStackIds() == null
                ? List.of() : new ArrayList<>(project.getTechStackIds()))
            .techStackNames(techStackNames == null ? List.of() : List.copyOf(techStackNames))
            .hostId(project.getHost() == null ? null : project.getHost().getId())
            .createdAt(project.getCreatedAt() == null
                ? null : project.getCreatedAt().toInstant(ZoneOffset.UTC))
            .build();
    }
}
