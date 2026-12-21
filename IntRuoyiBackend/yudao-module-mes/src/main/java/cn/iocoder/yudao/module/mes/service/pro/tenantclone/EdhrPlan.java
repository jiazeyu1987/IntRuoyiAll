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

    EdhrPlan(JdbcTemplate db, MesProRouteSnapshotCanonicalizer canonical,long source,String order,String route,
             boolean allActive, boolean devices) {
        this.db=db;
        this.source=source;
        reports=new EdhrStaticReports(db,source);
        var codes=allActive ? db.queryForList("SELECT code FROM mes_pro_route WHERE tenant_id=? AND deleted=0 AND node_type='FLOW' AND status=0 ORDER BY id",
                String.class,source) : List.of(route);
        require(!codes.isEmpty(),"来源没有启用的正式路线");
        require(!allActive || order==null && route==null,"全部启用路线不能指定单一订单或路线");
        Map<String,List<Table>> grouped=new LinkedHashMap<>();
        for (String code:codes) {
            require(code!=null && !code.isBlank(),"启用的路线缺少编码");
            try {
                var graph=new EdhrSourceGraph(db,canonical,source,order,code,devices,reports);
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
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(graphs.stream().map(EdhrSourceGraph::fingerprint).toList(),reports.evidence())));
    }
    int routes() { return graphs.size(); }
    int records() { return graphs.stream().mapToInt(EdhrSourceGraph::records).sum(); }
    int slots() { return graphs.stream().mapToInt(EdhrSourceGraph::slots).sum(); }
    int count(String name) { return tables.get(name).rows().size(); }
    Map<String,Set<Long>> requiredIds() {
        return tables.values().stream().collect(Collectors.toMap(Table::name,t -> EdhrSourceGraph.refs(t.rows(),"id")));
    }

    void copy(Destination destination,long actor) {
        var rows=new EdhrRowCopy(db,source,destination,actor);
        long target=destination.tenant();
        reports.insert(target,actor);
        for (Table table:tables.values()) {
            if (destination.identities().containsKey(table.name())) {
                for (var original:table.rows()) rows.get(table.name(),number(original,"id"));
            } else rows.write(table,fields.get(table.name()));
        }
        EdhrInspections.link(db,tables,rows,target);
        Set<Long> templates=new HashSet<>();
        Map<Long,Long> losses=new HashMap<>();
        graphs.get(0).copySettings(target);
        for (var graph:graphs) {
            graph.production().insertLosses(db,target,actor,losses);
            graph.publish(rows,target,actor,templates);
        }
    }
}
