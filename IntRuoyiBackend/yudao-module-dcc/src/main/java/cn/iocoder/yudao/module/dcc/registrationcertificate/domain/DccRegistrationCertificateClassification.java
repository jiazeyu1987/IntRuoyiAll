package cn.iocoder.yudao.module.dcc.registrationcertificate.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

public final class DccRegistrationCertificateClassification {

    // Keys include the type because e.g. II means 第二类 domestically, Class II for FDA, and is ambiguous for CE.
    public static final Map<String, String> LABELS = labels();

    private DccRegistrationCertificateClassification() {}

    private static Map<String, String> labels() {
        Map<String, String> labels = new LinkedHashMap<>();
        domestic(labels, "一类", "I");
        domestic(labels, "二类", "II");
        domestic(labels, "三类", "III");
        international(labels, "CE", List.of("I", "Is", "Im", "Ir", "IIa", "IIb", "III"));
        international(labels, "FDA", List.of("I", "II", "III"));
        return java.util.Collections.unmodifiableMap(labels);
    }

    private static void domestic(Map<String, String> labels, String name, String roman) {
        for (String alias : List.of("第" + name, name, roman + "类", roman)) {
            labels.put("DOMESTIC|" + alias, "第" + name);
        }
    }

    private static void international(Map<String, String> labels, String type, List<String> classes) {
        for (String suffix : classes) {
            String code = suffix.toUpperCase(Locale.ROOT);
            labels.put(type + "|" + code, "Class " + suffix);
            labels.put(type + "|CLASS" + code, "Class " + suffix);
        }
    }

    public static String label(String type, String value) {
        if (value == null) return null;
        String key = value.toUpperCase(Locale.ROOT).replace(" ", "")
                .replace("Ⅲ", "III").replace("Ⅱ", "II").replace("Ⅰ", "I");
        return LABELS.getOrDefault(type + "|" + key, value.trim());
    }

    /** Matches label() for domestic filing records in queries using snapshot alias s. */
    public static final String FILING_SQL = """
            COALESCE(CONCAT(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')), '|',
              REPLACE(REPLACE(UPPER(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.classification'))),
                  ' ', ''), 'Ⅰ', 'I')), '') IN ('DOMESTIC|第一类','DOMESTIC|一类','DOMESTIC|I类','DOMESTIC|I')
            """.trim();

    /** These initial applications can be approved without a REGISTRATION_CERTIFICATE file. */
    public static final String OPTIONAL_PRIMARY_SQL = "(" + FILING_SQL + """
             OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA'
                 AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.submissionType')) = 'EXEMPT'))
            """;

    public static boolean isDomesticRegistration(String type, String value) {
        if (!"DOMESTIC".equals(type)) return false;
        String category = label(type, value);
        return "第二类".equals(category) || "第三类".equals(category);
    }

    public static boolean isFiling(String type, String value) {
        return "DOMESTIC".equals(type) && "第一类".equals(label(type, value));
    }

    public static String requireStandard(String type, String value) {
        if (value == null || !value.equals(LABELS.get(type + "|" + value.replace(" ", "").toUpperCase(Locale.ROOT)))) {
            throw invalidParamException("请选择当前注册证类型对应的产品分类");
        }
        return value;
    }
}
