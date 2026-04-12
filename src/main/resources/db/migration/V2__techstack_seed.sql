-- =========================================================================
-- TechStack seed data (P2)
-- Inserts a baseline catalog of languages / frameworks / infra / DBs / etc.
-- Idempotent via ON CONFLICT (name) DO NOTHING so that repeated boots with
-- the same migration state remain safe.
-- =========================================================================

INSERT INTO tech_stacks (name, category, created_at, updated_at) VALUES
    ('Java',         'LANGUAGE',  NOW(), NOW()),
    ('Kotlin',       'LANGUAGE',  NOW(), NOW()),
    ('JavaScript',   'LANGUAGE',  NOW(), NOW()),
    ('TypeScript',   'LANGUAGE',  NOW(), NOW()),
    ('Python',       'LANGUAGE',  NOW(), NOW()),
    ('Go',           'LANGUAGE',  NOW(), NOW()),
    ('Rust',         'LANGUAGE',  NOW(), NOW()),
    ('C++',          'LANGUAGE',  NOW(), NOW()),
    ('C#',           'LANGUAGE',  NOW(), NOW()),
    ('Swift',        'LANGUAGE',  NOW(), NOW()),
    ('Ruby',         'LANGUAGE',  NOW(), NOW()),
    ('PHP',          'LANGUAGE',  NOW(), NOW()),

    ('Spring',          'FRAMEWORK', NOW(), NOW()),
    ('Spring Boot',     'FRAMEWORK', NOW(), NOW()),
    ('Spring Security', 'FRAMEWORK', NOW(), NOW()),
    ('Spring Batch',    'FRAMEWORK', NOW(), NOW()),
    ('Django',          'FRAMEWORK', NOW(), NOW()),
    ('FastAPI',         'FRAMEWORK', NOW(), NOW()),
    ('Express',         'FRAMEWORK', NOW(), NOW()),
    ('React',           'FRAMEWORK', NOW(), NOW()),
    ('Vue',             'FRAMEWORK', NOW(), NOW()),
    ('Next.js',         'FRAMEWORK', NOW(), NOW()),
    ('Svelte',          'FRAMEWORK', NOW(), NOW()),
    ('Angular',         'FRAMEWORK', NOW(), NOW()),
    ('Flutter',         'FRAMEWORK', NOW(), NOW()),
    ('React Native',    'FRAMEWORK', NOW(), NOW()),

    ('Docker',     'INFRA', NOW(), NOW()),
    ('Kubernetes', 'INFRA', NOW(), NOW()),
    ('AWS',        'INFRA', NOW(), NOW()),
    ('GCP',        'INFRA', NOW(), NOW()),
    ('Terraform',  'INFRA', NOW(), NOW()),
    ('Nginx',      'INFRA', NOW(), NOW()),

    ('PostgreSQL',    'DB', NOW(), NOW()),
    ('MySQL',         'DB', NOW(), NOW()),
    ('MongoDB',       'DB', NOW(), NOW()),
    ('Redis',         'DB', NOW(), NOW()),
    ('Elasticsearch', 'DB', NOW(), NOW()),

    ('GraphQL',  'ETC', NOW(), NOW()),
    ('gRPC',     'ETC', NOW(), NOW()),
    ('Kafka',    'ETC', NOW(), NOW()),
    ('RabbitMQ', 'ETC', NOW(), NOW())
ON CONFLICT (name) DO NOTHING;
