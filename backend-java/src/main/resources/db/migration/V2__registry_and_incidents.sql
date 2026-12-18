CREATE TABLE monitored_models (
 id uuid PRIMARY KEY, organization_id uuid NOT NULL, project_id uuid NOT NULL, name text NOT NULL,
 framework text NOT NULL, owner_id uuid NOT NULL REFERENCES users, created_at timestamptz DEFAULT now() NOT NULL,
 FOREIGN KEY(organization_id,project_id) REFERENCES projects(organization_id,id), UNIQUE(project_id,name),
 UNIQUE(organization_id,project_id,id)
);
CREATE TABLE model_versions (
 id uuid PRIMARY KEY, organization_id uuid NOT NULL, project_id uuid NOT NULL, model_id uuid NOT NULL,
 version text NOT NULL, input_schema jsonb NOT NULL, artifact_uri text, created_at timestamptz DEFAULT now() NOT NULL,
 FOREIGN KEY(organization_id,project_id,model_id) REFERENCES monitored_models(organization_id,project_id,id), UNIQUE(model_id,version)
);
CREATE TABLE incidents (
 id uuid PRIMARY KEY, organization_id uuid NOT NULL, project_id uuid NOT NULL, title text NOT NULL,
 severity text NOT NULL CHECK (severity IN ('LOW','MEDIUM','HIGH','CRITICAL')),
 status text NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','INVESTIGATING','RESOLVED','CLOSED')),
 owner_id uuid REFERENCES users, created_at timestamptz DEFAULT now() NOT NULL,
 FOREIGN KEY(organization_id,project_id) REFERENCES projects(organization_id,id), UNIQUE(organization_id,project_id,id)
);
CREATE INDEX incident_queue ON incidents(organization_id,project_id,status,created_at DESC);
CREATE TABLE incident_evidence (
 id uuid PRIMARY KEY, organization_id uuid NOT NULL, project_id uuid NOT NULL, incident_id uuid NOT NULL,
 source_ref text NOT NULL, evidence_type text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY(organization_id,project_id,incident_id) REFERENCES incidents(organization_id,project_id,id)
);

