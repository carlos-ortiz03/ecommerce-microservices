-- Trace and correlation ID of the request that wrote the event, as JSON. The relay restores them when it publishes.
-- Null when there was no active trace, and for rows written before this column existed.
ALTER TABLE outbox_events ADD COLUMN trace_context TEXT;
