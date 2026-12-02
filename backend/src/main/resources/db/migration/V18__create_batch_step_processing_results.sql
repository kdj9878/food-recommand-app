CREATE TABLE batch_step_processing_results (
    step_execution_id BIGINT NOT NULL,
    recording_status VARCHAR(16) NOT NULL,
    metrics JSON NOT NULL,
    skip_reason VARCHAR(64) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (step_execution_id),
    CONSTRAINT fk_batch_processing_step FOREIGN KEY (step_execution_id)
        REFERENCES BATCH_STEP_EXECUTION (STEP_EXECUTION_ID) ON DELETE CASCADE
) ENGINE=InnoDB;
