package com.devmatch.infra.search;

import com.devmatch.domain.search.ProjectDocument;
import com.devmatch.domain.search.TechStackDocument;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.stereotype.Component;

/**
 * Ensures the {@code projects} and {@code tech_stacks} indices exist on
 * application boot. We disabled {@code createIndex = true} on @Document to avoid
 * creating indices during integration tests that exclude ES auto-configuration,
 * so this initializer is the single source of truth for index creation.
 */
@Slf4j
@Component
@ConditionalOnBean(ElasticsearchOperations.class)
@RequiredArgsConstructor
public class ElasticsearchIndexInitializer {

    private final ElasticsearchOperations elasticsearchOperations;

    @EventListener(ApplicationReadyEvent.class)
    public void initialize() {
        ensureIndex(ProjectDocument.class);
        ensureIndex(TechStackDocument.class);
    }

    private void ensureIndex(Class<?> docClass) {
        try {
            IndexOperations ops = elasticsearchOperations.indexOps(docClass);
            if (!ops.exists()) {
                ops.createWithMapping();
                log.info("Created Elasticsearch index for {}", docClass.getSimpleName());
            } else {
                log.debug("Elasticsearch index for {} already exists", docClass.getSimpleName());
            }
        } catch (Exception e) {
            // Don't block app boot if ES is down; logged at warn so ops can spot it.
            log.warn("Failed to ensure index for {}: {}", docClass.getSimpleName(), e.getMessage());
        }
    }
}
