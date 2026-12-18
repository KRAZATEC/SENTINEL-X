create table model_baselines (
 id uuid primary key, version_id uuid not null references model_versions,
 task text not null check(task in ('classification','regression')),
 samples jsonb not null, created_at timestamptz not null default clock_timestamp(),
 unique(version_id,id)
);
create index baseline_latest on model_baselines(version_id,created_at desc);
create table project_api_keys (
 id uuid primary key, version_id uuid not null references model_versions,
 digest text not null unique, created_at timestamptz not null default now(), revoked_at timestamptz
);
create table monitoring_windows (
 id uuid primary key, version_id uuid not null, baseline_id uuid not null,
 batch_id uuid not null, correlation_id uuid not null,
 input_digest text not null, revision int not null default 1, result jsonb,
 incident_id uuid references incidents, created_at timestamptz not null default clock_timestamp(),
 foreign key(version_id,baseline_id) references model_baselines(version_id,id),
 unique(version_id,batch_id)
);
create index window_history on monitoring_windows(version_id,created_at desc);
create table prediction_events (
 version_id uuid not null references model_versions, event_id uuid not null,
 window_id uuid not null references monitoring_windows, position int not null, payload jsonb not null,
 primary key(version_id,event_id), unique(window_id,position)
);
create table monitoring_results (
 window_id uuid references monitoring_windows, revision int, report jsonb not null,
 completed_at timestamptz not null default now(), primary key(window_id,revision)
);
create table monitoring_outbox (
 id uuid primary key, window_id uuid not null references monitoring_windows,
 topic text not null, payload text not null, created_at timestamptz not null default clock_timestamp(),
 published_at timestamptz
);
create index unpublished on monitoring_outbox(created_at) where published_at is null;
