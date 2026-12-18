-- Align biller table casing in SQL Server with Spring Boot CamelCaseToUnderscoresNamingStrategy
-- (which resolves Biller/@Table("BILLERS") -> billers and BillerService/@Table("BILLER_SERVICES") -> biller_services).
-- Uses case-sensitive collation comparison so CI_AS databases accurately detect uppercase table names,
-- and sp_rename preserves all existing rows, primary keys, and foreign keys in place.

IF EXISTS (
    SELECT 1
    FROM sys.tables
    WHERE schema_id = SCHEMA_ID('dbo')
      AND name COLLATE Latin1_General_CS_AS = 'BILLER_SERVICES'
)
    EXEC sp_rename 'dbo.BILLER_SERVICES', 'biller_services';

IF EXISTS (
    SELECT 1
    FROM sys.tables
    WHERE schema_id = SCHEMA_ID('dbo')
      AND name COLLATE Latin1_General_CS_AS = 'BILLERS'
)
    EXEC sp_rename 'dbo.BILLERS', 'billers';
