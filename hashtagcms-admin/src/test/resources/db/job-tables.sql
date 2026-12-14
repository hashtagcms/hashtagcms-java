-- The job tables, as V1__baseline.sql (mysql) creates them, for the H2 job tests.
CREATE TABLE scheduled_tasks (
    task_name            varchar(100) NOT NULL,
    task_instance        varchar(100) NOT NULL,
    task_data            blob,
    execution_time       timestamp(6) NOT NULL,
    picked               boolean      NOT NULL,
    picked_by            varchar(50),
    last_success         timestamp(6) NULL,
    last_failure         timestamp(6) NULL,
    consecutive_failures int,
    last_heartbeat       timestamp(6) NULL,
    version              bigint       NOT NULL,
    priority             smallint,
    PRIMARY KEY (task_name, task_instance),
    INDEX scheduled_tasks_execution_time_idx (execution_time),
    INDEX scheduled_tasks_last_heartbeat_idx (last_heartbeat),
    INDEX scheduled_tasks_priority_execution_time_idx (priority, execution_time)
);

CREATE TABLE background_jobs (
    id           varchar(64)  NOT NULL,
    job_type     varchar(40)  NOT NULL,
    status       varchar(20)  NOT NULL,
    payload      text,
    step         int          NOT NULL DEFAULT 0,
    total_steps  int          NOT NULL DEFAULT 0,
    step_name    varchar(100),
    step_message varchar(255),
    results      longtext,
    message      text,
    attempts     int          NOT NULL DEFAULT 0,
    created_by   bigint       NULL,
    created_at   timestamp(6) NULL,
    started_at   timestamp(6) NULL,
    finished_at  timestamp(6) NULL,
    updated_at   timestamp(6) NULL,
    PRIMARY KEY (id),
    INDEX background_jobs_status_updated_idx (status, updated_at)
);
