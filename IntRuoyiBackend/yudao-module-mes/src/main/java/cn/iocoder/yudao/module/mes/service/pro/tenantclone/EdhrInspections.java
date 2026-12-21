package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.Table;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.in;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.refs;

/** Preserve the exact QA composition frozen in the product version, including retired members.
 * Current common versions are separate references; never replace a frozen member with a newer one. */
final class EdhrInspections {
    static final String QA="mes_qa_inspection_regulation", VERSION=QA+"_version", PROCESS=QA+"_process", ITEM=QA+"_item";
    static final String SET="mes_qa_common_regulation_set", SET_VERSION=SET+"_version", MEMBER=SET_VERSION+"_member",
            BINDING="mes_qa_common_regulation_product_binding";
    private static final String PROJECT="dcc_project_code", PREFIX="QA-COMMON-PROJECT-";
    private final List<Map<String,Object>> regulations=new ArrayList<>(), versions=new ArrayList<>(),
            sets=new ArrayList<>(), setVersions=new ArrayList<>(), members=new ArrayList<>(), bindings;
    private final long project;

    EdhrInspections(EdhrSourceTables source,long project,Map<String,Object> regulation,Map<String,Object> productVersion,
                    Set<Long> machines) {
        this.project=project;
        regulations.add(regulation);
        versions.add(productVersion);
        var snapshot=parse((String)productVersion.get("snapshot_json"));
        var frozen=new ArrayList<Long>();
        if (snapshot.hasNonNull("commonRegulationVersionIds")) {
            var ids=snapshot.get("commonRegulationVersionIds");
            require(ids.isArray(),"通用规程版本必须是编号数组");
            ids.forEach(n -> frozen.add(positive(n)));
        }
        bindings=source.find(BINDING,"product_dcc_project_code_id=? AND binding_status='ENABLED'",project);
        require(bindings.size()==(frozen.isEmpty()?0:1),"项目通用规程绑定与正式快照不一致");
        if (bindings.isEmpty()) return;
        var binding=bindings.get(0);
        require("COMMON_PACKAGING".equals(binding.get("scope_code")),"项目含未支持的通用规程范围");
        require(number(binding,"regulation_version_id")==frozen.get(0),"通用规程首个版本与项目绑定不一致");
        if (binding.get("common_regulation_set_version_id")==null) {
            require(binding.get("common_regulation_set_id")==null && frozen.size()==1,"单版本通用规程绑定不完整");
        } else {
            long setId=number(binding,"common_regulation_set_id"), version=number(binding,"common_regulation_set_version_id");
            var set=source.one(SET,"id=? AND set_status='ENABLED'",setId);
            require(number(set,"current_version_id")==version,"通用规程组合绑定不是当前发布版本");
            String code=(String)set.get("set_code");
            require(code!=null && (!code.startsWith(PREFIX) || code.equals(PREFIX+project)),"通用规程组合引用了其他项目");
            sets.add(set);
            setVersions.add(source.one(SET_VERSION,"id=? AND set_id=? AND lifecycle_status='PUBLISHED'",version,setId));
            members.addAll(source.find(MEMBER,"set_version_id=?",version));
            members.sort(Comparator.<Map<String,Object>>comparingLong(m -> number(m,"sort")).thenComparingLong(m -> number(m,"id")));
            require(frozen.equals(members.stream().map(m -> number(m,"regulation_version_id")).toList()),"通用规程组合成员或顺序与正式快照不一致");
        }
        Set<Long> seen=new HashSet<>();
        for (int i=0;i<frozen.size();i++) {
            var member=members.isEmpty()?binding:members.get(i);
            long id=number(member,"regulation_id"), version=frozen.get(i);
            require(seen.add(id) && (i!=0 || id==number(binding,"regulation_id")),"通用规程重复或首个规程不匹配");
            var common=source.one(QA,"id=? AND owner_module='MES_QA_COMMON'",id);
            regulations.add(common);
            long current=number(common,"current_version_id");
            for (long selected:current==version?List.of(version):List.of(version,current)) {
                var row=source.one(VERSION,"id=? AND regulation_id=? AND lifecycle_status=?",selected,id,
                        selected==current?"PUBLISHED":"RETIRED");
                var body=parse((String)row.get("snapshot_json"));
                require(!body.hasNonNull("regulationId") || id(body,"regulationId")==id,"通用规程快照编号不匹配");
                require(!body.hasNonNull("commonRegulationVersionIds") || body.get("commonRegulationVersionIds").isArray()
                        && body.get("commonRegulationVersionIds").isEmpty(),"通用规程不允许嵌套其他规程");
                collectMachines(body,machines);
                versions.add(row);
            }
        }
    }

