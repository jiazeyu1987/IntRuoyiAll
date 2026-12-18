package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.model.BusinessApprovalContext;
import cn.iocoder.yudao.module.bpm.businessapproval.model.BusinessApprovalPolicyMode;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalOrchestrator;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalPolicyResolveService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductMigrationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProBatchChangeApprovalExecutor;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationPlan.Side;
import com.alibaba.fastjson.JSON;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationApproval.*;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class MesProRouteProductMigrationService {
    private final MesProRouteProductMigrationMapper migrations;
    private final MesProRouteMapper routes;
    private final MesProRouteVersionMapper versions;
    private final MesProRouteProductMapper products;
    private final MesProRouteProductBomMapper boms;
    private final MesMdItemMapper items;
    private final MesProRouteSnapshotCanonicalizer canonicalizer;
    private final MesProCraftService crafts;
    private final DccProjectAccessService projects;
    private final ObjectProvider<BusinessApprovalOrchestrator> approvals;
    private final BusinessApprovalPolicyResolveService policies;

    public record Preview(Long itemId, String itemCode, String specification, Long sourceRouteId, String sourceLabel,
                          Long sourceVersionId, Long targetRouteId, String targetLabel, Long targetVersionId,
                          int bomCount, String fingerprint) {}

    public Preview preview(Long itemId, Long source, Long target) {
        return describe(inspect(itemId, source, target, null, List.of(requireActor())));
    }

    private Preview describe(MesProRouteProductMigrationPlan plan) {
        Long itemId = plan.item().getId();
        Long source = plan.source().active().getRouteId();
        Long target = plan.target().active().getRouteId();
        return new Preview(itemId, plan.item().getCode(), plan.item().getSpecification(), source, plan.source().label(),
                plan.source().active().getId(), target, plan.target().label(), plan.target().active().getId(),
                plan.bomCount(), plan.fingerprint());
    }

    public Long create(Long itemId, Long source, Long target, String fingerprint, String reason) {
        crafts.lockCatalog();
        var plan = inspect(itemId, source, target, null, List.of(requireActor()));
        Preview preview = describe(plan);
        if (!preview.fingerprint().equals(fingerprint)) throw invalidParamException("预览已过期，请重新检查迁移影响");
        var draft = new MesProRouteProductMigrationDO();
        draft.setItemId(itemId);
        draft.setSourceProjectId(plan.source().binding().getDccProjectCodeId());
        draft.setTargetProjectId(plan.target().binding().getDccProjectCodeId());
        draft.setItemCode(preview.itemCode());
        draft.setSpecification(preview.specification());
        draft.setSourceRouteId(source);
        draft.setSourceLabel(preview.sourceLabel());
        draft.setSourceVersionId(preview.sourceVersionId());
        draft.setTargetRouteId(target);
        draft.setTargetLabel(preview.targetLabel());
        draft.setTargetVersionId(preview.targetVersionId());
        draft.setBomCount(preview.bomCount());
        draft.setFingerprint(fingerprint);
        draft.setReason(reason.trim());
        draft.setStatus("DRAFT");
        if (migrations.insert(draft) != 1 || draft.getId() == null) throw invalidParamException("迁移草稿未保存");
        return draft.getId();
    }

    @Transactional(readOnly = true)
    public List<MesProRouteProductMigrationDO> history(Long routeId) {
        var readable = new HashSet<>(projects.listReadableProjectIds(requireActor()));
        return migrations.history(routeId).stream().filter(row -> readable.contains(row.getSourceProjectId())
                && readable.contains(row.getTargetProjectId())).toList();
    }

    // 撤回/驳回不发布任何配置，按原单两端项目鉴权，避免项目改绑后旧单无法结束。
    void requireDraftProjects(MesProRouteProductMigrationDO draft, Long actor) {
        projects.assertProjectEditorOrOwner(actor, draft.getSourceProjectId());
        projects.assertProjectEditorOrOwner(actor, draft.getTargetProjectId());
    }

    public void cancel(Long id) {
        var draft = lock(id, "DRAFT");
        Long actor = requireActor();
        requireDraftProjects(draft, actor);
        draft.setDecisionBy(actor);
        save(draft, "CANCELLED");
    }

    public void submit(Long id) {
        var draft = lock(id, "DRAFT");
        Long user = requireActor();
        requireDraftProjects(draft, user);
        String summary = "产品 " + draft.getItemCode() + "（" + draft.getSpecification() + "），"
                + draft.getSourceLabel() + " → " + draft.getTargetLabel() + "，BOM " + draft.getBomCount()
                + " 行。原因：" + draft.getReason();
        // 使用既有整批审批任务展示和人员配置；生效执行器只接受本迁移单，不接受直发策略。
        var context = BusinessApprovalContext.builder().tenantId(TenantContextHolder.getRequiredTenantId())
                .systemCode("MES").dataDomain("MES").objectType(OBJECT_TYPE).objectState("DRAFT")
                .objectId(id.toString()).objectVersion(draft.getFingerprint()).actionCode("PUBLISH")
                .reason(draft.getReason()).applicantUserId(user)
                .variables(Map.of("businessType", MesProBatchChangeApprovalExecutor.CODE,
                        "changeId", "产品迁移-" + id, "affectedRouteCount", 2, "changeReason", summary)).build();
        var policy = policies.resolve(context);
        if (policy.getMode() != BusinessApprovalPolicyMode.BPM_REQUIRED || !CODE.equals(policy.getEffectExecutorCode())
                || !PROCESS.equals(policy.getProcessDefinitionKey())) throw invalidParamException("产品迁移必须使用工艺路线整批审批流程");
        var request = approvals.getObject().submit(context);
        var pending = migrations.lock(id);
        if (!"PENDING".equals(pending.getStatus()) || !Objects.equals(request.getRequestId(), pending.getApprovalRequestId())) {
            throw invalidParamException("整单审批未成功关联，迁移未提交");
        }
    }

    MesProRouteProductMigrationDO lock(Long id, String status) {
        crafts.lockCatalog();
        var row = migrations.lock(id);
        if (row == null || !status.equals(row.getStatus())) throw invalidParamException("迁移单不存在或状态已变化，请刷新后重试");
        return row;
    }

    void save(MesProRouteProductMigrationDO row, String status) {
        row.setStatus(status);
        if (migrations.updateById(row) != 1) throw invalidParamException("产品迁移状态保存失败");
    }

    MesProRouteProductMigrationPlan verify(MesProRouteProductMigrationDO draft, List<Long> actors) {
        var plan = inspect(draft.getItemId(), draft.getSourceRouteId(), draft.getTargetRouteId(), draft.getId(), actors);
        if (!plan.fingerprint().equals(draft.getFingerprint())
                || !plan.source().binding().getDccProjectCodeId().equals(draft.getSourceProjectId())
                || !plan.target().binding().getDccProjectCodeId().equals(draft.getTargetProjectId())
                || !plan.source().active().getId().equals(draft.getSourceVersionId())
                || !plan.target().active().getId().equals(draft.getTargetVersionId())) {
            throw invalidParamException("路线版本、所属项目、产品型号或 BOM 已变化，请作废后重新预览");
        }
        return plan;
    }

    private MesProRouteProductMigrationPlan inspect(Long itemId, Long source, Long target, Long self, List<Long> actors) {
        if (actors.isEmpty()) throw invalidParamException("缺少迁移操作人");
        if (source.equals(target)) throw invalidParamException("来源和目标不能是同一条路线");
        // 统一锁顺序，反向迁移也不反向取锁。预览、保存、送审和审批通过都使用同一套校验。
        Side first = load(Math.min(source, target), actors);
        Side second = load(Math.max(source, target), actors);
        var item = items.selectByIdForUpdate(itemId);
        if (migrations.lockConflicts(itemId, source, target).stream().anyMatch(id -> !id.equals(self))) {
            throw invalidParamException("产品或路线已有未结束迁移单，请先处理原单");
        }
        var owners = products.selectListByItemId(itemId);
        if (owners.size() != 1 || !source.equals(owners.get(0).getRouteId())) {
            throw invalidParamException("来源路线不是该产品唯一的正式归属");
        }
        for (String ids : products.selectOtherRouteVersionItemIds(source)) {
            if (ids != null && JSON.parseArray(ids, Long.class).contains(itemId)) {
                throw invalidParamException("其他路线的正式或候选版本已包含该产品");
            }
        }
        if (migrations.lockWorkOrder(itemId) != null) throw invalidParamException("该产品仍有未完成生产工单");
        if (migrations.lockActiveOrder(itemId) != null) throw invalidParamException("该产品仍有活跃订单或升版中的订单");
        if (migrations.lockSchedule(itemId) != null) throw invalidParamException("该产品仍有未结束排产工单");
        if (migrations.lockBatch(itemId) != null) throw invalidParamException("该产品仍有未结束批次执行");
        var master = migrations.lockEnabledBom(itemId);
        for (var row : master) {
            var material = items.selectByIdForUpdate(row.getBomItemId());
            if (material == null || !Integer.valueOf(0).equals(material.getStatus())) {
                throw invalidParamException("产品 BOM 引用了缺失或停用的物料：" + row.getBomItemId());
            }
        }
        return source < target ? MesProRouteProductMigrationPlan.move(first, second, item, master)
                : MesProRouteProductMigrationPlan.move(second, first, item, master);
    }

    private Side load(Long routeId, List<Long> actors) {
        var route = routes.selectByIdForUpdate(routeId);
        if (route == null || !"FLOW".equals(route.getNodeType()) || !Integer.valueOf(0).equals(route.getStatus())) {
            throw invalidParamException("迁移两端必须都是已启用的实际工艺流程");
        }
        var binding = migrations.lockProjectBinding(routeId);
        if (binding == null) throw invalidParamException(route.getName() + " 未绑定启用的项目");
        for (Long actor : actors) projects.assertProjectEditorOrOwner(actor, binding.getDccProjectCodeId());
        var active = versions.selectActiveByRouteIdForUpdate(routeId);
        if (active == null || migrations.lockOpenVersion(routeId) != null) {
            throw invalidParamException(route.getName() + " 没有正式版本，或已有草稿、审批中、待发布版本");
        }
        String json = active.getRouteSnapshotJson();
        String problem = MesProRouteVersionSnapshotValidator.configSnapshotProblem(json);
        if (problem != null) throw invalidParamException(route.getName() + " 正式版本不完整：" + problem);
        if (!canonicalizer.sha256(json).equals(active.getRouteSnapshotSha256())) throw invalidParamException("正式版本校验值不一致");
        MesRouteOutputFactors.requireForPublish(json);
        MesProRouteVersionSnapshotValidator.requireProductionLeaderAssignments(json);
        String label = route.getCode() + " / " + route.getName() + " · " + active.getVersionNo();
        Side side = Side.read(active, label, binding, products.selectListByRouteId(routeId), boms.selectList(routeId, null, null));
        if (!Objects.equals(route.getCode(), side.root().getString("routeCode"))
                || !Objects.equals(route.getName(), side.root().getString("routeName"))
                || !Objects.equals(route.getStatus(), side.root().getInteger("status"))) {
            throw invalidParamException(label + " 路线资料与正式版本不一致，请先核对并发布");
        }
        return side;
    }

    private Long requireActor() {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null || actor <= 0) throw invalidParamException("缺少迁移操作人");
        return actor;
    }
}
