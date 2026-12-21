package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson;

/** 只移动产品和逐工序 BOM；不能按名称猜工序，不能把旧表行 ID 带到另一条路线。 */
record MesProRouteProductMigrationPlan(Side source, Side target, MesMdItemDO item, int bomCount, String fingerprint, String warning) {
    record Side(MesProRouteVersionDO active, String label, MesRouteDccProjectBindingDO binding, JSONObject root,
                JSONArray products, JSONArray boms) {
        static Side read(MesProRouteVersionDO active, String label, MesRouteDccProjectBindingDO binding,
                         List<MesProRouteProductDO> formal, List<MesProRouteProductBomDO> formalBoms) {
            JSONObject root = JSON.parseObject(active.getRouteSnapshotJson());
            JSONObject configs = root.getJSONObject("configSnapshots");
            if (!active.getRouteId().equals(root.getLong("routeId")) || configs == null) {
                throw invalidParamException(label + " 正式快照与路线不符");
            }
            JSONArray products = rows(configs.get("products"));
            JSONArray boms = rows(configs.get("productBoms"));
            for (JSONArray rows : List.of(products, boms)) {
                for (Object row : rows) {
                    if (row instanceof JSONObject data && data.containsKey("routeId")
                            && !active.getRouteId().equals(data.getLong("routeId"))) {
                        throw invalidParamException(label + " 产品或 BOM 归属不符");
                    }
                }
            }
            // 历史快照可用对象或数组；正式投影会重新分配行 ID，只比较投影的业务字段。
            if (!index(products, false).equals(index((JSONArray) JSON.toJSON(formal), false))
                    || !index(boms, true).equals(index((JSONArray) JSON.toJSON(formalBoms), true))) {
                throw invalidParamException(label + " 正式产品或 BOM 与当前版本不一致，请先核对");
            }
            configs.put("products", products);
            configs.put("productBoms", boms);
            configs.remove("craftChangeId"); // 不继承上一次已发布整批变更的审批身份
            return new Side(active, label, binding, root, products, boms);
        }

        static JSONArray rows(Object value) {
            if (value instanceof JSONArray array) return array;
            if (value instanceof JSONObject map) return new JSONArray(new ArrayList<>(map.values()));
            throw invalidParamException("正式版本缺少产品或 BOM 明细，不能迁移");
        }

        private static Map<List<Long>, List<Object>> index(JSONArray rows, boolean bom) {
            Map<List<Long>, List<Object>> result = new HashMap<>();
            for (int i = 0; i < rows.size(); i++) {
                Object raw = rows.get(i);
                if (!(raw instanceof JSONObject row)) throw invalidParamException("产品或 BOM 缺少明确编号");
                Long item = id(row, "itemId");
                List<Long> key = bom ? List.of(id(row, "productId"), id(row, "processId"), item) : List.of(item);
                List<Object> values = Arrays.asList(number(row, "quantity"), row.getString("remark"),
                        bom ? null : number(row, "productionTime"), bom ? null : row.getString("timeUnitType"));
                if (result.put(key, values) != null) throw invalidParamException("产品或 BOM 重复：" + key);
            }
            return result;
        }

        List<Long> projectIdentity() {
            return List.of(binding.getDccProjectCodeId(), binding.getId(), binding.getVersion());
        }

        // 按实际加入订单时的型号口径核对，不生成订单选料结果，也不改动工序配置。
        void requireModel(String specification) {
            var configs = root.getJSONObject("configSnapshots");
            for (Object raw : configs.getJSONArray("productionProcessConfigs")) {
                var config = (JSONObject) raw;
                var rules = config.getJSONArray("parameterRules");
                if (!rules.isEmpty()) {
                    MesDeviceParameterSnapshotCodec.freezeForOrder(rules.toJSONString(), config.getLong("routeProcessId"),
                            config.getLong("processId"), specification);
                }
            }
            for (Object raw : configs.getJSONArray("batchUseConfigs")) {
                var batch = (JSONObject) raw;
                for (String side : List.of(MesRouteMaterialGroups.INPUT, MesRouteMaterialGroups.OUTPUT)) {
                    var groups = MesRouteMaterialGroups.read(batch, side);
                    if (groups == null) continue;
                    for (var group : groups) {
                        if ("MODEL".equals(group.getMode()) && group.getModelByMaterialId().values().stream()
                                .noneMatch(model -> specification.trim().equals(model.trim()))) {
                            throw invalidParamException(label + " 工序 " + batch.getLong("routeProcessId")
                                    + " 物料组无法匹配产品型号：" + specification);
                        }
                    }
                }
            }
        }

        void requireProcess(Long processId) {
            JSONArray nodes = root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes");
            if (nodes.stream().filter(node -> node instanceof JSONObject n && processId.equals(n.getLong("processId"))).count() != 1) {
                throw invalidParamException(label + " 无法唯一匹配 BOM 工序 " + processId);
            }
        }
    }

