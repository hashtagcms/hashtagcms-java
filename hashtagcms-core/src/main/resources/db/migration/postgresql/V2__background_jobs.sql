-- Durable background jobs (site clone, language copy).
--
-- scheduled_tasks is db-scheduler's queue: one row per pending job, claimed by one
-- server at a time and handed to another if that server stops sending heartbeats.
-- background_jobs keeps each job's status, progress and results for the admin to read
-- from any server; finished rows are removed after cms.jobs.retention-days.
--
-- Written with IF NOT EXISTS: the admin also creates these tables on startup for an
-- install that has not run this migration yet.

CREATE TABLE IF NOT EXISTS scheduled_tasks (
    task_name            text                     NOT NULL,
    task_instance        text                     NOT NULL,
    task_data            bytea,
    execution_time       timestamp with time zone NOT NULL,
    picked               boolean                  NOT NULL,
    picked_by            text,
    last_success         timestamp with time zone,
    last_failure         timestamp with time zone,
    consecutive_failures int,
    last_heartbeat       timestamp with time zone,
    version              bigint                   NOT NULL,
    priority             smallint,
    PRIMARY KEY (task_name, task_instance)
);
CREATE INDEX IF NOT EXISTS scheduled_tasks_execution_time_idx ON scheduled_tasks (execution_time);
CREATE INDEX IF NOT EXISTS scheduled_tasks_last_heartbeat_idx ON scheduled_tasks (last_heartbeat);
CREATE INDEX IF NOT EXISTS scheduled_tasks_priority_execution_time_idx ON scheduled_tasks (priority DESC, execution_time ASC);

CREATE TABLE IF NOT EXISTS background_jobs (
    id           varchar(64)  NOT NULL,
    job_type     varchar(40)  NOT NULL,
    status       varchar(20)  NOT NULL,
    payload      text,
    step         int          NOT NULL DEFAULT 0,
    total_steps  int          NOT NULL DEFAULT 0,
    step_name    varchar(100),
    step_message varchar(255),
    results      text,
    message      text,
    attempts     int          NOT NULL DEFAULT 0,
    created_by   bigint,
    created_at   timestamp with time zone,
    started_at   timestamp with time zone,
    finished_at  timestamp with time zone,
    updated_at   timestamp with time zone,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS background_jobs_status_updated_idx ON background_jobs (status, updated_at);
