package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

/** Runs on the caller's transaction. Every local identity is regenerated, never reused across tenants. */
public class ErpTenantCopyEngine {
    private static final int PAGE_SIZE = 500;
    private final JdbcTemplate jdbc;
    private final List<ErpTenantCopyTable> tables;

    public ErpTenantCopyEngine(JdbcTemplate jdbc, List<ErpTenantCopyTable> tables) {
        this.jdbc = jdbc;
        this.tables = List.copyOf(tables);
    }

    public Map<String, Long> counts(long source) {
        validateProductionMaterials(source);
        Map<String, Long> result = new LinkedHashMap<>();
        for (var table : tables) result.put(table.table(), jdbc.queryForObject(
            "SELECT COUNT(*) FROM " + table.table() + " s WHERE s.tenant_id=? AND s.deleted=0 AND " + table.predicate(), Long.class, source));
        return result;
    }

    /** A missing parent is corruption, not evidence that the line belongs to a non-ERP order. */
    public void validateProductionMaterials(long source) {
        if (tables.stream().noneMatch(t -> t.table().equals("mes_kingdee_production_material_list"))) return;
        var missing = jdbc.queryForList("""
                SELECT m.id, m.work_order_id FROM mes_kingdee_production_material_list m
                LEFT JOIN mes_pro_work_order o ON o.id=m.work_order_id AND o.tenant_id=m.tenant_id AND o.deleted=0
                WHERE m.tenant_id=? AND m.deleted=0 AND m.work_order_id<>0 AND o.id IS NULL LIMIT 1
                """, source);
        if (!missing.isEmpty()) throw new ErpOperationRejectedException("生产用料清单 #" + missing.get(0).get("id")
                + " 引用的生产订单在来源租户不存在或已删除：" + missing.get(0).get("work_order_id"));
    }

    /** Inspect empty tables too; do not wait for the first non-empty page to discover schema drift. */
    public void validateSchema() {
        for (var table : tables) {
            Set<String> columns = jdbc.query("SELECT * FROM " + table.table() + " WHERE 1=0", result -> {
                Set<String> names = new HashSet<>();
                var metadata = result.getMetaData();
                for (int i = 1; i <= metadata.getColumnCount(); i++)
                    names.add(metadata.getColumnName(i).toLowerCase(Locale.ROOT));
                return names;
            });
            columns.removeAll(generatedColumns(table.table()));
            if (!columns.containsAll(Set.of("id", "tenant_id", "deleted")) || !columns.containsAll(table.references().keySet()))
                throw new ErpOperationRejectedException("克隆表缺少主键、租户字段或关联字段：" + table.table());
            validateReferences(table, columns);
        }
    }

    private static void validateReferences(ErpTenantCopyTable table, Set<String> columns) {
        for (String column : columns) {
            if ((column.endsWith("_id") || column.endsWith("_ids"))
                    && !Set.of("tenant_id", "source_form_id", "source_entry_id").contains(column)
                    && !table.references().containsKey(column) && !table.resets().containsKey(column))
                throw new ErpOperationRejectedException("存在未定义复制规则的关联字段: " + table.table() + "." + column);
        }
    }

    public Map<String, Long> copy(long source, long target, String operator) {
        return copy(source, target, operator, new LinkedHashMap<>(), Set.of(), Map.of(), Map.of());
    }

    @FunctionalInterface
    public interface RowReference {
        Object remap(Map<String, Object> row, String column, java.util.function.BiFunction<String, Long, Long> resolve);
    }

