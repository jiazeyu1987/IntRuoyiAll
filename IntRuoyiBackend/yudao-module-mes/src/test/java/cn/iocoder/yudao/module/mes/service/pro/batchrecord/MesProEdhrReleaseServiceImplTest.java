package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson;
import cn.iocoder.yudao.module.bpm.approval.content.PreparedApprovalContent;
import cn.iocoder.yudao.module.bpm.approval.content.PreviewAttachment;
import cn.iocoder.yudao.module.mes.approval.content.EdhrActiveOrderDossierManifest;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentResolver;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentSemanticValidator;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentVersions;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleasePrecheckContentReader;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesEdhrVerifiedCompletionReceiptFact;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrVerifiedActiveOrderReleaseFact;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadinessService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import cn.iocoder.yudao.module.bpm.dal.mysql.signature.BpmApprovalSignatureRecordMapper;
import cn.iocoder.yudao.module.bpm.dal.dataobject.formcenter.FormActionInstanceDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper;
import cn.iocoder.yudao.module.bpm.formcenter.model.FormInstanceStatus;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseApproveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleasePageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleasePrecheckReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseWithdrawReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionAttachmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseCheckItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseDecisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionAttachmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseCheckItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseDecisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.springframework.jdbc.core.JdbcTemplate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamStatePort;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseAuthoritativeContextPort;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseAuthoritativeContextPortImpl;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationEvidence;
import cn.iocoder.yudao.module.mes.productionrelease.core.CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseMaterialGateReceipt;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseOrigin;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import com.alibaba.fastjson.JSON;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_PRECHECK_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_DEVIATION_MARKET_RELEASE_BLOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskErrorCodeConstants.PRO_EDHR_WORK_TASK_CANDIDATE_POOL_EMPTY;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_PASSWORD_FAILED;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Import({cn.iocoder.yudao.module.mes.support.MesExecutionMysqlTextTestConfiguration.class,MesProEdhrReleaseServiceImpl.class, MesMarketReleaseAccess.class, MesProEdhrCandidateResolver.class,
        cn.iocoder.yudao.module.mes.approval.content.EdhrSignedDossierReader.class,
        cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentSemanticValidator.class,
        cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentPolicy.class,
        MesProEdhrDeviationServiceImpl.class, MesProEdhrDeviationNumberGenerator.class,
        MesProEdhrDeviationAccessService.class, MesDeviationAdministratorService.class,
        cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSignatureH2DialectConfiguration.class,
        cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector.class})
@org.mybatis.spring.annotation.MapperScan(basePackageClasses = cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper.class)
class MesProEdhrReleaseServiceImplTest extends BaseDbUnitTest {
    @org.springframework.boot.test.mock.mockito.MockBean private cn.iocoder.yudao.module.mes.approval.MesActiveOrderHandoffApprovalProjection handoffProjection;


    @Resource private EdhrReleaseContentSemanticValidator releaseContentValidator;
    @Resource private cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper actualSignatures;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper actualApplications;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper actualWorkTasks;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper actualOperationAudits;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper actualActiveOrders;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper actualEvents;

    @org.springframework.test.context.bean.override.mockito.MockitoBean private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard lifecycleGuard;

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionEventMapper terminalEventMapper;

