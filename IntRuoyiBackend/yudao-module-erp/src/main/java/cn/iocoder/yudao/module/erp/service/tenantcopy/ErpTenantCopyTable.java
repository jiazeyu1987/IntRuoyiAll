package cn.iocoder.yudao.module.erp.service.tenantcopy;

import java.util.*;

/** Only server-owned identifiers and predicates are allowed here, never request SQL. */
public record ErpTenantCopyTable(String table, String label, String predicate,
                                 Map<String, String> references, Map<String, Object> resets) {
    public ErpTenantCopyTable {
        if (!table.matches("[a-z_]+")) throw new IllegalArgumentException("Invalid copy table");
        references = Map.copyOf(references);
        // Some resets deliberately clear a local reference to NULL.
        resets = Collections.unmodifiableMap(new LinkedHashMap<>(resets));
    }

    public static ErpTenantCopyTable of(String table, String label, String... refs) {
        Map<String, String> mapping = new LinkedHashMap<>();
        for (int i = 0; i < refs.length; i += 2) mapping.put(refs[i], refs[i + 1]);
        return new ErpTenantCopyTable(table, label, "1=1", mapping, Map.of());
    }

    public ErpTenantCopyTable where(String predicate) {
        return new ErpTenantCopyTable(table, label, predicate, references, resets);
    }

    public ErpTenantCopyTable reset(Object... pairs) {
        Map<String, Object> values = new LinkedHashMap<>(resets);
        for (int i = 0; i < pairs.length; i += 2) values.put((String) pairs[i], pairs[i + 1]);
        return new ErpTenantCopyTable(table, label, predicate, references, values);
    }
}
