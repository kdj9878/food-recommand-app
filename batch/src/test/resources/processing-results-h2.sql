SET MODE MySQL;
CREATE TABLE batch_step_processing_results (
    step_execution_id BIGINT PRIMARY KEY,
    recording_status VARCHAR(16) NOT NULL,
    metrics VARCHAR(8192) NOT NULL,
    skip_reason VARCHAR(64),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
