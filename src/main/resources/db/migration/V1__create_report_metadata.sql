CREATE TABLE report_metadata (
  share_id VARCHAR(12) PRIMARY KEY,
  root_url TEXT NOT NULL,
  version VARCHAR(16) NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL,
  expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
  storage_path TEXT NOT NULL,
  ip_address VARCHAR(128)
);

CREATE INDEX idx_report_metadata_expires_at ON report_metadata (expires_at);
