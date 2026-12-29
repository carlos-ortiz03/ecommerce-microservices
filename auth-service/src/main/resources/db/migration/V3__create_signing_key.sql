-- One row at most: every instance must sign with the same key
CREATE TABLE signing_key (
    only_row   BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (only_row),
    jwk        TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