    /** Share only the identity maps needed for subsequent business modules, not every detail row. */
    public Map<String, Long> copy(long source, long target, String operator,
                                  Map<String, Map<Long, Long>> identities, Set<String> retain,
                                  Map<String, Set<Long>> selectedKeys, Map<String, RowReference> dynamicReferences) {
        if (source == target) throw new IllegalStateException("来源租户和目标租户不能相同");
        Set<String> referencedTables = tables.stream().flatMap(t -> t.references().values().stream()).collect(Collectors.toSet());
        referencedTables.addAll(retain);
        List<PendingReference> pending = new ArrayList<>();
        Map<String, Long> copied = new LinkedHashMap<>();
        for (var table : tables) {
            // Leaf/detail tables need new keys but no later row will look them up.
            // A single order may need just two rows of a multi-million-line pick list.
            boolean keepAll = referencedTables.contains(table.table());
            Set<Long> needed = selectedKeys.get(table.table());
            Map<Long, Long> tableIds = keepAll || needed != null ? new HashMap<>() : null;
            if (tableIds != null && identities.putIfAbsent(table.table(), tableIds) != null)
                throw new IllegalStateException("重复的复制表：" + table.table());
            Set<String> generatedColumns = generatedColumns(table.table());
            // Resolve imported-order membership once. Repeating EXISTS for every page made
            // MySQL sort the entire matching order graph thousands of times.
            List<Long> selectedIds = "1=1".equals(table.predicate()) ? null : jdbc.queryForList(
                "SELECT s.id FROM " + table.table() + " s WHERE s.tenant_id=? AND s.deleted=0 AND "
                    + table.predicate() + " ORDER BY s.id", Long.class, source);
            int selectedOffset = 0;
            long cursor = 0, count = 0;
            while (true) {
                List<Map<String, Object>> rows;
                if (selectedIds == null) {
                    rows = jdbc.queryForList("SELECT s.* FROM " + table.table()
                        + " s WHERE s.tenant_id=? AND s.deleted=0 AND s.id>? ORDER BY s.id LIMIT " + PAGE_SIZE, source, cursor);
                } else {
                    if (selectedOffset == selectedIds.size()) break;
                    int end = Math.min(selectedOffset + PAGE_SIZE, selectedIds.size());
                    var pageIds = selectedIds.subList(selectedOffset, end);
                    List<Object> arguments = new ArrayList<>();
                    arguments.add(source);
                    arguments.addAll(pageIds);
                    rows = jdbc.queryForList("SELECT s.* FROM " + table.table()
                        + " s WHERE s.tenant_id=? AND s.deleted=0 AND s.id IN ("
                        + String.join(",", Collections.nCopies(pageIds.size(), "?")) + ") ORDER BY s.id", arguments.toArray());
                    if (rows.size() != pageIds.size()) throw new IllegalStateException("来源复制快照数量不一致: " + table.table());
                    selectedOffset = end;
                }
                if (rows.isEmpty()) break;
                List<PreparedRow> batch = new ArrayList<>();
                for (var raw : rows) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    raw.forEach((key, value) -> row.put(key.toLowerCase(Locale.ROOT), value));
                    long oldId = ((Number) row.remove("id")).longValue();
                    // Recompute derived values in the target, after identities and reset fields change.
                    row.keySet().removeAll(generatedColumns);
                    validateReferences(table, row.keySet());
                    cursor = oldId;
                    row.put("tenant_id", target);
                    for (String audit : List.of("creator", "updater")) if (row.containsKey(audit)) row.put(audit, operator);
                    for (String time : List.of("create_time", "update_time")) if (row.containsKey(time)) row.put(time, Timestamp.from(java.time.Instant.now()));
                    table.resets().forEach((key, value) -> { if (row.containsKey(key)) row.put(key, value); });
                    // Defer self references, including parent categories with larger IDs than children.
                    Map<String, Long> deferred = new LinkedHashMap<>();
                    table.references().forEach((column, referencedTable) -> {
                        if (!row.containsKey(column)) throw new IllegalStateException("缺少复制关联字段: " + table.table() + "." + column);
                        Object value = row.get(column);
                        if (value == null) return;
                        if (referencedTable.startsWith("@")) {
                            var rule = dynamicReferences.get(referencedTable);
                            if (rule == null) throw new IllegalStateException("缺少动态关联规则：" + referencedTable);
                            row.put(column, rule.remap(row, column, (type, key) -> requireIdentity(identities, type, key,
                                    table.table() + "." + column)));
                            return;
                        }
                        if (((Number) value).longValue() == 0) return;
                        long reference = ((Number) value).longValue();
                        if (referencedTable.equals(table.table())) {
                            deferred.put(column, reference);
                            // Children sharing a display name cannot temporarily be siblings of every other child.
                            switch (table.table()) {
                                case "dcc_file_type_taxonomy" -> row.put(column, -reference);
                                case "dcc_file_directory", "dcc_project_product_create_request" -> row.put(column, null);
                                default -> row.put(column, 0L);
                            }
                        } else {
                            row.put(column, requireIdentity(identities, referencedTable, reference, table.table() + "." + column));
                        }
                    });
                    batch.add(new PreparedRow(oldId, row, deferred));
                }
                List<Long> keys = insertBatch(table.table(), batch);
                for (int i = 0; i < batch.size(); i++) {
                    var row = batch.get(i);
                    long id = keys.get(i);
                    if (keepAll || (needed != null && needed.contains(row.oldId()))) tableIds.put(row.oldId(), id);
                    row.deferred().forEach((column, oldReference) -> pending.add(new PendingReference(table.table(), id, column, oldReference)));
                }
                count += batch.size();
            }
            if (needed != null && !tableIds.keySet().containsAll(needed))
                throw new ErpOperationRejectedException("指定订单的关联记录不在复制范围内：" + table.label());
            copied.put(table.table(), count);
        }
        for (var ref : pending) {
            long id = requireIdentity(identities, ref.table(), ref.oldReference(), ref.table() + "." + ref.column());
            if (jdbc.update("UPDATE " + ref.table() + " SET " + ref.column() + "=? WHERE id=? AND tenant_id=?", id, ref.id(), target) != 1)
                throw new IllegalStateException("复制后关联校验失败: " + ref.table());
        }
        for (var table : tables) {
            // DCC creates the QMS and GENERAL library roots synchronously during tenant creation.
            String scope = switch (table.table()) {
                case "dcc_project_code", "dcc_project_folder" -> " AND " + table.predicate();
                default -> "";
            };
            Long actual = jdbc.queryForObject("SELECT COUNT(*) FROM " + table.table() + " s WHERE s.tenant_id=?" + scope, Long.class, target);
            if (!Objects.equals(actual, copied.get(table.table()))) throw new IllegalStateException("复制数量校验失败: " + table.label());
        }
        return copied;
    }

    private Set<String> generatedColumns(String table) {
        return jdbc.execute((ConnectionCallback<Set<String>>) connection -> {
            DatabaseMetaData metadata = connection.getMetaData();
            // Connector/J also labels DEFAULT_GENERATED (e.g. JSON defaults) as generated.
            // Only an actual expression column must be omitted from INSERT on MySQL.
            if ("MySQL".equals(metadata.getDatabaseProductName())) {
                try (var ps = connection.prepareStatement("SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema=DATABASE() AND table_name=? AND generation_expression<>''")) {
                    ps.setString(1, table);
                    try (var result = ps.executeQuery()) {
                        Set<String> fields = new HashSet<>();
                        while (result.next()) fields.add(result.getString(1).toLowerCase(Locale.ROOT));
                        return fields;
                    }
                }
            }
            String escape = metadata.getSearchStringEscape();
            String pattern = table.replace("_", escape + "_");
            Set<String> generated = new HashSet<>();
            try (ResultSet columns = metadata.getColumns(connection.getCatalog(), null, pattern, null)) {
                while (columns.next()) {
                    if ("YES".equals(columns.getString("IS_GENERATEDCOLUMN")))
                        generated.add(columns.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            return generated;
        });
    }

    private List<Long> insertBatch(String table, List<PreparedRow> batch) {
        Map<String, Object> row = batch.get(0).values();
        String columns = row.keySet().stream().map(key -> "`" + key + "`").collect(Collectors.joining(","));
        String placeholders = String.join(",", Collections.nCopies(row.size(), "?"));
        var keys = new GeneratedKeyHolder();
        // Connector/J can execute a JDBC batch serially. Send one VALUES list per page,
        // and require the driver to return every new key in insertion order.
        String values = String.join(",", Collections.nCopies(batch.size(), "(" + placeholders + ")"));
        int written = jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO " + table + " (" + columns + ") VALUES " + values,
                    new String[]{"id"});
            try {
                int index = 1;
                for (var entry : batch) {
                    for (String column : row.keySet()) statement.setObject(index++, entry.values().get(column));
                }
                return statement;
            } catch (SQLException | RuntimeException ex) {
                try { statement.close(); } catch (SQLException close) { ex.addSuppressed(close); }
                throw ex;
            }
        }, keys);
        if (written != batch.size()) throw new IllegalStateException("批量复制写入数量不符: " + table);
        if (keys.getKeyList().size() != batch.size()) throw new IllegalStateException("复制未返回完整的新编号: " + table);
        return keys.getKeyList().stream().map(key -> {
            if (key.size() != 1 || !(key.values().iterator().next() instanceof Number number))
                throw new IllegalStateException("复制返回的新编号无效: " + table);
            return number.longValue();
        }).toList();
    }

    private static long requireIdentity(Map<String, Map<Long, Long>> identities, String table, long id, String context) {
        Long mapped = identities.getOrDefault(table, Map.of()).get(id);
        if (mapped == null) throw new ErpOperationRejectedException("来源数据关联不完整，已取消复制: " + context + " -> " + table + "#" + id);
        return mapped;
    }

    private record PendingReference(String table, long id, String column, long oldReference) { }
    private record PreparedRow(long oldId, Map<String, Object> values, Map<String, Long> deferred) { }
}
