package com.devmatch.infra.search;

import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.search.ProjectIndexEventListener;
import com.devmatch.domain.search.ProjectSearchRepository;
import com.devmatch.domain.search.ProjectSearchService;
import com.devmatch.domain.search.ProjectSearchServiceImpl;
import com.devmatch.domain.search.TechStackAutocompleteService;
import com.devmatch.domain.search.TechStackSearchRepository;
import com.devmatch.domain.search.reindex.SearchReindexService;
import com.devmatch.domain.search.retry.SearchReindexRetryQueue;
import com.devmatch.domain.search.retry.SearchReindexRetryScheduler;
import com.devmatch.domain.techstack.TechStackRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;

/**
 * Central wiring for the P5 Elasticsearch-backed search stack.
 *
 * <p>Registered as an {@link AutoConfiguration}, ordered after
 * {@link ElasticsearchDataAutoConfiguration}. This guarantees that by the time
 * {@code @ConditionalOnBean(ElasticsearchOperations.class)} is evaluated the
 * ES bean (if enabled) has already been contributed to the context — which is
 * the scenario where class-level {@code @ConditionalOnBean} is actually
 * reliable (per Spring Boot reference: use it only on auto-configurations).
 *
 * <p>Excluding the four ES auto-configurations (as
 * {@code ContextLoadTest} does) leaves no {@link ElasticsearchOperations}
 * bean, so this whole block is skipped as a unit.
 *
 * <p>The classes themselves remain annotation-free at the stereotype level,
 * so they are not picked up by the global component scan — this auto-config
 * is their only registration path.
 */
@AutoConfiguration(after = ElasticsearchDataAutoConfiguration.class)
@AutoConfigureAfter(ElasticsearchDataAutoConfiguration.class)
@ConditionalOnBean(ElasticsearchOperations.class)
public class SearchBeanConfiguration {

    @Bean
    public ElasticsearchIndexInitializer elasticsearchIndexInitializer(ElasticsearchOperations operations) {
        return new ElasticsearchIndexInitializer(operations);
    }

    @Bean
    public ProjectSearchService projectSearchService(
        ElasticsearchOperations operations,
        ProjectSearchRepository projectSearchRepository,
        ProjectRepository projectRepository,
        TechStackRepository techStackRepository
    ) {
        return new ProjectSearchServiceImpl(
            operations, projectSearchRepository, projectRepository, techStackRepository);
    }

    @Bean
    public TechStackAutocompleteService techStackAutocompleteService(
        ElasticsearchOperations operations,
        TechStackSearchRepository techStackSearchRepository,
        TechStackRepository techStackRepository
    ) {
        return new TechStackAutocompleteService(
            operations, techStackSearchRepository, techStackRepository);
    }

    @Bean
    public ProjectIndexEventListener projectIndexEventListener(
        ProjectSearchService projectSearchService,
        SearchReindexRetryQueue retryQueue
    ) {
        return new ProjectIndexEventListener(projectSearchService, retryQueue);
    }

    @Bean
    public SearchReindexService searchReindexService(
        ProjectSearchService projectSearchService,
        TechStackAutocompleteService techStackAutocompleteService
    ) {
        return new SearchReindexService(projectSearchService, techStackAutocompleteService);
    }

    @Bean
    public SearchReindexRetryScheduler searchReindexRetryScheduler(
        SearchReindexRetryQueue queue,
        ProjectSearchService projectSearchService
    ) {
        return new SearchReindexRetryScheduler(queue, projectSearchService);
    }
}
