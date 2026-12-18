CREATE TABLE users (
 id uuid PRIMARY KEY, email varchar(254) UNIQUE NOT NULL,
 password_hash text NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE refresh_sessions (
 id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES users,
 expires_at timestamptz NOT NULL, revoked_at timestamptz
);
CREATE INDEX session_owner ON refresh_sessions(user_id);
CREATE TABLE refresh_tokens (
 digest text PRIMARY KEY, session_id uuid NOT NULL REFERENCES refresh_sessions ON DELETE CASCADE,
 used_at timestamptz
);
CREATE INDEX token_session ON refresh_tokens(session_id);
CREATE TABLE organizations (
 id uuid PRIMARY KEY, name text NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE roles (name text PRIMARY KEY);
INSERT INTO roles VALUES ('ORG_ADMIN'),('ML_ENGINEER'),('SECURITY_ANALYST'),('INCIDENT_RESPONDER'),('AUDITOR');
CREATE TABLE permissions (name text PRIMARY KEY);
INSERT INTO permissions VALUES ('ADMIN'),('MODEL_WRITE'),('INCIDENT_WRITE'),('AUDIT_READ');
CREATE TABLE role_permissions (
 role text REFERENCES roles, permission text REFERENCES permissions, PRIMARY KEY(role,permission)
);
INSERT INTO role_permissions SELECT 'ORG_ADMIN', name FROM permissions;
INSERT INTO role_permissions VALUES ('ML_ENGINEER','MODEL_WRITE'),('SECURITY_ANALYST','INCIDENT_WRITE'),
 ('INCIDENT_RESPONDER','INCIDENT_WRITE'),('AUDITOR','AUDIT_READ');
CREATE TABLE organization_members (
 organization_id uuid REFERENCES organizations, user_id uuid REFERENCES users, role text NOT NULL REFERENCES roles,
 PRIMARY KEY(organization_id,user_id)
);
CREATE INDEX member_orgs ON organization_members(user_id,organization_id);
CREATE TABLE projects (
 id uuid PRIMARY KEY, organization_id uuid NOT NULL REFERENCES organizations, name text NOT NULL,
 environment text NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(organization_id,id), UNIQUE(organization_id,name,environment)
);
CREATE TABLE project_members (
 organization_id uuid, project_id uuid, user_id uuid,
 FOREIGN KEY(organization_id,user_id) REFERENCES organization_members ON DELETE CASCADE,
 FOREIGN KEY(organization_id,project_id) REFERENCES projects(organization_id,id),
 PRIMARY KEY(organization_id,project_id,user_id)
);
CREATE TABLE audit_logs (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, organization_id uuid REFERENCES organizations,
 actor_id uuid REFERENCES users, action text NOT NULL, resource_id uuid,
 occurred_at timestamptz DEFAULT clock_timestamp() NOT NULL, correlation_id uuid NOT NULL,
 metadata jsonb NOT NULL DEFAULT '{}'
);
CREATE INDEX audit_timeline ON audit_logs(organization_id,id DESC);
CREATE FUNCTION reject_audit_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Audit records are append only'; END $$;
CREATE TRIGGER immutable_audit BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_logs
 FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_change();
CREATE TABLE command_receipts (
 actor_id uuid REFERENCES users, command_id uuid, fingerprint text NOT NULL,
 resource_id uuid NOT NULL, PRIMARY KEY(actor_id,command_id)
);

