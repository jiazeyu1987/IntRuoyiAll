package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyEngine.RowReference;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Discriminated references must use the row's type, not a coincidentally equal ID in another table. */
final class BusinessReferences {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, String> SUBJECTS = Map.of("USER","system_users", "DEPT","system_dept",
            "ROLE","system_role", "POST","system_post", "POSITION","dcc_approval_position", "DCC_POSITION","dcc_approval_position");
    private static final Map<String,String> JSON_IDS = Map.of("projectCodeId","dcc_project_code", "productCatalogId","dcc_product_catalog",
            "enterpriseId","mdm_enterprise", "productMasterId","mdm_product", "ownerCompanyId","mdm_enterprise");

    static Map<String, RowReference> rules() {
        return Map.of(
            "@stock", (row, col, resolve) -> {
                int type = ((Number)row.get("biz_type")).intValue();
                String header = switch (type) {
                    case 10,11 -> "erp_stock_in";
                    case 20,21 -> "erp_stock_out";
                    case 30,31,32,33 -> "erp_stock_move";
                    case 40,41,42,43 -> "erp_stock_check";
                    case 50,51 -> "erp_sale_out";
                    case 60,61 -> "erp_sale_return";
                    case 70,71 -> "erp_purchase_in";
                    case 80,81 -> "erp_purchase_return";
                    default -> throw new ErpOperationRejectedException("未知库存流水类型：" + type);
                };
                String table = col.equals("biz_id") ? header : header + (type < 50 ? "_item" : "_items");
                return resolve.apply(table, EdhrRowCopy.number(row,col));
            },
            "@payment", typed("biz_type", Map.of("10","erp_purchase_order","11","erp_purchase_in","12","erp_purchase_return")),
            "@receipt", typed("biz_type", Map.of("20","erp_sale_order","21","erp_sale_out","22","erp_sale_return")),
            "@exhibit", typed("item_type", Map.of("PRODUCT","showroom_product", "AWARD","showroom_award")),
            "@subject", typed("subject_type", SUBJECTS), "@candidate", typed("candidate_source_type", SUBJECTS),
            "@certificateJson", (row,col,resolve) -> json(row.get(col).toString(), resolve),
            "@users", (row,col,resolve) -> userLists(row.get(col).toString(),resolve)
        );
    }

    private static RowReference typed(String discriminator, Map<String,String> targets) {
        return (row,col,resolve) -> {
            String kind = String.valueOf(row.get(discriminator));
            String table = targets.get(kind);
            require(table != null,"未支持的关联类型："+discriminator+"="+kind);
            Object value = row.get(col);
            if (value instanceof Number n) return resolve.apply(table,n.longValue());
            String ids = value.toString();
            require(ids.matches("[0-9]+(,[0-9]+)*"),"候选人员编号格式无效："+col);
            return Arrays.stream(ids.split(",")).map(id -> resolve.apply(table,Long.valueOf(id)).toString()).collect(Collectors.joining(","));
        };
    }

    private static JsonNode parse(String value) {
        try { return JSON.readTree(value); }
        catch (JsonProcessingException ex) { throw new ErpOperationRejectedException("注册证配置格式不正确",ex); }
    }
    private static String userLists(String value, BiFunction<String,Long,Long> resolve) {
        JsonNode node = parse(value);
        require(node.isObject(),"提醒人员配置必须按提醒类型分组");
        for (JsonNode list : node) {
            require(list.isArray(),"提醒人员列表无效");
            for (int i=0;i<list.size();i++) {
                require(list.get(i).isIntegralNumber(),"提醒人员编号无效");
                ((ArrayNode)list).set(i,JSON.getNodeFactory().numberNode(resolve.apply("system_users",list.get(i).longValue())));
            }
        }
        return node.toString();
    }
    private static String json(String value, BiFunction<String,Long,Long> resolve) {
        JsonNode node = parse(value);
        rewrite(node,resolve);
        return node.toString();
    }
    private static void rewrite(JsonNode node, BiFunction<String,Long,Long> resolve) {
        if (node.isArray()) node.forEach(n -> rewrite(n,resolve));
        if (!node.isObject()) return;
        node.fields().forEachRemaining(field -> {
            String key = field.getKey();
            JsonNode child = field.getValue();
            if (child.isNull()) return;
            if (key.equals("projectCodeIds")) {
                require(child.isArray(),"注册证项目集合格式无效");
                for (int i=0;i<child.size();i++) {
                    require(child.get(i).isIntegralNumber(),"注册证项目编号无效");
                    long id=resolve.apply("dcc_project_code",child.get(i).longValue());
                    ((ArrayNode)child).set(i,JSON.getNodeFactory().numberNode(id));
                }
            } else if (key.endsWith("Id") || key.endsWith("Ids")) {
                String table = key.equals("relationId") ? switch (node.path("source").asText()) {
                    case "APPROVED" -> "dcc_project_product_relation";
                    case "CONFIRMED" -> "dcc_data_relation";
                    default -> throw new ErpOperationRejectedException("未知注册证产品关系类型");
                } : JSON_IDS.get(key);
                require(table != null && (child.isIntegralNumber() || child.isTextual() && child.asText().matches("[0-9]+")),
                        "未支持的注册证快照引用："+key);
                long id = resolve.apply(table,Long.parseLong(child.asText()));
                if (child.isTextual()) ((ObjectNode)node).put(key,Long.toString(id));
                else ((ObjectNode)node).put(key,id);
            } else rewrite(child,resolve);
        });
    }
}