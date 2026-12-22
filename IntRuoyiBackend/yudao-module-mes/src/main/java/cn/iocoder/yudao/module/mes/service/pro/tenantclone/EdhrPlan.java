package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.Table;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;

/** One source snapshot, one ID map. A bad route blocks the entire selection before tenant creation. */
final class EdhrPlan {
    private final JdbcTemplate db;
    private final long source;
    private final List<EdhrSourceGraph> graphs=new ArrayList<>();
    private final Map<String,Table> tables=new LinkedHashMap<>();
    private final Map<String,List<String>> fields=new HashMap<>();
    private final EdhrStaticReports reports;
    private final List<List<Map<String,Object>>> ruleRows;

    EdhrPlan(JdbcTemplate db, MesProRouteSnapshotCanonicalizer canonical,long source,String order,String route,
             boolean allActive, boolean devices) {
        this.db=db;
        this.source=source;
        reports=new EdhrStaticReports(db,source);
        require(!allActive || order==null && route==null,"全部启用路线不能指定单一订单或路线");
        var selection=new EdhrSourceTables(db,source);
        var routes=allActive ? selection.find(EdhrForms.ROUTE,"node_type='FLOW' AND status=0")
                : List.of(selection.one(EdhrForms.ROUTE,"node_type='FLOW' AND status=0 AND code=?",route));
        require(!routes.isEmpty(),"来源没有启用的正式路线");
        var selectedIds=EdhrSourceGraph.refs(routes,"id");
        var organization=EdhrSourceGraph.organization(db,source);
        var selectedSteps=new HashSet<>(db.queryForList("SELECT id FROM mes_pro_route_process WHERE tenant_id=? AND deleted=0 AND route_id IN "
                +EdhrSourceGraph.in(selectedIds),Long.class,source));
        Map<String,List<Table>> grouped=new LinkedHashMap<>();
        for (var selected:routes) {
            String code=(String)selected.get("code");
            require(code!=null && !code.isBlank(),"启用的路线缺少编码");
            try {
                var graph=new EdhrSourceGraph(db,canonical,source,order,selected,devices,reports,selectedIds,selectedSteps,organization);
                graphs.add(graph);
                for (Table table:graph.tables()) {
                    grouped.computeIfAbsent(table.name(),k -> new ArrayList<>()).add(table);
                    if (!table.rows().isEmpty()) fields.putIfAbsent(table.name(),graph.fields(table.name()));
                }
            } catch (ErpOperationRejectedException ex) {
                throw new ErpOperationRejectedException("路线 "+code+"："+ex.getMessage(),ex);
            }
        }
        grouped.forEach((name,group) -> tables.put(name,merge(group)));
        graphs.forEach(graph -> graph.validateHistoricalScopes(tables.get(EdhrForms.BINDING).rows()));
        require(EdhrSourceGraph.refs(tables.get(EdhrForms.STEP).rows(),"id").equals(selectedSteps),"所选工序范围已变化");
        // Rules can span several selected routes. Validate only against the complete, deduplicated graph.
        var dependencies=requiredIds();
        organization.forEach((name,ids) -> dependencies.put(name,ids.keySet()));
        var rules=new EdhrRules(selection,reports,tables.get(EdhrForms.REPORT).rows());
        rules.registerSlots(tables.get(EdhrForms.BINDING).rows(),tables.get(EdhrRules.ROUTE_VERSION).rows());
        rules.collect(selectedIds,dependencies);
        for (var table:selection.tables) {
            if (!table.rows().isEmpty()) fields.put(table.name(),EdhrRowCopy.fields(db,table));
            require(tables.putIfAbsent(table.name(),table)==null,"重复的规则表："+table.name());
        }
        ruleRows=selection.tables.stream().map(Table::rows).toList();
    }

    static Table merge(List<Table> group) {
        Table first=group.get(0);
        Map<Long,Map<String,Object>> unique=new LinkedHashMap<>();
        Map<Long,Table> owners=new HashMap<>();
        for (Table part:group) {
            require(first.name().equals(part.name()) && first.custom().equals(part.custom()) && first.clear().equals(part.clear())
                    && first.references().equals(part.references()),"路线依赖的复制规则不一致："+first.name());
            for (var row:part.rows()) {
                long id=number(row,"id");
                unique.putIfAbsent(id,row);
                owners.putIfAbsent(id,part);
            }
        }
        return new Table(first.name(),List.copyOf(unique.values()),first.references(),first.clear(),first.custom(),
                (row,ids) -> owners.get(number(row,"id")).values(row,ids));
    }

    String fingerprint() {
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(graphs.stream().map(EdhrSourceGraph::fingerprint).toList(),ruleRows,reports.evidence())));
    }
    int routes() { return graphs.size(); }
    int records() { return graphs.stream().mapToInt(EdhrSourceGraph::records).sum(); }
    int slots() { return graphs.stream().mapToInt(EdhrSourceGraph::slots).sum(); }
    int count(String name) { return tables.get(name).rows().size(); }
    Map<String,Set<Long>> requiredIds() {
        return tables.values().stream().collect(Collectors.toMap(Table::name,t -> EdhrSourceGraph.refs(t.rows(),"id")));
    }

    int includeAttachments(BusinessCopyFiles files) {
        Set<Long> sops=new HashSet<>();
        for (var graph:graphs) for (String url:graph.sopUrls) sops.add(files.includeUrl("工序 SOP",url));
        return sops.size();
    }

    void copy(Destination destination,long actor,Map<String,String> replacements) {
        var rows=new EdhrRowCopy(db,source,destination,actor,replacements);
        long target=destination.tenant();
        reports.insert(target,actor);
        for (Table table:tables.values()) {
            if (destination.identities().containsKey(table.name())) {
                for (var original:table.rows()) rows.get(table.name(),number(original,"id"));
            } else rows.write(table,fields.get(table.name()));
        }
        EdhrInspections.link(db,tables,rows,target);
        EdhrForms.link(db,rows,target,tables.get(EdhrForms.DEFINITION).rows(),tables.get(EdhrForms.TEMPLATE).rows());
        Map<Long,Long> losses=new HashMap<>();
        graphs.get(0).copySettings(target);
        for (var graph:graphs) {
            graph.production().insertLosses(db,target,actor,losses);
            graph.publish(rows,target,actor);
        }
    }
}
