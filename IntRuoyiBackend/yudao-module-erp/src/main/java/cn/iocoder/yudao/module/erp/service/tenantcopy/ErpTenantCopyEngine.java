package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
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
        Map<String, Long> result = new LinkedHashMap<>();
        for (var table : tables) result.put(table.table(), jdbc.queryForObject(
            "SELECT COUNT(*) FROM " + table.table() + " s WHERE s.tenant_id=? AND s.deleted=0 AND " + table.predicate(), Long.class, source));
        return result;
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
        if (source == target) throw new IllegalStateException("来源租户和目标租户不能相同");
        Map<String, Map<Long, Long>> identities = new LinkedHashMap<>();
        Set<String> referencedTables = tables.stream().flatMap(t -> t.references().values().stream()).collect(Collectors.toSet());
        List<PendingReference> pending = new ArrayList<>();
        Map<String, Long> copied = new LinkedHashMap<>();
        for (var table : tables) {
            // Leaf/detail tables need new keys but no later row will look them up.
            Map<Long, Long> tableIds = referencedTables.contains(table.table()) ? new HashMap<>() : null;
            if (tableIds != null) identities.put(table.table(), tableIds);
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
                        if (value == null || ((Number) value).longValue() == 0) return;
                        long reference = ((Number) value).longValue();
                        if (referencedTable.equals(table.table())) {
                            deferred.put(column, reference);
                            row.put(column, 0L);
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
                    if (tableIds != null) tableIds.put(row.oldId(), id);
                    row.deferred().forEach((column, oldReference) -> pending.add(new PendingReference(table.table(), id, column, oldReference)));
                }
                count += batch.size();
            }
            copied.put(table.table(), count);
        }
        for (var ref : pending) {
            long id = requireIdentity(identities, ref.table(), ref.oldReference(), ref.table() + "." + ref.column());
            if (jdbc.update("UPDATE " + ref.table() + " SET " + ref.column() + "=? WHERE id=? AND tenant_id=?", id, ref.id(), target) != 1)
                throw new IllegalStateException("复制后关联校验失败: " + ref.table());
        }
        for (var table : tables) {
            Long actual = jdbc.queryForObject("SELECT COUNT(*) FROM " + table.table() + " WHERE tenant_id=?", Long.class, target);
            if (!Objects.equals(actual, copied.get(table.table()))) throw new IllegalStateException("复制数量校验失败: " + table.label());
        }
        return copied;
    }

    private Set<String> generatedColumns(String table) {
        return jdbc.execute((ConnectionCallback<Set<String>>) connection -> {
            DatabaseMetaData metadata = connection.getMetaData();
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
        jdbc.batchUpdate(connection -> connection.prepareStatement("INSERT INTO " + table + " (" + columns + ") VALUES (" + placeholders + ")", new String[]{"id"}),
            new BatchPreparedStatementSetter() {
                @Override public void setValues(PreparedStatement statement, int position) throws SQLException {
                    int index = 1;
                    for (Object value : batch.get(position).values().values()) statement.setObject(index++, value);
                }
                @Override public int getBatchSize() { return batch.size(); }
            }, keys);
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
