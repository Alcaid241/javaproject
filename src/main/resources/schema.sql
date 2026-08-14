CREATE TABLE IF NOT EXISTS knowledge_document (
    id VARCHAR(36) NOT NULL,
    user_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(150) NULL,
    file_size BIGINT NOT NULL DEFAULT 0,
    stored_path VARCHAR(1000) NOT NULL,
    pipeline_version VARCHAR(32) NOT NULL DEFAULT 'legacy',
    graph_space VARCHAR(32) NOT NULL DEFAULT 'legacy',
    status VARCHAR(32) NOT NULL,
    progress INT NOT NULL DEFAULT 0,
    chunks INT NOT NULL DEFAULT 0,
    processed_chunks INT NOT NULL DEFAULT 0,
    current_chunk INT NULL,
    entities INT NOT NULL DEFAULT 0,
    relations INT NOT NULL DEFAULT 0,
    error_message VARCHAR(1000) NULL,
    uploaded_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_knowledge_document_user_time (user_id, uploaded_at),
    INDEX idx_knowledge_document_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_execution (
    id VARCHAR(36) NOT NULL,
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    user_message TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    current_step VARCHAR(40) NULL,
    total_steps INT NOT NULL DEFAULT 0,
    completed_steps INT NOT NULL DEFAULT 0,
    plan_json LONGTEXT NOT NULL,
    observations_json LONGTEXT NULL,
    error_message VARCHAR(1000) NULL,
    final_answer LONGTEXT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    completed_at DATETIME NULL,
    PRIMARY KEY (id),
    INDEX idx_agent_execution_user_time (user_id, created_at),
    INDEX idx_agent_execution_conversation (conversation_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_step_execution (
    id BIGINT NOT NULL AUTO_INCREMENT,
    execution_id VARCHAR(36) NOT NULL,
    step_id VARCHAR(40) NOT NULL,
    task_type VARCHAR(50) NOT NULL,
    skill_id VARCHAR(100) NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt INT NOT NULL DEFAULT 1,
    input_json LONGTEXT NULL,
    output_json LONGTEXT NULL,
    error_message VARCHAR(1000) NULL,
    started_at DATETIME NOT NULL,
    completed_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_step_attempt (execution_id, step_id, attempt),
    INDEX idx_agent_step_execution (execution_id),
    CONSTRAINT fk_agent_step_execution
        FOREIGN KEY (execution_id) REFERENCES agent_execution(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS knowledge_document_chunk (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id VARCHAR(36) NOT NULL,
    chunk_index INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    duration_ms BIGINT NULL,
    error_message VARCHAR(1000) NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_knowledge_chunk_document_index (document_id, chunk_index),
    CONSTRAINT fk_knowledge_chunk_document
        FOREIGN KEY (document_id) REFERENCES knowledge_document(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS annual_report_metric_candidate (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id VARCHAR(36) NOT NULL,
    user_id BIGINT NOT NULL,
    metric_code VARCHAR(100) NOT NULL,
    metric_name VARCHAR(255) NOT NULL,
    raw_value VARCHAR(255) NULL,
    raw_unit VARCHAR(32) NULL,
    normalized_value DECIMAL(38,8) NULL,
    normalized_unit VARCHAR(32) NULL,
    report_year INT NULL,
    metric_scope VARCHAR(32) NOT NULL,
    value_type VARCHAR(32) NOT NULL DEFAULT 'NUMBER',
    metric_qualifier VARCHAR(64) NOT NULL DEFAULT 'STANDARD',
    binding_status VARCHAR(32) NOT NULL DEFAULT 'LEGACY',
    period_type VARCHAR(32) NOT NULL DEFAULT 'ANNUAL',
    pdf_page INT NULL,
    evidence LONGTEXT NOT NULL,
    evidence_source VARCHAR(32) NULL,
    validation_status VARCHAR(24) NOT NULL,
    issues_json JSON NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_metric_candidate_document_status (document_id, validation_status),
    INDEX idx_metric_candidate_lookup (metric_code, report_year, metric_scope),
    CONSTRAINT fk_metric_candidate_document
        FOREIGN KEY (document_id) REFERENCES knowledge_document(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS llm_wiki_extracted_fact (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id VARCHAR(36) NOT NULL,
    user_id BIGINT NOT NULL,
    bank_name VARCHAR(255) NULL,
    report_year INT NULL,
    metric_code VARCHAR(100) NOT NULL,
    canonical_name VARCHAR(255) NOT NULL,
    metric_name VARCHAR(255) NOT NULL,
    metric_scope VARCHAR(100) NULL,
    raw_value VARCHAR(255) NOT NULL,
    raw_unit VARCHAR(64) NULL,
    pdf_page INT NOT NULL,
    evidence LONGTEXT NOT NULL,
    extraction_status VARCHAR(24) NOT NULL,
    skill_hash VARCHAR(64) NOT NULL,
    requirements_hash VARCHAR(64) NOT NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_llm_wiki_fact_document (document_id),
    INDEX idx_llm_wiki_fact_metric (metric_code,report_year),
    CONSTRAINT fk_llm_wiki_fact_document
        FOREIGN KEY (document_id) REFERENCES knowledge_document(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS llm_wiki_vector_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    document_id VARCHAR(36) NOT NULL,
    vector_id VARCHAR(64) NOT NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_llm_wiki_vector_id (vector_id),
    INDEX idx_llm_wiki_vector_document (document_id),
    CONSTRAINT fk_llm_wiki_vector_document
        FOREIGN KEY (document_id) REFERENCES knowledge_document(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_analysis_preference (
    user_id BIGINT NOT NULL,
    preferred_banks TEXT NULL,
    preferred_metrics TEXT NULL,
    preferred_output_format VARCHAR(32) NOT NULL DEFAULT 'DEFAULT',
    analysis_depth VARCHAR(32) NOT NULL DEFAULT 'STANDARD',
    personalization_enabled TINYINT(1) NOT NULL DEFAULT 1,
    updated_at DATETIME NOT NULL,
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_profile_candidate (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    category VARCHAR(32) NOT NULL,
    candidate_value VARCHAR(255) NOT NULL,
    evidence_count INT NOT NULL DEFAULT 1,
    confidence DECIMAL(5,4) NOT NULL DEFAULT 0,
    status VARCHAR(24) NOT NULL DEFAULT 'CANDIDATE',
    first_seen_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    confirmed_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_profile_candidate (user_id, category, candidate_value),
    INDEX idx_profile_candidate_user_status (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS skill_execution (
    id BIGINT NOT NULL AUTO_INCREMENT, execution_id VARCHAR(36) NOT NULL, step_id VARCHAR(40) NOT NULL,
    skill_id VARCHAR(100) NOT NULL, skill_version VARCHAR(32) NOT NULL, model_name VARCHAR(100) NULL,
    status VARCHAR(32) NOT NULL, attempt INT NOT NULL, duration_ms BIGINT NOT NULL,
    input_tokens INT NOT NULL DEFAULT 0, output_tokens INT NOT NULL DEFAULT 0,
    retry_reason VARCHAR(500) NULL, error_message VARCHAR(1000) NULL, created_at DATETIME NOT NULL,
    PRIMARY KEY(id), INDEX idx_skill_execution_task(execution_id,step_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_event (
    id BIGINT NOT NULL AUTO_INCREMENT,
    execution_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    step_id VARCHAR(80) NULL,
    message VARCHAR(1000) NOT NULL,
    data_json JSON NOT NULL,
    created_at DATETIME NOT NULL,
    PRIMARY KEY(id), INDEX idx_agent_event_execution(execution_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS skill_candidate (
    id BIGINT NOT NULL AUTO_INCREMENT,
    execution_id VARCHAR(36) NOT NULL,
    recommended TINYINT(1) NOT NULL,
    score DECIMAL(5,4) NOT NULL,
    workflow_json JSON NOT NULL,
    reasons_json JSON NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'CANDIDATE',
    created_at DATETIME NOT NULL,
    PRIMARY KEY(id), UNIQUE KEY uk_skill_candidate_execution(execution_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS retrieval_log (
    id BIGINT NOT NULL AUTO_INCREMENT, execution_id VARCHAR(36) NULL, user_id BIGINT NOT NULL,
    query_hash VARCHAR(64) NOT NULL, query_summary VARCHAR(500) NULL, sources VARCHAR(200) NULL,
    result_count INT NOT NULL, hit TINYINT(1) NOT NULL, duration_ms BIGINT NOT NULL,
    circuit_open TINYINT(1) NOT NULL DEFAULT 0, created_at DATETIME NOT NULL,
    PRIMARY KEY(id), INDEX idx_retrieval_execution(execution_id), INDEX idx_retrieval_user(user_id,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS answer_evaluation (
    id BIGINT NOT NULL AUTO_INCREMENT, execution_id VARCHAR(36) NOT NULL,
    prompt_version VARCHAR(100) NOT NULL, model_name VARCHAR(100) NULL, evidence_count INT NOT NULL,
    rejected_claims INT NOT NULL, status VARCHAR(32) NOT NULL, created_at DATETIME NOT NULL,
    PRIMARY KEY(id), INDEX idx_answer_evaluation_execution(execution_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS prompt_version (
    version VARCHAR(100) NOT NULL, prompt_name VARCHAR(100) NOT NULL, content_hash VARCHAR(64) NOT NULL,
    active TINYINT(1) NOT NULL, created_at DATETIME NOT NULL, PRIMARY KEY(version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_reflection_report (
    id VARCHAR(36) NOT NULL,
    window_start DATETIME NOT NULL,
    window_end DATETIME NOT NULL,
    metrics_json JSON NOT NULL,
    recommendations_json JSON NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'CANDIDATE',
    created_at DATETIME NOT NULL,
    PRIMARY KEY(id), INDEX idx_reflection_created(created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS prompt_release (
    prompt_id VARCHAR(120) NOT NULL,
    version VARCHAR(40) NOT NULL,
    content LONGTEXT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'CANDIDATE',
    change_note VARCHAR(500) NULL,
    created_by BIGINT NULL,
    created_at DATETIME NOT NULL,
    activated_at DATETIME NULL,
    PRIMARY KEY(prompt_id,version),
    INDEX idx_prompt_release_active(prompt_id,status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
