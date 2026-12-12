-- Infrastructure only. Product tables arrive with their owning feature cards.
COMMENT ON SCHEMA setwise IS 'SetWise canonical application data';

ALTER DEFAULT PRIVILEGES IN SCHEMA setwise
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO setwise_runtime;
ALTER DEFAULT PRIVILEGES IN SCHEMA setwise
    GRANT USAGE, SELECT ON SEQUENCES TO setwise_runtime;
