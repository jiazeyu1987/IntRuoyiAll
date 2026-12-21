package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.dcc.service.file.DccBuiltinWorkflowService;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessCopyCatalog.Scope;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

@Service
@RequiredArgsConstructor
public class BusinessTenantCopyService {
    private final BusinessTenantProvisioner provisioner;
    private final JdbcTemplate db;
    private final MesProRouteSnapshotCanonicalizer canonical;
    private final StringRedisTemplate redis;
    private final FileService files;
    private final DccBuiltinWorkflowService workflows;

    public record Request(@Positive long source, @NotBlank @Size(max=30) String name,
                          @NotEmpty List<@NotNull Scope> scopes,
                          @Pattern(regexp="[A-Za-z0-9_.-]{1,64}") String orderCode,
                          @Pattern(regexp="[A-Za-z0-9_.-]{1,100}") String routeCode, boolean allActiveRoutes,
                          @Pattern(regexp="[a-f0-9-]{36}") String previewId) {
        Set<Scope> selection() {
            require(scopes!=null && !scopes.isEmpty() && scopes.stream().noneMatch(Objects::isNull),"请选择复制范围");
            var selected=EnumSet.copyOf(scopes);
            require(selected.size()==scopes.size() && selected.contains(Scope.ACCOUNTS),"复制范围重复或缺少组织账号");
            if (selected.contains(Scope.EDHR)) {
                if (allActiveRoutes) require(orderCode==null && routeCode==null,"全部启用路线不能同时指定订单或单条路线");
                else require(routeCode!=null && !routeCode.isBlank(),"请选择正式路线");
                require(orderCode==null || !orderCode.isBlank(),"生产订单号不能为空白");
            } else require(!allActiveRoutes && orderCode==null && routeCode==null,"未选择 eDHR 时不能指定订单或路线");
            return selected;
        }
    }
    public record Result(String sourceName, long packageId, String name, int users, int signatures,
                         long orders, long projects, long devices, long documentRoutes, long certificates, long exhibits,
                         int files, int routes, int steps, int inspections, int records, int slots, int crafts,
                         int productBoms, int sopFiles, int formRules, int taskRules, int cellLinks, int repeatGroups,
                         String previewId, Long tenantId) {}

    @Transactional(isolation=Isolation.REPEATABLE_READ,rollbackFor=Exception.class,timeout=7200)
    public Result run(Request request, boolean execute) {
        require(execute==(request.previewId()!=null),"执行必须使用预览凭据");
        var scopes=request.selection();
        var plan=provisioner.inspect(request.source(),request.name(),execute);
        var login=new TenantLoginSettings(db,plan.source(),plan.users());
        var graph=scopes.contains(Scope.EDHR) ? new EdhrPlan(db,canonical,plan.source(),request.orderCode(),request.routeCode(),
                request.allActiveRoutes(),scopes.contains(Scope.DEVICES)) : null;
        var data=new BusinessDataCopy(db,plan.source(),scopes,graph);
        String ticket=execute ? request.previewId() : UUID.randomUUID().toString();
        String key="tenant:business-copy:"+plan.platform()+":"+plan.operator()+":"+ticket;
        String digest=DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(plan.fingerprint(),login.fingerprint,data.fingerprint,
                request.orderCode(),request.routeCode(),request.allActiveRoutes(),graph==null ? null : graph.fingerprint())));
        Long tenantId=null;
        if (!execute) {
            redis.opsForValue().set(key,digest,Duration.ofMinutes(15));
        } else {
            require(digest.equals(redis.opsForValue().getAndDelete(key)),"预览过期、已经使用或来源数据有变，请重新预览");
            var target=provisioner.create(plan);
            login.copy(target.tenant());
            if (scopes.contains(Scope.DOCUMENT_RULES))
                TenantUtils.execute(target.tenant(), () -> workflows.initializeCopiedTenant(target.tenant()));
            data.copy(target,plan.operator(),files,graph);
            tenantId=target.tenant();
        }
        return new Result(plan.sourceName(),plan.packageId(),plan.name(),plan.users(),login.authorizations,
                graph!=null && request.orderCode()!=null && !scopes.contains(Scope.ERP) ? 1 : data.count("mes_pro_work_order"),
                graph!=null && !scopes.contains(Scope.PRODUCTS) ? graph.count("dcc_project_code") : data.count("dcc_project_code"),
                data.count("mes_dv_machinery"),data.count("dcc_category_approval_route"),data.count("dcc_registration_certificate"),
                data.count("showroom_product"),data.fileCount(),graph==null ? 0 : graph.routes(),graph==null ? 0 : graph.count("mes_pro_route_process"),
                graph==null ? 0 : graph.count("mes_qa_inspection_regulation_item"),
                graph==null ? 0 : graph.records(),graph==null ? 0 : graph.slots(),graph==null ? 0 : graph.count(EdhrProduction.CRAFT),
                graph==null ? 0 : graph.count(EdhrRecipe.BOM),data.sopFiles,
                graph==null ? 0 : graph.count(EdhrRules.PERMISSION),graph==null ? 0 : graph.count(EdhrRules.TASK),
                graph==null ? 0 : graph.count(EdhrRules.LINK),graph==null ? 0 : graph.count(EdhrRules.REPEAT),
                execute?null:ticket,tenantId);
    }
}