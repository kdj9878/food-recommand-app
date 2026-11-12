CREATE TABLE service_updates (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(200) NOT NULL,
    app_version VARCHAR(50) NULL,
    published_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_service_update_published (published_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE service_update_changes (
    update_id BIGINT NOT NULL,
    change_order INT NOT NULL,
    category VARCHAR(20) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    PRIMARY KEY (update_id, change_order),
    CONSTRAINT fk_service_update_change FOREIGN KEY (update_id) REFERENCES service_updates (id),
    CONSTRAINT chk_service_update_category CHECK (category IN ('APP', 'SERVER', 'FOOD')),
    CONSTRAINT chk_service_update_change_order CHECK (change_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