    static MesProRouteProductMigrationPlan move(Side source, Side target, MesMdItemDO item, List<MesMdProductBomDO> master) {
        return transfer(source, target, item, master, false);
    }

    static MesProRouteProductMigrationPlan correctWithoutBom(Side source, Side target, MesMdItemDO item) {
        return transfer(source, target, item, List.of(), true);
    }

    private static MesProRouteProductMigrationPlan transfer(Side source, Side target, MesMdItemDO item,
                                                            List<MesMdProductBomDO> master, boolean correction) {
        if (item == null || !Integer.valueOf(0).equals(item.getStatus()) || item.getCode() == null || item.getCode().isBlank()
                || item.getSpecification() == null || item.getSpecification().isBlank()) {
            throw invalidParamException("产品不存在、已停用或缺少产品编码/规格型号");
        }
        Long id = item.getId();
        if (source.active().getRouteId().equals(target.active().getRouteId())) throw invalidParamException("请选择另一条路线");
        if (contains(target.products(), "itemId", id) || contains(target.boms(), "productId", id)) {
            throw invalidParamException("目标路线已存在该产品或其 BOM");
        }
        JSONObject product = source.products().stream().map(JSONObject.class::cast)
                .filter(row -> id.equals(row.getLong("itemId"))).findFirst()
                .orElseThrow(() -> invalidParamException("产品不属于来源路线正式版本"));
        Map<Long, BigDecimal> materials = new TreeMap<>();
        for (MesMdProductBomDO row : master) {
            if (row.getBomItemId() == null || row.getQuantity() == null || row.getQuantity().signum() <= 0
                    || materials.put(row.getBomItemId(), row.getQuantity().stripTrailingZeros()) != null) {
                throw invalidParamException("产品启用的 BOM 明细重复或用量无效");
            }
        }
        List<JSONObject> moved = source.boms().stream().map(JSONObject.class::cast)
                .filter(row -> id.equals(row.getLong("productId"))).toList();
        if (correction && !moved.isEmpty()) throw invalidParamException("来源有工序 BOM，不能只纠正归属");
        if (!correction && moved.isEmpty()) throw invalidParamException("来源路线没有该产品的工序 BOM，不能迁移");
        for (JSONObject row : moved) {
            if (!materials.containsKey(row.getLong("itemId")) || row.getBigDecimal("quantity") == null
                    || row.getBigDecimal("quantity").signum() <= 0) throw invalidParamException("工序 BOM 物料不在启用的产品 BOM 中或用量无效");
            source.requireProcess(row.getLong("processId"));
            target.requireProcess(row.getLong("processId"));
        }
        target.requireModel(item.getSpecification());
        source.products().remove(product);
        source.boms().removeAll(moved);
        target.products().add(relocate(product, target.active().getRouteId()));
        for (JSONObject row : moved) target.boms().add(relocate(row, target.active().getRouteId()));
        String fingerprint = DigestUtil.sha256Hex(toSnapshotJson(List.of(id, item.getCode(), item.getSpecification(), materials,
                source.active().getId(), source.active().getRouteSnapshotSha256(), source.projectIdentity(), source.label(),
                target.active().getId(), target.active().getRouteSnapshotSha256(), target.projectIdentity(), target.label())));
        return new MesProRouteProductMigrationPlan(source, target, item, moved.size(), fingerprint, null);
    }

    private static JSONObject relocate(JSONObject row, Long routeId) {
        JSONObject copy = new JSONObject(new LinkedHashMap<>(row));
        copy.keySet().removeAll(Set.of("id", "creator", "updater", "createTime", "updateTime", "deleted"));
        copy.put("routeId", routeId);
        return copy;
    }

    private static boolean contains(JSONArray rows, String key, Long id) {
        return rows.stream().anyMatch(value -> id.equals(((JSONObject) value).getLong(key)));
    }

    private static Long id(JSONObject row, String name) {
        Long value = row.getLong(name);
        if (value == null || value <= 0) throw invalidParamException("产品或 BOM 的 " + name + " 无效");
        return value;
    }

    private static BigDecimal number(JSONObject row, String name) {
        BigDecimal value = row.getBigDecimal(name);
        return value == null ? null : value.stripTrailingZeros();
    }
}
