CREATE TABLE incident (
    id           UUID          PRIMARY KEY,
    resource_id  UUID          NOT NULL,
    type         VARCHAR(20)   NOT NULL CHECK (type IN ('BREAKDOWN', 'VANDALISM', 'BLOCKED', 'MISSING', 'OTHER')),
    description  VARCHAR(500)  NOT NULL CHECK (description ~ '[^[:space:]]'),
    status       VARCHAR(20)   NOT NULL CHECK (status IN ('REPORTED', 'RESOLVED')),
    reported_by  UUID          NOT NULL,
    reported_at  TIMESTAMPTZ   NOT NULL,
    resolved_by  UUID,
    resolved_at  TIMESTAMPTZ,
    resolution   VARCHAR(500)  CHECK (char_length(resolution) >= 1),
    CHECK (resolved_at >= reported_at),
    CHECK ((status = 'REPORTED' AND resolved_by IS NULL AND resolved_at IS NULL AND resolution IS NULL)
        OR (status = 'RESOLVED' AND resolved_by IS NOT NULL AND resolved_at IS NOT NULL AND resolution IS NOT NULL))
);

CREATE INDEX incident_reported ON incident (reported_at DESC, id);
CREATE INDEX incident_by_reporter ON incident (reported_by, reported_at DESC, id);
CREATE INDEX incident_by_status ON incident (status, reported_at DESC, id);
CREATE INDEX incident_by_resource ON incident (resource_id, reported_at DESC, id);