    private void terminalAction(boolean withdraw, Long transactionId, String reason) {
        if (withdraw) {
            releaseService.withdraw(new MesProEdhrReleaseWithdrawReqVO().setReleaseTransactionId(transactionId)
                    .setIdempotencyKey("terminal-audit").setWithdrawReason(reason));
        } else {
            releaseService.reject(new MesProEdhrReleaseRejectReqVO().setReleaseTransactionId(transactionId)
                    .setIdempotencyKey("terminal-audit").setRejectReason(reason));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void releaseScopeSubmitCapturesPersistedTaskCandidatesAndReplay(boolean delegated) {
        var batch = insertClosedBatch("SCOPE-SUBMIT");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        var batchTask = insertApprovedOrdinaryTask(batch.getId(), 7351L);
        insertCompletedExecution(batchTask.getExecutionId(), true);
        var precheck = precheckAsUser(10001L, batch.getId());
        clearInvocations(gxpAuditService);
        var created = new java.util.concurrent.atomic.AtomicReference<MesProEdhrWorkTaskDO>();
        org.mockito.Mockito.doAnswer(invocation -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            var task = releaseApprovalTask(precheck.getReleaseTransactionId(), null)
                    .setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId()).setStatus("TODO")
                    .setTaskCode("SCOPE-SUBMIT-" + batch.getId()).setAssigneeUserId(10001L)
                    .setCandidateSourceType("ROLE").setCandidateSourceId(44L).setCandidateUserSnapshot("10001,10002")
                    .setSourceUserId(10003L).setResponsibilitySourceType("ROLE")
                    .setResponsibilitySourceKey("RELEASE_APPROVER").setResponsibilitySourceVersion("scope-v1")
                    .setResponsibilitySourceDigest("scope-candidate-digest").setOwnershipLocked(true)
                    .setActionUrl("/mes/production-release/manager");
            m8WorkTaskMapper.insert(task);
            created.set(task);
            return task;
        }).when(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            for (int attempt = 0; attempt < 2; attempt++) {
                if (delegated) releaseService.submitForApproval(new MesProEdhrReleaseSubmitForApprovalCommand()
                        .setReleaseTransactionId(precheck.getReleaseTransactionId())
                        .setIdempotencyKey("scope-submit").setSubmitReason("提交审核"));
                else releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                        .setReleaseTransactionId(precheck.getReleaseTransactionId()).setIdempotencyKey("scope-submit")
                        .setPassword("fixture-only").setSubmitReason("提交审核"));
            }
        }
        var audit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        var persisted = m8WorkTaskMapper.selectById(created.get().getId());
        assertNotNull(persisted);
        var association = unitSubmissionAssociations.get(unitSubmissionKey(0L, precheck.getReleaseTransactionId(), "scope-submit"));
        assertNotNull(association);
        var submission = terminalEventMapper.selectById(association.getSubmissionEventId());
        assertNotNull(submission);
        assertEquals(precheck.getReleaseTransactionId(), submission.getReleaseTransactionId());
        assertEquals(submission.getEvidenceHash(), association.getSubmissionEvidenceHash());
        assertEquals(persisted.getId(), association.getApprovalWorkTaskId());
        var material = materialReceipts.getCreationVerifiedByReceiptId(0L, batch.getId(),
                association.getMaterialReceiptId(), association.getSourceSnapshotHash());
        assertEquals(association.getMaterialCreationEventHash(), material.provenance().creationEventHash());
        assertEquals(material.ownerReceipt(), materialReceipts.getLatestVerified(0L, batch.getId(), association.getSourceSnapshotHash()));
        assertThrows(IllegalStateException.class, () -> materialReceipts.getLatestVerified(2L, batch.getId(), association.getSourceSnapshotHash()));
        assertThrows(IllegalStateException.class, () -> materialReceipts.getLatestVerified(0L, batch.getId(), "unknown-source"));
        assertThrows(IllegalStateException.class, () -> materialReceipts.getCreationVerifiedByReceiptId(
                0L, batch.getId(), "unknown-receipt", association.getSourceSnapshotHash()));
        var before = releaseScopeAffected(audit.getValue(), true);
        var after = releaseScopeAffected(audit.getValue(), false);
        assertTrue(before.getJSONArray("workTasks").stream().map(JSON::toJSON).map(value -> (com.alibaba.fastjson.JSONObject) value)
                .noneMatch(row -> persisted.getId().equals(row.getLong("id"))));
        var taskState = releaseScopeRow(after, "workTasks", persisted.getId());
        assertEquals("TODO", taskState.getString("status"));
        assertEquals(persisted.getAssigneeUserId(), taskState.getLong("assigneeUserId"));
        assertEquals(persisted.getCandidateUserSnapshot(), taskState.getString("candidateUserSnapshot"));
        assertEquals(persisted.getSourceUserId(), taskState.getLong("sourceUserId"));
        assertEquals(persisted.getResponsibilitySourceDigest(), taskState.getString("responsibilitySourceDigest"));
        verify(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void releaseScopeTerminalCapturesPersistedTaskBeforeAfterAndReplay(boolean withdraw) {
        var batch = insertClosedBatch("SCOPE-TERMINAL");
        Long id = insertPendingApprovalRelease(batch).getReleaseTransactionId();
        clearInvocations(gxpAuditService);
        var task = releaseApprovalTask(id, null).setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId())
                .setStatus("TODO").setTaskCode("SCOPE-TERMINAL-" + id).setAssigneeUserId(10001L)
                .setCandidateUserSnapshot("10001,10002").setActionUrl("/mes/production-release/manager");
        m8WorkTaskMapper.insert(task);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(task);
        org.mockito.stubbing.Answer<Object> taskWrite = invocation -> {
            m8WorkTaskMapper.updateById(new MesProEdhrWorkTaskDO().setId(task.getId())
                    .setStatus(withdraw ? "CANCELED" : "DONE").setCompletedAt(LocalDateTime.now())
                    .setReason("正式终止原因"));
            return null;
        };
        org.mockito.Mockito.doAnswer(taskWrite).when(workTaskService).completeReleaseApprovalTask(any(), any(), any(), any());
        org.mockito.Mockito.doAnswer(taskWrite).when(workTaskService).cancelReleaseApprovalTask(any(), any());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            terminalAction(withdraw, id, "正式终止原因");
            terminalAction(withdraw, id, "正式终止原因");
        }
        var audit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        var before = releaseScopeRow(releaseScopeAffected(audit.getValue(), true), "workTasks", task.getId());
        var after = releaseScopeRow(releaseScopeAffected(audit.getValue(), false), "workTasks", task.getId());
        assertEquals("TODO", before.getString("status"));
        assertEquals(m8WorkTaskMapper.selectById(task.getId()).getStatus(), after.getString("status"));
        assertEquals("10001,10002", before.getString("candidateUserSnapshot"));
        assertEquals("正式终止原因", after.getString("reason"));
        assertNotNull(after.get("completedAt"));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper releaseScopeWorkOrders;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskMapper releaseScopeProductionTasks;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void releaseScopeApprovalCapturesPersistedWorkOrderAndTaskClosure(boolean alreadyFinished) {
        var batch = insertClosedBatch("SCOPE-UPSTREAM");
        var precheck = insertPendingApprovalRelease(batch);
        clearInvocations(gxpAuditService);
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT INTO mes_pro_work_order (id, code, product_id, quantity, quantity_produced, status, tenant_id) VALUES (?, 'SCOPE-WO', 901, 10, 7.125, ?, 0)",
                batch.getWorkOrderId(), alreadyFinished ? 2 : 1);
        jdbc.update("INSERT INTO mes_pro_task (id, work_order_id, status, tenant_id) VALUES (991001, ?, ?, 0)",
                batch.getWorkOrderId(), alreadyFinished ? 4 : 1);
        jdbc.update("INSERT INTO mes_pro_task (id, work_order_id, status, tenant_id) VALUES (991002, ?, 5, 0)", batch.getWorkOrderId());
        var realTasks = new cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(realTasks, "taskMapper", releaseScopeProductionTasks);
        var realWorkOrders = new cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(realWorkOrders, "workOrderMapper", releaseScopeWorkOrders);
        org.springframework.test.util.ReflectionTestUtils.setField(realWorkOrders, "taskService", realTasks);
        var realUpstream = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamStatePortImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(realUpstream, "workOrderService", realWorkOrders);
        org.springframework.test.util.ReflectionTestUtils.setField(realUpstream, "activeOrderService", org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderService.class));
        org.mockito.Mockito.doAnswer(invocation -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return realUpstream.closeAfterRelease(invocation.getArgument(0));
        }).when(upstreamStatePort).closeAfterRelease(any());
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 991003L);
        var request = approvalRequest(precheck, batch, task, "scope-upstream", "verified-signoff", "上市放行")
                .setOrigin(MesReleaseOrigin.ACTIVE_ORDER).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(991004L).setActiveOrderExpectedVersion(5)
                .setDualProgressCompleted(true).setThreeBackfillsSucceeded(true)
                .setCompletionBackfillReceiptId("completion-scope").setCompletionEventId("completion-event-scope")
                .setPickListBindingId("991005").setPickListId(991006L);
        var pickSource = new MesBatchExecutionPickListSource().setPickListBindingId(991005L).setPickListId(991006L)
                .setBindingVersion(1L).setSourceSnapshotHash("pick-scope");
        org.mockito.Mockito.doAnswer(invocation -> {
            MesReleaseFinalizationCommand command = invocation.getArgument(0);
            command.setPickListSources(List.of(pickSource));
            return new MesReleaseFinalizationEvidence().setMaterialGateReceipt(command.getMaterialGateReceipt())
                    .setCompletionBackfillReceipt(new CompletionBackfillReceipt().setReceiptId("completion-scope")
                            .setTenantId(TenantContextHolder.getRequiredTenantId()).setActiveOrderId(991004L).setWorkOrderId(batch.getWorkOrderId())
                            .setPickListSources(List.of(pickSource)).setSourceSnapshotHash(command.getSourceSnapshotHash())
                            .setCompletionVersion(1).setCompletionTransactionId("completion-tx-scope")
                            .setCompletionEventId("completion-event-scope").setBatchRecordId(81L).setProcessInspectionId(82L)
                            .setBatchRecordSourceIds(List.of(81L)).setProcessInspectionSourceIds(List.of(82L))
                            .setHasActualLoss(false).setLossDecision("NO_LOSS").setLossReportStatus("NOT_REQUIRED")
                            .setReceiptHash("completion-hash-scope").setIdempotencyKey("completion-idem-scope")
                            .setAuditEventId("completion-audit-scope").setStatus("BACKFILL_SUCCEEDED").setIssuedAt(LocalDateTime.now()));
        }).when(authoritativeContextPort).require(any());
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(task);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            releaseService.finalizeRelease(signedFinalization(request));
        }
        var persistedWorkOrder = releaseScopeWorkOrders.selectById(batch.getWorkOrderId());
        assertEquals(2, persistedWorkOrder.getStatus());
        assertNotNull(persistedWorkOrder.getReleaseDecisionId());
        assertEquals(4, releaseScopeProductionTasks.selectById(991001L).getStatus());
        assertEquals(5, releaseScopeProductionTasks.selectById(991002L).getStatus());
        var audit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        var before = releaseScopeAffected(audit.getValue(), true);
        var after = releaseScopeAffected(audit.getValue(), false);
        var priorOrder = releaseScopeRow(before, "workOrders", batch.getWorkOrderId());
        var currentOrder = releaseScopeRow(after, "workOrders", batch.getWorkOrderId());
        assertEquals(alreadyFinished ? 2 : 1, priorOrder.getIntValue("status"));
        assertEquals(null, priorOrder.getLong("releaseDecisionId"));
        assertEquals(persistedWorkOrder.getReleaseDecisionId(), currentOrder.getLong("releaseDecisionId"));
        assertNull(persistedWorkOrder.getOutputAccountingStatus());
        assertNull(persistedWorkOrder.getOutputAccountingReason());
        assertEquals(0, new java.math.BigDecimal("7.125").compareTo(priorOrder.getBigDecimal("quantityProduced")));
        assertEquals(0, priorOrder.getBigDecimal("quantityProduced").compareTo(persistedWorkOrder.getQuantityProduced()));
        assertEquals(0, persistedWorkOrder.getQuantityProduced().compareTo(currentOrder.getBigDecimal("quantityProduced")));
        assertEquals(10001L, currentOrder.getLong("releasedBy"));
        assertNotNull(currentOrder.get("releasedAt"));
        assertEquals(alreadyFinished ? 4 : 1, releaseScopeRow(before, "productionTasks", 991001L).getIntValue("status"));
        assertEquals(4, releaseScopeRow(after, "productionTasks", 991001L).getIntValue("status"));
        assertEquals(5, releaseScopeRow(after, "productionTasks", 991002L).getIntValue("status"),
                "already cancelled task remains cancelled; snapshots must not fabricate a finish");
    }

    private static com.alibaba.fastjson.JSONObject releaseScopeAffected(
            cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand command, boolean before) {
        var envelope = before ? command.getBeforeState() : command.getAfterState();
        var result = JSON.parseObject(envelope.getCanonicalJson()).getJSONObject("affectedState");
        assertNotNull(result, (before ? "before" : "after") + " must contain persisted affectedState, not only relation IDs");
        return result;
    }

    private static com.alibaba.fastjson.JSONObject releaseScopeRow(
            com.alibaba.fastjson.JSONObject state, String collection, Long id) {
        var rows = state.getJSONArray(collection);
        assertNotNull(rows, "missing affected rows: " + collection);
        return rows.toJavaList(com.alibaba.fastjson.JSONObject.class).stream()
                .filter(row -> id.equals(row.getLong("id"))).findFirst()
                .orElseThrow(() -> new AssertionError("missing " + collection + " row " + id));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void terminalReplayReadsCommittedEventDespiteOlderReadSnapshot(boolean withdraw) throws Exception {
        var batch = insertClosedBatch("TERMINAL-CURRENT-READ");
        Long id = insertPendingApprovalRelease(batch).getReleaseTransactionId();
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(releaseApprovalTask(id, 7992L));
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            terminalAction(withdraw, id, "正式原因");
            var event = terminalEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                    id, withdraw ? "WITHDRAW" : "REJECT", "terminal-audit");
            assertNotNull(event);
            long eventCount = terminalEventMapper.selectCount();
            long decisionCount = releaseDecisionMapper.selectCount();
            String persisted = JSON.toJSONString(releaseTransactionMapper.selectById(id));
            var queryMapper = org.mockito.Mockito.mock(
                    cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionEventMapper.class,
                    org.mockito.Mockito.CALLS_REAL_METHODS);
            // Models RR visibility at the query boundary; does not claim a live MySQL concurrency test.
            org.mockito.Mockito.doAnswer(invocation -> {
                com.baomidou.mybatisplus.core.conditions.Wrapper<?> query = invocation.getArgument(0);
                return query.getSqlSegment().contains("FOR UPDATE") ? event : null;
            }).when(queryMapper).selectOne(org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.conditions.Wrapper<
                    cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO>>any());
            var target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(releaseService);
            org.springframework.test.util.ReflectionTestUtils.setField(target, "releaseTransactionEventMapper", queryMapper);
            clearInvocations(gxpAuditService, operationAuditService, workTaskService);
            try {
                terminalAction(withdraw, id, "正式原因");
                var conflict = assertThrows(MesReleaseFlowBlockerException.class,
                        () -> terminalAction(withdraw, id, "改变原因"));
                assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                        conflict.getFailure().getBlockers().get(0).getBlockerType());
                assertEquals(persisted, JSON.toJSONString(releaseTransactionMapper.selectById(id)));
                assertEquals(eventCount, terminalEventMapper.selectCount());
                assertEquals(decisionCount, releaseDecisionMapper.selectCount());
                verify(gxpAuditService, never()).append(any());
                verify(operationAuditService, never()).record(any());
                verify(operationAuditService, never()).recordInCallerTransaction(any());
                verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
                verify(workTaskService, never()).cancelReleaseApprovalTask(any(), any());
            } finally {
                org.springframework.test.util.ReflectionTestUtils.setField(target, "releaseTransactionEventMapper", terminalEventMapper);
            }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void terminalRealWriterPersistsPresentEnvelopeAndWhitelistedBusinessState(boolean withdraw) {
        var batch = insertClosedBatch("TERMINAL-V2-CONTRACT");
        Long id = insertPendingApprovalRelease(batch).getReleaseTransactionId();
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(releaseApprovalTask(id, 7993L));
        var writer = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditServiceImpl();
        var ledgerMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditLedgerSequenceMapper.class);
        var ledger = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditLedgerSequenceDO();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var users = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper.class);
        var account = new cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO()
                .setId(10001L).setUsername("terminal-reviewer").setNickname("放行负责人").setStatus(0);
        account.setTenantId(tenant);
        when(users.selectGxpAuditActor(tenant, 10001L)).thenReturn(account);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "adminUserMapper", users);
        ledger.setTenantId(tenant);
        ledger.setNextLedgerSequence(1L);
        when(ledgerMapper.selectByTenantIdForUpdate(tenant)).thenReturn(ledger);
        when(ledgerMapper.updateById(org.mockito.ArgumentMatchers.<cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditLedgerSequenceDO>any())).thenReturn(1);
        var activationMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyActivationMapper.class);
        var activation = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyActivationDO();
        activation.setTenantId(tenant);
        activation.setPolicyVersion("TERMINAL-TEST-ONLY");
        when(activationMapper.selectLatestForUpdate(tenant)).thenReturn(activation);
        var policies = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyOperationMapper.class);
        var policy = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyOperationDO();
        policy.setTenantId(tenant);
        policy.setPolicyVersion("TERMINAL-TEST-ONLY");
        policy.setActive(true);
        policy.setApplicability("GXP");
        policy.setDomain("MES");
        policy.setSubjectType("RELEASE_TRANSACTION");
        policy.setActionType(withdraw ? "WITHDRAW" : "REJECT");
        policy.setReasonPolicy("REQUIRED");
        policy.setSignaturePolicy("NONE");
        policy.setStatePolicy("PRESENT_TO_PRESENT");
        when(policies.selectByPolicyVersionForUpdate(any(), any(), any())).thenReturn(policy);
        var events = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper.class);
        when(events.insert(org.mockito.ArgumentMatchers.<cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO>any()))
                .thenAnswer(invocation -> { ((cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO) invocation.getArgument(0)).setId(901L); return 1; });
        var relations = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventRelationMapper.class);
        when(relations.insert(org.mockito.ArgumentMatchers.<cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventRelationDO>any())).thenReturn(1);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "ledgerSequenceMapper", ledgerMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyActivationMapper", activationMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyOperationMapper", policies);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "auditEventMapper", events);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "eventRelationMapper", relations);
        org.mockito.Mockito.doAnswer(invocation -> writer.append(invocation.getArgument(0))).when(gxpAuditService).append(any());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            var actor = new cn.iocoder.yudao.framework.security.core.LoginUser();
            actor.setId(10001L);
            actor.setTenantId(tenant);
            actor.setUserType(2);
            actor.setInfo(java.util.Map.of("username", "terminal-reviewer", "nickname", "放行负责人"));
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(actor);
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            terminalAction(withdraw, id, "正式用户原因");
        }
        var capture = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditEventDO.class);
        verify(events).insert(capture.capture());
        var written = capture.getValue();
        assertEquals("PRESENT", written.getBeforeState());
        assertEquals("PRESENT", written.getAfterState());
        var before = JSON.parseObject(written.getBeforeStateJson());
        var after = JSON.parseObject(written.getAfterStateJson());
        assertEquals("PENDING_APPROVAL", before.getString("releaseStatus"));
        assertEquals(withdraw ? "WITHDRAWN" : "REJECTED", after.getString("releaseStatus"));
        assertEquals(id, after.getLong("releaseTransactionId"));
        assertEquals(releaseTransactionMapper.selectById(id).getReleaseDecisionId(), after.getLong("releaseDecisionId"));
        assertEquals(null, before.getLong("releaseDecisionId"));
        var allowed = Set.of("releaseTransactionId", "batchExecutionId", "releaseStatus", "version", "releaseDecisionId",
                "submittedBy", "submittedAt", "approvedBy", "approvedAt", "rejectedBy", "rejectedAt", "rejectReason",
                "withdrawnBy", "withdrawnAt", "withdrawReason", "finalizationPayloadHash", "affectedState");
        assertTrue(allowed.containsAll(before.keySet()), "before must not serialize the complete DO");
        assertTrue(allowed.containsAll(after.keySet()), "after must not serialize the complete DO");
        assertEquals("USER", written.getReasonSource());
        assertEquals(null, written.getSignatureRecordId());
    }

    @Test
    void terminalPolicyRemainsUnapprovedDraftOutsideRuntimeBundle() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory());
        String yaml = Files.readString(Path.of("src/test/resources/gxp/gxp-audit-release-terminal-policy.draft.yaml"));
        var proposal = mapper.readTree(yaml);
        assertEquals("DRAFT", proposal.path("status").asText());
        assertTrue(proposal.path("approvalReference").isNull());
        assertFalse(proposal.path("runtimeLoad").asBoolean());
        assertEquals(2, proposal.path("operations").size());
        var loader = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditPolicyBundleLoader();
        var bundle = loader.load();
        for (var operation : proposal.path("operations")) {
            assertTrue(bundle.policyNode().path("operations").toString().contains(operation.path("operationId").asText()));
            assertEquals("NONE", operation.path("signaturePolicy").asText());
            assertEquals("REQUIRED", operation.path("reasonPolicy").asText());
        }
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                loader, "load", yaml, bundle.rawSchema()));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void terminalAuditUsesIndependentOperationAndReplayDoesNotAppend(boolean withdraw) {
        var batch = insertClosedBatch("TERMINAL-AUDIT");
        var prepared = insertPendingApprovalRelease(batch);
        Long id = prepared.getReleaseTransactionId();
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(releaseApprovalTask(id, 7991L));
        clearInvocations(gxpAuditService, operationAuditService);
        long decisions = releaseDecisionMapper.selectCount();
        long events = terminalEventMapper.selectCount();
        var originalTransaction = releaseTransactionMapper.selectById(id);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            terminalAction(withdraw, id, "退回补充正式资料");
            String persisted = JSON.toJSONString(releaseTransactionMapper.selectById(id));
            terminalAction(withdraw, id, "退回补充正式资料");
            assertEquals(persisted, JSON.toJSONString(releaseTransactionMapper.selectById(id)));
            var conflict = assertThrows(MesReleaseFlowBlockerException.class,
                    () -> terminalAction(withdraw, id, "不同原因"));
            assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                    conflict.getFailure().getBlockers().get(0).getBlockerType());
            assertEquals(persisted, JSON.toJSONString(releaseTransactionMapper.selectById(id)));
        }
        assertEquals(decisions + 1, releaseDecisionMapper.selectCount());
        assertEquals(events + 1, terminalEventMapper.selectCount());
        var captor = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(captor.capture());
        var audit = captor.getValue();
        assertEquals(withdraw ? "mes.market-release.withdraw" : "mes.market-release.reject", audit.getOperationId());
        assertEquals("RELEASE_TRANSACTION:" + id, audit.getSubjectId());
        assertEquals("PRESENT", audit.getBeforeState().getState());
        var beforeSnapshot = JSON.parseObject(audit.getBeforeState().getCanonicalJson());
        assertEquals(originalTransaction.getVersion(), beforeSnapshot.getInteger("version"));
        assertEquals(originalTransaction.getReleaseDecisionId(), beforeSnapshot.getLong("releaseDecisionId"));
        assertEquals("PENDING_APPROVAL", beforeSnapshot.getString("releaseStatus"));
        assertEquals("PRESENT", audit.getAfterState().getState());
        assertEquals(withdraw ? "WITHDRAWN" : "REJECTED",
                JSON.parseObject(audit.getAfterState().getCanonicalJson()).getString("releaseStatus"));
        assertEquals("USER", audit.getReasonSource());
        assertEquals("退回补充正式资料", audit.getReason());
        assertEquals(null, audit.getSignatureRecordId());
        assertTrue(audit.getIdempotencyKey().length() <= 96);
        assertTrue(audit.getSourceLocator().endsWith(withdraw ? "#finalizeWithdraw" : "#finalizeReject"));
        assertTrue(audit.getAfterState().getCanonicalJson().contains("releaseDecisionId"));
        assertEquals(releaseTransactionMapper.selectById(id).getReleaseDecisionId(),
                JSON.parseObject(audit.getAfterState().getCanonicalJson()).getLong("releaseDecisionId"));
        verify(operationAuditService).recordInCallerTransaction(any());
        verify(operationAuditService, never()).record(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void terminalUnifiedFailureRollsBackActualSpecializedAndBusinessWrites(boolean withdraw) {
        var batch = insertClosedBatch("TERMINAL-ROLLBACK");
        var prepared = insertPendingApprovalRelease(batch);
        Long id = prepared.getReleaseTransactionId();
        var task = releaseApprovalTask(id, null).setBatchExecutionId(batch.getId()).setStatus("PENDING")
                .setTaskCode("TERMINAL-" + id).setAssigneeUserId(10001L).setActionUrl("/test/terminal");
        m8WorkTaskMapper.insert(task);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(task);
        // Boundary substitute writes the real task table; this is not full WorkTaskService integration.
        org.mockito.stubbing.Answer<Object> taskWrite = invocation -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            m8WorkTaskMapper.updateById(new MesProEdhrWorkTaskDO().setId(task.getId())
                    .setStatus(withdraw ? "CANCELLED" : "COMPLETED"));
            return null;
        };
        org.mockito.Mockito.doAnswer(taskWrite).when(workTaskService).completeReleaseApprovalTask(any(), any(), any(), any());
        org.mockito.Mockito.doAnswer(taskWrite).when(workTaskService).cancelReleaseApprovalTask(any(), any());
        m8UseRealSpecializedAudit();
        long audits = m8AuditMapper.selectCount();
        long decisions = releaseDecisionMapper.selectCount();
        long events = terminalEventMapper.selectCount();
        String before = JSON.toJSONString(releaseTransactionMapper.selectById(id));
        var reached = new java.util.concurrent.atomic.AtomicBoolean();
        org.mockito.Mockito.doAnswer(invocation -> {
            assertEquals(audits + 1, m8AuditMapper.selectCount());
            assertEquals(decisions + 1, releaseDecisionMapper.selectCount());
            assertEquals(events + 1, terminalEventMapper.selectCount());
            assertEquals(withdraw ? "WITHDRAWN" : "REJECTED", releaseTransactionMapper.selectById(id).getReleaseStatus());
            assertEquals(withdraw ? "CANCELLED" : "COMPLETED", m8WorkTaskMapper.selectById(task.getId()).getStatus());
            reached.set(true);
            throw new IllegalStateException("terminal unified audit failure");
        }).when(gxpAuditService).append(any());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            var failure = assertThrows(IllegalStateException.class, () -> terminalAction(withdraw, id, "撤销或驳回原因"));
            assertEquals("terminal unified audit failure", failure.getMessage());
        }
        assertTrue(reached.get(), "failure must occur after actual persisted writes");
        assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
        assertEquals(before, JSON.toJSONString(releaseTransactionMapper.selectById(id)));
        assertEquals("PENDING", m8WorkTaskMapper.selectById(task.getId()).getStatus());
        assertEquals(audits, m8AuditMapper.selectCount());
        assertEquals(decisions, releaseDecisionMapper.selectCount());
        assertEquals(events, terminalEventMapper.selectCount());
    }

    @Test
    void m8PolicyProposalIsNotApprovedOrPackaged() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory());
        String yaml = Files.readString(Path.of("src/test/resources/gxp/gxp-audit-release-preparation-policy.draft.yaml"));
        var proposal = mapper.readTree(yaml);
        assertEquals("DRAFT", proposal.path("status").asText());
        assertTrue(proposal.path("approvalReference").isNull());
        assertFalse(proposal.path("runtimeLoad").asBoolean());
        assertEquals(3, proposal.path("operations").size());
        var loader = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditPolicyBundleLoader();
        var bundle = loader.load();
        for (var operation : proposal.path("operations")) {
            assertTrue(bundle.policyNode().path("operations").toString().contains(operation.path("operationId").asText()));
        }
        assertThrows(ServiceException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                loader, "load", yaml, bundle.rawSchema()));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper m8AuditMapper;
    @Resource
    private org.springframework.transaction.PlatformTransactionManager m8TransactionManager;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper m8WorkTaskMapper;

    private void m8UseRealSpecializedAudit() {
        var target = new MesProEdhrOperationAuditServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(target, "auditEventMapper", m8AuditMapper);
        var factory = new org.springframework.aop.framework.ProxyFactory(target);
        factory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(m8TransactionManager,
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        var real = (MesProEdhrOperationAuditService) factory.getProxy();
        when(operationAuditService.recordInCallerTransaction(any())).thenAnswer(i -> real.recordInCallerTransaction(i.getArgument(0)));
        when(operationAuditService.record(any())).thenAnswer(i -> real.record(i.getArgument(0)));
    }

    @Test
    void m8MissingPolicyRollsBackRealSpecializedAuditAndBusiness() {
        var batch = insertClosedBatch("M8-MISSING-POLICY");
        m8UseRealSpecializedAudit();
        long auditCount = m8AuditMapper.selectCount();
        var writer = new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditServiceImpl();
        var policies = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyOperationMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyOperationMapper", policies);
        var ledgerMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditLedgerSequenceMapper.class);
        var watermark = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditLedgerSequenceDO();
        watermark.setTenantId(0L);
        watermark.setNextLedgerSequence(1L);
        when(ledgerMapper.selectByTenantIdForUpdate(0L)).thenReturn(watermark);
        var activationMapper = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyActivationMapper.class);
        var activation = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyActivationDO();
        activation.setPolicyVersion("M8-MISSING-OPERATION");
        when(activationMapper.selectLatestForUpdate(0L)).thenReturn(activation);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "ledgerSequenceMapper", ledgerMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(writer, "policyActivationMapper", activationMapper);
        org.mockito.Mockito.doAnswer(i -> {
            assertEquals(auditCount + 1, m8AuditMapper.selectCount());
            return writer.append(i.getArgument(0));
        }).when(gxpAuditService).append(any());
        var failure = assertThrows(ServiceException.class, () -> precheckAsUser(10001L, batch.getId()));
        assertEquals(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.GXP_AUDIT_POLICY_NOT_FOUND.getCode(), failure.getCode());
        assertEquals(auditCount, m8AuditMapper.selectCount());
        assertEquals(null, releaseTransactionMapper.selectByBatchExecutionId(batch.getId()));
        verify(ledgerMapper).selectByTenantIdForUpdate(0L);
        verify(activationMapper).selectLatestForUpdate(0L);
        verify(policies).selectByPolicyVersionForUpdate(0L, "M8-MISSING-OPERATION", "mes.market-release.precheck-create");
    }

    @Test
    void m8SpecializedAuditFailureRollsBackPrecheckBeforeUnifiedAppend() {
        var batch = insertClosedBatch("M8-SPECIAL-FAIL");
        doThrow(new IllegalStateException("special audit failed")).when(operationAuditService).recordInCallerTransaction(any());
        assertThrows(IllegalStateException.class, () -> precheckAsUser(10001L, batch.getId()));
        assertEquals(null, releaseTransactionMapper.selectByBatchExecutionId(batch.getId()));
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    void m8PrecheckAppendsUnifiedAuditAndUsesCallerTransaction() {
        var batch = insertClosedBatch("M8-PRECHECK");
        var result = precheckAsUser(10001L, batch.getId());
        var captor = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(captor.capture());
        var audit = captor.getValue();
        assertEquals("mes.market-release.precheck-create", audit.getOperationId());
        assertTrue(audit.getIdempotencyKey().length() <= 96);
        assertEquals("ABSENT", audit.getBeforeState().getState());
        assertEquals(result.getReleaseStatus(), audit.getAfterState().getState());
        assertTrue(audit.getAfterState().getCanonicalJson().contains("checkItems"));
        verify(operationAuditService).recordInCallerTransaction(any());
        verify(operationAuditService, never()).record(any());
    }

    @Test
    void m8PrecheckAuditFailureRollsBackPersistedTransactionAndChecks() {
        var batch = insertClosedBatch("M8-ROLLBACK");
        long checksBefore = releaseCheckItemMapper.selectCount();
        doThrow(new IllegalStateException("M8 audit failure")).when(gxpAuditService).append(any());
        assertThrows(IllegalStateException.class, () -> precheckAsUser(10001L, batch.getId()));
        assertEquals(null, releaseTransactionMapper.selectByBatchExecutionId(batch.getId()));
        assertEquals(checksBefore, releaseCheckItemMapper.selectCount());
    }

    @Test
    void m8RepeatedPrecheckFreezesOldChecksAndUsesUpdateEvent() {
        var batch = insertClosedBatch("M8-RECHECK");
        var first = precheckAsUser(10001L, batch.getId());
        var oldChecks = releaseCheckItemMapper.selectList(new LambdaQueryWrapperX<MesProEdhrReleaseCheckItemDO>()
                .eq(MesProEdhrReleaseCheckItemDO::getReleaseTransactionId, first.getReleaseTransactionId()));
        clearInvocations(gxpAuditService);
        precheckAsUser(10001L, batch.getId());
        var captor = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(captor.capture());
        var audit = captor.getValue();
        assertEquals("mes.market-release.precheck", audit.getOperationId());
        assertEquals(first.getReleaseStatus(), audit.getBeforeState().getState());
        var before = JSON.parseObject(audit.getBeforeState().getCanonicalJson()).getJSONArray("checkItems");
        assertEquals(oldChecks.size(), before.size());
        assertEquals("OPEN", before.getJSONObject(0).getString("itemStatus"));
        assertTrue(audit.getAfterState().getCanonicalJson().contains("SUPERSEDED"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void m8SubmitAuditFailureRollsBackState(boolean delegated) {
        var batch = insertClosedBatch("M8-SUBMIT-ROLLBACK");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        var task = insertApprovedOrdinaryTask(batch.getId(), 7351L);
        insertCompletedExecution(task.getExecutionId(), true);
        var precheck = precheckAsUser(10001L, batch.getId());
        m8UseRealSpecializedAudit();
        long auditCount = m8AuditMapper.selectCount();
        doThrow(new IllegalStateException("M8 audit failure")).when(gxpAuditService).append(any());
        long tasksBefore = m8WorkTaskMapper.selectCount();
        org.mockito.Mockito.doAnswer(i -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            var inserted = releaseApprovalTask(precheck.getReleaseTransactionId(), null)
                    .setBatchExecutionId(batch.getId()).setStatus("PENDING")
                    .setTaskCode("M8-ROLLBACK-" + batch.getId()).setAssigneeUserId(10001L)
                    .setActionUrl("/test/m8-release");
            m8WorkTaskMapper.insert(inserted);
            assertEquals(tasksBefore + 1, m8WorkTaskMapper.selectCount());
            return inserted;
        }).when(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            assertThrows(IllegalStateException.class, () -> {
                if (delegated) {
                    releaseService.submitForApproval(new MesProEdhrReleaseSubmitForApprovalCommand()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("M8-rollback").setSubmitReason("提交审核"));
                } else {
                    releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("M8-rollback").setPassword("test-secret").setSubmitReason("提交审核"));
                }
            });
        }
        var persisted = releaseTransactionMapper.selectById(precheck.getReleaseTransactionId());
        assertEquals("PRECHECK_PASSED", persisted.getReleaseStatus());
        assertEquals(null, persisted.getSubmittedAt());
        assertEquals(null, persisted.getSubmitIdempotencyKey());
        assertEquals(auditCount, m8AuditMapper.selectCount());
        assertEquals(tasksBefore, m8WorkTaskMapper.selectCount());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void m8SubmitAppendsUnifiedAuditAndUsesCallerTransaction(boolean delegated) {
        var batch = insertClosedBatch("M8-SUBMIT");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        var task = insertApprovedOrdinaryTask(batch.getId(), 7351L);
        insertCompletedExecution(task.getExecutionId(), true);
        var precheck = precheckAsUser(10001L, batch.getId());
        clearInvocations(gxpAuditService, operationAuditService);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            for (int attempt = 0; attempt < 2; attempt++) {
            if (delegated) {
                releaseService.submitForApproval(new MesProEdhrReleaseSubmitForApprovalCommand()
                        .setReleaseTransactionId(precheck.getReleaseTransactionId())
                        .setIdempotencyKey("M8-submit").setSubmitReason("提交审核"));
            } else {
                releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                        .setReleaseTransactionId(precheck.getReleaseTransactionId())
                        .setIdempotencyKey("M8-submit").setPassword("test-secret").setSubmitReason("提交审核"));
            }
            }
        }
        var captor = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(captor.capture());
        assertEquals("mes.market-release.submit", captor.getValue().getOperationId());
        assertEquals("PRECHECK_PASSED", captor.getValue().getBeforeState().getState());
        assertEquals("PENDING_APPROVAL", captor.getValue().getAfterState().getState());
        assertTrue(captor.getValue().getSourceLocator().endsWith(delegated ? "#submitForApproval" : "#submit"));
        assertEquals(null, captor.getValue().getSignatureRecordId());
        verify(operationAuditService).recordInCallerTransaction(any());
        verify(operationAuditService, never()).record(any());
        verify(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
    }

    @Resource
    private MesProEdhrReleaseService releaseService;
    @Resource
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Resource
    private MesProEdhrBatchExecutionTaskMapper batchTaskMapper;
    @Resource
    private MesProBatchRecordExecutionMapper executionMapper;
    @Resource
    private MesProBatchRecordExecutionSignatureMapper signatureMapper;
    @Resource
    private MesProBatchRecordExecutionAttachmentMapper attachmentMapper;
    @Resource
    private MesProEdhrReleaseCheckItemMapper releaseCheckItemMapper;
    @Resource
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Resource
    private MesProEdhrReleaseDecisionMapper releaseDecisionMapper;
    @Resource
    private MesProEdhrBatchExecutionSignatureMapper batchSignatureMapper;
    @Resource
    private MesProEdhrWorkTaskAssignmentRuleMapper assignmentRuleMapper;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private MesProEdhrWorkTaskService workTaskService;
    @MockitoBean
    private MesProEdhrOperationAuditService operationAuditService;
    @MockitoBean
    private FormActionInstanceMapper formActionInstanceMapper;
    @MockitoBean
    private BpmApprovalSignatureRecordMapper approvalSignatureRecordMapper;
    @MockitoBean
    private MesProEdhrReleaseDossierRequirementSettingService dossierRequirementSettingService;
    @MockitoBean
    private MesOrderReleaseCompletenessService releaseCompletenessService;
    @MockitoBean
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @MockitoBean
    private MesProductionReleaseManagerApprovalService managerApprovalService;
    @MockitoBean
    private MesReleaseUpstreamStatePort upstreamStatePort;
    @MockitoBean
    private MesReleaseAuthoritativeContextPort authoritativeContextPort;
    @MockitoBean
    private MesProEdhrFourMaterialGateService fourMaterialGateService;
    @MockitoBean
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @MockitoBean
    private MesProEdhrBatchTraceabilityService batchTraceabilityService;
    @MockitoBean
    private GxpAuditService gxpAuditService;
    @MockitoBean
    private MesProBatchRecordExecutionSignatureService executionSignatureService;

    @MockitoBean private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;
    @MockitoBean private cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseCorrectionService marketCorrectionService;
    @MockitoBean private cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader orderExceptionReader;
    @MockitoBean private cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService securityFrameworkService;
    @MockitoBean private MesEdhrReleaseSubmissionMaterialAssociationStore submissionMaterials;
    @MockitoBean private MesEdhrReleaseMaterialSelectionRegistry materialSelections;
    @MockitoBean private cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseMaterialGateReceiptPort materialReceipts;
    @MockitoBean private MesEdhrSourceCreationVerificationService sourceCreation;
    @MockitoBean private cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService centerSignatureFacts;
    @MockitoBean private cn.iocoder.yudao.module.system.service.gxpaudit.GxpCreationAuditVerificationService approvalCreationEvents;

    // Explicit external unit-port boundary for the legacy tenant-0 release tests.
    // It checks the real H2 batch/SUBMIT graph and the existing four-material inputs.
    // It does not accept material creation ownership, trusted-center provenance, or
    // the formal positive-tenant association producer; those require their own suites.
    private final java.util.Map<Long, String> unitMaterialSources = new java.util.HashMap<>();
    private final java.util.Map<Long, MesEdhrVerifiedMaterialGateFact> unitMaterialFacts = new java.util.HashMap<>();
    private final java.util.Map<String, cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesEdhrReleaseSubmissionMaterialAssociationDO>
            unitSubmissionAssociations = new java.util.HashMap<>();

    private void installLegacyReleaseUnitPorts() {
        unitMaterialSources.clear(); unitMaterialFacts.clear(); unitSubmissionAssociations.clear();
        when(sourceCreation.requireCompletionCreation(any(), any())).thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(sourceCreation.requireCompletionTransactionId(any(), any())).thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(sourceCreation.requireMaterialCreation(any(), any(), any())).thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(centerSignatureFacts.requireVerifiedFact(any())).thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(approvalCreationEvents.requireVerifiedEvent(any(), any())).thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(materialSelections.requireCurrentVerified(any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenThrow(new IllegalStateException("TEST_SCOPE_NOT_TRUSTED_CENTER"));
        when(batchTraceabilityService.resolveSourcePrecheck(any())).thenAnswer(call -> {
            MesProEdhrBatchTraceSourcePrecheckCommand command = call.getArgument(0);
            Long batchId = command.getBatchExecutionId();
            String hash = unitMaterialSources.get(batchId);
            if (hash == null || batchExecutionMapper.selectById(batchId) == null)
                throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_SOURCE_UNKNOWN");
            return new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO()
                    .setBatchExecutionId(batchId).setSourceSnapshotHash(hash);
        });
        when(materialReceipts.getLatestVerified(any(), any(), any())).thenAnswer(call ->
                requireUnitMaterialFact(call.getArgument(0), call.getArgument(1), call.getArgument(2)).ownerReceipt());
        when(materialReceipts.getVerifiedByReceiptId(any(), any(), any(), any())).thenAnswer(call -> {
            var fact = requireUnitMaterialFact(call.getArgument(0), call.getArgument(1), call.getArgument(3));
            if (!java.util.Objects.equals(fact.ownerReceipt().getReceiptId(), call.getArgument(2)))
                throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_RECEIPT_UNKNOWN");
            return fact.ownerReceipt();
        });
        when(materialReceipts.getCreationVerifiedByReceiptId(any(), any(), any(), any())).thenAnswer(call -> {
            var fact = requireUnitMaterialFact(call.getArgument(0), call.getArgument(1), call.getArgument(3));
            if (!java.util.Objects.equals(fact.ownerReceipt().getReceiptId(), call.getArgument(2)))
                throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_RECEIPT_UNKNOWN");
            return fact;
        });
        var sequence = new java.util.concurrent.atomic.AtomicLong();
        // Unit acknowledgement for the existing external audit port only; tests that
        // install the actual writer or audit failure keep their explicit override.
        when(gxpAuditService.append(any())).thenAnswer(call -> {
            cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand command = call.getArgument(0);
            long ordinal = sequence.incrementAndGet();
            return new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(
                    ordinal, ordinal, DigestUtil.sha256Hex(JSON.toJSONString(command)), false);
        });
        when(submissionMaterials.build(any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            Long tenant = call.getArgument(0), task = call.getArgument(3);
            MesProEdhrReleaseTransactionDO transaction = call.getArgument(1);
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO event = call.getArgument(2);
            String method = call.getArgument(4);
            MesEdhrVerifiedMaterialGateFact material = call.getArgument(5);
            var expected = requireUnitMaterialFact(tenant, transaction.getBatchExecutionId(), material.ownerReceipt().getSourceSnapshotHash());
            assertEquals(expected, material);
            var persisted = terminalEventMapper.selectById(event.getId());
            assertNotNull(persisted); assertEquals(transaction.getId(), persisted.getReleaseTransactionId());
            assertEquals("SUBMIT", persisted.getEventType()); assertEquals(event.getEvidenceHash(), persisted.getEvidenceHash());
            assertEquals(transaction.getSubmittedBy(), persisted.getActorUserId());
            assertEquals(transaction.getSubmitIdempotencyKey(), persisted.getIdempotencyKey());
            assertNotNull(task); assertTrue(task > 0);
            var proof = material.provenance();
            var row = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesEdhrReleaseSubmissionMaterialAssociationDO()
                    .setTenantId(tenant).setAssociationId("TEST_EXTERNAL_SUBMISSION:" + persisted.getId())
                    .setAssociationProtocol("TEST_EXTERNAL_UNIT_BOUNDARY").setAssociationVersion(1)
                    .setReleaseTransactionId(transaction.getId()).setBatchExecutionId(transaction.getBatchExecutionId())
                    .setSubmissionEventId(persisted.getId()).setSubmissionTransactionVersion(transaction.getVersion())
                    .setApprovalWorkTaskId(task).setSourceMethod(method).setSubmitIdempotencyKey(transaction.getSubmitIdempotencyKey())
                    .setSubmittedBy(transaction.getSubmittedBy()).setSubmissionEvidenceHash(persisted.getEvidenceHash())
                    .setPrecheckSnapshotHash(DigestUtil.sha256Hex(transaction.getPrecheckSnapshotJson()))
                    .setMaterialSourceRowId(proof.sourceRowId()).setMaterialReceiptId(material.ownerReceipt().getReceiptId())
                    .setMaterialVersion(material.ownerReceipt().getVersion()).setMaterialReceiptHash(material.ownerReceipt().getReceiptHash())
                    .setMaterialManifestHash(material.ownerReceipt().getManifestHash()).setSourceSnapshotHash(material.ownerReceipt().getSourceSnapshotHash())
                    .setMaterialCreationEventId(proof.creationEventId()).setMaterialCreationEventHash(proof.creationEventHash());
            String payload = JSON.toJSONString(row);
            return row.setAssociationPayloadJson(payload).setAssociationHash(DigestUtil.sha256Hex(payload));
        });
        org.mockito.Mockito.doAnswer(call -> {
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesEdhrReleaseSubmissionMaterialAssociationDO row = call.getArgument(0);
            cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult binding = call.getArgument(1);
            assertNotNull(binding); assertFalse(binding.replayed()); assertNotNull(binding.eventId()); assertTrue(binding.eventId() > 0);
            row.setSubmissionAuditEventId(binding.eventId()).setSubmissionAuditEventHash(binding.eventHash());
            String key = unitSubmissionKey(row.getTenantId(), row.getReleaseTransactionId(), row.getSubmitIdempotencyKey());
            assertEquals(null, unitSubmissionAssociations.putIfAbsent(key, row));
            return null;
        }).when(submissionMaterials).insert(any(), any());
        when(submissionMaterials.requireReplay(any(), any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            Long tenant = call.getArgument(0), release = call.getArgument(1), actor = call.getArgument(4);
            String key = call.getArgument(2), method = call.getArgument(3), reason = call.getArgument(6);
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO event = call.getArgument(5);
            var row = unitSubmissionAssociations.get(unitSubmissionKey(tenant, release, key));
            if (row == null || !java.util.Objects.equals(row.getSourceMethod(), method)
                    || !java.util.Objects.equals(row.getSubmittedBy(), actor)
                    || !java.util.Objects.equals(row.getSubmissionEventId(), event.getId())
                    || !java.util.Objects.equals(row.getSubmissionEvidenceHash(), event.getEvidenceHash())
                    || !java.util.Objects.equals(event.getReason(), reason))
                throw new IllegalStateException("TEST_EXTERNAL_SUBMISSION_REPLAY_MISMATCH");
            var persisted = terminalEventMapper.selectById(event.getId());
            assertNotNull(persisted); assertEquals(event.getEvidenceHash(), persisted.getEvidenceHash());
            assertEquals(reason, persisted.getReason());
            var material = requireUnitMaterialFact(tenant, row.getBatchExecutionId(), row.getSourceSnapshotHash());
            assertEquals(row.getMaterialReceiptId(), material.ownerReceipt().getReceiptId());
            assertEquals(row.getMaterialCreationEventHash(), material.provenance().creationEventHash());
            return row;
        });
    }

    private static String unitSubmissionKey(Long tenant, Long release, String key) {
        if (tenant == null || release == null || key == null || key.isBlank())
            throw new IllegalStateException("TEST_EXTERNAL_SUBMISSION_KEY_REQUIRED");
        return tenant + ":" + release + ":" + key;
    }

    private static String unitMaterialSourceHash(MesProEdhrBatchExecutionDO batch) {
        return DigestUtil.sha256Hex(JSON.toJSONString(java.util.List.of(batch.getId(), batch.getTenantId(),
                batch.getWorkOrderId(), batch.getRouteId(), batch.getBatchCode())));
    }

    private MesEdhrVerifiedMaterialGateFact requireUnitMaterialFact(Long tenant, Long batchId, String sourceHash) {
        var batch = batchId == null ? null : batchExecutionMapper.selectById(batchId);
        String expected = unitMaterialSources.get(batchId);
        if (batch == null || !java.util.Objects.equals(batch.getTenantId(), tenant)
                || expected == null || !expected.equals(sourceHash) || !expected.equals(unitMaterialSourceHash(batch)))
            throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_SCOPE_MISMATCH");
        var gate = fourMaterialGateService.requireMaterialsReady(batchId);
        if (gate == null || !gate.ready() || !"MATERIALS_READY".equals(gate.status())
                || gate.manifestHash() == null || gate.materials() == null || gate.materials().size() != 4
                || !gate.materials().stream().allMatch(row -> batchId.equals(row.getBatchExecutionId()))
                || !gate.materials().stream().map(MesProBatchRecordExecutionAttachmentDO::getAttachmentGroupKey)
                        .collect(java.util.stream.Collectors.toSet()).equals(new java.util.HashSet<>(MesProEdhrFourMaterialGateService.REQUIRED_MATERIAL_TYPES)))
            throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_INPUTS_MISSING");
        var known = unitMaterialFacts.get(batchId);
        if (known != null) {
            if (!known.ownerReceipt().getManifestHash().equals(gate.manifestHash())
                    || !known.ownerReceipt().getMaterialVersionSetHash().equals(DigestUtil.sha256Hex(JSON.toJSONString(gate.materials()))))
                throw new IllegalStateException("TEST_EXTERNAL_MATERIAL_MANIFEST_CHANGED");
            return known;
        }
        var receipt = new MesReleaseMaterialGateReceipt().setReceiptId("TEST_EXTERNAL_GATE:" + batchId)
                .setBatchExecutionId(batchId).setGateStatus("MATERIALS_READY")
                .setMaterialTypeKeys(MesReleaseMaterialGateReceipt.REQUIRED_MATERIAL_TYPES)
                .setManifestHash(gate.manifestHash()).setSourceSnapshotHash(sourceHash)
                .setMaterialVersionSetHash(DigestUtil.sha256Hex(JSON.toJSONString(gate.materials())))
                .setIssuedBy(10001L).setAuditEventId("TEST_EXTERNAL_OWNER_EVENT:" + batchId).setVersion(1);
        receipt.setReceiptHash(DigestUtil.sha256Hex(JSON.toJSONString(receipt)));
        // The external owner fact is a named unit input, not a claim that a GxP creation
        // event was produced here. Bind every returned field to this known batch/receipt.
        var proof = new MesEdhrSourceCreationEvidence("TEST_EXTERNAL_MATERIAL_OWNER", batchId,
                receipt.getReceiptId(), "1", receipt.getReceiptHash(), batchId,
                DigestUtil.sha256Hex(receipt.getAuditEventId() + ":" + receipt.getReceiptHash()));
        var fact = new MesEdhrVerifiedMaterialGateFact(receipt, proof);
        unitMaterialFacts.put(batchId, fact);
        return fact;
    }

    @BeforeEach
    void setUpDossierRequirementDefaults() {
        TenantContextHolder.setTenantId(0L);
        when(executionSignatureService.recordReleaseSubmission(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new ElectronicSignatureResult(97001L, "VALID", LocalDateTime.of(2026,12,24,9,35),
                        cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.fromRequest(
                                LocalDateTime.of(2026, 12, 24, 9, 35)),
                        "SERVER_CLOCK:2026-12-24T09:35:00", "1", "c".repeat(64), "e".repeat(64), "SHA-256", "digest-format-v2"));
        when(permissionApi.hasAnyPermissions(any(), org.mockito.ArgumentMatchers.eq("mes:pro-edhr-release:reject"))).thenReturn(true);
        when(permissionApi.hasAnyPermissions(any(), org.mockito.ArgumentMatchers.eq("mes:pro-edhr-release:withdraw"))).thenReturn(true);
        installLegacyReleaseUnitPorts();
        mockDossierRequirementState(false, false, false, false, "dossier-hash-all-false");
        mockReleaseCompletenessSourcesAsNotApplicable();
        when(fourMaterialGateService.evaluate(any())).thenAnswer(invocation ->
                readyMaterialGate(invocation.getArgument(0)));
        when(fourMaterialGateService.requireMaterialsReady(any())).thenAnswer(invocation ->
                readyMaterialGate(invocation.getArgument(0)));
        when(adminUserApi.getUser(any())).thenAnswer(invocation -> {
            Long userId = invocation.getArgument(0);
            return user(userId, "用户" + userId);
        });
        when(workTaskService.createReleaseApprovalTaskAfterSubmit(any(), any()))
                .thenAnswer(invocation -> releaseApprovalTask(
                        ((MesProEdhrReleaseTransactionDO) invocation.getArgument(0)).getId(), 9900L));
        when(authoritativeContextPort.require(any())).thenAnswer(invocation -> {
            MesReleaseFinalizationCommand command = invocation.getArgument(0);
            if (command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER) {
                command.setPickListSources(List.of(new MesBatchExecutionPickListSource()
                        .setPickListBindingId(6081L).setPickListId(7081L)
                        .setBindingVersion(1L).setSourceSnapshotHash("pick-snapshot-81")));
            }
            return new MesReleaseFinalizationEvidence()
                    .setIndependentPrerequisiteReceipt(command.getIndependentPrerequisiteReceipt())
                    .setMaterialGateReceipt(command.getMaterialGateReceipt())
                    .setCompletionBackfillReceipt(command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER
                            ? new CompletionBackfillReceipt()
                            .setTenantId(TenantContextHolder.getRequiredTenantId())
                            .setPickListSources(command.getPickListSources())
                            .setReceiptId(command.getCompletionBackfillReceiptId())
                            .setActiveOrderId(command.getActiveOrderId())
                            .setWorkOrderId(command.getWorkOrderId())
                            .setPickListBindingId(command.getPickListBindingId())
                            .setPickListId(command.getPickListId())
                            .setSourceSnapshotHash(command.getSourceSnapshotHash())
                            .setBindingVersion(1)
                            .setCompletionVersion(1)
                            .setCompletionTransactionId("completion-tx")
                            .setCompletionEventId(command.getCompletionEventId())
                            .setBatchRecordId(1L)
                            .setProcessInspectionId(2L)
                            .setBatchRecordSourceIds(List.of(1L))
                            .setProcessInspectionSourceIds(List.of(2L))
                            .setHasActualLoss(false)
                            .setLossDecision("NO_LOSS")
                            .setLossReportStatus("NOT_REQUIRED")
                            .setReceiptHash("completion-receipt")
                            .setIdempotencyKey("completion-idem")
                            .setAuditEventId("completion-audit")
                            .setStatus(CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                            .setIssuedAt(LocalDateTime.now())
                            : null);
        });
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void precheckFailsWhenOrdinaryProcessMissingSubmitSignature() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-NO-SUBMIT-SIGNATURE");
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7101L);
        insertCompletedExecution(task.getExecutionId(), false);

        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_FAIL, result.getDhrStatus());
    }

    @Test
    void precheckDhrCompletenessPassesWithoutOrdinaryReviewApproveTasksWhenFillSignedAndClosed() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-SUBMIT-SIGNED");
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7201L);
        insertCompletedExecution(task.getExecutionId(), true);

        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.getDhrStatus());
    }

    @Test
    void precheckDhrCompletenessPassesWhenBatchSharedFormCenterRouteTaskIsEffective() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-FORMCENTER-SHARED-EFFECTIVE");
        MesProEdhrBatchExecutionTaskDO firstSharedTask = insertApprovedFormCenterRouteTask(batch.getId(), 83001L,
                "LOSS_SHARED", 0);
        MesProEdhrBatchExecutionTaskDO laterSharedTask = insertApprovedFormCenterRouteTask(batch.getId(), 83001L,
                "LOSS_SHARED", 1);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setTaskTotal(2)
                .setTaskApprovedCount(2));
        when(formActionInstanceMapper.selectById(83001L))
                .thenReturn(FormActionInstanceDO.builder()
                        .id(83001L)
                        .instanceCode("FCI-REL-FORMCENTER-SHARED")
                        .tenantId(1L)
                        .policyId(1L)
                        .applicantUserId(10001L)
                        .status(FormInstanceStatus.EFFECTIVE.name())
                        .dataDomain("MES")
                        .systemCode("MES")
                        .objectType("EDHR_ROUTE_FORM")
                        .objectId(String.valueOf(firstSharedTask.getId()))
                        .objectVersion("9001")
                        .actionCode("EDHR_RF_9001_LOSS_SHARED")
                        .objectState("ACTIVE")
                        .idempotencyKey("EDHR_ROUTE_FORM:" + batch.getId() + ":" + firstSharedTask.getId() + ":LOSS_SHARED")
                        .businessContextJson("{}")
                        .formDataJson("{}")
                        .build());

        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.getDhrStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, result.getReleaseStatus());
    }

    @Test
    void dossierRequirementEvidenceBlocksDuplicateSpecialNodeTasks() throws Exception {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-DUP-SPECIAL-NODE");
        insertSpecialTask(batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED);
        insertSpecialTask(batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED);

        Field mapperField = MesProEdhrReleaseServiceImpl.class.getDeclaredField("batchExecutionTaskMapper");
        mapperField.setAccessible(true);
        mapperField.set(releaseService, batchTaskMapper);

        Method method = MesProEdhrReleaseServiceImpl.class.getDeclaredMethod(
                "resolveDossierRequirementEvidence", Long.class, String.class, String.class);
        method.setAccessible(true);
        Object evidence = method.invoke(releaseService, batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                "来料检报告");
        Method failureReason = evidence.getClass().getDeclaredMethod("failureReason");
        failureReason.setAccessible(true);

        assertEquals("来料检报告特殊节点存在重复任务，无法确认放行资料已上传",
                failureReason.invoke(evidence));
    }

    @Test
    void precheckDhrCompletenessIgnoresNotIntegratedSpecialReportTasksWhenOrdinaryEvidenceComplete() {
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-SPECIAL-NODES-NOT-INTEGRATED");
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7251L);
        insertCompletedExecution(task.getExecutionId(), true);
        insertWaitingSpecialTask(batch.getId(), "INCOMING_INSPECTION_REPORT");
        insertWaitingSpecialTask(batch.getId(), "STERILIZATION_REPORT");
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setTaskTotal(3)
                .setTaskApprovedCount(1));

        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.getDhrStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, result.getReleaseStatus());
    }

    @Test
    void legacyDefaultOffCannotDisableFourMaterialGate() {
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-DOSSIER-DEFAULT-OFF");
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7261L);
        insertCompletedExecution(task.getExecutionId(), true);
        insertWaitingSpecialTask(batch.getId(), MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT);
        insertWaitingSpecialTask(batch.getId(), MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_STERILIZATION_REPORT);
        insertWaitingSpecialTask(batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT);
        insertWaitingSpecialTask(batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setTaskTotal(5)
                .setTaskApprovedCount(1));

        when(fourMaterialGateService.evaluate(batch.getId())).thenReturn(new MesProEdhrFourMaterialGateResult(
                MesProEdhrFourMaterialGateResult.STATUS_MATERIALS_PENDING, false, null, List.of()));
        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_FAILED, result.getReleaseStatus());
        assertEquals(4, result.getFailedCheckCount());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER,
                selectCheckItem(result.getReleaseTransactionId(),
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_INCOMING_INSPECTION_REPORT).getCheckResult());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER,
                selectCheckItem(result.getReleaseTransactionId(),
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_STERILIZATION_REPORT).getCheckResult());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER,
                selectCheckItem(result.getReleaseTransactionId(),
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT).getCheckResult());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER,
                selectCheckItem(result.getReleaseTransactionId(),
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD).getCheckResult());
    }

    @Test
    void precheckDossierRequirementFailsForEachEnabledSpecialNodeWithoutSavedAttachment() {
        List<DossierRequirementCase> cases = List.of(
                new DossierRequirementCase(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_INCOMING_INSPECTION_REPORT,
                        true, false, false, false),
                new DossierRequirementCase(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_STERILIZATION_REPORT,
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_STERILIZATION_REPORT,
                        false, true, false, false),
                new DossierRequirementCase(
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT,
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT,
                        false, false, true, false),
                new DossierRequirementCase(
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD,
                        MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD,
                        false, false, false, true));

        for (DossierRequirementCase requirementCase : cases) {
            mockDossierRequirementState(requirementCase.incomingRequired(), requirementCase.sterilizationRequired(),
                    requirementCase.finishedReportRequired(), requirementCase.finishedRecordRequired(),
                    "dossier-hash-" + requirementCase.nodeType());
            MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-DOSSIER-FAIL-"
                    + requirementCase.nodeType());
            MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), randomLongId());
            insertCompletedExecution(task.getExecutionId(), true);
            insertWaitingSpecialTask(batch.getId(), requirementCase.nodeType());
            batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                    .setId(batch.getId())
                    .setTaskTotal(2)
                    .setTaskApprovedCount(1));
            when(fourMaterialGateService.evaluate(batch.getId())).thenReturn(new MesProEdhrFourMaterialGateResult(
                    MesProEdhrFourMaterialGateResult.STATUS_MATERIALS_PENDING, false, null, List.of()));

            MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());
            MesProEdhrReleaseCheckItemDO item =
                    selectCheckItem(result.getReleaseTransactionId(), requirementCase.checkCode());

            assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_FAILED, result.getReleaseStatus(),
                    requirementCase.nodeType());
            assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, item.getCheckResult(),
                    requirementCase.nodeType());
            assertEquals("BLOCKER", item.getSeverity(), requirementCase.nodeType());
            assertTrue(item.getFailureReason().contains("MATERIALS_PENDING"), requirementCase.nodeType());
        }
    }

    @Test
    void precheckMapsFourMaterialReadyGateToPassItems() {
        mockDossierRequirementState(true, false, false, false, "dossier-hash-incoming-required");
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-DOSSIER-PASS-INCOMING");
        MesProEdhrBatchExecutionTaskDO ordinaryTask = insertApprovedOrdinaryTask(batch.getId(), 7271L);
        insertCompletedExecution(ordinaryTask.getExecutionId(), true);
        MesProEdhrBatchExecutionTaskDO specialTask = insertSpecialTask(batch.getId(),
                MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED);
        insertSavedSpecialNodeAttachment(specialTask, "ADD", "SPECIAL_NODE:9001",
                "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee");
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setTaskTotal(2)
                .setTaskApprovedCount(2));

        MesProEdhrReleaseRespVO result = precheckAsUser(10001L, batch.getId());
        MesProEdhrReleaseCheckItemDO item = selectCheckItem(result.getReleaseTransactionId(),
                MesProEdhrReleaseServiceImpl.CHECK_DOSSIER_INCOMING_INSPECTION_REPORT);

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, result.getReleaseStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, item.getCheckResult());
        assertEquals("INFO", item.getSeverity());
    }

    @Test
    void submitIgnoresLegacyDossierRequirementConfigChangeAfterPrecheck() {
        mockDossierRequirementState(false, false, false, false, "dossier-hash-before-submit");
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-DOSSIER-HASH-STALE");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7281L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        mockDossierRequirementState(true, false, false, false, "dossier-hash-after-submit");

        MesProEdhrReleaseRespVO submitted;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            submitted = releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-dossier-hash-stale")
                    .setPassword("owner-sign-secret"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, submitted.getReleaseStatus());
        verify(executionSignatureService).recordReleaseSubmission(eq(10001L), eq(batch.getId()),
                eq(precheck.getReleaseTransactionId()), eq("owner-sign-secret"), any(), any());
    }

    @Test
    void submitCreatesPendingApprovalWhenOwnerSignsAndDhrPasses() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-DHR-PASS-SOURCE-NA");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7301L);
        insertCompletedExecution(task.getExecutionId(), true);

        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, precheck.getReleaseStatus());
        assertEquals(0, precheck.getFailedCheckCount());
        assertEquals(0, precheck.getBlockingCheckCount());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, precheck.getInspectionStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, precheck.getDeviationStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, precheck.getReworkStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, precheck.getScrapStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, precheck.getInventoryStatus());

        MesProEdhrReleaseRespVO submitted;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            submitted = releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-dhr-pass-source-na")
                    .setPassword("owner-sign-secret")
                    .setSubmitReason("DHR 完整且外部来源未接入项按非阻塞信息项处理"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, submitted.getReleaseStatus());
        assertEquals(10001L, submitted.getSubmittedBy());
        assertEquals(null, submitted.getApprovedBy());
        assertNotNull(submitted.getSubmittedAt());
        assertEquals(null, submitted.getApprovedAt());
        assertNotNull(submitted.getReleaseApprovalWorkTaskId());
        verify(executionSignatureService).recordReleaseSubmission(eq(10001L), eq(batch.getId()),
                eq(precheck.getReleaseTransactionId()), eq("owner-sign-secret"), any(), any());
        verify(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
        List<MesProEdhrBatchExecutionSignatureDO> signatures =
                batchSignatureMapper.selectListByBatchExecutionId(batch.getId());
        assertEquals(0, signatures.size());
    }

    @Test
    void submitRecordsTerminalOperationAuditWhenOwnerSignsRelease() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-SUBMIT-AUDIT");
        insertActiveOrderOrigin(batch, 8101L);
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7351L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        clearInvocations(operationAuditService);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            var http = new org.springframework.mock.web.MockHttpServletRequest();
            http.addHeader("X-Signature-Business-Time", "2026-12-23T19:30:00");
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(http));
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("放行负责人");
            releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-terminal-audit")
                    .setPassword("owner-sign-secret")
                    .setSubmitReason("终态审计验证"));
            var event = terminalEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                    precheck.getReleaseTransactionId(), "SUBMIT", "submit-terminal-audit");
            var snapshot = JSON.parseObject(event.getEventSnapshotJson());
            assertEquals(97001L, snapshot.getLong("signatureId"));
            assertEquals("e".repeat(64), event.getSignoffEvidenceHash());
            assertEquals("2026-12-23T19:30", snapshot.getString("businessOccurredAt"));
            assertEquals(LocalDateTime.of(2026, 12, 24, 9, 35), event.getOccurredAt());
            http.removeHeader("X-Signature-Business-Time");
            assertThrows(ServiceException.class, () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId()).setIdempotencyKey("submit-terminal-audit")
                    .setPassword("owner-sign-secret").setSubmitReason("终态审计验证")));
            verify(executionSignatureService).recordReleaseSubmission(any(), any(), any(), any(), any(), any());
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }

        ArgumentCaptor<MesProEdhrOperationAuditCommand> captor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(captor.capture());
        MesProEdhrOperationAuditCommand audit = captor.getValue();
        assertEquals("submit-terminal-audit", audit.getRequestId());
        assertEquals("RELEASE_TRANSACTION", audit.getObjectType());
        assertEquals(String.valueOf(precheck.getReleaseTransactionId()), audit.getObjectId());
        assertEquals(batch.getId(), audit.getBatchExecutionId());
        assertEquals(MesProEdhrReleaseServiceImpl.EVENT_TYPE_SUBMIT, audit.getOperationType());
        assertEquals("mes:pro-edhr-release:submit", audit.getPermissionCode());
        assertEquals("ALLOW", audit.getPermissionDecision());
        assertEquals("SUCCESS", audit.getResultStatus());
        assertTrue(audit.getMetadataJson().contains("\"toStatus\":\"PENDING_APPROVAL\""));
        assertEquals(8101L, JSON.parseObject(audit.getMetadataJson()).getLong("activeOrderId"));
    }

    @Test
    void submitDoesNotCloseReadyBatchBeforeApproval() {
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-PRE-CLOSE-DHR-PASS");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7401L);
        insertCompletedExecution(task.getExecutionId(), true);

        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        LocalDateTime closedAtBeforeSubmit = batchExecutionMapper.selectById(batch.getId()).getClosedAt();

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, precheck.getReleaseStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, precheck.getDhrStatus());

        MesProEdhrReleaseRespVO submitted;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            submitted = releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-pre-close-dhr-pass")
                    .setPassword("owner-sign-secret"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, submitted.getReleaseStatus());
        MesProEdhrBatchExecutionDO pendingBatch = batchExecutionMapper.selectById(batch.getId());
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE, pendingBatch.getStatus());
        assertEquals(closedAtBeforeSubmit, pendingBatch.getClosedAt());
        verify(workTaskService, never()).createArchiveTaskAfterBatchClose(any());
        verify(workTaskService).createReleaseApprovalTaskAfterSubmit(any(), any());
    }

    @Test
    void submitCreatesPendingApprovalWhenRouteReleaseRoleMemberSigns() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-ROLE-MEMBER");
        insertRouteReleaseOwnerRoleRule(batch.getRouteId(), 8802L);
        when(permissionApi.getUserRoleIdListByRoleIds(Set.of(8802L))).thenReturn(Set.of(10002L));
        when(adminUserApi.getUserList(Set.of(10002L))).thenReturn(List.of(user(10002L, "角色放行人")));
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7402L);
        insertCompletedExecution(task.getExecutionId(), true);

        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());

        MesProEdhrReleaseRespVO submitted;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10002L);
            submitted = releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-role-member-dhr-pass")
                    .setPassword("role-owner-sign-secret"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, submitted.getReleaseStatus());
        assertEquals(10002L, submitted.getSubmittedBy());
        assertEquals(null, submitted.getApprovedBy());
        verify(executionSignatureService).recordReleaseSubmission(eq(10002L), eq(batch.getId()),
                eq(precheck.getReleaseTransactionId()), eq("role-owner-sign-secret"), any(), any());
    }

    @Test
    void shouldRejectConcurrentReleaseTerminalWhenPrecheckWasConsumedUnderForUpdateLock() throws Exception {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-CONCURRENT-TERMINAL");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7403L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, precheck.getReleaseStatus());

        MesProEdhrReleaseRespVO released;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            released = releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("submit-ac-m23-primary")
                    .setPassword("owner-sign-secret"));
        }
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, released.getReleaseStatus());

        String releaseServiceSource = Files.readString(sourcePath(
                "yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/"
                        + "MesProEdhrReleaseServiceImpl.java"));
        assertTrue(releaseServiceSource.contains("selectByIdForUpdate"),
                "release terminal transitions must reread the release transaction with selectByIdForUpdate");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-ac-m23-racing-duplicate")
                            .setPassword("owner-sign-secret")));
            assertEquals(PRO_EDHR_RELEASE_PRECHECK_REQUIRED.getCode(), exception.getCode());
        }
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(batch.getId()).size());
    }

    @Test
    void rejectPrecheckPassedReleaseWhenOwnerReturnsAndRecordsAudit() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-OWNER-RETURN");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7451L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        clearInvocations(operationAuditService, workTaskService, gxpAuditService);

        MesProEdhrReleaseRespVO rejected;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("放行负责人");
            rejected = releaseService.reject(new MesProEdhrReleaseRejectReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("reject-owner-return")
                    .setRejectReason("预检后退回补充记录"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_REJECTED, rejected.getReleaseStatus());
        assertEquals(10001L, rejected.getRejectedBy());
        assertEquals("预检后退回补充记录", rejected.getRejectReason());
        verify(workTaskService, never()).validateReleaseApprovalTask(any(), any());
        verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
        ArgumentCaptor<MesProEdhrOperationAuditCommand> captor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).recordInCallerTransaction(captor.capture());
        verify(operationAuditService, never()).record(any());
        var unified = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService).append(unified.capture());
        assertEquals("mes.market-release.reject", unified.getValue().getOperationId());
        assertEquals("PRESENT", unified.getValue().getBeforeState().getState());
        assertEquals("PRESENT", unified.getValue().getAfterState().getState());
        assertEquals("PRECHECK_PASSED", JSON.parseObject(unified.getValue().getBeforeState().getCanonicalJson()).getString("releaseStatus"));
        assertEquals("REJECTED", JSON.parseObject(unified.getValue().getAfterState().getCanonicalJson()).getString("releaseStatus"));
        MesProEdhrOperationAuditCommand audit = captor.getValue();
        assertEquals("reject-owner-return", audit.getRequestId());
        assertEquals(MesProEdhrReleaseServiceImpl.EVENT_TYPE_REJECT, audit.getOperationType());
        assertEquals("mes:pro-edhr-release:reject", audit.getPermissionCode());
        assertTrue(audit.getMetadataJson().contains("\"fromStatus\":\"PRECHECK_PASSED\""));
        assertTrue(audit.getMetadataJson().contains("\"toStatus\":\"REJECTED\""));
    }

    @Test
    void terminalDecisionCannotBeAddedWhenReleaseTransactionAlreadyHasAnotherTerminalDecision() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-ONE-TERMINAL-DECISION");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7453L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        releaseDecisionMapper.insert(MesProEdhrReleaseDecisionDO.builder()
                .releaseTransactionId(precheck.getReleaseTransactionId())
                .batchExecutionId(batch.getId())
                .decisionStatus(MesProEdhrReleaseServiceImpl.STATUS_RELEASED)
                .idempotencyKey("released-before-reject")
                .payloadHash("released-payload")
                .actorUserId(10001L)
                .auditSnapshotJson("{}")
                .decidedAt(LocalDateTime.now())
                .version(1)
                .build());

        MesReleaseFlowBlockerException exception;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            exception = assertThrows(MesReleaseFlowBlockerException.class, () ->
                    releaseService.reject(new MesProEdhrReleaseRejectReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("reject-after-release")
                            .setRejectReason("重复终态")));
        }

        assertEquals(MesReleaseFlowBlockerType.RELEASE_DECISION_ALREADY_FINALIZED,
                exception.getFailure().getBlockers().get(0).getBlockerType());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
    }

    @Test
    void rejectPrecheckPassedReleaseRejectsNonOwner() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-RETURN-NON-OWNER");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7452L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        clearInvocations(operationAuditService, workTaskService);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10002L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.reject(new MesProEdhrReleaseRejectReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("reject-non-owner-return")
                            .setRejectReason("非负责人退回")));
            assertEquals(1_040_750_435, exception.getCode());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        verify(workTaskService, never()).validateReleaseApprovalTask(any(), any());
        verify(operationAuditService, never()).record(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void passwordAloneCannotReplaceSignedDossierEvenWithApprovalTask(boolean hasTask) {
        var batch = insertClosedBatch("BATCH-REL-APPROVE-NO-DOSSIER");
        var precheck = insertPendingApprovalRelease(batch);
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 7901L);
        var request = approvalRequest(precheck, batch, task, "no-dossier", "f".repeat(64), "负责人电子密码放行");
        if (!hasTask) request.setWorkTaskId(null);
        clearInvocations(operationAuditService, workTaskService);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            var error = assertThrows(IllegalStateException.class, () -> releaseService.approve(request));
            assertEquals("请在审批中心或上市放行待办中预览资料后签署放行", error.getMessage());
        }
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0L, releaseDecisionMapper.selectCount());
        verify(approvalSignatureRecordMapper, never()).selectList(any());
        verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
        verify(operationAuditService, never()).record(any());
        verify(upstreamStatePort, never()).closeAfterRelease(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void directInlineApproveForwardsFormalSignatureAndRawCredentialButRequiresSignedDossier(boolean suppliedHash) {
        var batch = insertReadyToCloseBatch("BATCH-REL-INLINE-DOSSIER-GATE");
        var precheck = insertPendingApprovalRelease(batch);
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 7991L);
        String idempotencyKey = "direct-inline-dossier-gate";
        String expectedHash = DigestUtil.sha256Hex(String.join("|", "MES_MARKET_RELEASE_SIGNATURE",
                precheck.getReleaseTransactionId().toString(), "10001", idempotencyKey));
        String rawCredential = "  inline-credential\t ";
        String rawOpinion = "  已核对上市放行资料\n保留原始意见  ";
        var request = approvalRequest(precheck, batch, task, idempotencyKey,
                suppliedHash ? expectedHash : null, rawOpinion)
                .setPassword(rawCredential).setSignatureId(999999L);
        Integer originalVersion = request.getExpectedVersion();
        long originalEventCount = terminalEventMapper.selectCount();
        clearInvocations(executionSignatureService, adminUserApi, authoritativeContextPort,
                workTaskService, operationAuditService, upstreamStatePort, gxpAuditService);
        // The signature writer and upstream evidence owner are external boundaries here.
        // Keep approve, finalization validation, row locks and release writes real.
        when(executionSignatureService.recordMarketReleaseSignature(10001L, batch.getId(),
                precheck.getReleaseTransactionId(), rawCredential, rawOpinion)).thenReturn(97991L);

        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            var error = assertThrows(IllegalStateException.class, () -> releaseService.approve(request));
            assertEquals("请在审批中心或上市放行待办中预览资料后签署放行", error.getMessage());
        }

        verify(executionSignatureService).recordMarketReleaseSignature(10001L, batch.getId(),
                precheck.getReleaseTransactionId(), rawCredential, rawOpinion);
        verify(adminUserApi, never()).reauthenticateForSignature(any(), any());
        var finalization = ArgumentCaptor.forClass(MesReleaseFinalizationCommand.class);
        verify(authoritativeContextPort).require(finalization.capture());
        var command = finalization.getValue();
        assertEquals(MesReleaseFinalizationAction.APPROVE, command.getAction());
        assertEquals(97991L, command.getSignatureId());
        assertEquals(expectedHash, command.getSignoffEvidenceHash());
        assertEquals(10001L, command.getActorUserId());
        assertEquals(rawOpinion, command.getApprovalOpinion());
        assertTrue(command.isPasswordReauthenticated());
        assertNull(command.getApprovalContentPolicyVersion());
        assertNull(command.getSignedDossierManifestJson());
        var persisted = releaseTransactionMapper.selectById(precheck.getReleaseTransactionId());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL, persisted.getReleaseStatus());
        assertEquals(originalVersion, persisted.getVersion());
        assertNull(persisted.getApprovalSignatureId());
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE,
                batchExecutionMapper.selectById(batch.getId()).getStatus());
        assertEquals(0L, releaseDecisionMapper.selectCount());
        assertEquals(originalEventCount, terminalEventMapper.selectCount());
        verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
        verify(workTaskService, never()).createArchiveTaskAfterBatchClose(any());
        verify(upstreamStatePort, never()).closeAfterRelease(any());
        verify(operationAuditService, never()).recordInCallerTransaction(any());
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    void directInlineApproveStopsAtSignatureAuthenticationFailureBeforeFinalization() {
        var batch = insertReadyToCloseBatch("BATCH-REL-INLINE-AUTH-FAIL");
        var precheck = insertPendingApprovalRelease(batch);
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 7992L);
        String rawCredential = "  rejected-inline-credential\t ";
        var request = approvalRequest(precheck, batch, task, "direct-inline-auth-fail", null, "上市放行")
                .setPassword(rawCredential);
        var rejected = new ServiceException(USER_PASSWORD_FAILED);
        clearInvocations(executionSignatureService, adminUserApi, authoritativeContextPort,
                workTaskService, operationAuditService, upstreamStatePort, gxpAuditService);
        when(executionSignatureService.recordMarketReleaseSignature(10001L, batch.getId(),
                precheck.getReleaseTransactionId(), rawCredential, "上市放行")).thenThrow(rejected);

        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            assertEquals(rejected, assertThrows(ServiceException.class, () -> releaseService.approve(request)));
        }

        verify(executionSignatureService).recordMarketReleaseSignature(10001L, batch.getId(),
                precheck.getReleaseTransactionId(), rawCredential, "上市放行");
        verify(adminUserApi, never()).reauthenticateForSignature(any(), any());
        verify(authoritativeContextPort, never()).require(any());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0L, releaseDecisionMapper.selectCount());
        verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
        verify(upstreamStatePort, never()).closeAfterRelease(any());
        verify(operationAuditService, never()).recordInCallerTransaction(any());
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    void withdrawPendingApprovalRoutesThroughUnifiedFinalizer() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-WITHDRAW-FINALIZER");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        clearInvocations(operationAuditService, workTaskService);

        MesProEdhrReleaseRespVO withdrawn;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            withdrawn = releaseService.withdraw(new MesProEdhrReleaseWithdrawReqVO()
                    .setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setIdempotencyKey("withdraw-unified-finalizer")
                    .setWithdrawReason("撤回待审批申请"));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_WITHDRAWN, withdrawn.getReleaseStatus());
        assertEquals(10001L, withdrawn.getWithdrawnBy());
        assertEquals("撤回待审批申请", withdrawn.getWithdrawReason());
        verify(workTaskService).cancelReleaseApprovalTask(precheck.getReleaseTransactionId(), "撤回待审批申请");
        verify(operationAuditService).recordInCallerTransaction(any());
        verify(operationAuditService, never()).record(any());
    }

    @Test
    void signedFinalizationRecordsTerminalAuditWithSignoffEvidence() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-APPROVE-AUDIT");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        MesProEdhrWorkTaskDO approvalTask = releaseApprovalTask(precheck.getReleaseTransactionId(), 7902L);
        when(workTaskService.validateReleaseApprovalTask(any(), any()))
                .thenReturn(approvalTask);
        String signatureUrl = "http://localhost/signature/edhr-release-7902.png";
        String signoffEvidenceHash = DigestUtil.sha256Hex(signatureUrl);
        clearInvocations(operationAuditService);

        MesProEdhrReleaseRespVO approved;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("审批放行人");
            approved = releaseService.finalizeRelease(signedFinalization(approvalRequest(precheck, batch, approvalTask,
                    "approve-terminal-audit", signoffEvidenceHash, "审批中心签名放行")));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_RELEASED, approved.getReleaseStatus());
        assertEquals(signoffEvidenceHash, approved.getApprovalSignoffEvidenceHash());
        verify(workTaskService).completeReleaseApprovalTask(approvalTask.getId(),
                precheck.getReleaseTransactionId(), "APPROVE", "审批中心签名放行");
        ArgumentCaptor<MesProEdhrOperationAuditCommand> captor =
                ArgumentCaptor.forClass(MesProEdhrOperationAuditCommand.class);
        verify(operationAuditService).record(captor.capture());
        MesProEdhrOperationAuditCommand audit = captor.getValue();
        assertEquals("approve-terminal-audit", audit.getRequestId());
        assertEquals(MesProEdhrReleaseServiceImpl.EVENT_TYPE_APPROVE, audit.getOperationType());
        assertEquals("mes:pro-edhr-release:approve", audit.getPermissionCode());
        assertTrue(audit.getMetadataJson().contains("\"signoffEvidenceHash\":\"" + signoffEvidenceHash + "\""));
        assertTrue(audit.getMetadataJson().contains("\"toStatus\":\"RELEASED\""));
    }

    @Test
    void approveHydratesBatchExecutionIdFromReleaseTransactionBeforeMaterialGate() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-APPROVE-HYDRATE-BATCH-ID");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        MesProEdhrWorkTaskDO approvalTask = releaseApprovalTask(precheck.getReleaseTransactionId(), 7905L);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(approvalTask);
        String signatureUrl = "http://localhost/signature/edhr-release-7905.png";
        String signoffEvidenceHash = DigestUtil.sha256Hex(signatureUrl);
        when(fourMaterialGateService.requireMaterialsReady(batch.getId()))
                .thenReturn(readyMaterialGate(batch.getId()));
        when(fourMaterialGateService.requireMaterialsReady(null))
                .thenThrow(new AssertionError("material gate must not receive a null batchExecutionId"));

        MesProEdhrReleaseApproveReqVO request = approvalRequest(precheck, batch, approvalTask,
                "approve-hydrate-batch-id", signoffEvidenceHash, "事务上下文恢复批次编号").setBatchExecutionId(null);

        MesProEdhrReleaseRespVO approved;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("审批放行人");
            approved = releaseService.finalizeRelease(signedFinalization(request));
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_RELEASED, approved.getReleaseStatus());
        assertEquals(batch.getId(), approved.getBatchExecutionId());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"0, false", "10, false", "10, true"})
    // Formal V1/V2 columns: 20261010_edhr_approval_content_v2_draft.sql:2-3.
    // The detail query also reads the review columns from the 20260803 signature and
    // 20260825 simulation migrations, absent from this method's compact H2 schema.
    @org.springframework.test.context.jdbc.Sql(scripts = {"/sql/pqc-signature-contract.sql", "/sql/sa07-read-contract.sql"},
            statements = {
                    "ALTER TABLE system_electronic_signature ADD COLUMN IF NOT EXISTS evidence_format_version varchar(8) NULL",
                    "ALTER TABLE system_electronic_signature ADD COLUMN IF NOT EXISTS command_hash_version varchar(8) NULL",
                    "ALTER TABLE mes_pro_process_pool_submission_review ADD COLUMN IF NOT EXISTS simulated boolean NOT NULL DEFAULT false",
                    "ALTER TABLE mes_pro_process_pool_submission_review ADD COLUMN IF NOT EXISTS review_signature_snapshot_json varchar(1000000000) NULL"
            })
    @org.springframework.test.context.jdbc.Sql(scripts = {"/sql/pqc-signature-contract-clean.sql", "/sql/sa07-read-contract-clean.sql"},
            statements = {"DELETE FROM mes_pro_process_pool_active_order_release_application WHERE id = 5081",
                    "DELETE FROM mes_pro_process_pool_active_order_process_snapshot WHERE active_order_id = 8081"},
            executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD)
    @org.springframework.test.context.jdbc.SqlMergeMode(org.springframework.test.context.jdbc.SqlMergeMode.MergeMode.MERGE)
    void managedActiveOrderApprovalArchivesOpenBatchAndPreservesQuantityDrafts(int initialStatus,
                                                                                boolean missingPick) throws Exception {
        String rawOpinion = "\u00a0\uFEFF  evidence checked\n  user \"opinion\" \\ kept\tsecond line\r\nlast line  \u202f";
        String opinion = "evidence checked\n  user \"opinion\" \\ kept\tsecond line\r\nlast line";
        var jdbc = new JdbcTemplate(dataSource);
        cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSignatureDetailFixture.installJsonFunctions(jdbc);
        var batch = insertCreatedBatch("BATCH-MANAGED-ACTIVE-ORDER");
        var precheck = insertPendingApprovalRelease(batch);
        var quantityDrafts = new java.util.ArrayList<MesProBatchRecordExecutionDO>();
        if (initialStatus == MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS) {
            for (int i = 0; i < 10; i++) {
                Long executionId = randomLongId();
                var quantityTask = insertApprovedOrdinaryTask(batch.getId(), executionId);
                batchTaskMapper.updateById(new MesProEdhrBatchExecutionTaskDO().setId(quantityTask.getId())
                        .setStatus(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_DRAFT));
                var draft = MesProBatchRecordExecutionDO.builder().id(executionId)
                        .executionCode("QUANTITY-" + i).workOrderId(batch.getWorkOrderId())
                        .workOrderCode(batch.getWorkOrderCode()).batchExecutionId(batch.getId())
                        .taskId(quantityTask.getId()).routeProcessId(quantityTask.getRouteProcessId())
                        .batchRecordReportId(quantityTask.getBatchRecordReportId()).batchCode(batch.getBatchCode())
                        .status(0).sheetLayoutJson("{\"rows\":{}}")
                        .cellValuesJson("[{\"rowIndex\":1,\"columnIndex\":1,\"value\":\"10\"}]")
                        .cellValuesHash("a".repeat(64)).fieldAuditRevision(1L)
                        .fieldAuditHeadHash("b".repeat(64)).build();
                executionMapper.insert(draft);
                quantityDrafts.add(executionMapper.selectById(executionId));
            }
            var actualBatchService = new MesProEdhrBatchExecutionServiceImpl();
            org.springframework.test.util.ReflectionTestUtils.setField(actualBatchService, "batchTaskMapper", batchTaskMapper);
            org.springframework.test.util.ReflectionTestUtils.setField(actualBatchService, "executionMapper", executionMapper);
            org.springframework.test.util.ReflectionTestUtils.setField(actualBatchService, "batchExecutionMapper", batchExecutionMapper);
            org.springframework.test.util.ReflectionTestUtils.invokeMethod(actualBatchService, "syncBatchStatus", batch);
            assertEquals(initialStatus, batchExecutionMapper.selectById(batch.getId()).getStatus(),
                    "actual quantity DRAFT tasks project batch IN_PROGRESS");
        }
        long batchRecordSignatures = signatureMapper.selectCount();
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 7981L);
        if (missingPick) {
            batch.setRouteVersionId(1L).setRouteVersionNo("1").setProvisioningStatus("BATCH_READY");
        }
        batch.setTenantId(1L); batchExecutionMapper.updateById(batch);
        TenantContextHolder.setTenantId(1L);
        task.setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId()).setCandidateSourceType("ROLE_GROUP").setCandidateSourceId(77L)
                .setCandidateUserSnapshot("10001").setResponsibilitySourceKey("MES_MANAGEMENT_REPRESENTATIVE").setStatus("TODO")
                .setTaskCode("SA08-TASK").setAssigneeUserId(10001L).setActionUrl("/test/manager-release");
        if (missingPick) {
            // Manager tasks freeze the same tenant|roleId|roleCode|sortedUserIds hash in both fields.
            String candidateHash = DigestUtil.sha256Hex(batch.getTenantId() + "|" + task.getCandidateSourceId() + "|"
                    + task.getResponsibilitySourceKey() + "|" + task.getCandidateUserSnapshot());
            task.setResponsibilitySourceType("ROLE").setResponsibilitySourceVersion(candidateHash)
                    .setResponsibilitySourceDigest(candidateHash).setOwnershipLocked(true);
        }
        actualWorkTasks.insert(task);
        var completion = missingPick ? missingPickCompletion(batch) : null;
        var application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(5081L).setActiveOrderId(8081L).setWorkOrderId(batch.getWorkOrderId()).setWorkOrderCode(batch.getWorkOrderCode())
                .setRouteId(batch.getRouteId()).setRouteVersionId(1L).setBatchCode(batch.getBatchCode())
                .setBatchExecutionId(batch.getId()).setReleaseTransactionId(precheck.getReleaseTransactionId())
                .setReleaseApprovalWorkTaskId(task.getId()).setPqcReleaseWorkTaskId(951L).setPqcDecision("APPROVE")
                .setPqcDecidedBy(10001L).setPqcDecidedAt(LocalDateTime.of(2026,10,4,10,0))
                .setSourceSnapshotHash(missingPick ? completion.getSourceSnapshotHash() : "formal-source")
                .setVersion(5).setApplicationStatus("MANAGER_RELEASE_PENDING")
                .setRequestIdempotencyKey("sa08-request").setBusinessIdempotencyKey("sa08-business");
        application.setTenantId(1L);
        application.setReportSnapshotHash(cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots.recomputeActiveOrderFactsSnapshot(application));
        actualApplications.insert(application);
        var pqcTask = new MesProEdhrWorkTaskDO().setId(application.getPqcReleaseWorkTaskId())
                .setTaskCode("PQC-TASK-951").setTaskType("PQC_PRODUCTION_RELEASE")
                .setBusinessScopeType("RELEASE_APPLICATION").setBusinessScopeId(application.getId())
                .setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId())
                .setAssigneeUserId(application.getPqcDecidedBy()).setStatus("DONE").setReason("APPROVE")
                .setCompletedAt(application.getPqcDecidedAt()).setActionUrl("/test/pqc-release");
        actualWorkTasks.insert(pqcTask);
        assertEquals(951L, pqcTask.getId());
        assertEquals(application.getPqcReleaseWorkTaskId(), pqcTask.getId());
        assertEquals(1, jdbc.update("UPDATE mes_pro_edhr_work_task SET tenant_id=? WHERE id=?",
                application.getTenantId(), pqcTask.getId()));
        var persistedPqcTask = cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderSignatureEvidenceService
                .readPqcTask(actualWorkTasks, application.getPqcReleaseWorkTaskId());
        assertNotNull(persistedPqcTask);
        assertEquals(application.getPqcReleaseWorkTaskId(), persistedPqcTask.getId());
        assertEquals(application.getId(), persistedPqcTask.getBusinessScopeId());
        assertEquals("RELEASE_APPLICATION", persistedPqcTask.getBusinessScopeType());
        assertEquals("PQC_PRODUCTION_RELEASE", persistedPqcTask.getTaskType());
        assertEquals(application.getBatchExecutionId(), persistedPqcTask.getBatchExecutionId());
        assertEquals(application.getWorkOrderId(), persistedPqcTask.getWorkOrderId());
        assertEquals(application.getPqcDecidedBy(), persistedPqcTask.getAssigneeUserId());
        assertEquals("DONE", persistedPqcTask.getStatus());
        assertEquals("APPROVE", persistedPqcTask.getReason());
        assertEquals(application.getPqcDecidedAt(), persistedPqcTask.getCompletedAt());
        var request = missingPick
                ? new MesProEdhrReleaseApproveReqVO().setReleaseTransactionId(precheck.getReleaseTransactionId())
                        .setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId()).setWorkTaskId(task.getId())
                        .setExpectedVersion(releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getVersion())
                        .setIdempotencyKey("APPROVAL-CENTER-MISSING-PICK-7981").setApprovalOpinion(opinion).setPassword("owner-sign-secret")
                        .setOrigin(MesReleaseOrigin.ACTIVE_ORDER).setEntryType("ACTIVE_ORDER_COMPLETION")
                        .setActiveOrderId(application.getActiveOrderId()).setActiveOrderExpectedVersion(5)
                        .setDualProgressCompleted(true).setThreeBackfillsSucceeded(true)
                        .setCompletionBackfillReceiptId(completion.getReceiptId().toString()).setCompletionEventId(completion.getCompletionEventId())
                        .setSourceRelation("FLOW4_COMPLETION_BACKFILL_RECEIPT").setSourceSnapshotHash(completion.getSourceSnapshotHash())
                : approvalRequest(precheck, batch, task, "APPROVAL-CENTER-APPROVE-7981", "verified-signoff", opinion);
        request.setReleaseApplicationId(application.getId());
        if (!missingPick) org.mockito.Mockito.doAnswer(invocation -> {
            MesReleaseFinalizationCommand command = invocation.getArgument(0);
            var pickSource = new MesBatchExecutionPickListSource().setPickListBindingId(6081L).setPickListId(7081L)
                    .setBindingVersion(1L).setSourceSnapshotHash("pick-snapshot-81");
            command.setPickListSources(List.of(pickSource)).setOrigin(MesReleaseOrigin.ACTIVE_ORDER)
                    .setEntryType(request.getEntryType()).setActiveOrderId(application.getActiveOrderId())
                    .setReleaseApplicationId(application.getId()).setWorkOrderId(batch.getWorkOrderId())
                    .setActiveOrderExpectedVersion(5).setDualProgressCompleted(true).setThreeBackfillsSucceeded(true)
                    .setCompletionBackfillReceiptId(request.getCompletionBackfillReceiptId())
                    .setCompletionEventId(request.getCompletionEventId()).setPickListBindingId(request.getPickListBindingId())
                    .setPickListId(request.getPickListId()).setSourceRelation(request.getSourceRelation())
                    .setSourceSnapshotHash(request.getSourceSnapshotHash());
            return new MesReleaseFinalizationEvidence().setMaterialGateReceipt(command.getMaterialGateReceipt())
                    .setCompletionBackfillReceipt(new CompletionBackfillReceipt().setReceiptId("completion-81")
                            .setTenantId(1L).setActiveOrderId(8081L).setWorkOrderId(batch.getWorkOrderId())
                            .setPickListSources(List.of(pickSource)).setSourceSnapshotHash(command.getSourceSnapshotHash())
                            .setCompletionVersion(1).setCompletionTransactionId("completion-tx-81")
                            .setCompletionEventId("completion-event-81").setBatchRecordId(81L).setProcessInspectionId(82L)
                            .setBatchRecordSourceIds(List.of(81L)).setProcessInspectionSourceIds(List.of(82L))
                            .setHasActualLoss(false).setLossDecision("NO_LOSS").setLossReportStatus("NOT_REQUIRED")
                            .setReceiptHash("completion-hash-81").setIdempotencyKey("completion-idem-81")
                            .setAuditEventId("completion-audit-81").setStatus("BACKFILL_SUCCEEDED")
                            .setIssuedAt(LocalDateTime.now()));
        }).when(authoritativeContextPort).require(any());
        var signatures = new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSignaturePersistenceFixture(
                actualSignatures, adminUserApi, new org.springframework.jdbc.datasource.DataSourceTransactionManager(dataSource));
        signatures.registerAuditActor(1L, 10001L, "manager-10001", "Manager");
        var readiness = missingPick ? missingPickReadiness(completion) : org.mockito.Mockito.mock(MesProductionReleaseBusinessReadinessService.class);
        if (!missingPick) {
            when(readiness.resolveActiveOrderFormalFactsReadiness(any(), any())).thenReturn(
                    new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadiness(
                            "PASS","PASS","PASS","PASS","PASS","PASS",6,0,0,"{\"items\":[]}","business-hash",List.of()));
        }
        var directory = org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.service.user.AdminUserService.class);
        when(directory.getUser(10001L)).thenReturn(new cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO().setId(10001L).setNickname("Manager"));
        var auditWriter = new MesProEdhrOperationAuditServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(auditWriter,"auditEventMapper",actualOperationAudits);
        var realManager = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalServiceImpl(
                actualApplications,releaseTransactionMapper,terminalEventMapper,actualWorkTasks,batchExecutionMapper,batchTaskMapper,
                new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseSignoffService(signatures.query),
                readiness,new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseAuditRecorder(auditWriter,directory));
        org.springframework.test.util.ReflectionTestUtils.setField(realManager, "workTaskService", workTaskService);
        when(managerApprovalService.isManagedReleaseTransaction(any())).thenAnswer(inv -> realManager.isManagedReleaseTransaction(inv.getArgument(0)));
        when(managerApprovalService.prepareForFinalization(any(),any())).thenAnswer(inv -> realManager.prepareForFinalization(inv.getArgument(0),inv.getArgument(1)));
        when(managerApprovalService.completeAfterFinalization(any(),any(),any(),any())).thenAnswer(inv -> realManager.completeAfterFinalization(inv.getArgument(0),inv.getArgument(1),inv.getArgument(2),inv.getArgument(3)));
        when(batchTraceabilityService.getTraceability(batch.getId())).thenReturn(
                new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO()
                        .setOrigins(List.of(new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO.Origin()
                                .setId(9081L).setActiveOrderId(8081L).setWorkOrderId(batch.getWorkOrderId())
                                .setSourceSnapshotHash(request.getSourceSnapshotHash()))));
        var active = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO()
                .setId(8081L).setLeaderUserId(10001L).setWorkOrderId(batch.getWorkOrderId()).setRouteId(batch.getRouteId())
                .setActiveStatus("ACTIVE").setVersion(5);
        active.setTenantId(1L);
        actualActiveOrders.insert(active);
        var persistedActive = actualActiveOrders.selectById(active.getId());
        assertNotNull(persistedActive);
        assertEquals(application.getActiveOrderId(), persistedActive.getId());
        assertEquals(application.getTenantId(), persistedActive.getTenantId());
        assertEquals(application.getWorkOrderId(), persistedActive.getWorkOrderId());
        assertEquals(application.getVersion(), persistedActive.getVersion());
        if (missingPick) {
            org.mockito.Mockito.doAnswer(call -> {
                realManager.preflightApprovalCenterReview(call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3));
                return null;
            }).when(managerApprovalService).preflightApprovalCenterReview(any(), any(), any(), any());
        }
        Long pqcSignatureId;
        Long signatureId;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            var operator = new cn.iocoder.yudao.framework.security.core.LoginUser();
            operator.setId(10001L); operator.setTenantId(1L); operator.setUserType(2);
            operator.setInfo(java.util.Map.of("username", "manager-10001",
                    cn.iocoder.yudao.framework.security.core.LoginUser.INFO_KEY_NICKNAME, "Manager"));
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(operator);
            // Explicit upstream fixture through the real kernel, not the full PQC approve workflow.
            String pqcOpinion = "PQC upstream evidence checked\nindependent production release opinion";
            String pqcSubject = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter
                    .encodeSubjectId(batch.getId(), "PQC_RELEASE", null, null, null, null, null, null, null,
                            "PQC_RELEASE_APPLICATION", application.getId(), "PQC生产放行", "PQC_RELEASE",
                            null, null, null, null);
            String pqcOpinionSubject = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter
                    .withOpinionSource(pqcSubject, pqcOpinion);
            var pqcSigned = signatures.transactions.execute(status -> signatures.writer.sign(
                    new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand(
                            "MES", "PQC_RELEASE", "MES_BATCH_RECORD", pqcOpinionSubject,
                            cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter
                                    .subjectVersion(pqcOpinionSubject),
                            "test-only", pqcOpinion, "PQC-UPSTREAM-FIXTURE-5081-951", null, null)));
            pqcSignatureId = pqcSigned.signatureId();
            var pqcVerified = signatures.query.verifyEvidence(pqcSignatureId);
            assertEquals("VALID", pqcVerified.verificationStatus());
            assertEquals("CONSISTENT", pqcVerified.digestStatus());
            assertEquals("CONSISTENT", pqcVerified.timeConsistencyStatus());
            assertEquals("CONSISTENT", pqcVerified.auditBindingStatus());
            assertEquals(pqcOpinion, signatures.query.getById(pqcSignatureId).reason());
            var pqcReceipt = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseDecisionResult()
                    .setApplicationId(application.getId()).setPqcReleaseWorkTaskId(pqcTask.getId())
                    .setBatchExecutionId(batch.getId()).setSignatureId(pqcSignatureId).setDecision("APPROVE")
                    .setDecidedBy(application.getPqcDecidedBy()).setDecidedAt(application.getPqcDecidedAt())
                    .setStatus(application.getApplicationStatus()).setVersion(application.getVersion())
                    .setSourceSnapshotHash(application.getSourceSnapshotHash()).setReportSnapshotHash(application.getReportSnapshotHash())
                    .setBatchRecordEvidenceIds(List.of()).setProcessInspectionEvidenceIds(List.of())
                    .setProcessInspectionFormCenterInstanceIds(List.of()).setLossReportEvidenceIds(List.of())
                    .setLossReportFormCenterInstanceIds(List.of()).setLossReportFieldAuditIds(List.of())
                    .setLossReportFieldAuditHeadHashes(List.of());
            actualApplications.updateById(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO()
                    .setId(application.getId()).setDossierSummaryJson(JSON.toJSONString(pqcReceipt)));
            var storedPqcApplication = actualApplications.selectById(application.getId());
            String formalSnapshot = cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots
                    .recomputeActiveOrderFactsSnapshot(storedPqcApplication);
            assertEquals(application.getReportSnapshotHash(), formalSnapshot);
            actualApplications.updateById(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO()
                    .setId(application.getId()).setReportSnapshotHash(formalSnapshot));
            var legacy = signatures.bpm(10001L, task.getId(), rawOpinion);
            assertEquals(opinion, actualSignatures.selectById(legacy.getUnifiedSignatureId()).getReason());
            MesReleaseFinalizationCommand finalization;
            ElectronicSignatureResult recorded;
            if (missingPick) {
                var pqc = signatures.verifiedFacts.requireVerifiedFact(pqcSignatureId);
                var prepared = prepareMissingPickApproval(batch, task, storedPqcApplication, readiness, completion,
                        pqcSignatureId, pqc.evidenceHash(), pqc.auditEventId());
                assertEquals(EdhrReleaseContentVersions.MISSING_PICK_V3, prepared.contentPolicyVersion());
                var content = ApprovalContentJson.parse(prepared.canonicalBusinessContentJson());
                finalization = new MesReleaseFinalizationCommand();
                org.springframework.beans.BeanUtils.copyProperties(request, finalization);
                finalization.setAction(MesReleaseFinalizationAction.APPROVE).setPasswordReauthenticated(true)
                        .setMaterialGateRequired(false)
                        .setApprovalContentPolicyVersion(prepared.contentPolicyVersion())
                        .setSignedDossierManifestJson(ApprovalContentJson.canonical(content.at("/finalization/materialManifest")));
                recorded = signatures.signReleaseContent(10001L, task.getId(), precheck.getReleaseTransactionId(),
                        prepared.subjectVersion(), request.getIdempotencyKey(), opinion, content);
            } else {
                finalization = signedFinalization(request).setMaterialGateRequired(false);
                recorded = signatures.signRelease(10001L, task.getId(), precheck.getReleaseTransactionId(),
                        request.getExpectedVersion().toString(), request.getIdempotencyKey(), opinion,
                        finalization.getSignedDossierManifestJson());
            }
            signatureId = recorded.signatureId();
            org.springframework.test.util.ReflectionTestUtils.setField(realManager, "centerSignatureFacts", signatures.verifiedFacts);
            assertNotEquals(pqcSignatureId, signatureId);
            var verified = signatures.query.verifyEvidence(signatureId);
            assertEquals("VALID", verified.verificationStatus(), verified.reasonCodes().toString());
            assertEquals("CONSISTENT", verified.digestStatus());
            assertEquals("CONSISTENT", verified.timeConsistencyStatus());
            assertEquals("CONSISTENT", verified.auditBindingStatus());
            var signedOpinion = actualSignatures.selectById(signatureId);
            assertEquals(opinion, signedOpinion.getReason());
            assertEquals(opinion, JSON.parseObject(signedOpinion.getCanonicalContentJson()).getString("reason"));
            assertEquals("V2", verified.evidenceFormatVersion());
            String subjectId = "EDHR_RELEASE:" + precheck.getReleaseTransactionId();
            finalization.setSignatureId(signatureId).setSignoffSubjectId(subjectId).setSignoffEvidenceHash(recorded.evidenceHash());
            // Wrong task/source/actor/tenant/hash must not advance the persisted release graph.
            var wrongSource = signatures.bpm(10001L,task.getId(),rawOpinion,
                    cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.DCC,"EDHR_WORK_TASK");
            for (String invalid : List.of("task","source","actor","tenant","hash")) {
                finalization.setWorkTaskId(task.getId()).setSignoffSubjectId(subjectId).setSignoffEvidenceHash(recorded.evidenceHash());
                security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
                TenantContextHolder.setTenantId(1L);
                switch (invalid) {
                    case "task" -> finalization.setWorkTaskId(9999L);
                    case "source" -> finalization.setSignoffSubjectId(wrongSource.getSubjectId()).setSignoffEvidenceHash(wrongSource.getEvidenceHash());
                    case "actor" -> security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10002L);
                    case "tenant" -> TenantContextHolder.setTenantId(2L);
                    case "hash" -> finalization.setSignoffEvidenceHash("b".repeat(64));
                }
                assertThrows(RuntimeException.class, () -> releaseService.finalizeRelease(finalization),invalid);
                assertEquals("PENDING_APPROVAL",releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus(),invalid);
                assertEquals("MANAGER_RELEASE_PENDING",actualApplications.selectById(application.getId()).getApplicationStatus(),invalid);
                assertEquals("TODO",actualWorkTasks.selectById(task.getId()).getStatus(),invalid);
                assertEquals(0L,releaseDecisionMapper.selectCount(),invalid);
                assertEquals(0L,actualOperationAudits.selectCount(),invalid);
            }
            finalization.setWorkTaskId(task.getId()).setSignoffSubjectId(subjectId).setSignoffEvidenceHash(recorded.evidenceHash());
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            TenantContextHolder.setTenantId(1L);
            for (int forbiddenStatus : List.of(15, 25, 50, 60)) {
                batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                        .setId(batch.getId()).setStatus(forbiddenStatus));
                ServiceException error = assertThrows(ServiceException.class, () -> releaseService.finalizeRelease(finalization));
                assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID.getCode(), error.getCode());
                assertEquals(forbiddenStatus, batchExecutionMapper.selectById(batch.getId()).getStatus());
                assertEquals("PENDING_APPROVAL", releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
                assertEquals("MANAGER_RELEASE_PENDING", actualApplications.selectById(application.getId()).getApplicationStatus());
                assertEquals("TODO", actualWorkTasks.selectById(task.getId()).getStatus());
                assertEquals(0L, releaseDecisionMapper.selectCount());
                assertEquals(0L, actualOperationAudits.selectCount());
                verify(upstreamStatePort, never()).closeAfterRelease(any());
            }
            batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                    .setId(batch.getId()).setStatus(initialStatus));
            when(workTaskService.getReleaseApprovalTaskForReview(task.getId(),null)).thenReturn(task);
            var approvalAdapter = new cn.iocoder.yudao.module.mes.approval.MesProEdhrApprovalTaskAdapter(
                    workTaskService, releaseService, new cn.iocoder.yudao.module.mes.approval.MesManagerReleaseCompletedActorResolver(
                    actualWorkTasks, releaseTransactionMapper));
            var reviewContext = cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext.of(10001L,
                    cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode.EDHR,"EDHR_WORK_TASK",
                    String.valueOf(task.getId()),String.valueOf(task.getId()),null,
                    cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskReviewResult.APPROVE,opinion,request.getPassword(),false)
                    .setSignatureSubjectId(legacy.getSubjectId()).setSignatureEvidenceHash(legacy.getEvidenceHash());
            long signatureRecords = actualSignatures.selectCount();
            if (missingPick) {
                var missingPreview = assertThrows(MesReleaseFlowBlockerException.class, () -> approvalAdapter.review(reviewContext));
                assertEquals("missing pick list requires the V3 approval content policy", missingPreview.getMessage());
            } else {
                var missingPreview = assertThrows(IllegalStateException.class, () -> approvalAdapter.review(reviewContext));
                assertEquals("请在审批中心或上市放行待办中预览资料后签署放行", missingPreview.getMessage());
            }
            assertEquals(0L, releaseDecisionMapper.selectCount());
            releaseService.finalizeRelease(finalization);
            var first = releaseTransactionMapper.selectById(precheck.getReleaseTransactionId());
            assertEquals(signatureId, first.getApprovalSignatureId());
            assertEquals(signedOpinion.getReason(), reviewContext.getReason());
            assertEquals(opinion, first.getApprovalOpinion());
            assertEquals(opinion, actualWorkTasks.selectById(task.getId()).getRemark());
            verify(upstreamStatePort).closeAfterRelease(argThat(command ->
                    command.getActiveOrderId().equals(8081L) && command.getActiveOrderExpectedVersion().equals(5)
                            && command.getReleaseDecisionId().equals(first.getReleaseDecisionId())
                            && String.valueOf(signatureId).equals(command.getParentSignatureRecordId())));
            verify(gxpAuditService).append(argThat(a -> "mes.market-release.approve".equals(a.getOperationId())
                    && String.valueOf(signatureId).equals(a.getSignatureRecordId())));
            var approvalAudit = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
            verify(gxpAuditService, atLeastOnce()).append(approvalAudit.capture());
            var marketAudit = approvalAudit.getAllValues().stream()
                    .filter(a -> "mes.market-release.approve".equals(a.getOperationId())).findFirst().orElseThrow();
            assertEquals(opinion, JSON.parseObject(marketAudit.getAfterState().getCanonicalJson()).getString("approvalOpinion"));
            assertEquals("SYSTEM", marketAudit.getReasonSource());
            assertEquals("上市放行已完成正式审批", marketAudit.getReason());
            long decisions = releaseDecisionMapper.selectCount();
            long auditCount = actualOperationAudits.selectCount();
            clearInvocations(upstreamStatePort,gxpAuditService);
            releaseService.finalizeRelease(finalization);
            assertEquals(signatureRecords,actualSignatures.selectCount());
            assertEquals(decisions,releaseDecisionMapper.selectCount());
            assertEquals(auditCount,actualOperationAudits.selectCount());
            verify(upstreamStatePort,never()).closeAfterRelease(any());
            var replay = new MesProEdhrReleaseApproveReqVO().setReleaseTransactionId(precheck.getReleaseTransactionId())
                    .setWorkTaskId(task.getId()).setExpectedVersion(request.getExpectedVersion()).setIdempotencyKey(request.getIdempotencyKey())
                    .setSignoffSubjectId(subjectId).setSignoffEvidenceHash(recorded.evidenceHash()).setApprovalOpinion(opinion)
                    .setSignatureId(pqcSignatureId);
            assertThrows(IllegalStateException.class, () -> realManager.prepareForFinalization(10001L, replay));
            replay.setSignatureId(signatureId);
            assertTrue(realManager.prepareForFinalization(10001L, replay).isReplayed());
            assertEquals(signatureId, replay.getSignatureId());
        }
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED,
                batchExecutionMapper.selectById(batch.getId()).getStatus());
        for (var draft : quantityDrafts) {
            assertEquals(draft, executionMapper.selectById(draft.getId()), "quantity values, audit head and DRAFT status remain unchanged");
            assertEquals(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_DRAFT,
                    batchTaskMapper.selectById(draft.getTaskId()).getStatus());
        }
        assertEquals(batchRecordSignatures, signatureMapper.selectCount(), "market release does not sign quantity drafts");
        var released = releaseTransactionMapper.selectById(precheck.getReleaseTransactionId());
        assertEquals("RELEASED", released.getReleaseStatus());
        assertEquals(signatureId, released.getApprovalSignatureId());
        assertEquals(opinion, released.getApprovalOpinion());
        var decision = releaseDecisionMapper.selectById(released.getReleaseDecisionId());
        assertEquals(opinion, decision.getApprovalOpinion());
        assertEquals(signatureId,JSON.parseObject(decision.getAuditSnapshotJson()).getLong("signatureId"));
        var approvalEvent = terminalEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(released.getId(),"APPROVE",request.getIdempotencyKey());
        assertEquals(opinion, approvalEvent.getOpinion());
        assertEquals(opinion, JSON.parseObject(approvalEvent.getEventSnapshotJson()).getString("opinion"));
        assertEquals(signatureId,JSON.parseObject(approvalEvent.getEventSnapshotJson()).getLong("signatureId"));
        var formalAudit = actualOperationAudits.selectSuccessfulListByActiveOrderId(8081L).stream()
                .filter(a -> "BATCH_RECORD_RELEASE_APPROVED".equals(a.getOperationType())).findFirst().orElseThrow();
        assertEquals(signatureId,JSON.parseObject(formalAudit.getMetadataJson()).getLong("signatureId"));
        jdbc.update("INSERT INTO mes_pro_process_pool_active_order_process_snapshot(active_order_id,work_order_id,route_id,route_version_id,route_process_id,process_id,erp_fixed_quantity_snapshot,production_quantity_factor_snapshot,planned_quantity_snapshot,process_name_snapshot,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                8081L,batch.getWorkOrderId(),batch.getRouteId(),1L,41L,30L,10,1,10,"Process",1L);
        jdbc.update("INSERT INTO mes_pro_process(id,tenant_id,name) VALUES(30,1,'Process')");
        jdbc.update("INSERT INTO mes_pro_route(id,tenant_id,name) VALUES(?,1,'Route')",batch.getRouteId());
        jdbc.update("INSERT INTO mes_pro_work_order(id,tenant_id,code) VALUES(?,1,?)",batch.getWorkOrderId(),batch.getWorkOrderCode());
        var detailService = cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSignatureDetailFixture.detail(
                jdbc,actualActiveOrders,actualEvents,signatures,null,actualApplications,releaseTransactionMapper,actualOperationAudits);
        org.springframework.test.util.ReflectionTestUtils.setField(detailService, "workTaskMapper", actualWorkTasks);
        org.springframework.test.util.ReflectionTestUtils.setField(detailService, "batchExecutionMapper", batchExecutionMapper);
        var batchDetails = new MesProEdhrBatchActiveOrderDetailService(null,
                org.mockito.Mockito.mock(MesMarketReleaseAccess.class),actualActiveOrders,detailService);
        var evidenceReader = new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderSignatureEvidenceService(
                detailService,null,batchDetails,signatures.query,null,null,null,null,null,
                actualApplications,releaseTransactionMapper,actualWorkTasks,batchExecutionMapper,
                new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseSignoffService(signatures.query));
        org.springframework.test.util.ReflectionTestUtils.setField(evidenceReader, "verifiedSignatureFacts", signatures.verifiedFacts);
        var receipts = org.mockito.Mockito.mock(cn.iocoder.yudao.module.bpm.approval.content.ApprovalCenterReceiptService.class);
        var receipt = new cn.iocoder.yudao.module.bpm.dal.dataobject.approval.BpmApprovalReviewReceiptDO();
        var signed = signatures.verifiedFacts.requireVerifiedFact(signatureId);
        if (missingPick) {
            var content = ApprovalContentJson.parse(signed.canonicalContentJson()).path("approvalContent");
            assertEquals(EdhrReleaseContentVersions.MISSING_PICK_V3, content.path("contentPolicyVersion").asText());
            assertEquals(task.getId().toString(), content.at("/workTask/id").asText());
            assertEquals("WARNING", content.at("/release/inventoryStatus").asText());
            assertEquals(ApprovalContentJson.parse("[]"), content.at("/finalization/completionBackfillReceipt/pickListSources"));
            assertEquals(application.getId(), decision.getReleaseApplicationId());
            assertEquals("RELEASED", decision.getDecisionStatus());
            assertNull(decision.getPickListBindingId());
            assertNull(decision.getMaterialGateReceiptId());
            var snapshot = ApprovalContentJson.parse(decision.getAuditSnapshotJson());
            assertEquals(EdhrReleaseContentVersions.MISSING_PICK_V3, snapshot.path("approvalContentPolicyVersion").asText());
            assertEquals(ApprovalContentJson.parse("[]"), snapshot.path("pickListSources"));
            assertFalse(snapshot.hasNonNull("pickListBindingId"));
            var manifest = content.at("/finalization/materialManifest");
            assertEquals("601", manifest.at("/files/0/fileId").asText());
            assertEquals(ApprovalContentJson.canonical(manifest), snapshot.path("signedDossierManifestJson").asText());
            org.mockito.Mockito.doAnswer(call -> signatures.verifiedFacts.requireVerifiedFact(call.getArgument(0)))
                    .when(centerSignatureFacts).requireVerifiedFact(signatureId);
            assertEquals(ApprovalContentJson.canonical(manifest), releaseService.get(released.getId()).getSignedDossierManifestJson());
        }
        receipt.setTenantId(signed.tenantId());
        receipt.setActorId(signed.actorId());
        receipt.setCenterSignatureId(signatureId);
        receipt.setCenterEvidenceHash(signed.evidenceHash());
        receipt.setSubjectVersion(signed.subjectVersion());
        receipt.setActionCode("APPROVE");
        receipt.setResultCode("APPROVE");
        receipt.setResultingStatus("RELEASED");
        receipt.setReason(signed.reason());
        receipt.setIdentityJson(JSON.toJSONString(java.util.Map.of("ownerCode", "EDHR", "sourceTaskType", "EDHR_WORK_TASK",
                "sourceTaskId", task.getId().toString(), "domainSubjectType", "EDHR_RELEASE", "domainSubjectId", released.getId().toString())));
        receipt.setDomainLinksJson(JSON.toJSONString(java.util.Map.of("releaseId", released.getId().toString())));
        when(receipts.findVerified(10001L, request.getIdempotencyKey())).thenReturn(receipt);
        org.springframework.test.util.ReflectionTestUtils.setField(evidenceReader, "centerReceipts", receipts);
        var preservedPqcTask = cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderSignatureEvidenceService
                .readPqcTask(actualWorkTasks, application.getPqcReleaseWorkTaskId());
        assertNotNull(preservedPqcTask);
        assertEquals(persistedPqcTask.getId(), preservedPqcTask.getId());
        assertEquals(persistedPqcTask.getBusinessScopeId(), preservedPqcTask.getBusinessScopeId());
        assertEquals(persistedPqcTask.getBusinessScopeType(), preservedPqcTask.getBusinessScopeType());
        assertEquals(persistedPqcTask.getTaskType(), preservedPqcTask.getTaskType());
        assertEquals(persistedPqcTask.getBatchExecutionId(), preservedPqcTask.getBatchExecutionId());
        assertEquals(persistedPqcTask.getWorkOrderId(), preservedPqcTask.getWorkOrderId());
        assertEquals(persistedPqcTask.getAssigneeUserId(), preservedPqcTask.getAssigneeUserId());
        assertEquals(persistedPqcTask.getStatus(), preservedPqcTask.getStatus());
        assertEquals(persistedPqcTask.getReason(), preservedPqcTask.getReason());
        assertEquals(persistedPqcTask.getCompletedAt(), preservedPqcTask.getCompletedAt());
        assertEquals(signatureId,detailService.getDetail(10001L,8081L).getOperationFacts().get(0).getSignatureId());
        assertEquals(pqcSignatureId, detailService.getDetail(10001L,8081L).getPqcProductionRelease().getSignature().getSignatureId());
        assertEquals("VALID",evidenceReader.getTeam(10001L,8081L,signatureId).verification().verificationStatus());
        assertEquals("VALID",evidenceReader.getBatch(null,8081L,signatureId).verification().verificationStatus());
        assertNotNull(released.getReleaseDecisionId());
        verify(workTaskService, never()).createArchiveTaskAfterBatchClose(any());
        verify(batchTraceabilityService).appendReleaseDecision(argThat(command ->
                command.getOriginId().equals(9081L) && command.getReleaseApplicationId().equals(5081L)
                        && command.getReleaseDecisionId().equals(released.getReleaseDecisionId())));
        // The first upstream closure is captured before replay clears its interactions below.
    }

    private MesFlow6CompletionBackfillReceipt missingPickCompletion(MesProEdhrBatchExecutionDO batch) {
        var snapshot = JsonNodeFactory.instance.objectNode();
        snapshot.putObject("activeOrderBinding").put("id", 8081L).put("tenantId", 1L).put("workOrderId", batch.getWorkOrderId())
                .put("routeId", batch.getRouteId()).put("routeVersionId", batch.getRouteVersionId());
        snapshot.putObject("workOrderBinding").put("id", batch.getWorkOrderId()).put("productId", batch.getProductId())
                .put("batchCode", batch.getBatchCode());
        snapshot.putArray("pickListBindings");
        snapshot.putObject("pickListBindingItems");
        snapshot.putArray("orderExceptions").addObject().put("code", MesOrderException.PICK_LIST_MISSING)
                .put("message", "完工时未找到领料单");
        String raw = snapshot.toString();
        String sourceHash = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.sourceSnapshotHash(raw, "[]");
        String receiptHash = DigestUtil.sha256Hex("completion-81:" + sourceHash);
        return new MesFlow6CompletionBackfillReceipt().setReceiptId(81L).setTenantId(1L).setActiveOrderId(8081L)
                .setWorkOrderId(batch.getWorkOrderId()).setWorkOrderCode(batch.getWorkOrderCode()).setBatchCode(batch.getBatchCode())
                .setRouteId(batch.getRouteId()).setRouteVersionId(batch.getRouteVersionId()).setPickListSources(List.of())
                .setRequestIdempotencyKey("completion-81").setCreatedAt(LocalDateTime.of(2026, 10, 4, 9, 0))
                .setFormalSourceSnapshotJson(raw).setSourceSnapshotHash(sourceHash).setSignatureSnapshotJson("{\"signatureId\":81}")
                .setCompletionVersion(1).setExpectedActiveOrderVersion(4L).setCompletionTransactionId("completion-tx-81")
                .setCompletionEventId("981").setAuditEventId("981").setSourceVersion("1").setReceiptVersion("1")
                .setReceiptHash(receiptHash).setPayloadHash(receiptHash).setStatus(CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setBatchRecordStatus("SUCCESS").setProcessInspectionStatus("SUCCESS").setBatchRecordId(81L).setProcessInspectionId(82L)
                .setBatchRecordSourceIdsJson("[81]").setProcessInspectionSourceIdsJson("[82]")
                .setHasActualLoss(false).setLossConditionFactsJson("[]").setLossQuantity(java.math.BigDecimal.ZERO)
                .setLossReportStatus("NOT_REQUIRED").setZeroLossConfirmationSnapshot("{\"confirmed\":true}");
    }

    private void installMissingPickOwners(MesProEdhrBatchExecutionOriginDO origin,
                                          MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort owner,
                                          MesFlow6CompletionBackfillReceipt completion) {
        // Only upstream owners are doubles: use the real finalization port to bind the evidence to the command.
        var backfills = org.mockito.Mockito.mock(MesProcessPoolActiveOrderCompletionBackfillMapper.class);
        when(backfills.selectListByActiveOrderIdForUpdate(origin.getActiveOrderId())).thenReturn(List.of(
                new MesProcessPoolActiveOrderCompletionBackfillDO().setId(completion.getBatchRecordId())
                        .setActiveOrderId(completion.getActiveOrderId()).setWorkOrderId(completion.getWorkOrderId())
                        .setBackfillType("BATCH_RECORD").setStatus("SUCCESS"),
                new MesProcessPoolActiveOrderCompletionBackfillDO().setId(completion.getProcessInspectionId())
                        .setActiveOrderId(completion.getActiveOrderId()).setWorkOrderId(completion.getWorkOrderId())
                        .setBackfillType("PROCESS_INSPECTION").setStatus("SUCCESS")));
        var picks = org.mockito.Mockito.mock(MesProcessPoolActiveOrderPickListBindingMapper.class);
        when(picks.selectListByActiveOrderId(origin.getActiveOrderId())).thenReturn(List.of());
        var captured = new MesProEdhrBatchTraceabilityRespVO.Origin();
        org.springframework.beans.BeanUtils.copyProperties(origin, captured);
        var link = new MesProEdhrBatchTraceabilityRespVO.TraceLink().setOriginId(origin.getId())
                .setLinkType(MesProEdhrBatchTraceLinkType.ACTIVE_ORDER).setSourceObjectId(origin.getActiveOrderId())
                .setSnapshotJson(completion.getFormalSourceSnapshotJson());
        when(batchTraceabilityService.getTraceability(origin.getBatchExecutionId())).thenReturn(
                new MesProEdhrBatchTraceabilityRespVO().setBatchExecutionId(origin.getBatchExecutionId())
                        .setOrigins(List.of(captured)).setTraceLinks(List.of(link)));
        var port = new MesReleaseAuthoritativeContextPortImpl(releaseTransactionMapper, batchExecutionMapper,
                actualApplications, batchExecutionOriginMapper, actualActiveOrders, backfills, picks, owner, null, batchTraceabilityService);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "materialSelections", materialSelections);
        org.springframework.test.util.ReflectionTestUtils.setField(port, "approvalTasks", actualWorkTasks);
        org.mockito.Mockito.doAnswer(call -> port.require(call.getArgument(0))).when(authoritativeContextPort).require(any());
    }

    private MesProductionReleaseBusinessReadinessService missingPickReadiness(MesFlow6CompletionBackfillReceipt completion) {
        var readiness = new MesProductionReleaseBusinessReadinessService(batchTaskMapper, batchExecutionOriginMapper,
                executionMapper, signatureMapper, attachmentMapper, formActionInstanceMapper, releaseCompletenessService);
        org.springframework.test.util.ReflectionTestUtils.setField(readiness, "orderExceptionReader", orderExceptionReader);
        when(orderExceptionReader.read(any(), org.mockito.ArgumentMatchers.eq(completion.getActiveOrderId()),
                org.mockito.ArgumentMatchers.eq(completion.getWorkOrderId())))
                .thenReturn(MesOrderException.fromSnapshot(completion.getFormalSourceSnapshotJson()));
        when(releaseCompletenessService.evaluateInspectionResult(any())).thenReturn(new MesOrderReleaseCompletenessCheck(
                MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT, "检验结果检查", "INSPECTION", "PASS", "INFO", "QMS",
                "ACTIVE_ORDER", completion.getActiveOrderId().toString(), completion.getWorkOrderCode(), "必检已完成", "无需处理"));
        return readiness;
    }

    private PreparedApprovalContent prepareMissingPickApproval(MesProEdhrBatchExecutionDO batch, MesProEdhrWorkTaskDO task,
            MesProcessPoolActiveOrderReleaseApplicationDO application, MesProductionReleaseBusinessReadinessService readiness,
            MesFlow6CompletionBackfillReceipt completion, Long pqcSignatureId, String pqcEvidenceHash, Long pqcAuditId) {
        var proof = new MesEdhrSourceCreationEvidence("COMPLETION_MAIN_V1", completion.getReceiptId(),
                completion.getReceiptId().toString(), completion.getSourceVersion(), completion.getReceiptHash(),
                Long.valueOf(completion.getAuditEventId()), DigestUtil.sha256Hex("completion-audit-981"));
        var fact = new MesEdhrVerifiedActiveOrderReleaseFact(application.getId(), batch.getId(), application.getReportSnapshotHash(),
                completion.getSourceSnapshotHash(), proof, pqcSignatureId, pqcEvidenceHash, pqcAuditId);
        // Replace the generic pending-release fixture's ten checks with the six formal active-order checks.
        var checks = readiness.resolveActiveOrderFormalFactsReadiness(batch, application);
        assertEquals("WARNING", checks.inventoryStatus());
        var transaction = releaseTransactionMapper.selectById(application.getReleaseTransactionId())
                .setTenantId(application.getTenantId()).setDhrStatus(checks.dhrStatus()).setInspectionStatus(checks.inspectionStatus())
                .setDeviationStatus(checks.deviationStatus()).setReworkStatus(checks.reworkStatus())
                .setScrapStatus(checks.scrapStatus()).setInventoryStatus(checks.inventoryStatus());
        MesProEdhrReleaseServiceImpl producer = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(releaseService);
        producer.produceActiveOrderManagerPrecheck(transaction, batch, checks, fact);
        assertEquals(1, releaseTransactionMapper.updateById(transaction.setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL)));

        var origin = new MesProEdhrBatchExecutionOriginDO().setId(9081L).setTenantId(application.getTenantId())
                .setBatchExecutionId(batch.getId()).setEntryType("ACTIVE_ORDER_COMPLETION").setOriginKey("ACTIVE_ORDER:8081")
                .setActiveOrderId(application.getActiveOrderId()).setWorkOrderId(batch.getWorkOrderId())
                .setCompletionTransactionId(completion.getRequestIdempotencyKey()).setCompletionVersion(completion.getCompletionVersion())
                .setCompletionBackfillReceiptId(completion.getReceiptId()).setCompletionBackfillReceiptHash(completion.getReceiptHash())
                .setHasActualLoss(false).setSourceSnapshotHash(completion.getSourceSnapshotHash()).setBatchProvisionReceiptId(9001L)
                .setBatchProvisionStatus("COMPLETED").setSourceBundleHash(DigestUtil.sha256Hex("bundle-81"))
                .setIdempotencyKey("ACTIVE-ORDER-ORIGIN-8081").setRelationStatus("CAPTURED").setRelationReason(MesOrderException.PICK_LIST_MISSING)
                .setCapturedBy(10001L).setCapturedAt(completion.getCreatedAt());
        batchExecutionOriginMapper.insert(origin);
        when(workTaskService.validateReleaseApprovalTask(task.getId(), null)).thenReturn(task);
        org.mockito.Mockito.doReturn(new MesProEdhrBatchTraceSourcePrecheckRespVO().setBatchExecutionId(batch.getId())
                .setOriginLinkId(origin.getId()).setTraceLinkHash(DigestUtil.sha256Hex("trace-9081"))
                .setSourceSnapshotHash(origin.getSourceSnapshotHash()).setRelationStatus(origin.getRelationStatus()))
                .when(batchTraceabilityService).resolveSourcePrecheck(argThat(c -> batch.getId().equals(c.getBatchExecutionId())));
        org.mockito.Mockito.doReturn(proof).when(sourceCreation).requireCompletionCreation(application.getTenantId(), completion.getReceiptId());
        org.mockito.Mockito.doReturn(new MesEdhrVerifiedMaterialSelection("MANAGED_ACTIVE_ORDER", transaction.getId(), task.getId(),
                DigestUtil.sha256Hex(transaction.getPrecheckSnapshotJson()), null, fact)).when(materialSelections).requireCurrentVerified(
                org.mockito.ArgumentMatchers.eq(application.getTenantId()), argThat(tx -> transaction.getId().equals(tx.getId())),
                argThat(t -> task.getId().equals(t.getId())), org.mockito.ArgumentMatchers.eq(true));
        var owner = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort.class);
        when(owner.requireVerifiedByReceiptId(completion.getReceiptId(), application.getTenantId()))
                .thenReturn(new MesEdhrVerifiedCompletionReceiptFact(completion, proof, completion.getCompletionTransactionId()));
        installMissingPickOwners(origin, owner, completion);
        var dossiers = org.mockito.Mockito.mock(EdhrActiveOrderDossierManifest.class);
        when(dossiers.read(application.getTenantId(), application.getActiveOrderId(), application.getId(), batch.getId(), false))
                .thenReturn(missingPickDossier(application));
        var resolver = new EdhrReleaseContentResolver(releaseService, new EdhrReleasePrecheckContentReader(releaseCheckItemMapper),
                releaseContentValidator, owner, fourMaterialGateService, null);
        org.springframework.test.util.ReflectionTestUtils.setField(resolver, "dossierManifest", dossiers);
        return resolver.prepare(10001L, "EDHR_WORK_TASK", task.getId().toString(), null);
    }

    private EdhrActiveOrderDossierManifest.Snapshot missingPickDossier(MesProcessPoolActiveOrderReleaseApplicationDO application) {
        var manifest = JsonNodeFactory.instance.objectNode().put("tenantId", application.getTenantId().toString())
                .put("activeOrderId", application.getActiveOrderId().toString()).put("applicationId", application.getId().toString())
                .put("batchExecutionId", application.getBatchExecutionId().toString()).put("revision", "1");
        String digest = DigestUtil.sha256Hex("PQC report");
        manifest.putArray("files").addObject().put("attachmentId", "501").put("activeOrderId", application.getActiveOrderId().toString())
                .put("applicationId", application.getId().toString()).put("categoryKey", "OTHER_FILE").put("fileId", "601")
                .put("fileName", "PQC.txt").put("fileSize", "10").put("contentType", "text/plain").put("sha256", digest);
        manifest.put("manifestHash", ApprovalContentJson.hash(manifest));
        return new EdhrActiveOrderDossierManifest.Snapshot(manifest, List.of(
                new PreviewAttachment("601", "PQC.txt", "501", digest, "10", "text/plain", "https://test.invalid/601")));
    }

    @Test
    void approveClosesReadyBatchAndCreatesArchiveTask() {
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-APPROVE-CLOSE-AND-ARCHIVE");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        MesProEdhrWorkTaskDO approvalTask = releaseApprovalTask(precheck.getReleaseTransactionId(), 7906L);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(approvalTask);
        String signatureUrl = "http://localhost/signature/edhr-release-7906.png";
        String signoffEvidenceHash = DigestUtil.sha256Hex(signatureUrl);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("审批放行人");
            releaseService.finalizeRelease(signedFinalization(approvalRequest(precheck, batch, approvalTask,
                    "approve-close-and-archive", signoffEvidenceHash, null)));
        }

        MesProEdhrBatchExecutionDO closed = batchExecutionMapper.selectById(batch.getId());
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED, closed.getStatus());
        assertEquals(10001L, closed.getClosedBy());
        assertNotNull(closed.getClosedAt());
        verify(workTaskService).createArchiveTaskAfterBatchClose(any());
        var audits = ArgumentCaptor.forClass(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class);
        verify(gxpAuditService, atLeastOnce()).append(audits.capture());
        var approvalAudit = audits.getAllValues().stream()
                .filter(audit -> "mes.market-release.approve".equals(audit.getOperationId()))
                .findFirst().orElseThrow();
        assertEquals("上市放行已完成正式审批", approvalAudit.getReason());
        assertEquals("SYSTEM", approvalAudit.getReasonSource());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MANUAL", "SCHEDULED", "ACTIVE_ORDER_COMPLETION"})
    void approveRejectsInProgressBatchWithoutManagedActiveOrderApplication(String entryType) {
        var batch = insertReadyToCloseBatch("BATCH-UNMANAGED-IN-PROGRESS");
        var precheck = insertPendingApprovalRelease(batch);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO().setId(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS));
        var task = releaseApprovalTask(precheck.getReleaseTransactionId(), 7907L);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(task);
        var request = approvalRequest(precheck, batch, task, "unmanaged-in-progress", "verified-signoff", "上市放行")
                .setEntryType(entryType);
        if (!"ACTIVE_ORDER_COMPLETION".equals(entryType)) {
            request.setOrigin(MesReleaseOrigin.valueOf(entryType)).setActiveOrderId(null);
        }
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            if (request.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER) {
                var error = assertThrows(ServiceException.class,
                        () -> releaseService.finalizeRelease(signedFinalization(request)));
                assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID.getCode(), error.getCode());
            } else {
                var error = assertThrows(MesReleaseFlowBlockerException.class, () -> releaseService.approve(request));
                assertEquals(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                        error.getFailure().getBlockers().get(0).getBlockerType());
            }
        }
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS,
                batchExecutionMapper.selectById(batch.getId()).getStatus());
        assertEquals("PENDING_APPROVAL", releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0L, releaseDecisionMapper.selectCount());
        verify(workTaskService, never()).completeReleaseApprovalTask(any(), any(), any(), any());
        verify(workTaskService, never()).createArchiveTaskAfterBatchClose(any());
        verify(upstreamStatePort, never()).closeAfterRelease(any());
    }

    @Test
    void approveRejectsOpenDeviationAfterAcquiringBatchLockAndKeepsReleasePending() {
        MesProEdhrBatchExecutionDO batch = insertReadyToCloseBatch("BATCH-REL-OPEN-DEVIATION-BLOCK");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        MesProEdhrWorkTaskDO approvalTask = releaseApprovalTask(precheck.getReleaseTransactionId(), 7907L);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(approvalTask);
        String signatureUrl = "http://localhost/signature/edhr-release-open-deviation.png";
        String signoffEvidenceHash = DigestUtil.sha256Hex(signatureUrl);
        new JdbcTemplate(dataSource).update("INSERT INTO mes_pro_edhr_deviation "
                        + "(tenant_id, deviation_code, batch_execution_id, status, deleted) "
                        + "VALUES (?, ?, ?, ?, ?)",
                0L, "PC-202610-0091", batch.getId(), "OPEN", false);
        MesProEdhrReleaseApproveReqVO request = approvalRequest(precheck, batch, approvalTask,
                "approve-open-deviation", signoffEvidenceHash, "偏差未关闭不应上市放行");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            security.when(SecurityFrameworkUtils::getLoginUserNickname).thenReturn("审批放行人");
            ServiceException error = assertThrows(ServiceException.class, () -> releaseService.finalizeRelease(signedFinalization(request)));
            assertEquals(PRO_EDHR_DEVIATION_MARKET_RELEASE_BLOCKED.getCode(), error.getCode());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE,
                batchExecutionMapper.selectById(batch.getId()).getStatus());
    }

    @Test
    void approveRejectsIdempotencyPayloadConflictOnReplay() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-APPROVE-IDEMPOTENCY-CONFLICT");
        MesProEdhrReleaseRespVO precheck = insertPendingApprovalRelease(batch);
        MesProEdhrWorkTaskDO approvalTask = releaseApprovalTask(precheck.getReleaseTransactionId(), 7904L);
        when(workTaskService.validateReleaseApprovalTask(any(), any())).thenReturn(approvalTask);
        String signatureUrl = "http://localhost/signature/edhr-release-7904.png";
        String signoffEvidenceHash = DigestUtil.sha256Hex(signatureUrl);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            releaseService.finalizeRelease(signedFinalization(approvalRequest(precheck, batch, approvalTask,
                    "approve-idempotency-conflict", signoffEvidenceHash, "首次批准")));

            MesProEdhrReleaseApproveReqVO changedPayload = approvalRequest(precheck, batch, approvalTask,
                    "approve-idempotency-conflict", signoffEvidenceHash, "修改后的批准意见");
            MesReleaseFlowBlockerException exception = assertThrows(MesReleaseFlowBlockerException.class,
                    () -> releaseService.finalizeRelease(signedFinalization(changedPayload)));
            assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                    exception.getFailure().getBlockers().get(0).getBlockerType());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_RELEASED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
    }

    @Test
    void submitRejectsWhenCurrentUserIsNotRouteReleaseOwner() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-NON-OWNER");
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7501L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10002L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-non-owner")
                            .setPassword("non-owner-secret")
                            .setSubmitReason("非负责人尝试放行")));
            assertEquals(1_040_750_435, exception.getCode());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(batch.getId()).size());
        verify(workTaskService, never()).createReleaseApprovalTaskAfterSubmit(any(), any());
    }

    @Test
    void submitRejectsWhenOwnerSignaturePasswordIsMissingOrInvalid() {
        MesProEdhrBatchExecutionDO missingPasswordBatch = insertClosedBatch("BATCH-REL-MISSING-SIGNATURE");
        insertRouteReleaseOwnerRule(missingPasswordBatch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO missingPasswordTask =
                insertApprovedOrdinaryTask(missingPasswordBatch.getId(), 7601L);
        insertCompletedExecution(missingPasswordTask.getExecutionId(), true);
        MesProEdhrReleaseRespVO missingPasswordPrecheck = precheckAsUser(10001L, missingPasswordBatch.getId());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(missingPasswordPrecheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-missing-owner-signature")
                            .setPassword(" ")));
            assertEquals(1_040_750_436, exception.getCode());
        }
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(missingPasswordPrecheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(missingPasswordBatch.getId()).size());

        MesProEdhrBatchExecutionDO invalidPasswordBatch = insertClosedBatch("BATCH-REL-INVALID-SIGNATURE");
        insertRouteReleaseOwnerRule(invalidPasswordBatch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO invalidPasswordTask =
                insertApprovedOrdinaryTask(invalidPasswordBatch.getId(), 7602L);
        insertCompletedExecution(invalidPasswordTask.getExecutionId(), true);
        MesProEdhrReleaseRespVO invalidPasswordPrecheck = precheckAsUser(10001L, invalidPasswordBatch.getId());
        doThrow(new ServiceException(USER_PASSWORD_FAILED)).when(executionSignatureService)
                .recordReleaseSubmission(eq(10001L), any(), any(), eq("wrong-pass"), any(), any());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(invalidPasswordPrecheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-invalid-owner-signature")
                            .setPassword("wrong-pass")));
            assertEquals(USER_PASSWORD_FAILED.getCode(), exception.getCode());
        }
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(invalidPasswordPrecheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(invalidPasswordBatch.getId()).size());
        verify(workTaskService, never()).createReleaseApprovalTaskAfterSubmit(any(), any());
    }

    @Test
    void submitRejectsWhenOnlyRouteCloseOwnerIsConfigured() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-CLOSE-OWNER-NOT-RELEASE");
        insertRouteCloseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7603L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-close-owner-without-release-owner")
                            .setPassword("owner-sign-secret")
                            .setSubmitReason("关闭负责人不能替代放行负责人")));
            assertEquals(1_040_750_435, exception.getCode());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(batch.getId()).size());
        verify(executionSignatureService, never()).recordReleaseSubmission(any(), any(), any(), any(), any(), any());
    }

    @Test
    void submitRejectsWhenRouteReleaseRoleHasNoEnabledMembers() {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("BATCH-REL-EMPTY-ROLE");
        insertRouteReleaseOwnerRoleRule(batch.getRouteId(), 8803L);
        when(permissionApi.getUserRoleIdListByRoleIds(Set.of(8803L))).thenReturn(Set.of());
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), 7604L);
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            ServiceException exception = assertThrows(ServiceException.class,
                    () -> releaseService.submit(new MesProEdhrReleaseSubmitReqVO()
                            .setReleaseTransactionId(precheck.getReleaseTransactionId())
                            .setIdempotencyKey("submit-empty-release-role")
                            .setPassword("owner-sign-secret")));
            assertEquals(PRO_EDHR_WORK_TASK_CANDIDATE_POOL_EMPTY.getCode(), exception.getCode());
        }

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED,
                releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getReleaseStatus());
        assertEquals(0, batchSignatureMapper.selectListByBatchExecutionId(batch.getId()).size());
        verify(executionSignatureService, never()).recordReleaseSubmission(any(), any(), any(), any(), any(), any());
    }

    @Test
    void precheckCreatesNewRoundAfterRejectionAndReusesThatRoundWithoutChangingHistory() {
        assertRejectedRoundResubmissionPreservesHistory(false);
    }

    @Test
    void precheckWithExplicitRejectedIdCreatesNewRoundAndPreservesHistoryOnReplay() {
        assertRejectedRoundResubmissionPreservesHistory(true);
    }

    private void assertRejectedRoundResubmissionPreservesHistory(boolean explicitRejectedId) {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch("E2E-REL-RETURNED-REJECTED");
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setBatchExecutionCode("EDHRB-1784554940202"));
        batch = batchExecutionMapper.selectById(batch.getId());
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), randomLongId());
        insertCompletedExecution(task.getExecutionId(), true);
        Long transactionId = randomLongId();
        releaseTransactionMapper.insert(MesProEdhrReleaseTransactionDO.builder()
                .id(transactionId)
                .releaseCode("EDHR-REL-RETURNED-" + transactionId)
                .batchExecutionId(batch.getId())
                .batchExecutionCode(batch.getBatchExecutionCode())
                .workOrderId(batch.getWorkOrderId())
                .workOrderCode(batch.getWorkOrderCode())
                .batchCode(batch.getBatchCode())
                .productId(batch.getProductId())
                .productCode(batch.getProductCode())
                .productName(batch.getProductName())
                .routeId(batch.getRouteId())
                .routeCode(batch.getRouteCode())
                .routeName(batch.getRouteName())
                .releaseStatus(MesProEdhrReleaseServiceImpl.STATUS_REJECTED)
                .dhrStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .inspectionStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE)
                .deviationStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE)
                .reworkStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE)
                .scrapStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE)
                .inventoryStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE)
                .requiredCheckCount(6)
                .failedCheckCount(0)
                .blockingCheckCount(0)
                .submittedBy(10001L)
                .submittedAt(LocalDateTime.now())
                .rejectedBy(10002L)
                .rejectedAt(LocalDateTime.now())
                .rejectReason("资料需重新确认")
                .version(1)
                .build());

        String rejectedRoundBefore = JSON.toJSONString(releaseTransactionMapper.selectById(transactionId));
        MesProEdhrReleaseRespVO result = precheckRejectedRoundAsUser(batch.getId(), transactionId, explicitRejectedId);

        assertNotEquals(transactionId, result.getReleaseTransactionId());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, result.getReleaseStatus());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.getDhrStatus());
        assertEquals(0, result.getFailedCheckCount());
        assertEquals(0, result.getBlockingCheckCount());
        assertEquals(rejectedRoundBefore, JSON.toJSONString(releaseTransactionMapper.selectById(transactionId)),
                "rejected round identity, decision, actor, timestamps and version must remain unchanged");
        assertEquals(2, releaseTransactionMapper.selectListByBatchExecutionIds(List.of(batch.getId())).size());

        MesProEdhrReleaseRespVO replay = precheckRejectedRoundAsUser(batch.getId(), transactionId, explicitRejectedId);
        assertEquals(result.getReleaseTransactionId(), replay.getReleaseTransactionId());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED, replay.getReleaseStatus());
        assertEquals(2, releaseTransactionMapper.selectListByBatchExecutionIds(List.of(batch.getId())).size(),
                "repeating precheck must not create another release round");
        assertEquals(rejectedRoundBefore, JSON.toJSONString(releaseTransactionMapper.selectById(transactionId)));
    }

    private MesProEdhrReleaseRespVO precheckRejectedRoundAsUser(
            Long batchId, Long rejectedId, boolean explicitRejectedId) {
        if (!explicitRejectedId) {
            return precheckAsUser(10001L, batchId);
        }
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            return releaseService.precheck(new MesProEdhrReleasePrecheckReqVO().setReleaseTransactionId(rejectedId));
        }
    }

    @Test
    void pageFiltersPendingApprovalBeforeBatchPagination() {
        MesProEdhrBatchExecutionDO pendingBatch = insertClosedBatch(910000L, "BATCH-REL-PENDING-SECOND-PAGE");
        releaseTransactionMapper.insert(MesProEdhrReleaseTransactionDO.builder()
                .id(920000L)
                .releaseCode("EDHR-REL-PENDING-SECOND-PAGE")
                .batchExecutionId(pendingBatch.getId())
                .batchExecutionCode(pendingBatch.getBatchExecutionCode())
                .workOrderId(pendingBatch.getWorkOrderId())
                .workOrderCode(pendingBatch.getWorkOrderCode())
                .batchCode(pendingBatch.getBatchCode())
                .productId(pendingBatch.getProductId())
                .productCode(pendingBatch.getProductCode())
                .productName(pendingBatch.getProductName())
                .routeId(pendingBatch.getRouteId())
                .routeCode(pendingBatch.getRouteCode())
                .routeName(pendingBatch.getRouteName())
                .releaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL)
                .dhrStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .inspectionStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .deviationStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .reworkStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .scrapStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .inventoryStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .requiredCheckCount(6)
                .failedCheckCount(0)
                .blockingCheckCount(0)
                .submittedBy(10001L)
                .submittedAt(LocalDateTime.now())
                .version(1)
                .build());
        for (int i = 1; i <= 20; i++) {
            insertClosedBatch(910000L + i, "BATCH-REL-NO-TX-" + i);
        }
        MesProEdhrReleasePageReqVO reqVO = new MesProEdhrReleasePageReqVO()
                .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL)
                .setBatchExecutionCode(pendingBatch.getBatchExecutionCode());
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);

        PageResult<MesProEdhrReleaseRespVO> page = releaseService.getPage(reqVO);

        assertEquals(1L, page.getTotal());
        assertEquals(1, page.getList().size());
        assertEquals(pendingBatch.getId(), page.getList().get(0).getBatchExecutionId());
        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL,
                page.getList().get(0).getReleaseStatus());
    }

    @Test
    void pageCompletedTraceIncludesReleasedAndTerminalBatchPartitionsBeforePagination() {
        MesProEdhrBatchExecutionDO releasedClosedBatch = insertClosedBatch(930000L, "BATCH-TRACE-RELEASED-CLOSED");
        releaseTransactionMapper.insert(MesProEdhrReleaseTransactionDO.builder()
                .id(931000L)
                .releaseCode("EDHR-REL-COMPLETED-CLOSED")
                .batchExecutionId(releasedClosedBatch.getId())
                .batchExecutionCode(releasedClosedBatch.getBatchExecutionCode())
                .workOrderId(releasedClosedBatch.getWorkOrderId())
                .workOrderCode(releasedClosedBatch.getWorkOrderCode())
                .batchCode(releasedClosedBatch.getBatchCode())
                .productId(releasedClosedBatch.getProductId())
                .productCode(releasedClosedBatch.getProductCode())
                .productName(releasedClosedBatch.getProductName())
                .routeId(releasedClosedBatch.getRouteId())
                .routeCode(releasedClosedBatch.getRouteCode())
                .routeName(releasedClosedBatch.getRouteName())
                .releaseStatus(MesProEdhrReleaseServiceImpl.STATUS_RELEASED)
                .dhrStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .inspectionStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .deviationStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .reworkStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .scrapStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .inventoryStatus(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS)
                .requiredCheckCount(6)
                .failedCheckCount(0)
                .blockingCheckCount(0)
                .submittedBy(10001L)
                .submittedAt(LocalDateTime.now())
                .approvedBy(10001L)
                .approvedAt(LocalDateTime.now())
                .version(1)
                .build());
        MesProEdhrBatchExecutionDO archivedBatch = insertClosedBatch(930001L, "BATCH-TRACE-ARCHIVED");
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(archivedBatch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED));
        MesProEdhrBatchExecutionDO rejectedBatch = insertClosedBatch(930002L, "BATCH-TRACE-REJECTED");
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(rejectedBatch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED));
        insertClosedBatch(930003L, "BATCH-TRACE-STILL-EXECUTING-CLOSED");

        MesProEdhrReleasePageReqVO reqVO = new MesProEdhrReleasePageReqVO()
                .setCompletedTraceOnly(true);
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);

        PageResult<MesProEdhrReleaseRespVO> page = releaseService.getPage(reqVO);
        List<Long> batchIds = page.getList().stream()
                .map(MesProEdhrReleaseRespVO::getBatchExecutionId)
                .toList();

        assertEquals(3L, page.getTotal());
        assertTrue(batchIds.contains(releasedClosedBatch.getId()));
        assertTrue(batchIds.contains(archivedBatch.getId()));
        assertTrue(batchIds.contains(rejectedBatch.getId()));

        reqVO.setPageSize(1);
        reqVO.setListFilters("[{\"key\":\"releaseStatus\",\"operator\":\"contains\",\"value\":\"已放行\"}]");
        PageResult<MesProEdhrReleaseRespVO> filtered = releaseService.getPage(reqVO);
        assertEquals(2L, filtered.getTotal(), "display status must filter the whole database scope before pagination");
        assertEquals(1, filtered.getList().size());
    }

    private MesProEdhrBatchExecutionDO insertClosedBatch(String batchCode) {
        return insertClosedBatch(null, batchCode);
    }

    private void insertActiveOrderOrigin(MesProEdhrBatchExecutionDO batch, Long activeOrderId) {
        batchExecutionOriginMapper.insert(MesProEdhrBatchExecutionOriginDO.builder()
                .batchExecutionId(batch.getId())
                .entryType("ACTIVE_ORDER_COMPLETION")
                .originKey("ACTIVE_ORDER:" + activeOrderId)
                .activeOrderId(activeOrderId)
                .workOrderId(batch.getWorkOrderId())
                .sourceSnapshotHash("active-order-source-" + activeOrderId)
                .batchProvisionReceiptId(9001L)
                .batchProvisionStatus("COMPLETED")
                .sourceCredentialId("active-order-receipt-" + activeOrderId)
                .sourceCredentialHash("active-order-receipt-hash-" + activeOrderId)
                .sourceBundleHash("active-order-bundle-hash-" + activeOrderId)
                .idempotencyKey("ACTIVE-ORDER-ORIGIN-" + activeOrderId)
                .relationStatus("ACTIVE")
                .capturedBy(10001L)
                .capturedAt(LocalDateTime.now())
                .build());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,false", "true,false", "false,true", "true,true"})
    @org.springframework.test.context.jdbc.Sql(statements = {
            "DELETE FROM mes_pro_process_pool_active_order_release_application WHERE id IN (5071,5072)",
            "DELETE FROM mes_pro_edhr_work_task WHERE id IN (7971,7972)"},
            executionPhase = org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD)
    @org.springframework.test.context.jdbc.SqlMergeMode(org.springframework.test.context.jdbc.SqlMergeMode.MergeMode.MERGE)
    void managedNegativeDecisionPersistsOrRollsBackOriginalGraph(boolean withdraw, boolean failHandoff) {
        var batch = insertClosedBatch("MARKET-NEGATIVE");
        var pending = insertPendingApprovalRelease(batch);
        var transaction = releaseTransactionMapper.selectById(pending.getReleaseTransactionId());
        var task = releaseApprovalTask(transaction.getId(), withdraw ? 7972L : 7971L).setTaskCode("MARKET-NEGATIVE-" + withdraw)
                .setBatchExecutionId(batch.getId()).setWorkOrderId(batch.getWorkOrderId())
                .setCandidateSourceType("ROLE_GROUP").setCandidateSourceId(77L).setCandidateUserSnapshot("10001")
                .setResponsibilitySourceKey("MES_MANAGEMENT_REPRESENTATIVE").setStatus("TODO")
                .setAssigneeUserId(10001L).setActionUrl("/mes/production-release/manager");
        actualWorkTasks.insert(task);
        var application = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(withdraw ? 5072L : 5071L).setActiveOrderId(withdraw ? 8072L : 8071L).setWorkOrderId(batch.getWorkOrderId())
                .setWorkOrderCode(batch.getWorkOrderCode()).setRouteId(batch.getRouteId()).setRouteVersionId(1L)
                .setBatchCode(batch.getBatchCode()).setBatchExecutionId(batch.getId())
                .setReleaseTransactionId(transaction.getId()).setReleaseApprovalWorkTaskId(task.getId())
                .setPqcReleaseWorkTaskId(withdraw ? 9472L : 9471L).setPqcDecision("APPROVE").setAppliedBy(10001L)
                .setSourceSnapshotHash("negative-formal-source").setVersion(5)
                .setApplicationStatus("MANAGER_RELEASE_PENDING").setRequestIdempotencyKey("negative-request-" + withdraw)
                .setBusinessIdempotencyKey("negative-business-" + withdraw);
        application.setTenantId(0L);
        actualApplications.insert(application);
        var realManager = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalServiceImpl(
                actualApplications, releaseTransactionMapper, terminalEventMapper, actualWorkTasks,
                batchExecutionMapper, batchTaskMapper,
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseSignoffService.class),
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadinessService.class),
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseAuditRecorder.class));
        when(managerApprovalService.isManagedReleaseTransaction(any())).thenAnswer(inv -> realManager.isManagedReleaseTransaction(inv.getArgument(0)));
        when(managerApprovalService.prepareNegativeDecision(any())).thenAnswer(inv -> realManager.prepareNegativeDecision(inv.getArgument(0)));
        org.mockito.Mockito.doAnswer(inv -> { realManager.completeNegativeDecision(inv.getArgument(0), inv.getArgument(1)); return null; })
                .when(managerApprovalService).completeNegativeDecision(any(), any());
        when(executionSignatureService.recordBatchActionSignature(any(), any(), any(), any(), any(), any(), any())).thenReturn(99671L);
        org.mockito.Mockito.doAnswer(inv -> { actualWorkTasks.updateById(new MesProEdhrWorkTaskDO().setId(task.getId()).setStatus("DONE").setReason("REJECT")); return null; })
                .when(workTaskService).completeReleaseApprovalTask(any(), any(), any(), any());
        org.mockito.Mockito.doAnswer(inv -> { actualWorkTasks.updateById(new MesProEdhrWorkTaskDO().setId(task.getId()).setStatus("CANCELED")); return null; })
                .when(workTaskService).cancelReleaseApprovalTask(any(), any());
        when(marketCorrectionService.create(any(), any(), any())).thenReturn(9571L);
        when(nonconformanceReviewService.createFromMarketReleaseRejection(any(), any(), any())).thenReturn(
                new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewRespVO()
                        .setId(9671L).setActiveOrderId(application.getActiveOrderId()).setBatchExecutionId(batch.getId())
                        .setWorkOrderId(batch.getWorkOrderId()).setQaReviewerUserId(10002L).setSourceType("ACTIVE_ORDER")
                        .setSourceId(application.getActiveOrderId()).setReviewStatus("pending_review"));
        if (failHandoff) {
            if (withdraw) doThrow(new IllegalStateException("正式补正交接失败")).when(marketCorrectionService).create(any(), any(), any());
            else doThrow(new IllegalStateException("正式QA交接失败")).when(nonconformanceReviewService)
                    .createFromMarketReleaseRejection(any(), any(), any());
        }
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(10001L);
            Runnable action = () -> {
                if (withdraw) releaseService.withdraw(new MesProEdhrReleaseWithdrawReqVO()
                        .setReleaseTransactionId(transaction.getId()).setWorkTaskId(task.getId())
                        .setExpectedVersion(transaction.getVersion()).setIdempotencyKey("managed-negative")
                        .setWithdrawReason("资料需要补正"));
                else releaseService.reject(new MesProEdhrReleaseRejectReqVO()
                        .setReleaseTransactionId(transaction.getId()).setWorkTaskId(task.getId())
                        .setExpectedVersion(transaction.getVersion()).setIdempotencyKey("managed-negative")
                        .setQaReviewerUserId(10002L).setPassword("fixture-only").setRejectReason("质量证据不充分"));
            };
            if (failHandoff) assertThrows(IllegalStateException.class, action::run);
            else {
                action.run();
                action.run();
                if (!withdraw) {
                    var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
                    var http = new org.springframework.mock.web.MockHttpServletRequest();
                    http.addHeader("X-Signature-Business-Time", "2026-01-01T08:00:00");
                    try {
                        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                                new org.springframework.web.context.request.ServletRequestAttributes(http));
                        var conflict = assertThrows(MesReleaseFlowBlockerException.class, action::run);
                        assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                                conflict.getFailure().getBlockers().get(0).getBlockerType());
                    } finally {
                        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(attributes);
                    }
                }
                var terminal = releaseTransactionMapper.selectById(transaction.getId());
                var stale = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                        () -> releaseService.withdraw(new MesProEdhrReleaseWithdrawReqVO()
                                .setReleaseTransactionId(transaction.getId()).setWorkTaskId(task.getId())
                                .setExpectedVersion(transaction.getVersion()).setIdempotencyKey("stale-page-new-withdrawal")
                                .setWithdrawReason("旧页面再次撤回")));
                assertEquals(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_STATUS_INVALID.getCode(), stale.getCode());
                var unchanged = releaseTransactionMapper.selectById(transaction.getId());
                assertEquals(terminal.getReleaseStatus(), unchanged.getReleaseStatus());
                assertEquals(terminal.getVersion(), unchanged.getVersion());
                assertEquals(terminal.getReleaseDecisionId(), unchanged.getReleaseDecisionId());
            }
        }
        if (failHandoff) {
            assertEquals("PENDING_APPROVAL", releaseTransactionMapper.selectById(transaction.getId()).getReleaseStatus());
            assertEquals(transaction.getVersion(), releaseTransactionMapper.selectById(transaction.getId()).getVersion());
            assertEquals("MANAGER_RELEASE_PENDING", actualApplications.selectById(application.getId()).getApplicationStatus());
            assertEquals(5, actualApplications.selectById(application.getId()).getVersion());
            assertEquals("TODO", actualWorkTasks.selectById(task.getId()).getStatus());
            assertEquals(null, releaseDecisionMapper.selectByTransactionIdForUpdate(transaction.getId()));
            return;
        }
        var persisted = releaseTransactionMapper.selectById(transaction.getId());
        assertEquals(withdraw ? "WITHDRAWN" : "REJECTED", persisted.getReleaseStatus());
        assertEquals(transaction.getVersion() + 1, persisted.getVersion());
        assertEquals(withdraw ? "MARKET_RELEASE_WITHDRAWN" : "MARKET_RELEASE_REJECTED",
                actualApplications.selectById(application.getId()).getApplicationStatus());
        assertEquals("APPROVE", actualApplications.selectById(application.getId()).getPqcDecision());
        assertEquals(withdraw ? "CANCELED" : "DONE", actualWorkTasks.selectById(task.getId()).getStatus());
        var decision = releaseDecisionMapper.selectById(persisted.getReleaseDecisionId());
        assertEquals(application.getId(), decision.getReleaseApplicationId());
        if (withdraw) {
            verify(marketCorrectionService).create(any(), org.mockito.ArgumentMatchers.eq(10001L), org.mockito.ArgumentMatchers.eq("资料需要补正"));
            verify(nonconformanceReviewService, never()).create(any());
            verify(nonconformanceReviewService, never()).createFromMarketReleaseRejection(any(), any(), any());
            verify(executionSignatureService, never()).recordBatchActionSignature(any(), any(), any(), any(), any(), any(), any());
        } else {
            verify(nonconformanceReviewService).createFromMarketReleaseRejection(argThat(req -> application.getActiveOrderId().equals(req.getActiveOrderId())
                    && batch.getId().equals(req.getBatchExecutionId()) && Long.valueOf(10002L).equals(req.getQaReviewerUserId())
                    && req.getSignaturePassword() == null
                    && req.getRemark().equals("上市放行不予批准；原放行事务:" + transaction.getId())),
                    org.mockito.ArgumentMatchers.eq(transaction.getId()), org.mockito.ArgumentMatchers.eq(99671L));
            verify(nonconformanceReviewService, never()).create(any());
            verify(executionSignatureService).recordBatchActionSignature(any(), any(), any(), any(), any(), any(), any());
            verify(marketCorrectionService, never()).create(any(), any(), any());
            assertEquals(99671L, JSON.parseObject(decision.getAuditSnapshotJson()).getLong("signatureId"));
            assertEquals(decision.getPayloadHash(), decision.getSignoffEvidenceHash());
        }
    }

    private MesProEdhrReleaseRespVO insertPendingApprovalRelease(MesProEdhrBatchExecutionDO batch) {
        insertRouteReleaseOwnerRule(batch.getRouteId(), 10001L);
        MesProEdhrBatchExecutionTaskDO task = insertApprovedOrdinaryTask(batch.getId(), randomLongId());
        insertCompletedExecution(task.getExecutionId(), true);
        MesProEdhrReleaseRespVO precheck = precheckAsUser(10001L, batch.getId());
        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(precheck.getReleaseTransactionId())
                .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL)
                .setSubmittedBy(10001L)
                .setSubmittedAt(LocalDateTime.now()));
        return precheck;
    }

    private MesProEdhrWorkTaskDO releaseApprovalTask(Long releaseTransactionId, Long workTaskId) {
        return new MesProEdhrWorkTaskDO()
                .setId(workTaskId)
                .setTaskType(MesProEdhrWorkTaskService.TASK_TYPE_RELEASE_APPROVE)
                .setBusinessScopeType("RELEASE_TRANSACTION")
                .setBusinessScopeId(releaseTransactionId);
    }

    private MesProEdhrReleaseApproveReqVO approvalRequest(MesProEdhrReleaseRespVO precheck,
                                                            MesProEdhrBatchExecutionDO batch,
                                                            MesProEdhrWorkTaskDO approvalTask,
                                                            String idempotencyKey,
                                                            String signoffEvidenceHash,
                                                            String opinion) {
        String sourceSnapshotHash = "snapshot-" + batch.getId();
        return new MesProEdhrReleaseApproveReqVO()
                .setReleaseTransactionId(precheck.getReleaseTransactionId())
                .setBatchExecutionId(batch.getId())
                .setOrigin(MesReleaseOrigin.ACTIVE_ORDER).setEntryType("ACTIVE_ORDER_COMPLETION")
                .setActiveOrderId(8081L).setActiveOrderExpectedVersion(5)
                .setDualProgressCompleted(true).setThreeBackfillsSucceeded(true)
                .setCompletionBackfillReceiptId("completion-81").setCompletionEventId("completion-event-81")
                .setPickListBindingId("6081").setPickListId(7081L)
                .setSourceRelation("ACTIVE_ORDER_COMPLETION").setSourceSnapshotHash(sourceSnapshotHash)
                .setWorkOrderId(batch.getWorkOrderId())
                .setMaterialGateReceiptId("gate-" + batch.getId())
                .setMaterialGateManifestHash("gate-manifest-" + batch.getId())
                .setMaterialGateSourceSnapshotHash(sourceSnapshotHash)
                .setMaterialGateReceipt(new MesReleaseMaterialGateReceipt()
                        .setReceiptId("gate-" + batch.getId())
                        .setBatchExecutionId(batch.getId())
                        .setGateStatus(MesReleaseMaterialGateReceipt.STATUS_MATERIALS_READY)
                        .setMaterialTypeKeys(MesReleaseMaterialGateReceipt.REQUIRED_MATERIAL_TYPES)
                        .setManifestHash("gate-manifest-" + batch.getId())
                        .setSourceSnapshotHash(sourceSnapshotHash)
                        .setMaterialVersionSetHash("version-set-" + batch.getId())
                        .setReceiptHash("gate-receipt-" + batch.getId())
                        .setIssuedBy(10001L)
                        .setAuditEventId("gate-audit-" + batch.getId())
                        .setVersion(1))
                .setWorkTaskId(approvalTask.getId())
                .setExpectedVersion(releaseTransactionMapper.selectById(precheck.getReleaseTransactionId()).getVersion())
                .setIdempotencyKey(idempotencyKey)
                .setPassword("owner-sign-secret")
                .setSignoffEvidenceHash(signoffEvidenceHash)
                .setApprovalOpinion(opinion);
    }

    // Unit boundary: the center verifies the signature and hands its V2 dossier to the finalizer.
    private MesReleaseFinalizationCommand signedFinalization(MesProEdhrReleaseApproveReqVO request) {
        var command = new MesReleaseFinalizationCommand();
        org.springframework.beans.BeanUtils.copyProperties(request, command);
        var manifest = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        manifest.put("tenantId", TenantContextHolder.getRequiredTenantId().toString());
        manifest.put("activeOrderId", request.getActiveOrderId().toString());
        manifest.put("applicationId", "5081");
        manifest.put("batchExecutionId", releaseTransactionMapper.selectById(request.getReleaseTransactionId())
                .getBatchExecutionId().toString());
        manifest.put("revision", "0");
        manifest.putArray("files");
        manifest.put("manifestHash", ApprovalContentJson.hash(manifest));
        return command.setAction(MesReleaseFinalizationAction.APPROVE).setPasswordReauthenticated(true)
                .setApprovalContentPolicyVersion("approval-content-active-order-v2")
                .setSignedDossierManifestJson(ApprovalContentJson.canonical(manifest));
    }

    private MesProEdhrReleaseRespVO precheckAsUser(Long actorUserId, Long batchExecutionId) {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(actorUserId);
            return releaseService.precheck(new MesProEdhrReleasePrecheckReqVO()
                    .setBatchExecutionId(batchExecutionId));
        }
    }

    private Path sourcePath(String relativePath) {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 8 && current != null; i++, current = current.getParent()) {
            Path direct = current.resolve(relativePath);
            Path backend = current.resolve("IntRuoyiBackend").resolve(relativePath);
            if (Files.isRegularFile(direct)) {
                return direct;
            }
            if (Files.isRegularFile(backend)) {
                return backend;
            }
        }
        throw new IllegalStateException("source file not found: " + relativePath);
    }

    private void mockDossierRequirementState(boolean incomingRequired,
                                             boolean sterilizationRequired,
                                             boolean finishedReportRequired,
                                             boolean finishedRecordRequired,
                                             String configHash) {
        when(dossierRequirementSettingService.getRequirementState())
                .thenReturn(new MesProEdhrReleaseDossierRequirementState(
                        incomingRequired,
                        sterilizationRequired,
                        finishedReportRequired,
                        finishedRecordRequired,
                        configHash));
    }

    private void mockReleaseCompletenessSourcesAsNotApplicable() {
        when(releaseCompletenessService.evaluateInspectionResult(any()))
                .thenReturn(notApplicableSource(MesProEdhrReleaseServiceImpl.CHECK_INSPECTION_RESULT,
                        "检验结果检查", "INSPECTION", "QMS"));
        when(releaseCompletenessService.evaluateDeviationClosed(any()))
                .thenReturn(notApplicableSource(MesProEdhrReleaseServiceImpl.CHECK_DEVIATION_CLOSED,
                        "偏差关闭检查", "DEVIATION", "QMS"));
        when(releaseCompletenessService.evaluateReworkClosed(any()))
                .thenReturn(notApplicableSource(MesProEdhrReleaseServiceImpl.CHECK_REWORK_CLOSED,
                        "返工完成检查", "REWORK", "MES"));
        when(releaseCompletenessService.evaluateScrapRecorded(any()))
                .thenReturn(notApplicableSource(MesProEdhrReleaseServiceImpl.CHECK_SCRAP_RECORDED,
                        "报废记录检查", "SCRAP", "MES"));
        when(releaseCompletenessService.evaluateInventoryConsistency(any()))
                .thenReturn(notApplicableSource(MesProEdhrReleaseServiceImpl.CHECK_INVENTORY_CONSISTENCY,
                        "库存一致性检查", "INVENTORY", "WMS"));
    }

    private MesOrderReleaseCompletenessCheck notApplicableSource(String checkCode, String checkName,
                                                                String category, String module) {
        return new MesOrderReleaseCompletenessCheck(checkCode, checkName, category,
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE, "INFO", module,
                "EDHR_BATCH_EXECUTION", "test", "test",
                "该老用例不覆盖 M4 外部来源适配器", "无需处理");
    }

    private MesProEdhrReleaseCheckItemDO selectCheckItem(Long releaseTransactionId, String checkCode) {
        MesProEdhrReleaseCheckItemDO item = releaseCheckItemMapper.selectOne(
                new LambdaQueryWrapperX<MesProEdhrReleaseCheckItemDO>()
                        .eq(MesProEdhrReleaseCheckItemDO::getReleaseTransactionId, releaseTransactionId)
                        .eq(MesProEdhrReleaseCheckItemDO::getCheckCode, checkCode)
                        .eq(MesProEdhrReleaseCheckItemDO::getItemStatus,
                                MesProEdhrReleaseServiceImpl.ITEM_STATUS_OPEN));
        assertNotNull(item, "check item must exist: " + checkCode);
        return item;
    }

    private MesProEdhrBatchExecutionDO insertReadyToCloseBatch(String batchCode) {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch(batchCode);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE)
                .setAggregateHash(null)
                .setClosedBy(null)
                .setClosedAt(null));
        return batchExecutionMapper.selectById(batch.getId());
    }

    private MesProEdhrBatchExecutionDO insertCreatedBatch(String batchCode) {
        MesProEdhrBatchExecutionDO batch = insertClosedBatch(batchCode);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CREATED)
                .setAggregateHash(null)
                .setClosedBy(null)
                .setClosedAt(null));
        return batchExecutionMapper.selectById(batch.getId());
    }

    private MesProEdhrBatchExecutionDO insertClosedBatch(Long id, String batchCode) {
        MesProEdhrBatchExecutionDO batch = MesProEdhrBatchExecutionDO.builder()
                .id(id)
                .batchExecutionCode("EDHR-BATCH-" + randomLongId())
                .workOrderId(randomLongId())
                .workOrderCode("WO-" + randomLongId())
                .batchCode(batchCode)
                .productId(randomLongId())
                .productCode("PRODUCT-" + randomLongId())
                .productName("测试产品")
                .routeId(randomLongId())
                .routeCode("ROUTE-" + randomLongId())
                .routeName("测试路线")
                .status(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED)
                .taskTotal(1)
                .taskApprovedCount(1)
                .blockedCount(0)
                .aggregateHash("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
                .closedBy(10001L)
                .closedAt(LocalDateTime.now())
                .build();
        batchExecutionMapper.insert(batch);
        var persisted = batchExecutionMapper.selectById(batch.getId());
        assertNotNull(persisted);
        unitMaterialSources.put(batch.getId(), unitMaterialSourceHash(persisted));
        return batch;
    }

    private MesProEdhrBatchExecutionTaskDO insertApprovedOrdinaryTask(Long batchExecutionId, Long executionId) {
        MesProEdhrBatchExecutionTaskDO task = MesProEdhrBatchExecutionTaskDO.builder()
                .batchExecutionId(batchExecutionId)
                .nodeType("ROUTE_FORM")
                .routeProcessId(randomLongId())
                .routeProcessSort(1)
                .processId(randomLongId())
                .processCode("PROC-" + randomLongId())
                .processName("普通工序")
                .batchRecordReportId("RPT-" + randomLongId())
                .batchRecordReportName("普通工序记录")
                .batchRecordSort(1)
                .executionMode("SEQUENTIAL")
                .recordCategory("BATCH_RECORD")
                .validationProfile("CONTROLLED_BATCH")
                .requiredPolicy("REQUIRED")
                .ownerRoleKey("PRODUCTION")
                .archiveVisibility("FINAL_DHR")
                .executionId(executionId)
                .status(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED)
                .requiredFlag(Boolean.TRUE)
                .submittedAt(LocalDateTime.now())
                .approvedAt(LocalDateTime.now())
                .build();
        batchTaskMapper.insert(task);
        return task;
    }

    private MesProEdhrBatchExecutionTaskDO insertApprovedFormCenterRouteTask(Long batchExecutionId, Long instanceId,
                                                                            String sharedFormKey,
                                                                            int routeProcessSort) {
        MesProEdhrBatchExecutionTaskDO task = MesProEdhrBatchExecutionTaskDO.builder()
                .batchExecutionId(batchExecutionId)
                .nodeType("ROUTE_FORM")
                .routeProcessId(randomLongId())
                .routeProcessSort(routeProcessSort)
                .processId(randomLongId())
                .processCode("PROC-FC-" + randomLongId())
                .processName("FormCenter 共享表单工序")
                .batchRecordSort(routeProcessSort)
                .instanceScope("BATCH_SHARED")
                .sharedFormKey(sharedFormKey)
                .executionMode("SEQUENTIAL")
                .formSlotType("LOSS_REPORT")
                .formBindingKey(sharedFormKey)
                .formTemplateId(25L)
                .formTemplateNameSnapshot("损耗单")
                .formTemplateVersionId(27L)
                .formTemplateVersionNo("V1.0")
                .formCenterInstanceId(instanceId)
                .recordCategory("ROUTE_FORM")
                .validationProfile("FORM_CENTER")
                .requiredPolicy("REQUIRED")
                .ownerRoleKey("PRODUCTION")
                .archiveVisibility("FINAL_DHR")
                .status(MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED)
                .requiredFlag(Boolean.TRUE)
                .submittedAt(LocalDateTime.now())
                .approvedAt(LocalDateTime.now())
                .build();
        batchTaskMapper.insert(task);
        return task;
    }

    private void insertRouteCloseOwnerRule(Long routeId, Long ownerUserId) {
        assignmentRuleMapper.insert(MesProEdhrWorkTaskAssignmentRuleDO.builder()
                .scopeType("ROUTE")
                .scopeId(routeId)
                .taskType(MesProEdhrWorkTaskService.TASK_TYPE_CLOSE)
                .assigneeUserId(ownerUserId)
                .candidateSourceType("USER")
                .candidateSourceId(ownerUserId)
                .enabled(Boolean.TRUE)
                .build());
    }

    private void insertRouteReleaseOwnerRule(Long routeId, Long ownerUserId) {
        assignmentRuleMapper.insert(MesProEdhrWorkTaskAssignmentRuleDO.builder()
                .scopeType("ROUTE")
                .scopeId(routeId)
                .taskType(MesProEdhrWorkTaskService.TASK_TYPE_RELEASE_APPROVE)
                .assigneeUserId(ownerUserId)
                .candidateSourceType("USER")
                .candidateSourceId(ownerUserId)
                .enabled(Boolean.TRUE)
                .build());
    }

    private void insertRouteReleaseOwnerRoleRule(Long routeId, Long roleId) {
        assignmentRuleMapper.insert(MesProEdhrWorkTaskAssignmentRuleDO.builder()
                .scopeType("ROUTE")
                .scopeId(routeId)
                .taskType(MesProEdhrWorkTaskService.TASK_TYPE_RELEASE_APPROVE)
                .candidateSourceType("ROLE_GROUP")
                .candidateSourceId(roleId)
                .enabled(Boolean.TRUE)
                .build());
    }

    private AdminUserRespDTO user(Long id, String nickname) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname(nickname);
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return user;
    }

    private void insertWaitingSpecialTask(Long batchExecutionId, String nodeType) {
        insertSpecialTask(batchExecutionId, nodeType, MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_WAITING);
    }

    private MesProEdhrBatchExecutionTaskDO insertSpecialTask(Long batchExecutionId, String nodeType, int status) {
        MesProEdhrBatchExecutionTaskDO task = MesProEdhrBatchExecutionTaskDO.builder()
                .batchExecutionId(batchExecutionId)
                .nodeType(nodeType)
                .routeProcessSort(2)
                .processName(nodeType)
                .recordCategory("SPECIAL_REPORT")
                .validationProfile("EXTERNAL_SOURCE")
                .requiredPolicy("REQUIRED")
                .ownerRoleKey("QUALITY")
                .archiveVisibility("FINAL_DHR")
                .status(status)
                .requiredFlag(Boolean.TRUE)
                .submittedAt(status == MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED
                        ? LocalDateTime.now() : null)
                .approvedAt(status == MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED
                        ? LocalDateTime.now() : null)
                .build();
        batchTaskMapper.insert(task);
        return task;
    }

    private void insertSavedSpecialNodeAttachment(MesProEdhrBatchExecutionTaskDO task,
                                                  String action,
                                                  String groupKey,
                                                  String attachmentHash) {
        String nodeType = task.getNodeType();
        attachmentMapper.insert(MesProBatchRecordExecutionAttachmentDO.builder()
                .executionId(0L)
                .batchExecutionId(task.getBatchExecutionId())
                .batchTaskId(task.getId())
                .rowIndex(0)
                .columnIndex(0)
                .fieldKey(nodeType)
                .fieldPath("specialNode." + nodeType)
                .fieldLabel(task.getProcessName())
                .attachmentType("PDF")
                .attachmentGroupKey(groupKey)
                .attachmentAction(action)
                .versionNo(1)
                .fileId(9001L)
                .fileUrl("http://127.0.0.1/files/dossier.pdf")
                .storageConfigId(28L)
                .storagePath("/edhr/dossier.pdf")
                .fileName("dossier.pdf")
                .contentType("application/pdf")
                .fileSize(1024L)
                .sha256("dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd")
                .storageRetentionJson("{\"fileId\":9001,\"retention\":\"special-node\"}")
                .storageRetentionHash("ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff")
                .previousAttachmentHash(
                        "0000000000000000000000000000000000000000000000000000000000000000")
                .attachmentHash(attachmentHash)
                .operatorId(10001L)
                .operatorName("生产负责人")
                .operatedAt(LocalDateTime.now())
                .reasonCategory("SPECIAL_NODE_ATTACHMENT")
                .reasonText("测试保存资料附件")
                .build());
    }

    private void insertCompletedExecution(Long executionId, boolean includeSubmitSignature) {
        executionMapper.insert(MesProBatchRecordExecutionDO.builder()
                .id(executionId)
                .executionCode("BRE-" + randomLongId())
                .templateId(randomLongId())
                .templateCode("TPL-" + randomLongId())
                .templateName("普通工序模板")
                .workOrderId(randomLongId())
                .workOrderCode("WO-" + randomLongId())
                .routeProcessId(randomLongId())
                .batchRecordReportId("RPT-" + randomLongId())
                .batchCode("BATCH")
                .status(4)
                .sheetLayoutJson("{\"rows\":{}}")
                .metaJson("{}")
                .executionSnapshotJson("{\"layout\":{\"rows\":{}},\"fields\":[]}")
                .cellValuesJson("[{\"rowIndex\":1,\"columnIndex\":1,\"value\":\"已填写\"}]")
                .cellValuesHash("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
                .fieldAuditRevision(1L)
                .fieldAuditHeadHash("cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc")
                .submittedBy(10001L)
                .submittedAt(LocalDateTime.now())
                .closedAt(LocalDateTime.now())
                .domainTraceStatus("VERIFIED")
                .build());
        if (includeSubmitSignature) {
            signatureMapper.insert(MesProBatchRecordExecutionSignatureDO.builder()
                    .executionId(executionId)
                    .actorId(10001L)
                    .actorName("生产填写人")
                    .actionType("SUBMIT")
                    .signatureMode("PASSWORD")
                    .passwordVerified(Boolean.TRUE)
                    .signedAt(LocalDateTime.now())
                    .fieldAuditRevision(1L)
                    .fieldAuditHeadHash("cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc")
                    .cellValuesHash("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
                    .build());
        }
    }

    private MesProEdhrFourMaterialGateResult readyMaterialGate(Long batchExecutionId) {
        List<MesProBatchRecordExecutionAttachmentDO> materials =
                MesProEdhrFourMaterialGateService.REQUIRED_MATERIAL_TYPES.stream()
                        .map(node -> MesProBatchRecordExecutionAttachmentDO.builder()
                                .batchExecutionId(batchExecutionId)
                                .batchTaskId(Math.abs((long) node.hashCode()))
                                .fieldKey(node)
                                .attachmentGroupKey(node)
                                .build())
                        .toList();
        return new MesProEdhrFourMaterialGateResult(
                MesProEdhrFourMaterialGateResult.STATUS_MATERIALS_READY, true,
                "gate-manifest-" + batchExecutionId, materials);
    }

    private record DossierRequirementCase(String nodeType,
                                           String checkCode,
                                           boolean incomingRequired,
                                           boolean sterilizationRequired,
                                           boolean finishedReportRequired,
                                           boolean finishedRecordRequired) {
    }
}
