-- One persistent marker for the completeness of the reservation incident projection.
CREATE TABLE IF NOT EXISTS delivery_incident_coverage (
    id INTEGER PRIMARY KEY,
    starts_at TIMESTAMP WITH TIME ZONE NOT NULL
);
