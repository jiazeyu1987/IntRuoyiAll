package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.model.BusinessApprovalContext;
import cn.iocoder.yudao.module.bpm.businessapproval.model.BusinessApprovalPolicyMode;
import cn.iocoder.yudao.module.bpm.businessapproval.model.BusinessApprovalRequestStatus;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalOrchestrator;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalPolicyResolveService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductMigrationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProBatchChangeApprovalExecutor;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationPlan.Side;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
    private final MesMigrationSnapshotCheck snapshots;

    public record Preview(Long itemId, String itemCode, String specification, Long sourceRouteId, String sourceLabel,
                          Long sourceVersionId, Long targetRouteId, String targetLabel, Long targetVersionId,
                          int bomCount, String fingerprint, String warning) {}

    public Preview preview(Long itemId, Long source, Long target) {
        return preview(itemId, source, target, false);
    }

    public Preview preview(Long itemId, Long source, Long target, boolean futureOnly) {
        return describe(inspect(itemId, source, target, null, List.of(requireActor()), futureOnly));
    }

    private Preview describe(MesProRouteProductMigrationPlan plan) {
        Long itemId = plan.item().getId();
        Long source = plan.source().active().getRouteId();
        Long target = plan.target().active().getRouteId();
        return new Preview(itemId, plan.item().getCode(), plan.item().getSpecification(), source, plan.source().label(),
                plan.source().active().getId(), target, plan.target().label(), plan.target().active().getId(),
                plan.bomCount(), plan.fingerprint(), plan.warning());
    }

    public Long create(Long itemId, Long source, Long target, String fingerprint, String reason) {
        return create(itemId, source, target, fingerprint, reason, false);
    }

    public Long create(Long itemId, Long source, Long target, String fingerprint, String reason, boolean futureOnly) {
        crafts.lockCatalog();
        var plan = inspect(itemId, source, target, null, List.of(requireActor()), futureOnly);
        Preview preview = describe(plan);
        if (!preview.fingerprint().equals(fingerprint)) throw invalidParamException("预览已过期，请重新检查迁移影响");
        return insert(plan, fingerprint, reason, null, futureOnly).getId();
    }

    private MesProRouteProductMigrationDO insert(MesProRouteProductMigrationPlan plan, String fingerprint,
                                                 String reason, Long correctionId, boolean futureOnly) {
        Preview preview = describe(plan);
        var draft = new MesProRouteProductMigrationDO();
        draft.setCorrectionId(correctionId);
        draft.setFutureOnly(futureOnly);
        draft.setItemId(preview.itemId());
        draft.setSourceProjectId(plan.source().binding().getDccProjectCodeId());
        draft.setTargetProjectId(plan.target().binding().getDccProjectCodeId());
        draft.setItemCode(preview.itemCode());
        draft.setSpecification(preview.specification());
        draft.setSourceRouteId(preview.sourceRouteId());
        draft.setSourceLabel(preview.sourceLabel());
        draft.setSourceVersionId(preview.sourceVersionId());
        draft.setTargetRouteId(preview.targetRouteId());
        draft.setTargetLabel(preview.targetLabel());
        draft.setTargetVersionId(preview.targetVersionId());
        draft.setBomCount(preview.bomCount());
        draft.setFingerprint(fingerprint);
        draft.setReason(reason.trim());
        draft.setStatus("DRAFT");
        if (migrations.insert(draft) != 1 || draft.getId() == null) throw invalidParamException("迁移草稿未保存");
        return draft;
    }

    @Transactional(readOnly = true)
    public List<MesProRouteProductMigrationDO> history(Long routeId) {
        var readable = new HashSet<>(projects.listReadableProjectIds(requireActor()));
        var result = new ArrayList<MesProRouteProductMigrationDO>();
        var seen = new HashSet<Long>();
        for (var row : migrations.history(routeId)) {
            if (row.getCorrectionId() != null && !seen.add(row.getCorrectionId())) continue;
            var rows = row.getCorrectionId() == null ? List.of(row) : migrations.correction(row.getCorrectionId());
            if (rows.stream().allMatch(r -> readable.contains(r.getSourceProjectId())
                    && readable.contains(r.getTargetProjectId()))) result.addAll(rows);
        }
        return result;
    }

    // 撤回/驳回不发布任何配置，按原单两端项目鉴权，避免项目改绑后旧单无法结束。
    void requireDraftProjects(MesProRouteProductMigrationDO draft, Long actor) {
        projects.assertProjectEditorOrOwner(actor, draft.getSourceProjectId());
        projects.assertProjectEditorOrOwner(actor, draft.getTargetProjectId());
    }

    public void cancel(Long id) {
        var draft = lock(id, "DRAFT");
        Long actor = requireActor();
        for (var row : members(draft)) {
            requireDraftProjects(row, actor);
            row.setDecisionBy(actor);
            save(row, "CANCELLED");
        }
    }

    public String submit(Long id) {
        var draft = lock(id, "DRAFT");
        Long user = requireActor();
        var rows = members(draft);
        rows.forEach(row -> requireDraftProjects(row, user));
        int routeCount = 1 + (int) rows.stream().map(MesProRouteProductMigrationDO::getTargetRouteId).distinct().count();
        String summary = draft.getCorrectionId() != null
                ? "无 BOM 归属纠正 #" + id + "，共 " + rows.size() + " 项，从 " + draft.getSourceLabel()
                    + " 迁至 " + String.join("、", rows.stream().map(MesProRouteProductMigrationDO::getTargetLabel).distinct().toList())
                    + (draft.isFutureOnly() ? "。保留活跃订单原工艺，后续入池使用新工艺" : "")
                    + "。请在产品迁移单核对整批明细。原因：" + draft.getReason()
                : "产品 " + draft.getItemCode() + "（" + draft.getSpecification() + "），"
                + draft.getSourceLabel() + " → " + draft.getTargetLabel() + "，BOM " + draft.getBomCount()
                + " 行" + (draft.isFutureOnly() ? "。保留活跃订单原工艺，后续入池使用新工艺" : "") + "。原因：" + draft.getReason();
        var context = BusinessApprovalContext.builder().tenantId(TenantContextHolder.getRequiredTenantId())
                .systemCode("MES").dataDomain("MES").objectType(OBJECT_TYPE).objectState("DRAFT")
                .objectId(id.toString()).objectVersion(draft.getFingerprint()).actionCode("PUBLISH")
                .reason(draft.getReason()).applicantUserId(user)
                .variables(Map.of("businessType", MesProBatchChangeApprovalExecutor.CODE,
                        "changeId", "产品迁移-" + id, "affectedRouteCount", routeCount, "changeReason", summary)).build();
        var policy = policies.resolve(context);
        boolean direct = policy.getMode() == BusinessApprovalPolicyMode.DIRECT;
        if (!CODE.equals(policy.getEffectExecutorCode()) || (!direct && (policy.getMode() != BusinessApprovalPolicyMode.BPM_REQUIRED
                || !PROCESS.equals(policy.getProcessDefinitionKey())))) {
            throw invalidParamException("产品迁移发布策略无效");
        }
        var request = approvals.getObject().submit(context);
        var result = migrations.lock(id);
        if (result == null || request.getRequestId() == null || !request.getRequestId().equals(result.getApprovalRequestId())
                || request.getPolicyMode() != policy.getMode() || !Objects.equals(request.getPolicyId(), policy.getPolicyId())
                || request.getStatus() != (direct ? BusinessApprovalRequestStatus.DIRECT_EXECUTED : BusinessApprovalRequestStatus.PENDING_BPM)
                || !(direct ? "APPLIED" : "PENDING").equals(result.getStatus())) {
            throw invalidParamException("产品迁移发布结果与策略不一致，请刷新后重试");
        }
        return result.getStatus();
    }

    MesProRouteProductMigrationDO lock(Long id, String status) {
        crafts.lockCatalog();
        var row = migrations.lock(id);
        if (row == null || !status.equals(row.getStatus())) throw invalidParamException("迁移单不存在或状态已变化，请刷新后重试");
        if (row.getCorrectionId() != null && !id.equals(row.getCorrectionId())) {
            throw invalidParamException("不能单独操作纠正明细，请操作整单");
        }
        return row;
    }

    List<MesProRouteProductMigrationDO> members(MesProRouteProductMigrationDO head) {
        if (head.getCorrectionId() == null) return List.of(head);
        var rows = new ArrayList<>(migrations.lockCorrection(head.getId()));
        if (rows.isEmpty() || !head.getId().equals(rows.get(0).getId())) throw invalidParamException("纠正单首行缺失");
        rows.set(0, head);
        for (var row : rows) {
            if (!head.getId().equals(row.getCorrectionId()) || !head.getStatus().equals(row.getStatus())
                    || head.isFutureOnly() != row.isFutureOnly()
                    || !head.getSourceRouteId().equals(row.getSourceRouteId()) || !head.getReason().equals(row.getReason())
                    || !head.getFingerprint().equals(row.getFingerprint()) || !Objects.equals(head.getApplicantId(), row.getApplicantId())
                    || !Objects.equals(head.getProcessInstanceId(), row.getProcessInstanceId())
                    || (row != head && row.getApprovalRequestId() != null) || !Integer.valueOf(0).equals(row.getBomCount())) {
                throw invalidParamException("批量纠正单明细或审批状态不一致");
            }
        }
        return rows;
    }

    void save(MesProRouteProductMigrationDO row, String status) {
        row.setStatus(status);
        if (migrations.updateById(row) != 1) throw invalidParamException("产品迁移状态保存失败");
    }

    MesProRouteProductMigrationPlan verify(MesProRouteProductMigrationDO draft, List<Long> actors) {
        var plan = inspect(draft.getItemId(), draft.getSourceRouteId(), draft.getTargetRouteId(), draft.getId(), actors, draft.isFutureOnly());
        if (!plan.fingerprint().equals(draft.getFingerprint())
                || !plan.source().binding().getDccProjectCodeId().equals(draft.getSourceProjectId())
                || !plan.target().binding().getDccProjectCodeId().equals(draft.getTargetProjectId())
                || !plan.source().active().getId().equals(draft.getSourceVersionId())
                || !plan.target().active().getId().equals(draft.getTargetVersionId())) {
            throw invalidParamException("路线版本、所属项目、产品型号或 BOM 已变化，请作废后重新预览");
        }
        return plan;
    }

    private MesProRouteProductMigrationPlan inspect(Long itemId, Long source, Long target, Long self, List<Long> actors, boolean futureOnly) {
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
        if (futureOnly) {
            requireNoBom(itemId);
            var preservation = eligibleOrders(itemId, source);
            var plan = MesProRouteProductMigrationPlan.correctWithoutBom(source < target ? first : second,
                    source < target ? second : first, item);
            return preservation.describe(plan, true);
        }
        if (migrations.lockWorkOrder(itemId) != null) throw invalidParamException("该产品仍有未完成生产工单");
        requireIdle(itemId);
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

    private void requireNoBom(Long id) {
        if (migrations.lockAnyMasterBom(id) != null || migrations.lockAnyProcessBom(id) != null) {
            throw invalidParamException("存在产品或工序 BOM，不能只纠正归属");
        }
    }

    private void requireIdle(Long itemId) {
        if (migrations.lockActiveOrder(itemId) != null) throw invalidParamException("该产品仍有活跃订单或升版中的订单");
        if (migrations.lockSchedule(itemId) != null) throw invalidParamException("该产品仍有未结束排产工单");
        if (migrations.lockBatch(itemId) != null) throw invalidParamException("该产品仍有未结束批次执行");
    }

    public record CorrectionLine(@NotBlank @Size(max = 255) String itemCode,
                                 @NotBlank @Size(max = 255) String sourceCode,
                                 @NotBlank @Size(max = 255) String targetCode) {}
    public record Check(String itemCode, String targetCode, String specification, String problem, String warning) {}
    public record CorrectionPreview(String sourceLabel, List<Check> checks, String fingerprint) {}
    private record Selection(Long itemId, String code, Long targetId, String targetCode) {}
    private record Batch(CorrectionPreview preview, List<MesProRouteProductMigrationPlan> plans) {}

    public CorrectionPreview previewCorrection(Long source, List<CorrectionLine> lines) {
        return previewCorrection(source, lines, false);
    }

    public CorrectionPreview previewCorrection(Long source, List<CorrectionLine> lines, boolean futureOnly) {
        return inspectCorrection(source, lines, futureOnly).preview();
    }

    public Long createCorrection(Long source, List<CorrectionLine> lines, String fingerprint, String reason) {
        return createCorrection(source, lines, fingerprint, reason, false);
    }

    public Long createCorrection(Long source, List<CorrectionLine> lines, String fingerprint, String reason, boolean futureOnly) {
        crafts.lockCatalog();
        var batch = inspectCorrection(source, lines, futureOnly);
        if (fingerprint == null || !fingerprint.equals(batch.preview().fingerprint())) {
            throw invalidParamException("纠正清单存在阻塞或预览已过期，请重新检查");
        }
        Long head = null;
        for (var plan : batch.plans()) {
            var row = insert(plan, fingerprint, reason, head, futureOnly);
            if (head == null) {
                head = row.getId();
                row.setCorrectionId(head);
                save(row, "DRAFT");
            }
        }
        return head;
    }

    private Batch inspectCorrection(Long source, List<CorrectionLine> lines, boolean futureOnly) {
        Long actor = requireActor();
        if (lines == null || lines.isEmpty() || lines.size() > 100) throw invalidParamException("每批须包含 1 至 100 项");
        var targets = new HashMap<String, Long>();
        var selections = new ArrayList<Selection>();
        String sourceCode = lines.get(0).sourceCode();
        for (var line : lines) {
            if (!sourceCode.equals(line.sourceCode())) throw invalidParamException("整批必须来自同一条正式流程");
            Long target = targets.computeIfAbsent(line.targetCode(), code -> {
                var route = routes.selectByCode(code);
                if (route == null || !code.equals(route.getCode())) throw invalidParamException("找不到目标流程：" + code);
                return route.getId();
            });
            var item = items.selectByCode(line.itemCode());
            if (item == null || !line.itemCode().equals(item.getCode())) throw invalidParamException("找不到物料：" + line.itemCode());
            selections.add(new Selection(item.getId(), line.itemCode(), target, line.targetCode()));
        }
        return check(source, sourceCode, selections, Set.of(), List.of(actor), futureOnly);
    }

    // 同批共享每条路线的一份工作快照，最终每条路线只生成一个新版本。
    private Batch check(Long source, String sourceCode, List<Selection> selections, Set<Long> self, List<Long> actors, boolean futureOnly) {
        var routeIds = new TreeSet<Long>();
        var itemIds = new HashSet<Long>();
        routeIds.add(source);
        for (var selection : selections) {
            if (!itemIds.add(selection.itemId())) throw invalidParamException("清单物料重复：" + selection.code());
            if (source.equals(selection.targetId())) throw invalidParamException("目标与来源相同：" + selection.code());
            routeIds.add(selection.targetId());
        }
        Map<Long, Side> sides = new HashMap<>();
        for (Long id : routeIds) sides.put(id, load(id, actors));
        Side from = sides.get(source);
        if (sourceCode != null && !sourceCode.equals(from.root().getString("routeCode"))) {
            throw invalidParamException("清单来源与当前流程不符");
        }
        var occupied = new HashSet<Long>();
        for (String ids : products.selectOtherRouteVersionItemIds(source)) {
            if (ids != null) occupied.addAll(JSON.parseArray(ids, Long.class));
        }
        var plans = new ArrayList<MesProRouteProductMigrationPlan>();
        var checks = new ArrayList<Check>();
        for (var line : selections) {
            Long id = line.itemId();
            Side target = sides.get(line.targetId());
            String code = target.root().getString("routeCode");
            var item = items.selectByIdForUpdate(id);
            if (item == null || !line.code().equals(item.getCode()) || (line.targetCode() != null && !line.targetCode().equals(code))) {
                throw invalidParamException("物料或目标流程编码已变化：" + line.code());
            }
            String problem = null;
            String warning = null;
            try {
                if (migrations.lockConflicts(id, source, line.targetId()).stream().anyMatch(other -> !self.contains(other))) {
                    throw invalidParamException("产品或流程已有未结束迁移单");
                }
                var owners = products.selectListByItemId(id);
                if (owners.size() != 1 || !source.equals(owners.get(0).getRouteId()) || occupied.contains(id)) {
                    throw invalidParamException("来源不是唯一正式归属，或其他流程版本已占用");
                }
                requireNoBom(id);
                Preservation preservation = null;
                if (futureOnly) {
                    preservation = eligibleOrders(id, source);
                } else {
                    requireIdle(id);
                    if (migrations.lockStartedWorkOrder(id) != null) throw invalidParamException("未结束工单已有生产、排产、放行记录或状态异常");
                }
                var plan = MesProRouteProductMigrationPlan.correctWithoutBom(from, target, item);
                if (preservation != null) plan = preservation.describe(plan, false);
                warning = plan.warning();
                plans.add(plan);
            } catch (ServiceException blocked) {
                if (!self.isEmpty()) throw invalidParamException(line.code() + "：" + blocked.getMessage());
                problem = blocked.getMessage();
            }
            checks.add(new Check(line.code(), code, item.getSpecification(), problem, warning));
        }
        String fingerprint = checks.size() == plans.size() ? DigestUtil.sha256Hex((futureOnly ? "KEEP_ACTIVE_BATCH:" : "CORRECTION:") +
                String.join(":", plans.stream().map(MesProRouteProductMigrationPlan::fingerprint).toList())) : null;
        return new Batch(new CorrectionPreview(from.label(), checks, fingerprint), plans);
    }

    private record Preservation(List<MesProRouteProductMigrationMapper.OrderRoute> orders,
                                Map<Long, List<String>> unmetered) {
        MesProRouteProductMigrationPlan describe(MesProRouteProductMigrationPlan plan, boolean single) {
            String fingerprint = single ? DigestUtil.sha256Hex("KEEP_ACTIVE_SINGLE:" + plan.fingerprint()) : plan.fingerprint();
            String warning = null;
            if (!unmetered.isEmpty()) {
                // 从预检到发布，任何新增或改变的历史计量异常都必须重新提示，不能沿用旧预览。
                fingerprint = DigestUtil.sha256Hex(fingerprint + ":UNMETERED:" + unmetered);
                warning = unmetered.size() + " 张旧单的原工艺和冻结记录都未配置输出系数。只切换后续订单，旧单不补系数，仍可能无法查看或报工。";
            }
            return new MesProRouteProductMigrationPlan(plan.source(), plan.target(), plan.item(), 0, fingerprint, warning);
        }
    }

    private Preservation eligibleOrders(Long item, Long route) {
        var orders = migrations.lockMigrationOrders(item);
        var schedule = migrations.lockUnmatchedSchedule(item, route);
        if (schedule != null) {
            throw invalidParamException("排产工单 {}（{}），生产订单 {}：{}。排产版本编号 {}，活跃版本编号 {}，不能迁移",
                    schedule.id(), Objects.toString(schedule.scheduleCode(), "编号缺失"),
                    Objects.toString(schedule.workOrderCode(), "编号缺失"), schedule.reason(),
                    Objects.toString(schedule.scheduledVersion(), "缺失"), Objects.toString(schedule.activeVersion(), "无"));
        }
        Long batch = migrations.lockUnmatchedBatch(item);
        if (batch != null) {
            throw invalidParamException("执行批次 {} 与活跃订单的产品、工艺或版本不一致，不能迁移", batch);
        }
        Set<Long> seen = new HashSet<>();
        Map<Long, List<String>> unmetered = new TreeMap<>();
        for (var order : orders) {
            if (!Integer.valueOf(1).equals(order.valid()) || order.activeId() == null || order.versionId() == null
                    || order.routeId() == null || !seen.add(order.workOrderId())
                    || (!Integer.valueOf(1).equals(order.pinned()) && !route.equals(order.routeId()))) {
                throw invalidParamException("工单 {} 缺少唯一活跃订单、正在升版或原工艺冲突，不能迁移", order.workOrderId());
            }
            var missing = snapshots.requirePreservable(item, order);
            if (!missing.isEmpty()) unmetered.put(order.workOrderId(), missing);
        }
        // 重复迁移也要检查已保留的版本，但绝不覆盖它。
        return new Preservation(orders.stream().filter(order -> Integer.valueOf(0).equals(order.pinned())).toList(), unmetered);
    }

    // 以生效事务为界，审批期间新入池的也要保留；没有入池的普通工单不固定工艺。
    void preserveOrders(List<MesProRouteProductMigrationDO> rows) {
        for (var row : rows) {
            if (!row.isFutureOnly()) continue;
            if (!Integer.valueOf(0).equals(row.getBomCount())) {
                throw invalidParamException("仅无 BOM 归属纠正可保留旧工单工艺");
            }
            var orders = eligibleOrders(row.getItemId(), row.getSourceRouteId()).orders();
            for (int offset = 0; offset < orders.size(); offset += 500) {
                var part = orders.subList(offset, Math.min(offset + 500, orders.size()));
                if (migrations.insertOrderPins(TenantContextHolder.getRequiredTenantId(), row, part) != part.size()) {
                    throw invalidParamException("工单工艺版本未完整保留，迁移已中止");
                }
            }
        }
    }

    List<MesProRouteProductMigrationPlan> verifyAll(List<MesProRouteProductMigrationDO> rows, List<Long> actors) {
        var head = rows.get(0);
        if (head.getCorrectionId() == null) return List.of(verify(head, actors));
        var selections = rows.stream().map(r -> new Selection(r.getItemId(), r.getItemCode(), r.getTargetRouteId(), null)).toList();
        var batch = check(head.getSourceRouteId(), null, selections,
                Set.copyOf(rows.stream().map(MesProRouteProductMigrationDO::getId).toList()), actors, head.isFutureOnly());
        if (!head.getFingerprint().equals(batch.preview().fingerprint())) throw invalidParamException("纠正内容或正式版本已变化，请重新预览");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var plan = batch.plans().get(i);
            if (!plan.source().binding().getDccProjectCodeId().equals(row.getSourceProjectId())
                    || !plan.target().binding().getDccProjectCodeId().equals(row.getTargetProjectId())
                    || !plan.source().active().getId().equals(row.getSourceVersionId())
                    || !plan.target().active().getId().equals(row.getTargetVersionId())
                    || !plan.source().label().equals(row.getSourceLabel()) || !plan.target().label().equals(row.getTargetLabel())
                    || !plan.item().getSpecification().equals(row.getSpecification())) throw invalidParamException("纠正单与正式资料不符");
        }
        return batch.plans();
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

    Long requireActor() {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        if (actor == null || actor <= 0) throw invalidParamException("缺少迁移操作人");
        return actor;
    }
}
