package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementLotNumberMapper.Source;
import com.alibaba.fastjson.JSONObject;

import java.util.*;
import java.util.function.BiFunction;

/** 一次预览、工单读取或完工共用同一组号码。回执自带对照，回看及打印均不重新取号。 */
public final class MappedLotNumbers {
    public static final String KEY = "mappedLotNumbers";
    public record Entry(long node, long input, String code, String lot, String number) {}

    private final BiFunction<Source, Set<String>, String> resolve;
    private final Set<String> excluded = new HashSet<>();
    private final Map<Source, String> used = new LinkedHashMap<>();

    MappedLotNumbers(BiFunction<Source, Set<String>, String> resolve) {
        this.resolve = resolve;
    }

    void exclude(String lot) {
        if (lot != null) excluded.add(lot);
    }

    public String get(Long node, Long input, String code, String lot) {
        if (lot == null || lot.isBlank()) return null;
        return used.computeIfAbsent(new Source(node, input, code, lot), key -> {
            String number = resolve.apply(key, excluded);
            excluded.add(number);
            return number;
        });
    }

    List<Entry> snapshot() {
        return used.entrySet().stream().map(e -> {
            Source s = e.getKey();
            return new Entry(s.node(), s.input(), s.code(), s.lot(), e.getValue());
        }).sorted(Comparator.comparingLong(Entry::node).thenComparingLong(Entry::input)
                .thenComparing(Entry::code).thenComparing(Entry::lot)).toList();
    }

    static final class MissingSource extends IllegalStateException {
        MissingSource() {
            super("完工回执缺少对应的映射批号");
        }
    }

    static MappedLotNumbers archived(JSONObject sources) {
        // 等长编号启用前的完工回执没有号码表，按当时的已签工序、物料、批号还原历史展示值。
        if (!sources.containsKey(KEY)) return new MappedLotNumbers((key, excluded) ->
                MappedMaterialEvidence.legacyMappedLot(key.node(), key.input(), key.code(), key.lot()));
        var frozen = new HashMap<Source, String>();
        var numbers = new HashSet<String>();
        for (Object value : sources.getJSONArray(KEY)) {
            var row = (JSONObject) value;
            var source = new Source(row.getLong("node"), row.getLong("input"), row.getString("code"), row.getString("lot"));
            var number = row.getString("number");
            if (number == null || number.isBlank() || number.equals(source.lot())
                    || number.codePointCount(0, number.length()) != source.lot().codePointCount(0, source.lot().length())
                    || !numbers.add(number) || frozen.put(source, number) != null) {
                throw new IllegalStateException("完工回执的映射批号无效");
            }
        }
        return new MappedLotNumbers((key, excluded) -> {
            String number = frozen.get(key);
            if (number == null) throw new MissingSource();
            return number;
        });
    }
}
