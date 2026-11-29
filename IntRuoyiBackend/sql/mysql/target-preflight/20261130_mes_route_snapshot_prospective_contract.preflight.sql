-- release-target-preflight: migrationId=20261130_mes_route_snapshot_prospective_contract; allowedEnvironments=test,backup,prod
-- Read-only structural admission; historical JSON and business identities are not rewritten.
SELECT CASE WHEN
    (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='mes_pro_route_version' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
    AND (SELECT COUNT(*) FROM information_schema.COLUMNS c JOIN information_schema.TABLES t
      ON t.TABLE_SCHEMA=c.TABLE_SCHEMA AND t.TABLE_NAME=c.TABLE_NAME
      WHERE c.TABLE_SCHEMA=DATABASE() AND c.TABLE_NAME='mes_pro_route_version'
        AND c.CHARACTER_SET_NAME='utf8mb4' AND BINARY c.COLLATION_NAME=BINARY t.TABLE_COLLATION
        AND c.COLUMN_DEFAULT IS NULL AND c.EXTRA='' AND c.GENERATION_EXPRESSION=''
        AND ((c.COLUMN_NAME='route_snapshot_sha256' AND c.COLUMN_TYPE='varchar(64)')
          OR (c.COLUMN_NAME='route_snapshot_format_version' AND c.COLUMN_TYPE='varchar(32)')))=2
    AND (SELECT COUNT(*) FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
      AND EVENT_OBJECT_TABLE='mes_pro_route_version' AND ACTION_TIMING='BEFORE'
      AND EVENT_MANIPULATION IN ('INSERT','UPDATE'))=2
    AND (SELECT COUNT(*) FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
      AND EVENT_OBJECT_TABLE='mes_pro_route_version' AND ACTION_TIMING='BEFORE'
      AND ((TRIGGER_NAME='mes_route_snapshot_identity_insert' AND EVENT_MANIPULATION='INSERT'
        AND BINARY REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]]+','')=BINARY 'BEGINIFNEW.route_snapshot_jsonISNULLORJSON_VALID(NEW.route_snapshot_json)<>1ORNEW.route_snapshot_sha256ISNULLORNOTREGEXP_LIKE(NEW.route_snapshot_sha256,''^[0-9a-f]{64}$'',''c'')ORNEW.route_snapshot_format_versionISNULLORBINARYNEW.route_snapshot_format_version<>BINARY''MES_ROUTE_SNAPSHOT_CANONICAL_V1''THENSIGNALSQLSTATE''45000''SETMESSAGE_TEXT=''newroutesnapshotrequiresvalidJSONandcanonicalidentity'';ENDIF;END')
        OR (TRIGGER_NAME='mes_route_snapshot_identity_update' AND EVENT_MANIPULATION='UPDATE'
        AND BINARY REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]]+','')=BINARY 'BEGINIFNOT(BINARYNEW.route_snapshot_json<=>BINARYOLD.route_snapshot_json)ORNOT(BINARYNEW.route_snapshot_sha256<=>BINARYOLD.route_snapshot_sha256)ORNOT(BINARYNEW.route_snapshot_format_version<=>BINARYOLD.route_snapshot_format_version)OR(NEW.lifecycle_status=''ACTIVE''AND(NOT(NEW.lifecycle_status<=>OLD.lifecycle_status)ORNOT(NEW.active<=>OLD.active)))THENIFNEW.route_snapshot_jsonISNULLORJSON_VALID(NEW.route_snapshot_json)<>1ORNEW.route_snapshot_sha256ISNULLORNOTREGEXP_LIKE(NEW.route_snapshot_sha256,''^[0-9a-f]{64}$'',''c'')ORNEW.route_snapshot_format_versionISNULLORBINARYNEW.route_snapshot_format_version<>BINARY''MES_ROUTE_SNAPSHOT_CANONICAL_V1''THENSIGNALSQLSTATE''45000''SETMESSAGE_TEXT=''changedroutesnapshotrequiresvalidJSONandcanonicalidentity'';ENDIF;ENDIF;END')))=2
THEN 'TARGET_PREFLIGHT_PASS:20261130_mes_route_snapshot_prospective_contract'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_route_snapshot_prospective_contract:SCHEMA_OR_TRIGGERS_UNRECOGNIZED' END;
