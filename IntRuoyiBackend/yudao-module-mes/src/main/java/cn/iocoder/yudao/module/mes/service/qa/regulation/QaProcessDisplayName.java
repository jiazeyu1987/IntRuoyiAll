package cn.iocoder.yudao.module.mes.service.qa.regulation;

/** 仅用于展示通用规程的检验工序，保留原规程名称和工序身份。 */
public final class QaProcessDisplayName {
    private QaProcessDisplayName() {}

    public static String forCommonRegulation(String name) {
        if (name == null) {
            return null;
        }
        return switch (name.trim()) {
            case "初包装", "初包装过程检验规程" -> "小包装";
            case "大中包装", "大中包装过程检验规程" -> "中大包装";
            default -> name;
        };
    }
}
