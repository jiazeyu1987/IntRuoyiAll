package cn.iocoder.yudao.module.erp.service.sync.admin;

import java.util.*;
import java.util.stream.Collectors;

/** Compare explicitly requested business keys; never collapse ambiguous source or target rows. */
public final class KingdeeReconcile {
    private KingdeeReconcile() {}
    public record Row(String key, String name, String specification) {}
    public record Difference(String key, String status, int sourceCount, int localCount, List<String> fields) {}
    public static List<Difference> compare(Collection<String> requested, List<Row> source, List<Row> local) {
        Set<String> keys = new LinkedHashSet<>(requested);
        if (keys.isEmpty() || keys.stream().anyMatch(k -> k == null || k.isBlank()))
            throw new IllegalArgumentException("请提供有效的业务编码");
        var left = group(keys, source);
        var right = group(keys, local);
        List<Difference> result = new ArrayList<>();
        for (String key : keys) {
            var a = left.getOrDefault(key, List.of());
            var b = right.getOrDefault(key, List.of());
            List<String> fields = new ArrayList<>();
            String status;
            if (a.size() > 1 || b.size() > 1) status = "DUPLICATE";
            else if (a.isEmpty()) status = "SOURCE_MISSING";
            else if (b.isEmpty()) status = "LOCAL_MISSING";
            else {
                if (!Objects.equals(a.get(0).name(), b.get(0).name())) fields.add("名称");
                if (!Objects.equals(a.get(0).specification(), b.get(0).specification())) fields.add("规格");
                status = fields.isEmpty() ? "MATCH" : "DIFFERENT";
            }
            result.add(new Difference(key, status, a.size(), b.size(), fields));
        }
        return result;
    }
    private static Map<String,List<Row>> group(Set<String> keys, List<Row> rows) {
        if (rows.stream().anyMatch(r -> r == null || !keys.contains(r.key())))
            throw new IllegalArgumentException("返回数据包含无效或超出范围的业务编码");
        return rows.stream().collect(Collectors.groupingBy(Row::key));
    }
}
