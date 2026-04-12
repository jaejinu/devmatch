package com.devmatch.domain.search;

import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.Setting;

/**
 * Elasticsearch document used for tech-stack autocomplete. The {@code name} field
 * is analyzed with an edge_ngram filter so a single-character prefix can match
 * without relying on a prefix query at read time.
 */
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PUBLIC)
@AllArgsConstructor
@Document(indexName = "#{@searchIndexNames.techStacks()}", createIndex = false)
@Setting(settingPath = "elasticsearch/analyzer-settings.json")
public class TechStackDocument {

    @Id
    private Long id;

    @Field(type = FieldType.Text, analyzer = "ngram_korean", searchAnalyzer = "ngram_korean")
    private String name;

    @Field(type = FieldType.Keyword)
    private String nameRaw;

    @Field(type = FieldType.Keyword)
    private TechCategory category;

    public static TechStackDocument from(TechStack ts) {
        if (ts == null) {
            throw new IllegalArgumentException("techStack must not be null");
        }
        return TechStackDocument.builder()
            .id(ts.getId())
            .name(ts.getName())
            .nameRaw(ts.getName())
            .category(ts.getCategory())
            .build();
    }
}