    Set<Long> versionIds() { return refs(versions,"id"); }

    void collect(EdhrSourceTables source) {
        source.add(QA,regulations,Map.of("dcc_project_code_id",PROJECT,"product_id","mdm_product","route_id","mes_pro_route",
                "route_version_id","mes_pro_route_version","route_process_id","mes_pro_route_process","process_id","mes_pro_process"),"current_version_id");
        source.add(VERSION,versions,Map.of("regulation_id",QA));
        String filter="regulation_version_id IN "+in(versionIds());
        var processes=source.find(PROCESS,filter);
        source.add(PROCESS,processes,Map.of("regulation_version_id",VERSION));
        var checks=source.find(ITEM,filter);
        require(refs(checks,"regulation_version_id").equals(versionIds()),"QA 存在未配置检验项目的版本");
        Map<Long,Long> owners=new HashMap<>();
        for (var process:processes) owners.put(number(process,"id"),number(process,"regulation_version_id"));
        for (var check:checks) if (check.get("qa_process_id")!=null)
            require(Objects.equals(owners.get(number(check,"qa_process_id")),number(check,"regulation_version_id")),"QA 检验项目与工序不属于同一版本");
        source.add(ITEM,checks,Map.of("regulation_version_id",VERSION,"qa_process_id",PROCESS));
        source.add(new Table(SET,sets,Map.of(),Set.of("current_version_id"),Set.of("set_code"),(row,ids) -> {
            String code=(String)row.get("set_code");
            return Map.of("set_code",code.equals(PREFIX+project)?PREFIX+ids.get(PROJECT,project):code);
        }));
        source.add(SET_VERSION,setVersions,Map.of("set_id",SET));
        source.add(MEMBER,members,Map.of("set_version_id",SET_VERSION,"regulation_id",QA,"regulation_version_id",VERSION));
        source.add(BINDING,bindings,Map.of("product_dcc_project_code_id",PROJECT,"dcc_project_code_id",PROJECT,
                "product_id","mdm_product","common_regulation_set_id",SET,"common_regulation_set_version_id",SET_VERSION,
                "regulation_id",QA,"regulation_version_id",VERSION),"idempotency_key");
    }

    static void validate(List<Table> tables,Ids ids) {
        for (Table table:tables) if (VERSION.equals(table.name()))
            for (var row:table.rows()) qa(parse((String)row.get("snapshot_json")),ids);
    }

    // Resolve cycles only once after all routes have been merged and every target ID exists.
    static void link(JdbcTemplate db,Map<String,Table> tables,Ids ids,long target) {
        for (var row:tables.get(VERSION).rows()) {
            String json=qa(parse((String)row.get("snapshot_json")),ids);
            require(db.update("UPDATE mes_qa_inspection_regulation_version SET snapshot_json=? WHERE tenant_id=? AND id=? AND regulation_id=?",
                    json,target,ids.get(VERSION,number(row,"id")),ids.get(QA,number(row,"regulation_id")))==1,"QA 正式快照写入失败");
        }
        for (String table:List.of(QA,SET)) {
            String type=table.equals(QA)?VERSION:SET_VERSION;
            for (var row:tables.get(table).rows())
                require(db.update("UPDATE "+table+" SET current_version_id=? WHERE tenant_id=? AND id=? AND current_version_id IS NULL",
                        ids.get(type,number(row,"current_version_id")),target,ids.get(table,number(row,"id")))==1,"QA 当前版本写入失败："+table);
        }
    }
}
