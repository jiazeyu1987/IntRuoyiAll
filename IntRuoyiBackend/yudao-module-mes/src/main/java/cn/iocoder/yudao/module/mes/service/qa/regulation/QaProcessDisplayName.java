package cn.iocoder.yudao.module.mes.service.qa.regulation;

import java.util.Comparator;

/** 仅用于展示通用规程的检验工序，保留原规程名称和工序身份。 */
public final class QaProcessDisplayName {
    private QaProcessDisplayName() {}

    public static String forCommonRegulation(String name) {
        if (name == null) {
            return null;
        }
        return switch (name.trim()) {
            case "小包装", "初包装", "初包装过程检验规程", "美联初包装", "美联初包装过程检验规程" -> "小包装";
            case "中大包装", "大中包装", "大中包装过程检验规程" -> "中大包装";
            default -> name;
        };
    }

    // 填报、归档、分段均按小包装、中大包装排列。其他通用工序沿用各自原有顺序。
    public static int compareCommon(String left, Long leftId, String right, Long rightId) {
        int a = commonRank(left), b = commonRank(right);
        if (a != b || a == 3) return Integer.compare(a, b);
        return Comparator.nullsLast(Long::compareTo).compare(leftId, rightId);
    }

    private static int commonRank(String name) {
        String display = forCommonRegulation(name);
        if ("小包装".equals(display)) return 1;
        if ("中大包装".equals(display)) return 2;
        return 3;
    }
}
