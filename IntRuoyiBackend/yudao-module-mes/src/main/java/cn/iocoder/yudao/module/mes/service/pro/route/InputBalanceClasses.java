package cn.iocoder.yudao.module.mes.service.pro.route;

import com.alibaba.fastjson.JSONObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class InputBalanceClasses {
    private InputBalanceClasses() {}

    public static Map<String, String> resolve(List<Long> inputs, Map<String, ?> configured) {
        Map<String, String> classes = new LinkedHashMap<>();
        for (Long id : inputs) {
            String key = id.toString();
            Object level = configured != null && configured.containsKey(key) ? configured.get(key) : "A";
            if (!(level instanceof String text) || !Set.of("A", "B", "C").contains(text)) {
                throw new IllegalArgumentException("输入物料平衡分类必须为 A、B 或 C：" + key);
            }
            classes.put(key, text);
        }
        return classes;
    }

    public static Map<String, String> read(JSONObject config, List<Long> inputs) {
        return resolve(inputs, config.getJSONObject("inputBalanceClasses"));
    }
}
