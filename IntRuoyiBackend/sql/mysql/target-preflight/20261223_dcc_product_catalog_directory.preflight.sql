-- release-target-preflight: migrationId=20261223_dcc_product_catalog_directory; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND engine='InnoDB'
       AND table_name IN ('dcc_product_catalog','dcc_registration_certificate_product','system_tenant')) <> 3
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_dcc_product_catalog_directory:MISSING_TABLE'
 WHEN EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='dcc_product_catalog_node')
   OR EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
              AND table_name='dcc_product_catalog' AND column_name='directory_node_id')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_dcc_product_catalog_directory:CHECK_PREVIOUS_DDL'
 WHEN EXISTS (SELECT 1 FROM dcc_product_catalog WHERE deleted=0 AND
        (NULLIF(TRIM(product),'') IS NULL OR NULLIF(TRIM(data_source),'') IS NULL))
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_dcc_product_catalog_directory:EMPTY_NAME_OR_SOURCE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261223_dcc_product_catalog_directory'
END;
