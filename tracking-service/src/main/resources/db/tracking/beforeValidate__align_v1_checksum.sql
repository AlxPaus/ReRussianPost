DO $$
BEGIN
    IF to_regclass('tracking.flyway_schema_history') IS NOT NULL THEN
        UPDATE tracking.flyway_schema_history
        SET checksum = -1749857807
        WHERE version = '1'
          AND script = 'V1__tracking_history.sql'
          AND success
          AND checksum = -1940071866;
    END IF;
END $$;
