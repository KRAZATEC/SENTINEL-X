insert into permissions values ('APPROVE');
insert into role_permissions values ('ORG_ADMIN','APPROVE'),('INCIDENT_RESPONDER','APPROVE');
alter table monitoring_outbox add column attempts integer not null default 0,
 add column next_attempt timestamptz not null default now(), add column failed_at timestamptz;
create table investigations (
 id uuid primary key, organization_id uuid not null, project_id uuid not null, incident_id uuid not null,
 actor_id uuid not null references users, objective text not null, status text not null default 'QUEUED',
 created_at timestamptz not null default now(), finished_at timestamptz, report jsonb,
 foreign key(organization_id,project_id,incident_id) references incidents(organization_id,project_id,id)
);
create index investigation_queue on investigations(project_id,created_at desc);
create table investigation_steps (
 investigation_id uuid references investigations, step text, created_at timestamptz default clock_timestamp(),
 details jsonb not null, primary key(investigation_id,step)
);
alter table monitoring_outbox alter column window_id drop not null,
 add column investigation_id uuid references investigations,
 add constraint scoped_job check (num_nonnulls(window_id,investigation_id)=1);
create table documents (
 id uuid primary key, organization_id uuid not null, project_id uuid not null, author_id uuid references users,
 title text not null, content text not null, private boolean not null, created_at timestamptz default now(),
 embedding public.vector(256), foreign key(organization_id,project_id) references projects(organization_id,id)
);
create index document_scope on documents(organization_id,project_id);
create table threat_indicators (
 id uuid primary key, organization_id uuid not null, project_id uuid not null,
 kind text not null, indicator text not null, source text not null, confidence int not null,
 retrieved_at timestamptz default now(), expires_at timestamptz not null, technique text,
 foreign key(organization_id,project_id) references projects(organization_id,id), unique(project_id,kind,indicator)
);
create table security_events (
 id uuid primary key, organization_id uuid not null, project_id uuid not null,
 source text not null, detail text not null, observed_at timestamptz not null default now(),
 indicator_id uuid references threat_indicators, incident_id uuid references incidents,
 foreign key(organization_id,project_id) references projects(organization_id,id)
);
create table response_actions (
 id uuid primary key, organization_id uuid not null,project_id uuid not null,incident_id uuid not null,
 actor_id uuid not null references users, action_type text not null, reason text not null,
 expected_status text not null, status text not null default 'PENDING', created_at timestamptz not null default now(),
 expires_at timestamptz not null default now()+interval '30 minutes', result text, executed_at timestamptz,
 foreign key(organization_id,project_id,incident_id) references incidents(organization_id,project_id,id)
);
create table approvals (
 action_id uuid primary key references response_actions, approver_id uuid not null references users,
 decision text not null, decided_at timestamptz not null default now()
);
create table response_effects (
 action_id uuid primary key references response_actions, effect text not null, created_at timestamptz default now()
);
create table organization_policies (
 organization_id uuid primary key references organizations, responses_enabled boolean not null default true,
 local_summary boolean not null default false
);
