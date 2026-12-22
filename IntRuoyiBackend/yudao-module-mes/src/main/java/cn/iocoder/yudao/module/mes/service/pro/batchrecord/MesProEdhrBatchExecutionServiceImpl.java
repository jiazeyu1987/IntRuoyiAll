package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.controller.admin.formcenter.vo.BusinessActionContextReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.formcenter.vo.FormInstanceCreateReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.formcenter.vo.FormInstanceDraftReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.formcenter.vo.FormInstanceRespVO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.formcenter.FormActionInstanceDO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.formcenter.FormTemplateVersionDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormTemplateVersionMapper;
import cn.iocoder.yudao.module.bpm.formcenter.model.FormInstanceStatus;
import cn.iocoder.yudao.module.bpm.formcenter.model.FormRecognizedField;
import cn.iocoder.yudao.module.bpm.formcenter.runtime.FormCenterRuntimeService;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.framework.file.core.client.StorageRetentionEvidence;
import cn.iocoder.yudao.module.infra.framework.file.core.client.StorageRetentionPolicy;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionArchiveGenerateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionArchiveDownloadRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionArchiveRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionOpenOrCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchHistoryRowRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionQualityRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionReexecuteReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRouteOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionReviewTimelineRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskOpenReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskOpenRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskPreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrRecordChangeRequestReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrRecordChangeRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionOpenOrCreateByContextRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionSignatureTimeReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionAttachmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionFieldAuditBatchDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordApprovalSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordDomainTraceSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionArchiveDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchDossierItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrFlowEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrOperationAuditEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrProcessFormPermissionRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrRecordChangeEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchProvisioningRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordReportDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessFlowEdgeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessBatchRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteFlowProcessConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionAttachmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionFieldAuditBatchMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordApprovalSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordDomainTraceSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionArchiveMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchDossierItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrFlowEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrProcessFormPermissionRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrRecordChangeEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchProvisioningRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordReportMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecordreport.MesProBatchRecordVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessFlowEdgeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessBatchRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteFlowProcessConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProEdhrDossierConstants;
import cn.iocoder.yudao.module.mes.enums.pro.MesProRouteFlowConfigTypeEnum;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchVisibilitySql;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportNodeEvidence;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.BatchRecordCellLinkAutoPersistCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.BatchRecordCellLinkAutoPersistResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.MesProBatchRecordCellLinkAutoPersistService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordcelllink.MesProBatchRecordCellLinkService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordJimuReportGateway;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordCellRuleSupport;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordReportErrorCodeConstants;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionBatchExecutionService.CompletionBatchCommand;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteFlowContextMatcher;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionPublishProjectionServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage4.MesStage4DossierUploadSimulationMarker;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PROCESS_FLOW_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_PUBLISHED_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_CHANGE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PERSIST_FAILED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_NOT_CLOSED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_CHECKSUM_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_PDFA_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_FAILED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_PENDING_VOID_ACTION_LOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_OWNER_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_BINDING_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_PRODUCT_IDENTITY_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_VERSION_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_SCHEDULE_PREREQUISITE_MISSING;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STERILIZATION_BATCH_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_TASK_BLOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_WORK_ORDER_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_WORK_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_ENTRY_SCENARIO_MISMATCH;

@Service
public class MesProEdhrBatchExecutionServiceImpl implements MesProEdhrBatchExecutionService {

    public static final int BATCH_STATUS_CREATED = 0;
    public static final int BATCH_STATUS_IN_PROGRESS = 10;
    public static final int BATCH_STATUS_FROZEN = 15;
    public static final int BATCH_STATUS_READY_TO_CLOSE = 20;
    public static final int BATCH_STATUS_REWORK_REQUIRED = 25;
    public static final int BATCH_STATUS_CLOSED = 30;
    public static final int BATCH_STATUS_ARCHIVED = 40;
    public static final int BATCH_STATUS_REJECTED = 50;
    public static final int BATCH_STATUS_VOIDED = 60;

    private static final String CHANGE_TYPE_VOID = "VOID";
    private static final String CHANGE_TYPE_REEXECUTE = "REEXECUTE";
    private static final String CHANGE_STATUS_SUBMITTED = "SUBMITTED";
    private static final String CHANGE_STATUS_EFFECTIVE = "EFFECTIVE";
    private static final String TARGET_SCOPE_BATCH = "BATCH";
    private static final String PENDING_VOID_ACTION_LOCK_REASON = "作废申请待处理，只能撤回作废申请";
    private static final String PENDING_RELEASE_ACTION_LOCK_REASON = "放行审批待处理，只能处理放行审批或撤回放行";
    private static final String NONCONFORMANCE_FROZEN_ACTION_LOCK_REASON =
            "不合格评审待处理，冻结后禁止报工、PQC提交、PQC放行";
    private static final String VOIDED_ACTION_LOCK_REASON = "批次已作废，只能追溯审计";

    public static final int TASK_STATUS_WAITING = 0;
    public static final int TASK_STATUS_DRAFT = 10;
    public static final int TASK_STATUS_SUBMITTED = 20;
    public static final int TASK_STATUS_REJECTED = 30;
    public static final int TASK_STATUS_REWORK_REQUIRED = 35;
    public static final int TASK_STATUS_APPROVED = 40;
    public static final int TASK_STATUS_SKIPPED = 45;
    public static final int TASK_STATUS_BLOCKED = 50;
    private static final String FLOW_EVENT_TYPE_FLOW_INTERVENTION = "FLOW_INTERVENTION";

    public static final String NODE_TYPE_ROUTE_FORM = "ROUTE_FORM";
    public static final String NODE_TYPE_INCOMING_INSPECTION_REPORT = "INCOMING_INSPECTION_REPORT";
    public static final String NODE_TYPE_STERILIZATION_REPORT = "STERILIZATION_REPORT";
    public static final String NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT = "FINISHED_PRODUCT_INSPECTION_REPORT";
    public static final String NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD = "FINISHED_PRODUCT_INSPECTION_RECORD";

    private static final Set<String> SKIPPABLE_SPECIAL_NODE_TYPES = Set.of(
            NODE_TYPE_INCOMING_INSPECTION_REPORT,
            NODE_TYPE_STERILIZATION_REPORT,
            NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT,
            NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD);
    private static final int SPECIAL_SORT_INCOMING_INSPECTION = 0;
    private static final int SPECIAL_SORT_STERILIZATION = 9000;
    private static final int SPECIAL_SORT_FINISHED_PRODUCT_INSPECTION_REPORT = 9010;
    private static final int SPECIAL_SORT_FINISHED_PRODUCT_INSPECTION_RECORD = 9020;
    private static final String BATCH_RECORD_ATTACHMENT_OWNERS_KEY = "batchRecordAttachmentOwners";

    private static final Set<Integer> COMPLETED_FORM_EXECUTION_STATUSES = Set.of(3, 4);
    private static final Set<String> REQUIRED_FORM_SIGNATURES = Set.of("SUBMIT");
    private static final String DEFAULT_SIGNATURE_DISPLAY_FORMAT = "ACTOR_SIGNED_AT";
    private static final String SIGNATURE_TIME_MODE_SERVER = "SERVER_TIME";
    private static final String SIGNATURE_TIME_POLICY_VERSION = "EDHR_SIGNATURE_TIME_V1";
    private static final String DEFAULT_SIGNATURE_TIME_ZONE = "Asia/Shanghai";
    private static final String ARCHIVE_STATUS_SEALED = "SEALED";
    private static final String ARTIFACT_TYPE_BATCH_FINAL_PDF = "BATCH_FINAL_PDF";
    private static final Set<String> OPEN_RECORD_CHANGE_STATUSES = Set.of("DRAFT", "SUBMITTED", "APPROVED");
    private static final String WORK_TASK_TYPE_FILL = "FILL";
    private static final String WORK_TASK_TYPE_REWORK = "REWORK";
    private static final String WORK_TASK_TYPE_REVIEW = "REVIEW";
    private static final String WORK_TASK_TYPE_APPROVE = "APPROVE";
    private static final String WORK_TASK_TYPE_ARCHIVE = "ARCHIVE";
    private static final String WORK_TASK_TYPE_CLOSE = "CLOSE";
    private static final String ENTITLEMENT_SOURCE_TYPE_FILLER = "EDHR_PROCESS_FORM_FILLER";
    private static final String RESPONSIBILITY_SCOPE_KEY_ALL = "ALL";
    private static final Set<String> PRE_CLOSE_ROUTE_FORM_FILL_STATUSES = Set.of(
            MesProEdhrWorkTaskStatus.TODO,
            MesProEdhrWorkTaskStatus.DOING,
            MesProEdhrWorkTaskStatus.OVERDUE,
            MesProEdhrWorkTaskStatus.DONE);
    private static final String PROCESS_RULE_TYPE_FILL = "FILL";
    private static final String PROCESS_RULE_TYPE_EQUIPMENT_FILL = "EQUIPMENT_FILL";
    private static final String PROCESS_RULE_TYPE_QUALITY_FILL = "QUALITY_FILL";
    private static final String RULE_SCOPE_TYPE_ROUTE = "ROUTE";
    private static final String CANDIDATE_SOURCE_TYPE_USER = "USER";
    private static final String CANDIDATE_SOURCE_TYPE_USERS = "USERS";
    private static final String CANDIDATE_SOURCE_TYPE_ROLE = "ROLE";
    private static final String CANDIDATE_SOURCE_TYPE_ROLE_GROUP = "ROLE_GROUP";
    private static final String CANDIDATE_SOURCE_TYPE_DEPT = "DEPT";
    private static final String CANDIDATE_SOURCE_TYPE_DEPT_GROUP = "DEPT_GROUP";
    private static final String EXECUTION_MODE_SEQUENTIAL = "SEQUENTIAL";
    private static final String EXECUTION_MODE_PARALLEL = "PARALLEL";
    private static final String FORM_SLOT_MAIN = "MAIN";
    private static final String INSTANCE_SCOPE_PROCESS = "PROCESS";
    private static final String INSTANCE_SCOPE_BATCH_SHARED = "BATCH_SHARED";
    private static final String FORM_POLICY_DATA_DOMAIN = "MES";
    private static final String FORM_POLICY_SYSTEM_CODE = "MES";
    private static final String FORM_POLICY_OBJECT_TYPE = "EDHR_ROUTE_FORM";
    private static final String FORM_POLICY_OBJECT_STATE = "ACTIVE";
    private static final String FORM_POLICY_EFFECT_EXECUTOR_CODE = "MES_EDHR_ROUTE_FORM_FILL";
    private static final String SLOT_TYPE_PROCESS_INSPECTION = "PROCESS_INSPECTION";
    private static final String SLOT_TYPE_PARAMETER_RECORD = "PARAMETER_RECORD";
    private static final String RECORD_CATEGORY_BATCH = "BATCH_RECORD";
    private static final String RECORD_CATEGORY_INTERNAL = "INTERNAL_RECORD";
    private static final String VALIDATION_PROFILE_BATCH = "CONTROLLED_BATCH";
    private static final String VALIDATION_PROFILE_INTERNAL = "INTERNAL_TRACE";
    private static final String REQUIRED_POLICY_REQUIRED = "REQUIRED";
    private static final String ARCHIVE_VISIBILITY_FINAL_DHR = "FINAL_DHR";
    private static final String OWNER_ROLE_PRODUCTION = "PRODUCTION";
    private static final String OWNER_ROLE_QUALITY = "QUALITY";
    private static final String OWNER_ROLE_EQUIPMENT = "EQUIPMENT";
    private static final Set<String> ROUTE_INSTANCE_SCOPES = Set.of(INSTANCE_SCOPE_PROCESS, INSTANCE_SCOPE_BATCH_SHARED);
    private static final Set<String> ROUTE_FORM_SLOT_TYPES = Set.of(
            FORM_SLOT_MAIN, "LOSS_REPORT", "PROCESS_INSPECTION", "PARAMETER_RECORD", "OTHER_INTERNAL");
    private static final Set<String> ROUTE_RECORD_CATEGORIES = Set.of("BATCH_RECORD", "INTERNAL_RECORD");
    private static final Set<String> ROUTE_VALIDATION_PROFILES = Set.of("CONTROLLED_BATCH", "INTERNAL_TRACE");
    private static final Set<String> ROUTE_REQUIRED_POLICIES = Set.of(
            "REQUIRED", "CONDITIONAL_REQUIRED", "OPTIONAL", "SKIPPABLE_CONTROLLED");
    private static final Set<String> ROUTE_ARCHIVE_VISIBILITIES = Set.of(
            "FINAL_DHR", "INTERNAL_REVIEW", "AUDIT_ONLY", "ATTACHMENT_REFERENCE");
    private static final String PRINTABLE_ARCHIVE_SCHEMA_VERSION = "EDHR_BATCH_PRINTABLE_ARCHIVE_V1";
    private static final String BATCH_ARCHIVE_PDF_FONT_PATH = "C:/Windows/Fonts/simhei.ttf";
    private static final String BATCH_ARCHIVE_PDF_SYMBOL_FONT_PATH = "C:/Windows/Fonts/seguisym.ttf";
    private static final String BATCH_ARCHIVE_DIRECTORY = "mes/edhr/batch-archive";
    private static final String BATCH_ARCHIVE_CONTENT_TYPE = "application/pdf";
    private static final String STORAGE_LEGAL_HOLD_ON = "ON";
    private static final float BATCH_ARCHIVE_PDF_MARGIN = 48F;
    private static final float BATCH_ARCHIVE_PDF_FONT_SIZE = 10F;
    private static final float BATCH_ARCHIVE_PDF_TITLE_FONT_SIZE = 16F;
    private static final float BATCH_ARCHIVE_PDF_LEADING = 14F;
    private static final int BATCH_ARCHIVE_PDF_WRAP_CHARS = 96;
    private static final Long SPECIAL_NODE_ATTACHMENT_EXECUTION_ID = 0L;
    private static final String SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX = "EDHR_SPECIAL_NODE_ATTACHMENT";
    private static final String SPECIAL_NODE_ATTACHMENT_RETENTION_PREFIX =
            "EDHR_SPECIAL_NODE_ATTACHMENT_V1:RETENTION\n";
    private static final String SPECIAL_NODE_ATTACHMENT_LEDGER_PREFIX =
            "EDHR_SPECIAL_NODE_ATTACHMENT_V1:LEDGER\n";
    private static final String SPECIAL_NODE_ATTACHMENT_REASON_CATEGORY = "SPECIAL_NODE_ATTACHMENT";
    private static final String SPECIAL_NODE_ATTACHMENT_ACTION_ADD = "ADD";
    private static final String SPECIAL_NODE_ATTACHMENT_ACTION_PENDING = "PENDING";
    private static final int PRODUCT_INFO_MEMBER_BATCH_RECORD_SORT = 80;
    private static final Pattern SHA256_PATTERN = Pattern.compile("^[0-9a-f]{64}$");
    public static final String DOSSIER_ITEM_TYPE_FINAL_INSPECTION =
            MesProEdhrDossierConstants.ITEM_TYPE_FINAL_INSPECTION;
    private static final String DOSSIER_ITEM_KEY_FINAL_INSPECTION =
            MesProEdhrDossierConstants.ITEM_KEY_FINAL_INSPECTION;
    private static final String DOSSIER_ITEM_NAME_FINAL_INSPECTION =
            MesProEdhrDossierConstants.ITEM_NAME_FINAL_INSPECTION;
    private static final String DOSSIER_ITEM_STATUS_PENDING =
            MesProEdhrDossierConstants.ITEM_STATUS_PENDING;
    @Resource
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Resource
    private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Resource
    private MesProEdhrActiveOrderPrintSource activeOrderPrintSource;
    @Resource
    private MesProEdhrBatchExecutionVisibilityService batchExecutionVisibilityService;
    @Resource
    private MesProEdhrBatchExecutionTaskMapper batchTaskMapper;
    @Resource
    private MesProEdhrFlowEventMapper flowEventMapper;
    @Resource
    private MesProEdhrBatchExecutionSignatureMapper batchSignatureMapper;
    @Resource
    private MesProEdhrBatchExecutionArchiveMapper batchArchiveMapper;
    @Resource
    private MesProEdhrBatchDossierItemMapper dossierItemMapper;
    @Resource
    private MesProWorkOrderMapper workOrderMapper;
    @Resource
    private MesMdItemMapper itemMapper;
    @Resource
    private MesProRouteMapper routeMapper;
    @Resource
    private MesProRouteProductMapper routeProductMapper;
    @Resource
    private MesProRouteVersionMapper routeVersionMapper;
    @Resource
    private MesProRouteProcessMapper routeProcessMapper;
    @Resource
    private MesProRouteProcessService routeProcessService;
    @Resource
    private MesProRouteProcessFlowEdgeMapper routeProcessFlowEdgeMapper;
    @Resource
    private MesProRouteFlowConfigMapper routeFlowConfigMapper;
    @Resource
    private MesProRouteFlowProcessConfigMapper routeFlowProcessConfigMapper;
    @Resource
    private MesProRouteFlowProcessBatchRecordMapper routeFlowProcessBatchRecordMapper;
    @Resource
    private MesProProcessMapper processMapper;
    @Resource
    private MesProBatchRecordReportMapper reportMapper;
    @Resource
    private MesProBatchRecordVersionMapper batchRecordVersionMapper;
    @Resource
    private MesProBatchRecordExecutionMapper executionMapper;
    @Resource
    private MesProBatchRecordExecutionAttachmentMapper attachmentMapper;
    @Resource
    private MesProBatchRecordExecutionFieldAuditBatchMapper fieldAuditBatchMapper;
    @Resource
    private MesProBatchRecordExecutionSignatureMapper executionSignatureMapper;
    @Resource
    private MesProBatchRecordApprovalSnapshotMapper approvalSnapshotMapper;
    @Resource
    private MesProBatchRecordDomainTraceSnapshotMapper domainTraceSnapshotMapper;
    @Resource
    private MesProBatchRecordExecutionService singleExecutionService;
    @Resource
    private MesProEdhrCompletionSourceBackfillService completionSourceBackfillService;
    @Resource
    private MesProBatchRecordCellLinkAutoPersistService cellLinkAutoPersistService;
    @Resource
    private MesProBatchRecordCellLinkService cellLinkService;
    @Resource
    private MesProBatchRecordJimuReportGateway jimuReportGateway;
    @Resource
    private MesProBatchRecordRuntimeSnapshotSupport runtimeSnapshotSupport;
    @Resource
    private MesProEdhrWorkTaskService workTaskService;
    @Resource
    private MesProEdhrOperationAuditService operationAuditService;
    @Resource
    private MesProEdhrOperationAuditEventMapper operationAuditEventMapper;
    @Resource
    private MesProEdhrPermissionGateService permissionGateService;
    @Resource
    private MesProEdhrRecordChangeEventMapper recordChangeEventMapper;
    @Resource
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Resource
    private MesProEdhrReleaseTransactionEventMapper releaseTransactionEventMapper;
    @Resource
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Resource
    private MesProEdhrWorkTaskAssignmentRuleMapper workTaskAssignmentRuleMapper;
    @Resource
    private MesProEdhrWorkTaskMapper workTaskMapper;
    @Resource
    private MesProEdhrProcessFormPermissionRuleMapper processFormPermissionRuleMapper;
    @Resource
    private MesProEdhrCandidateResolver candidateResolver;
    @Resource
    private FileService fileService;
    @Resource
    private MesEdhrArchiveProtectedStorage protectedStorage;
    @Resource
    private MesProEdhrPdfAValidator pdfAValidator;
    @Resource
    private MesProBatchRecordExecutionSignatureService signatureService;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private MesProEdhrBatchStageResolver batchStageResolver;
    @Resource
    private MesProEdhrPreReleaseEditabilityService preReleaseEditabilityService;
    @Resource
    private MesProEdhrRecordbookGlobalSettingService recordbookGlobalSettingService;
    @Resource
    private MesProEdhrGoldenFingerPermissionService goldenFingerPermissionService;
    @Resource
    private MesProEdhrBatchVoidEffectService batchVoidEffectService;
    @Resource
    private FormTemplateVersionMapper formTemplateVersionMapper;
    @Resource
    private FormActionInstanceMapper formActionInstanceMapper;
    @Resource
    private FormCenterRuntimeService formCenterRuntimeService;
    @Resource
    private MesBatchExecutionEntryContractService batchExecutionEntryContractService;
    @Resource
    private MesBatchExecutionAuthoritativeContextResolver authoritativeContextResolver;
    @Resource
    private MesProEdhrBatchProvisioningRecordMapper provisioningRecordMapper;
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private MesProEdhrBatchLookupService batchLookupService;
    @Resource private MesMarketReleaseAccess marketReleaseAccess;
    @Resource private MesProEdhrBatchSummaryReader batchSummaryReader;
    @Resource private MesProEdhrBatchVisibilityQueryService batchVisibilityQueryService;
    @Resource private MesProEdhrTraceSearchScopeService traceSearchScopeService;
    @Resource @org.springframework.context.annotation.Lazy
    private MesReleaseRehearsalService releaseRehearsals;

    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchSearchMapper batchSearchMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PageResult<EdhrBatchExecutionRespVO> getPage(EdhrBatchExecutionPageReqVO reqVO) {
        var rehearsals = new LinkedHashMap<>(marketRehearsals(reqVO));
        rehearsals.values().removeIf(item -> item.marketSignatureId() != null);
        var finished = completedMarketTodoIds(reqVO);
        PageResult<MesProEdhrBatchExecutionDO> page = selectVisiblePage(reqVO, rehearsals.keySet(), finished, Set.of());
        List<EdhrBatchExecutionRespVO> rows;
        if (Boolean.TRUE.equals(reqVO.getSummaryOnly())) {
            Long actor = currentUserId();
            boolean bypass = hasGoldenFingerActionBypass(actor);
            var formal = page.getList().stream().filter(b -> !rehearsals.containsKey(b.getId())).toList();
            var facts = batchSummaryReader.read(formal, actor, this::activeOrderIdFromProvisionAudit);
            rows = page.getList().stream().map(batch -> {
                var item = rehearsals.get(batch.getId());
                return item == null ? toListResp(batch, facts.get(batch.getId()), actor, bypass)
                        : rehearsalSummary(batch, item);
            }).toList();
        } else {
            rows = page.getList().stream().map(this::toPageResp).toList();
        }
        PageResult<EdhrBatchExecutionRespVO> result = new PageResult<>(rows, page.getTotal());
        recordOperationAudit("BATCH_EXECUTION_PAGE", "LIST", "QUERY",
                "查询 eDHR 批次列表", null, null, null, null, null,
                null, null, "mes:pro-edhr-batch-execution:query", "ALLOW",
                "SUCCESS", null, null, null);
        return result;
    }

    Set<Long> completedMarketTodoIds(EdhrBatchExecutionPageReqVO req) {
        if (!Boolean.TRUE.equals(req.getIncludeReleaseRehearsals())
                || !Boolean.TRUE.equals(req.getSummaryOnly()) || !Boolean.TRUE.equals(req.getExcludeReleased())
                || Boolean.TRUE.equals(req.getCompletedTraceOnly()) || Boolean.TRUE.equals(req.getReleasedOnly())) {
            return Set.of();
        }
        // Exclude verified current-round completions before both count and pagination, regardless of the gate.
        return releaseRehearsals.completedBatchExecutionIds();
    }

    private Map<Long, MesReleaseRehearsalService.Item> marketRehearsals(EdhrBatchExecutionPageReqVO req) {
        if (!Boolean.TRUE.equals(req.getIncludeReleaseRehearsals())) return Map.of();
        if (!Boolean.TRUE.equals(req.getSummaryOnly()) || !Boolean.TRUE.equals(req.getExcludeReleased())
                || Boolean.TRUE.equals(req.getCompletedTraceOnly()) || Boolean.TRUE.equals(req.getReleasedOnly())
                || MesProEdhrBatchLookupService.requested(req) || req.getExactMaterialLot() != null
                || req.getMaterialSpecification() != null || req.getOrderQuantity() != null) {
            throw new IllegalArgumentException("放行签名仅可在待放行摘要列表中查询");
        }
        Long actor = currentUserId();
        if (!permissionApi.hasAnyPermissions(actor, "mes:pro-edhr-release:approve")) return Map.of();
        return releaseRehearsals.list(actor, MesReleaseRehearsalService.Stage.MARKET).stream()
                .collect(Collectors.toMap(item -> Long.valueOf(item.batchExecutionId()), item -> item));
    }

    // Only a signed test subject is projected. Never use its visibility to return a formal dossier.
    static EdhrBatchExecutionRespVO rehearsalSummary(MesProEdhrBatchExecutionDO batch, MesReleaseRehearsalService.Item item) {
        if (item.productionSignatureId() == null || !item.batchExecutionId().equals(batch.getId().toString())
                || !item.workOrderCode().equals(batch.getWorkOrderCode()) || !item.batchCode().equals(batch.getBatchCode())) {
            throw new IllegalStateException("生产签名与上市批次不一致");
        }
        return new EdhrBatchExecutionRespVO().setId(batch.getId()).setBatchExecutionCode(batch.getBatchExecutionCode())
                .setWorkOrderCode(item.workOrderCode()).setBatchCode(item.batchCode()).setStatus(batch.getStatus())
                .setProductName(batch.getProductName()).setRouteName(batch.getRouteName()).setUpdateTime(batch.getUpdateTime())
                .setMainStageLabel(item.marketSignatureId() == null ? "待放行" : "流程结束（不可出货）")
                .setReleaseRehearsal(item);
    }

    private PageResult<MesProEdhrBatchExecutionDO> selectVisiblePage(EdhrBatchExecutionPageReqVO reqVO,
            Set<Long> rehearsalIds, Set<Long> finishedIds, Set<Long> historyIds) {
        var traceScope = traceSearchScopeService.prepare(reqVO);
        var visibility = batchVisibilityQueryService.prepare(reqVO, currentUserId(), traceScope);
        var query = historyIds.isEmpty() ? batchExecutionMapper.buildPageQuery(reqVO)
                : batchExecutionMapper.buildPageQuery(reqVO, historyIds);
        if (!finishedIds.isEmpty()) query.notIn(MesProEdhrBatchExecutionDO::getId, finishedIds);
        if (rehearsalIds.isEmpty()) {
            visibility.apply(query);
        } else {
            // Union before count/pagination; keep tenant, handover and all list filters outside the OR.
            query.eq(MesProEdhrBatchExecutionDO::getTenantId, visibility.tenantId())
                    .and(q -> q.apply(MesProEdhrBatchVisibilitySql.visible(
                            visibility.userId(), visibility.overview(), visibility.ruleIds()))
                            .or().in(MesProEdhrBatchExecutionDO::getId, rehearsalIds));
        }
        cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrTraceSearchSql.apply(query, reqVO, traceScope);
        query.getExpression().getOrderBy().clear();
        long total = batchSearchMapper.selectSearchCount(visibility.tenantId(), query);
        if (total == 0) return new PageResult<>(List.of(), 0L);
        boolean unpaged = PageParam.PAGE_SIZE_NONE.equals(reqVO.getPageSize());
        int limit = unpaged ? Math.toIntExact(total) : reqVO.getPageSize();
        long offset = unpaged ? 0 : (long) (reqVO.getPageNo() - 1) * limit;
        var rows = batchSearchMapper.selectSearchPage(visibility.tenantId(), query, offset, limit);
        // Search validates only its hits. Full-scope validation is an explicit independent action.
        // Keep formal readers bounded even when an export or a 200-row page is requested.
        for (int from = 0; from < rows.size(); from += 128) {
            batchLookupService.validateSearchHits(rows.subList(from, Math.min(from + 128, rows.size())), reqVO);
        }
        return new PageResult<>(rows, total);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PageResult<EdhrBatchHistoryRowRespVO> getHistoryPage(EdhrBatchExecutionPageReqVO reqVO) {
        // 双签结束的流程只作为独立历史，保留原批次状态、可见范围和查询过滤条件。
        reqVO.setCompletedTraceOnly(true);
        List<Integer> excludedStatuses = reqVO.getExcludeStatuses() == null
                ? new ArrayList<>() : new ArrayList<>(reqVO.getExcludeStatuses());
        if (!excludedStatuses.contains(BATCH_STATUS_REJECTED)) {
            excludedStatuses.add(BATCH_STATUS_REJECTED);
        }
        reqVO.setExcludeStatuses(excludedStatuses);
        if (reqVO.getReleaseApprovedTime() != null && reqVO.getReleaseApprovedTime().length > 0) {
            reqVO.setReleasedOnly(true);
        }
        var completed = new LinkedHashMap<Long, MesReleaseRehearsalService.Completion>();
        if (Boolean.TRUE.equals(reqVO.getIncludeReleaseRehearsals())) {
            completed.putAll(releaseRehearsals.completedFlows());
            var range = reqVO.getReleaseApprovedTime();
            if (range != null && range.length > 0) {
                completed.values().removeIf(flow -> (range[0] != null && flow.marketAt().isBefore(range[0]))
                        || (range.length > 1 && range[1] != null && flow.marketAt().isAfter(range[1])));
            }
        }
        // 无正式上市事务，不会产生正式管理者任务。签署人只能按原授权看到本人已办的流程摘要。
        Set<Long> ownFlows = new java.util.HashSet<>();
        Long actor = currentUserId();
        if (!completed.isEmpty() && permissionApi.hasAnyPermissions(actor, "mes:pro-edhr-release:approve")) {
            completed.forEach((id, flow) -> {
                if (actor.equals(flow.marketSignerId()) && marketReleaseAccess.get(id, actor).visible()) ownFlows.add(id);
            });
        }
        PageResult<MesProEdhrBatchExecutionDO> page = selectVisiblePage(reqVO, ownFlows, Set.of(), completed.keySet());
        Map<Long, MesProEdhrReleaseTransactionDO> releases = new LinkedHashMap<>();
        if (!page.getList().isEmpty()) {
            // Mapper 按 ID 倒序，取各批次最新事务，与原详情口径一致。
            for (MesProEdhrReleaseTransactionDO release : releaseTransactionMapper.selectListByBatchExecutionIds(
                    page.getList().stream().map(MesProEdhrBatchExecutionDO::getId).toList())) {
                releases.putIfAbsent(release.getBatchExecutionId(), release);
            }
        }
        Map<Long, MesProEdhrBatchExecutionOriginMapper.HistoryTimes> historyTimes = new LinkedHashMap<>();
        if (!page.getList().isEmpty()) {
            for (var times : batchExecutionOriginMapper.selectHistoryTimes(TenantContextHolder.getRequiredTenantId(),
                    page.getList().stream().map(MesProEdhrBatchExecutionDO::getId).toList())) {
                if (!Objects.equals(times.getActiveOrderId(), times.getResolvedActiveOrderId()) || times.getStartedAt() == null) {
                    throw new IllegalStateException("批次正式活跃订单来源或加入时间缺失：" + times.getBatchExecutionId());
                }
                var previous = historyTimes.putIfAbsent(times.getBatchExecutionId(), times);
                if (previous != null && !Objects.equals(previous.getActiveOrderId(), times.getActiveOrderId())) {
                    throw new IllegalStateException("批次执行存在多个不同的活跃订单来源：" + times.getBatchExecutionId());
                }
            }
        }
        Map<Long, MesProWorkOrderDO> historyOrders = new LinkedHashMap<>();
        if (!page.getList().isEmpty()) {
            for (var order : workOrderMapper.selectBatchIds(page.getList().stream()
                    .map(MesProEdhrBatchExecutionDO::getWorkOrderId).distinct().toList())) {
                if (!Objects.equals(order.getTenantId(), TenantContextHolder.getRequiredTenantId())) {
                    throw new IllegalStateException("历史追溯订单租户不一致");
                }
                historyOrders.put(order.getId(), order);
            }
        }
        List<EdhrBatchHistoryRowRespVO> rows = page.getList().stream().map(batch -> {
            var order = historyOrders.get(batch.getWorkOrderId());
            if (order == null) throw new IllegalStateException("历史追溯订单不存在：" + batch.getWorkOrderId());
            MesProEdhrReleaseTransactionDO release = releases.get(batch.getId());
            var times = historyTimes.get(batch.getId());
            var row = new EdhrBatchHistoryRowRespVO()
                    .setId(batch.getId())
                    .setBatchExecutionCode(batch.getBatchExecutionCode())
                    .setWorkOrderCode(batch.getWorkOrderCode())
                    .setBatchCode(batch.getBatchCode())
                    .setProductName(batch.getProductName())
                    .setMaterialSpecification(order.getMaterialSpecification())
                    .setOrderQuantity(order.getQuantity())
                    .setStatus(batch.getStatus())
                    .setCreateTime(batch.getCreateTime())
                    .setUpdateTime(batch.getUpdateTime())
                    .setStartedAt(times == null ? null : times.getStartedAt())
                    .setPqcReleasedAt(times == null ? null : times.getPqcReleasedAt())
                    .setReleaseTransactionId(release == null ? null : release.getId())
                    .setReleaseStatus(release == null ? null : release.getReleaseStatus())
                    .setReleaseApprovedAt(release == null ? null : release.getApprovedAt());
            var flow = completed.get(batch.getId());
            if (flow != null && !Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)
                    && !Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)) {
                if (release != null || !flow.workOrderCode().equals(batch.getWorkOrderCode())
                        || !flow.batchCode().equals(batch.getBatchCode())) {
                    throw new IllegalStateException("双签流程与历史批次不一致");
                }
                row.setReleaseStatus("SIGNATURE_FLOW_COMPLETED")
                        .setFlowProductionAt(flow.productionAt()).setFlowMarketAt(flow.marketAt());
            }
            return row;
        }).toList();
        recordOperationAudit("BATCH_EXECUTION_PAGE", "LIST", "QUERY",
                "查询 eDHR 批次列表", null, null, null, null, null,
                null, null, "mes:pro-edhr-batch-execution:query", "ALLOW",
                "SUCCESS", null, null, null);
        return new PageResult<>(rows, page.getTotal());
    }

    private EdhrBatchExecutionRespVO toPageResp(MesProEdhrBatchExecutionDO batch) {
        try {
            recoverMissingRouteFormTasksBeforePageRendering(batch);
            batch = batchExecutionMapper.selectById(batch.getId());
            return toResp(batch);
        } catch (ServiceException ex) {
            if (!isPageBlockingConfigurationException(ex)) {
                throw ex;
            }
            return toBlockedResp(batch, ex);
        }
    }

    private boolean isPageBlockingConfigurationException(ServiceException ex) {
        return Objects.equals(ex.getCode(), PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED.getCode())
                || Objects.equals(ex.getCode(), PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID.getCode())
                || Objects.equals(ex.getCode(), PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS.getCode());
    }

    private EdhrBatchExecutionRespVO toBlockedResp(MesProEdhrBatchExecutionDO batch, ServiceException ex) {
        EdhrBatchExecutionRespVO response = toBlockedPageResp(batch);
        List<String> blockers = new ArrayList<>();
        blockers.add(ex.getMessage());
        if (response.getCloseBlockers() != null) {
            blockers.addAll(response.getCloseBlockers());
        }
        response.setCanClose(Boolean.FALSE)
                .setCanArchive(Boolean.FALSE)
                .setCloseBlockers(blockers)
                .setStageBlockers(blockers);
        return response;
    }

    private EdhrBatchExecutionRespVO toBlockedPageResp(MesProEdhrBatchExecutionDO batch) {
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        MesProEdhrReleaseTransactionDO releaseTransaction =
                releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        String mainStage = batchStageResolver.resolveMainStageCode(latest, releaseTransaction);
        boolean pendingReleaseApproval = isReleasePendingApproval(releaseTransaction);
        List<String> blockers = collectCloseBlockers(batch.getId());
        return new EdhrBatchExecutionRespVO()
                .setId(latest.getId())
                .setBatchExecutionCode(latest.getBatchExecutionCode())
                .setWorkOrderId(latest.getWorkOrderId())
                .setWorkOrderCode(latest.getWorkOrderCode())
                .setActiveOrderId(resolveBatchActiveOrderId(latest.getId()))
                .setBatchCode(latest.getBatchCode())
                .setCreateTime(latest.getCreateTime())
                .setUpdateTime(latest.getUpdateTime())
                .setAttemptNo(latest.getAttemptNo())
                .setSourceRejectedBatchExecutionId(latest.getSourceRejectedBatchExecutionId())
                .setSupersededByBatchExecutionId(latest.getSupersededByBatchExecutionId())
                .setReexecutedByChangeEventId(latest.getReexecutedByChangeEventId())
                .setProductId(latest.getProductId())
                .setProductCode(latest.getProductCode())
                .setProductName(latest.getProductName())
                .setRouteId(latest.getRouteId())
                .setRouteVersionId(latest.getRouteVersionId())
                .setRouteVersionNo(latest.getRouteVersionNo())
                .setRouteCode(latest.getRouteCode())
                .setRouteName(latest.getRouteName())
                 .setStatus(latest.getStatus())
                 .setProvisioningStatus(latest.getProvisioningStatus())
                .setTaskTotal(latest.getTaskTotal())
                .setTaskApprovedCount(latest.getTaskApprovedCount())
                .setBlockedCount(latest.getBlockedCount())
                .setMainStage(mainStage)
                .setMainStageLabel(batchStageResolver.resolveMainStageDisplayLabel(mainStage))
                .setStageOwnerRole(batchStageResolver.resolveStageOwnerRole(mainStage))
                .setStageBlockers(blockers)
                .setCanClose(Boolean.FALSE)
                .setCanArchive(Boolean.FALSE)
                .setCloseBlockers(blockers)
                .setTasks(List.of())
                .setReleaseActionLocked(pendingReleaseApproval)
                .setReleaseActionLockReason(pendingReleaseApproval ? PENDING_RELEASE_ACTION_LOCK_REASON : null)
                .setCanWithdrawVoidRequest(Boolean.FALSE)
                .setClosedBy(latest.getClosedBy())
                .setClosedAt(latest.getClosedAt())
                .setCloseSignatureId(latest.getCloseSignatureId())
                .setRejectSignatureId(latest.getRejectSignatureId())
                .setRejectedBy(latest.getRejectedBy())
                .setRejectedAt(latest.getRejectedAt())
                .setRejectReason(latest.getRejectReason())
                .setAggregateHash(latest.getAggregateHash())
                .setReleaseTransactionId(releaseTransaction == null ? null : releaseTransaction.getId())
                .setReleaseStatus(releaseTransaction == null ? null : releaseTransaction.getReleaseStatus())
                .setReleaseApprovedBy(releaseTransaction == null ? null : releaseTransaction.getApprovedBy())
                .setReleaseApprovedAt(releaseTransaction == null ? null : releaseTransaction.getApprovedAt())
                .setMarketReleaseAccess(marketReleaseAccess.get(batch.getId(),currentUserId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO get(Long id) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(id);
        EdhrBatchExecutionRespVO result;
        try {
            recoverMissingRouteFormTasksBeforePageRendering(batch);
            syncIfActive(batch);
            batch = batchExecutionMapper.selectById(batch.getId());
            batchExecutionVisibilityService.requireVisibleBatch(batch, currentUserId());
            result = toResp(batch);
        } catch (ServiceException ex) {
            if (!isPageBlockingConfigurationException(ex)) {
                throw ex;
            }
            result = toBlockedResp(batch, ex);
        }
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(batch.getId()), "VIEW",
                "查看 eDHR 批次详情", batch.getId(), null, null, batch.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:query", "ALLOW",
                "SUCCESS", null, null, null);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public EdhrBatchExecutionRespVO getReadableBatchSource(Long id) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(id);
        batchExecutionVisibilityService.requireVisibleBatch(batch, currentUserId());
        return new EdhrBatchExecutionRespVO().setId(batch.getId()).setWorkOrderId(batch.getWorkOrderId())
                .setActiveOrderId(resolveBatchActiveOrderId(batch.getId()));
    }

    @Override
    public List<EdhrBatchExecutionRouteOptionRespVO> listRouteOptionsByWorkOrder(Long workOrderId) {
        MesProWorkOrderDO workOrder = validateSelectableWorkOrder(workOrderId);
        return resolveEnabledProductRoutes(workOrder).stream()
                .map(this::toRouteOption)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO openOrCreate(EdhrBatchExecutionOpenOrCreateReqVO reqVO) {
        if (reqVO == null) {
            throw exception(BAD_REQUEST);
        }
        MesBatchExecutionAuthoritativeContext context = authoritativeContextResolver.resolve(
                toProvisionCommand(reqVO), TenantContextHolder.getRequiredTenantId());
        if (context != null && context.getProvisionCommand() != null) {
            context.getProvisionCommand().setTrustedActiveOrderCompletion(reqVO instanceof CompletionBatchCommand);
        }
        MesBatchExecutionProvisionCommand provisionCommand = batchExecutionEntryContractService.validate(context);
        applyAuthoritativeContext(reqVO, provisionCommand);
        return openOrCreateInternal(reqVO, provisionCommand, false);
    }

    private EdhrBatchExecutionRespVO openOrCreateInternal(EdhrBatchExecutionOpenOrCreateReqVO reqVO,
                                                           MesBatchExecutionProvisionCommand provisionCommand,
                                                           boolean scheduleEntry) {
        if (scheduleEntry) {
            requireEntryType(reqVO.getEntryType(), "ACTIVE_ORDER_SCHEDULED", "SCHEDULED");
        } else {
            requireEntryType(reqVO.getEntryType(), "ACTIVE_ORDER_COMPLETION");
        }
        if (StrUtil.isBlank(reqVO.getBatchCode())) {
            throw exception(BAD_REQUEST);
        }
        MesProWorkOrderDO workOrder = validateSelectableWorkOrder(reqVO.getWorkOrderId());
        String batchCode = reqVO.getBatchCode().trim();
        Long requestedRouteId = reqVO.getRouteId() != null ? reqVO.getRouteId() : receiptRouteId(reqVO);
        Long requestedRouteVersionId = reqVO.getRouteVersionId() != null
                ? reqVO.getRouteVersionId() : receiptRouteVersionId(reqVO);
        if (requestedRouteId == null) {
            List<MesProEdhrBatchExecutionDO> existingBatches =
                    batchExecutionMapper.selectListByWorkOrderIdAndBatchCode(reqVO.getWorkOrderId(), batchCode);
            if (existingBatches.size() == 1) {
                validateExistingEntryContext(existingBatches.get(0), reqVO.getWorkOrderId(), batchCode,
                        requestedRouteId, requestedRouteVersionId);
                return openExistingBatch(existingBatches.get(0), provisionCommand);
            }
            if (existingBatches.size() > 1) {
                long routeCount = existingBatches.stream()
                        .map(MesProEdhrBatchExecutionDO::getRouteId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .count();
                if (routeCount == 1) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
                }
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
        }
        // 只有组长入口与正式完工回执核对通过，才沿用生产时的工艺，不重新选择产品当前路线。
        boolean frozenCompletion = provisionCommand.isTrustedActiveOrderCompletion();
        Long routeId = frozenCompletion ? provisionCommand.getRouteId()
                : resolveRouteId(requestedRouteId, workOrder, provisionCommand, batchCode);
        MesProRouteDO route = frozenCompletion ? null : routeMapper.selectByIdForUpdate(routeId);
        if (!frozenCompletion && route == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        boolean completionEntry = "ACTIVE_ORDER_COMPLETION".equals(provisionCommand.getEntryType());
        String completionContextKey = completionEntry
                ? completionContextKey(provisionCommand) : null;
        MesProEdhrBatchExecutionDO existing = completionEntry
                ? findCompletionBatch(provisionCommand)
                : batchExecutionMapper.selectByContext(reqVO.getWorkOrderId(), batchCode, routeId);
        if (existing != null) {
            validateExistingEntryContext(existing, reqVO.getWorkOrderId(), batchCode,
                    routeId, requestedRouteVersionId);
            if (frozenCompletion && (existing.getRouteId() == null || existing.getRouteVersionId() == null)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            return openExistingBatch(existing, provisionCommand);
        }
        if (!frozenCompletion && !CommonStatusEnum.isEnable(route.getStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        var pin = routeProductMapper.selectOrderPin(workOrder.getId());
        MesProRouteVersionDO activeRouteVersion = pin != null
                ? pin.requireVersion(workOrder.getProductId(), routeVersionMapper.selectById(pin.getRouteVersionId()))
                : completionEntry && requestedRouteVersionId != null
                ? routeVersionMapper.selectById(requestedRouteVersionId)
                : routeVersionMapper.selectActiveByRouteId(routeId);
        if (activeRouteVersion == null) {
            throw readableBusinessFailure(PRO_EDHR_BATCH_EXECUTION_ROUTE_VERSION_REQUIRED, new Object[]{}, routeId);
        }
        if (!Objects.equals(activeRouteVersion.getRouteId(), routeId) || (requestedRouteVersionId != null
                && !Objects.equals(requestedRouteVersionId, activeRouteVersion.getId()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        if (pin != null && !MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(provisionCommand.getEntryType())
                && !hasFrozenBatchTaskConfigSnapshot(activeRouteVersion.getRouteSnapshotJson())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        FrozenRouteIdentity frozen = frozenCompletion ? requireFrozenRouteIdentity(activeRouteVersion, routeId) : null;
        MesMdItemDO product = requireBatchProduct(workOrder);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setBatchExecutionCode("EDHRB-" + System.currentTimeMillis())
                .setWorkOrderId(workOrder.getId())
                .setWorkOrderCode(workOrder.getCode())
                .setBatchCode(batchCode)
                .setActiveContextKey(completionEntry ? completionContextKey
                        : buildActiveContextKey(workOrder.getId(), batchCode, routeId))
                .setAttemptNo(1)
                .setProductId(workOrder.getProductId())
                .setProductCode(product.getCode())
                .setProductName(product.getName())
                .setRouteId(routeId)
                .setRouteVersionId(activeRouteVersion.getId())
                .setRouteVersionNo(activeRouteVersion.getVersionNo())
                .setRouteSnapshotJson(activeRouteVersion.getRouteSnapshotJson())
                .setRouteCode(frozenCompletion ? frozen.routeCode() : route.getCode())
                .setRouteName(frozenCompletion ? frozen.routeName() : route.getName())
                .setStatus(BATCH_STATUS_CREATED)
                .setProvisioningStatus(MesBatchProvisioningStatus.BATCH_PROVISIONING.name())
                .setTaskApprovedCount(0)
                .setBlockedCount(0)
                .setRemark(reqVO.getRemark());
        List<BatchTaskConfig> taskConfigs = MesProEdhrBatchTraceFormalSourceResolver
                .isActiveOrderEntryType(provisionCommand.getEntryType())
                ? List.of()
                : buildBatchTaskConfigs(route, routeProcessMapper.selectListByRouteId(routeId), activeRouteVersion);
        batch.setTaskTotal(taskConfigs.size());
        batchExecutionMapper.insert(batch);
        if (!MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(provisionCommand.getEntryType())) {
            createDefaultDossierItems(batch);
        }

        List<MesProEdhrBatchExecutionTaskDO> insertedTasks = new ArrayList<>();
        for (BatchTaskConfig taskConfig : taskConfigs) {
            MesProEdhrBatchExecutionTaskDO task = toTaskDO(batch.getId(), taskConfig,
                    provisionCommand.getSourceSnapshotHash());
            applyFormalLossRequirement(task, provisionCommand);
            batchTaskMapper.insert(task);
            insertedTasks.add(task);
        }
        createFormCenterInstancesForInsertedTasks(batch, insertedTasks);
        freezeBatchSharedExecutions(batch, insertedTasks);
        batchExecutionMapper.updateById(batch);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        workTaskService.createInitialFillTask(latest);
        MesProEdhrBatchProvisioningRecordDO provisioningRecord = createProvisioningRecord(latest, provisionCommand);
        String openMetadata = completionRecordAuditMetadata(latest, provisionCommand,
                provisioningRecord.getId());
        EdhrBatchExecutionRespVO result = toResp(latest);
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(latest.getId()), "OPEN",
                "创建并打开 eDHR 批次", latest.getId(), null, null, latest.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:create", "ALLOW",
                "SUCCESS", null, null, openMetadata, true);
        publishBatchProvisioned(latest, provisionCommand, provisioningRecord.getId());
        return result;
    }

    /** 活跃工单明细是正式生产记录；下游批次引用完工证据，不再复制到逐工序模板。 */
    private String completionRecordAuditMetadata(MesProEdhrBatchExecutionDO batch,
            MesBatchExecutionProvisionCommand command, Long provisioningId) {
        if (command == null || !MesProEdhrBatchTraceFormalSourceResolver
                .isActiveOrderEntryType(command.getEntryType())) {
            return entryAuditMetadata(command, provisioningId);
        }
        if (command.getActiveOrderId() == null || command.getActiveOrderId() <= 0
                || StrUtil.isBlank(command.getCompletionBackfillReceiptId())
                || StrUtil.isBlank(command.getCompletionBackfillReceiptHash())
                || !Objects.equals(batch.getWorkOrderId(), command.getWorkOrderId())
                || !Objects.equals(batch.getRouteVersionId(), command.getRouteVersionId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        JSONObject metadata = JSON.parseObject(entryAuditMetadata(command, provisioningId));
        metadata.put("officialRecordSource", "ACTIVE_ORDER_DETAIL");
        metadata.put("officialRecordActiveOrderId", command.getActiveOrderId());
        return metadata.toJSONString();
    }

    private MesBatchExecutionProvisionCommand toProvisionCommand(EdhrBatchExecutionOpenOrCreateReqVO reqVO) {
        return new MesBatchExecutionProvisionCommand()
                .setEntryType(reqVO.getEntryType())
                .setEntryBusinessId(reqVO.getEntryBusinessId())
                .setSourceCredentialType(reqVO.getSourceCredentialType())
                .setSourceCredentialId(reqVO.getSourceCredentialId())
                .setSourceRelationId(reqVO.getSourceRelationId())
                .setSourceContextHash(reqVO.getSourceContextHash())
                .setTenantId(reqVO.getTenantId())
                .setActiveOrderId(reqVO.getActiveOrderId())
                .setWorkOrderId(reqVO.getWorkOrderId())
                .setWorkOrderCode(reqVO.getWorkOrderCode())
                .setBatchCode(reqVO.getBatchCode())
                .setRouteId(reqVO.getRouteId() != null ? reqVO.getRouteId() : receiptRouteId(reqVO))
                .setPickListBindingId(reqVO.getPickListBindingId())
                .setPickListId(reqVO.getPickListId())
                .setPickListSources(reqVO.getPickListSources())
                .setBindingVersion(reqVO.getBindingVersion())
                .setBatchPickListRelationId(reqVO.getBatchPickListRelationId())
                .setSourceSnapshotHash(reqVO.getSourceSnapshotHash())
                .setRouteVersionId(reqVO.getRouteVersionId() != null
                        ? reqVO.getRouteVersionId() : receiptRouteVersionId(reqVO))
                .setIdempotencyKey(reqVO.getIdempotencyKey())
                .setExpectedSourceVersion(reqVO.getExpectedSourceVersion())
                .setCompletionTransactionId(reqVO.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(reqVO.getExpectedActiveOrderVersion())
                .setCompletionVersion(reqVO.getCompletionVersion())
                .setSourceVersion(reqVO.getSourceVersion())
                .setSourceBundleHash(reqVO.getSourceBundleHash())
                .setCompletionBackfillReceiptId(reqVO.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(reqVO.getCompletionBackfillReceiptHash())
                .setPickListHeaderSnapshotHash(reqVO.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(reqVO.getPickListLineSnapshotHash())
                .setSourceEvidence(reqVO.getSourceEvidence())
                .setPayloadHash(reqVO.getPayloadHash());
    }

    private void applyAuthoritativeContext(EdhrBatchExecutionOpenOrCreateReqVO request,
                                           MesBatchExecutionProvisionCommand command) {
        request.setEntryType(command.getEntryType()).setEntryBusinessId(command.getEntryBusinessId())
                .setTenantId(command.getTenantId()).setActiveOrderId(command.getActiveOrderId())
                .setWorkOrderId(command.getWorkOrderId()).setWorkOrderCode(command.getWorkOrderCode())
                .setBatchCode(command.getBatchCode()).setRouteId(command.getRouteId())
                .setRouteVersionId(command.getRouteVersionId()).setSourceCredentialType(command.getSourceCredentialType())
                .setSourceCredentialId(command.getSourceCredentialId()).setSourceRelationId(command.getSourceRelationId())
                .setSourceContextHash(command.getSourceContextHash())
                .setSourceSnapshotHash(command.getSourceSnapshotHash()).setIdempotencyKey(command.getIdempotencyKey())
                .setCompletionVersion(command.getCompletionVersion())
                .setExpectedSourceVersion(command.getExpectedSourceVersion()).setSourceVersion(command.getSourceVersion())
                .setSourceBundleHash(command.getSourceBundleHash()).setPayloadHash(command.getPayloadHash())
                .setCompletionTransactionId(command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command.getExpectedActiveOrderVersion())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setPickListBindingId(command.getPickListBindingId()).setPickListId(command.getPickListId())
                .setPickListSources(command.getPickListSources())
                .setBindingVersion(command.getBindingVersion()).setBatchPickListRelationId(command.getBatchPickListRelationId())
                .setPickListHeaderSnapshotHash(command.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(command.getPickListLineSnapshotHash())
                .setSourceEvidence(command.getSourceEvidence())
                .setCompletionBackfillReceipt(command.getCompletionBackfillReceipt());
    }

    private void applyAuthoritativeContext(MesProEdhrProductionReleaseBatchCommand request,
                                           MesBatchExecutionProvisionCommand command) {
        request.setEntryType(command.getEntryType()).setEntryBusinessId(command.getEntryBusinessId())
                .setTenantId(command.getTenantId()).setActiveOrderId(command.getActiveOrderId())
                .setWorkOrderId(command.getWorkOrderId()).setWorkOrderCode(command.getWorkOrderCode())
                .setBatchCode(command.getBatchCode()).setRouteId(command.getRouteId())
                .setRouteVersionId(command.getRouteVersionId()).setSourceCredentialType(command.getSourceCredentialType())
                .setSourceCredentialId(command.getSourceCredentialId()).setSourceRelationId(command.getSourceRelationId())
                .setSourceContextHash(command.getSourceContextHash()).setSourceSnapshotHash(command.getSourceSnapshotHash())
                .setIdempotencyKey(command.getIdempotencyKey()).setExpectedSourceVersion(command.getExpectedSourceVersion())
                .setSourceVersion(command.getSourceVersion()).setSourceBundleHash(command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setPickListBindingId(command.getPickListBindingId()).setPickListId(command.getPickListId())
                .setPickListSources(command.getPickListSources())
                .setBindingVersion(command.getBindingVersion()).setBatchPickListRelationId(command.getBatchPickListRelationId())
                .setCompletionTransactionId(command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command.getCompletionVersion()).setPayloadHash(command.getPayloadHash())
                .setSourceEvidence(command.getSourceEvidence());
    }

    private void applyAuthoritativeContext(EdhrBatchExecutionReexecuteReqVO request,
                                           MesBatchExecutionProvisionCommand command) {
        request.setEntryType(command.getEntryType()).setEntryBusinessId(command.getEntryBusinessId())
                .setTenantId(command.getTenantId()).setActiveOrderId(command.getActiveOrderId())
                .setWorkOrderCode(command.getWorkOrderCode()).setRouteId(command.getRouteId())
                .setRouteVersionId(command.getRouteVersionId()).setSourceCredentialType(command.getSourceCredentialType())
                .setSourceCredentialId(command.getSourceCredentialId()).setSourceContextHash(command.getSourceContextHash())
                .setSourceSnapshotHash(command.getSourceSnapshotHash()).setExpectedSourceVersion(command.getExpectedSourceVersion())
                .setSourceVersion(command.getSourceVersion()).setSourceBundleHash(command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setPickListBindingId(command.getPickListBindingId()).setPickListId(command.getPickListId())
                .setPickListSources(command.getPickListSources())
                .setBindingVersion(command.getBindingVersion()).setBatchPickListRelationId(command.getBatchPickListRelationId())
                .setCompletionTransactionId(command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command.getCompletionVersion()).setPayloadHash(command.getPayloadHash())
                .setSourceEvidence(command.getSourceEvidence());
    }

    private void applyAuthoritativeContext(EdhrScheduleCompletionCreateCommand request,
                                           MesBatchExecutionProvisionCommand command) {
        request.setEntryType(command.getEntryType()).setEntryBusinessId(command.getEntryBusinessId())
                .setTenantId(command.getTenantId()).setActiveOrderId(command.getActiveOrderId())
                .setWorkOrderId(command.getWorkOrderId()).setWorkOrderCode(command.getWorkOrderCode())
                .setBatchCode(command.getBatchCode()).setRouteId(command.getRouteId())
                .setRouteVersionId(command.getRouteVersionId()).setSourceCredentialType(command.getSourceCredentialType())
                .setSourceCredentialId(command.getSourceCredentialId()).setSourceRelationId(command.getSourceRelationId())
                .setSourceContextHash(command.getSourceContextHash()).setSourceSnapshotHash(command.getSourceSnapshotHash())
                .setIdempotencyKey(command.getIdempotencyKey()).setExpectedSourceVersion(command.getExpectedSourceVersion())
                .setSourceVersion(command.getSourceVersion()).setSourceBundleHash(command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setPickListBindingId(command.getPickListBindingId()).setPickListId(command.getPickListId())
                .setPickListSources(command.getPickListSources())
                .setBindingVersion(command.getBindingVersion()).setBatchPickListRelationId(command.getBatchPickListRelationId())
                .setCompletionTransactionId(command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command.getCompletionVersion()).setPayloadHash(command.getPayloadHash())
                .setSourceEvidence(command.getSourceEvidence());
    }

    private MesBatchExecutionProvisionCommand toProvisionCommand(EdhrBatchExecutionReexecuteReqVO reqVO,
                                                                  MesProEdhrBatchExecutionDO source,
                                                                  MesProRouteVersionDO activeRouteVersion) {
        return new MesBatchExecutionProvisionCommand()
                .setEntryType(reqVO.getEntryType())
                .setEntryBusinessId(reqVO.getEntryBusinessId())
                .setSourceCredentialType(reqVO.getSourceCredentialType())
                .setSourceCredentialId(reqVO.getSourceCredentialId())
                .setSourceRelationId(reqVO.getSourceRelationId())
                .setSourceContextHash(reqVO.getSourceContextHash())
                .setTenantId(reqVO.getTenantId())
                .setActiveOrderId(reqVO.getActiveOrderId())
                .setWorkOrderId(source.getWorkOrderId())
                .setWorkOrderCode(reqVO.getWorkOrderCode())
                .setBatchCode(source.getBatchCode())
                .setRouteId(source.getRouteId())
                .setPickListBindingId(reqVO.getPickListBindingId())
                .setPickListId(reqVO.getPickListId())
                .setPickListSources(reqVO.getPickListSources())
                .setBindingVersion(reqVO.getBindingVersion())
                .setBatchPickListRelationId(reqVO.getBatchPickListRelationId())
                .setSourceSnapshotHash(reqVO.getSourceSnapshotHash())
                .setRouteVersionId(reqVO.getRouteVersionId() == null
                        ? activeRouteVersion.getId() : reqVO.getRouteVersionId())
                .setIdempotencyKey(reqVO.getIdempotencyKey())
                .setExpectedSourceVersion(reqVO.getExpectedSourceVersion())
                .setCompletionTransactionId(reqVO.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(reqVO.getExpectedActiveOrderVersion())
                .setCompletionVersion(reqVO.getCompletionVersion())
                .setSourceVersion(reqVO.getSourceVersion())
                .setSourceBundleHash(reqVO.getSourceBundleHash())
                .setCompletionBackfillReceiptId(reqVO.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(reqVO.getCompletionBackfillReceiptHash())
                .setPickListHeaderSnapshotHash(reqVO.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(reqVO.getPickListLineSnapshotHash())
                .setSourceEvidence(reqVO.getSourceEvidence())
                .setPayloadHash(reqVO.getPayloadHash());
    }

    private Long receiptRouteId(EdhrBatchExecutionOpenOrCreateReqVO reqVO) {
        if (reqVO.getCompletionBackfillReceipt() != null) {
            return reqVO.getCompletionBackfillReceipt().getRouteId();
        }
        return null;
    }

    private Long receiptRouteVersionId(EdhrBatchExecutionOpenOrCreateReqVO reqVO) {
        if (reqVO.getCompletionBackfillReceipt() != null) {
            return reqVO.getCompletionBackfillReceipt().getRouteVersionId();
        }
        return null;
    }

    private void requireEntryType(String actual, String... allowed) {
        if (actual == null || !Set.of(allowed).contains(actual)) {
            throw exception(PRO_EDHR_BATCH_ENTRY_SCENARIO_MISMATCH);
        }
    }

    private void validateExistingEntryContext(MesProEdhrBatchExecutionDO existing, Long workOrderId,
                                              String batchCode, Long routeId, Long routeVersionId) {
        if (!Objects.equals(workOrderId, existing.getWorkOrderId())
                || !Objects.equals(StrUtil.trim(batchCode), existing.getBatchCode())
                || (routeId != null && existing.getRouteId() != null
                && !Objects.equals(routeId, existing.getRouteId()))
                || (routeVersionId != null && existing.getRouteVersionId() != null
                && !Objects.equals(routeVersionId, existing.getRouteVersionId()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long openOrCreateFromProductionRelease(MesProEdhrProductionReleaseBatchCommand command) {
        if (command == null) {
            throw exception(BAD_REQUEST);
        }
        MesBatchExecutionProvisionCommand provisionCommand = batchExecutionEntryContractService.validate(
                authoritativeContextResolver.resolve(toProvisionCommand(command), TenantContextHolder.getRequiredTenantId()));
        applyAuthoritativeContext(command, provisionCommand);
        requireEntryType(command.getEntryType(), "ACTIVE_ORDER_PQC");
        if (command.getApplicationId() == null || command.getApplicationId() <= 0
                || command.getWorkOrderId() == null || command.getRouteId() == null
                || command.getRouteVersionId() == null || StrUtil.isBlank(command.getBatchCode())
                || StrUtil.isBlank(command.getActiveContextKey())) {
            throw exception(BAD_REQUEST);
        }
        MesProEdhrBatchExecutionDO existing = batchExecutionMapper.selectByActiveContextKey(
                command.getActiveContextKey());
        if (existing != null) {
            if (!Objects.equals(command.getWorkOrderId(), existing.getWorkOrderId())
                    || !Objects.equals(command.getRouteId(), existing.getRouteId())
                    || !Objects.equals(command.getRouteVersionId(), existing.getRouteVersionId())
                    || !Objects.equals(StrUtil.trim(command.getBatchCode()), existing.getBatchCode())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            openExistingBatch(existing, provisionCommand);
            return existing.getId();
        }
        MesProWorkOrderDO workOrder = validateSelectableWorkOrder(command.getWorkOrderId());
        MesProRouteDO route = routeMapper.selectByIdForUpdate(command.getRouteId());
        if (route == null || !CommonStatusEnum.isEnable(route.getStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        MesProRouteVersionDO frozenRouteVersion = routeVersionMapper.selectById(command.getRouteVersionId());
        FrozenRouteIdentity frozenRouteIdentity = requireFrozenRouteIdentity(frozenRouteVersion, command.getRouteId());

        String batchCode = StrUtil.trim(command.getBatchCode());
        MesMdItemDO product = requireBatchProduct(workOrder);
        MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
                .setBatchExecutionCode("EDHRB-" + System.currentTimeMillis())
                .setWorkOrderId(workOrder.getId())
                .setWorkOrderCode(workOrder.getCode())
                .setBatchCode(batchCode)
                .setActiveContextKey(command.getActiveContextKey())
                .setAttemptNo(1)
                .setProductId(workOrder.getProductId())
                .setProductCode(product.getCode())
                .setProductName(product.getName())
                .setRouteId(frozenRouteIdentity.routeId())
                .setRouteVersionId(frozenRouteIdentity.routeVersionId())
                .setRouteVersionNo(frozenRouteIdentity.routeVersionNo())
                .setRouteSnapshotJson(frozenRouteVersion.getRouteSnapshotJson())
                .setRouteCode(frozenRouteIdentity.routeCode())
                .setRouteName(frozenRouteIdentity.routeName())
                .setStatus(BATCH_STATUS_CREATED)
                .setProvisioningStatus(MesBatchProvisioningStatus.BATCH_PROVISIONING.name())
                .setTaskApprovedCount(0)
                .setBlockedCount(0)
                .setRemark(command.getRemark());
        List<MesProRouteProcessDO> routeProcesses = routeProcessMapper.selectListByRouteId(route.getId());
        // 正式记录和资料均由活跃工单链路承载，批次仅保存下游证据身份。
        List<BatchTaskConfig> taskConfigs = List.of();
        batch.setTaskTotal(taskConfigs.size());
        batchExecutionMapper.insert(batch);

        List<MesProEdhrBatchExecutionTaskDO> insertedTasks = new ArrayList<>();
        for (BatchTaskConfig taskConfig : taskConfigs) {
            MesProEdhrBatchExecutionTaskDO task = toTaskDO(batch.getId(), taskConfig,
                    provisionCommand.getSourceSnapshotHash());
            applyFormalLossRequirement(task, provisionCommand);
            batchTaskMapper.insert(task);
            insertedTasks.add(task);
        }
        createFormCenterInstancesForInsertedTasks(batch, insertedTasks);
        freezeBatchSharedExecutions(batch, insertedTasks);
        batchExecutionMapper.updateById(batch);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        workTaskService.createInitialFillTask(latest);
        MesProEdhrBatchProvisioningRecordDO provisioningRecord = createProvisioningRecord(latest, provisionCommand);
        String openMetadata = completionRecordAuditMetadata(latest, provisionCommand,
                provisioningRecord.getId());
        recordOperationAudit("PRODUCTION_RELEASE_APPLICATION", String.valueOf(command.getApplicationId()),
                "BATCH_EXECUTION_CREATED_FROM_RELEASE", "PQC 批准后创建申请唯一批次", latest.getId(),
                null, null, latest.getRouteId(), null, null, null,
                "mes:pro-production-release:pqc-approve", "ALLOW", "SUCCESS",
                null, null, openMetadata, true);
        publishBatchProvisioned(latest, provisionCommand, provisioningRecord.getId());
        return latest.getId();
    }

    private MesMdItemDO requireBatchProduct(MesProWorkOrderDO workOrder) {
        MesMdItemDO product = workOrder.getProductId() == null ? null : itemMapper.selectById(workOrder.getProductId());
        if (product == null || StrUtil.isBlank(product.getCode()) || StrUtil.isBlank(product.getName())) {
            throw readableBusinessFailure(PRO_EDHR_BATCH_EXECUTION_PRODUCT_IDENTITY_REQUIRED, new Object[]{workOrder.getCode()}, workOrder.getCode(), workOrder.getProductId());
        }
        return product;
    }

    private FrozenRouteIdentity requireFrozenRouteIdentity(MesProRouteVersionDO routeVersion, Long expectedRouteId) {
        if (routeVersion == null || !Objects.equals(expectedRouteId, routeVersion.getRouteId())) {
            throw readableBusinessFailure(PRO_EDHR_BATCH_EXECUTION_ROUTE_VERSION_REQUIRED, new Object[]{}, expectedRouteId);
        }
        if (StrUtil.isBlank(routeVersion.getVersionNo()) || StrUtil.isBlank(routeVersion.getRouteSnapshotJson())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
        JSONObject routeSnapshot;
        try {
            routeSnapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
        String routeCode = routeSnapshot == null ? null : routeSnapshot.getString("routeCode");
        String routeName = routeSnapshot == null ? null : routeSnapshot.getString("routeName");
        if (routeSnapshot == null || !Objects.equals(expectedRouteId, routeSnapshot.getLong("routeId"))
                || StrUtil.isBlank(routeCode) || StrUtil.isBlank(routeName)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
        return new FrozenRouteIdentity(routeVersion.getRouteId(), routeVersion.getId(),
                routeVersion.getVersionNo(), routeCode, routeName);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO reexecuteRejectedBatch(EdhrBatchExecutionReexecuteReqVO reqVO) {
        if (reqVO == null) {
            throw exception(BAD_REQUEST);
        }
        if (StrUtil.isBlank(reqVO.getEntryType())) {
            reqVO.setEntryType("MANUAL_CONTROLLED_RETRY");
        }
        if (reqVO.getSourceRejectedBatchExecutionId() == null || StrUtil.isBlank(reqVO.getReason())) {
            throw exception(BAD_REQUEST);
        }
        MesProEdhrBatchExecutionDO source = validateBatchExists(reqVO.getSourceRejectedBatchExecutionId());
        if (!Objects.equals(source.getStatus(), BATCH_STATUS_REJECTED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        requireBatchActionUnlocked(source.getId());
        MesProWorkOrderDO workOrder = validateSelectableWorkOrder(source.getWorkOrderId());
        MesProRouteDO route = routeMapper.selectByIdForUpdate(source.getRouteId());
        if (route == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        if (!CommonStatusEnum.isEnable(route.getStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        var pin = routeProductMapper.selectOrderPin(workOrder.getId());
        MesProRouteVersionDO activeRouteVersion = pin == null ? routeVersionMapper.selectActiveByRouteId(route.getId())
                : pin.requireVersion(workOrder.getProductId(), routeVersionMapper.selectById(source.getRouteVersionId()));
        if (pin != null && (!pin.getRouteId().equals(source.getRouteId()) || (!isActiveOrderDetailBatch(source)
                && !hasFrozenBatchTaskConfigSnapshot(activeRouteVersion.getRouteSnapshotJson())))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        if (activeRouteVersion == null) {
            throw readableBusinessFailure(PRO_EDHR_BATCH_EXECUTION_ROUTE_VERSION_REQUIRED, new Object[]{}, route.getId());
        }
        MesBatchExecutionProvisionCommand reexecuteProvisionCommand = toProvisionCommand(reqVO, source,
                activeRouteVersion);
        reexecuteProvisionCommand = batchExecutionEntryContractService.validate(
                authoritativeContextResolver.resolve(reexecuteProvisionCommand,
                        TenantContextHolder.getRequiredTenantId()));
        applyAuthoritativeContext(reqVO, reexecuteProvisionCommand);
        requireEntryType(reqVO.getEntryType(), "MANUAL_CONTROLLED_RETRY");
        MesMdItemDO product = requireBatchProduct(workOrder);
        int attemptNo = nextAttemptNo(source);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String reason = StrUtil.trim(reqVO.getReason());
        Long actorId = currentUserId();
        MesProEdhrRecordChangeEventDO event = MesProEdhrRecordChangeEventDO.builder()
                .changeCode("EDHR-REEXECUTE-" + source.getId() + "-" + System.currentTimeMillis())
                .changeType(CHANGE_TYPE_REEXECUTE)
                .targetScope(TARGET_SCOPE_BATCH)
                .batchExecutionId(source.getId())
                .changeStatus(CHANGE_STATUS_EFFECTIVE)
                .reasonCategory("QUALITY_REJECT_REEXECUTE")
                .reasonText(reason)
                .requestedBy(actorId)
                .requestedAt(now)
                .approvedBy(actorId)
                .approvedAt(now)
                .effectiveAt(now)
                .previousStatus(String.valueOf(source.getStatus()))
                .newStatus(String.valueOf(BATCH_STATUS_CREATED))
                .previousHeadHash(source.getAggregateHash())
                .remark(StrUtil.blankToDefault(StrUtil.trim(reqVO.getRemark()), null))
                .build();
        recordChangeEventMapper.insert(event);

        String activeContextKey = buildActiveContextKey(workOrder.getId(), source.getBatchCode(), route.getId(), attemptNo);
        MesProEdhrBatchExecutionDO newAttempt = new MesProEdhrBatchExecutionDO()
                .setBatchExecutionCode("EDHRB-" + System.currentTimeMillis())
                .setWorkOrderId(workOrder.getId())
                .setWorkOrderCode(workOrder.getCode())
                .setBatchCode(source.getBatchCode())
                .setActiveContextKey(activeContextKey)
                .setAttemptNo(attemptNo)
                .setSourceRejectedBatchExecutionId(source.getId())
                .setReexecutedByChangeEventId(event.getId())
                .setProductId(workOrder.getProductId())
                .setProductCode(product.getCode())
                .setProductName(product.getName())
                .setRouteId(route.getId())
                .setRouteVersionId(activeRouteVersion.getId())
                .setRouteVersionNo(activeRouteVersion.getVersionNo())
                .setRouteSnapshotJson(activeRouteVersion.getRouteSnapshotJson())
                .setRouteCode(route.getCode())
                .setRouteName(route.getName())
                .setStatus(BATCH_STATUS_CREATED)
                .setProvisioningStatus(MesBatchProvisioningStatus.BATCH_PROVISIONING.name())
                .setTaskApprovedCount(0)
                .setBlockedCount(0)
                .setRemark(StrUtil.blankToDefault(StrUtil.trim(reqVO.getRemark()), null));
        List<MesProRouteProcessDO> routeProcesses = routeProcessMapper.selectListByRouteId(route.getId());
        List<BatchTaskConfig> taskConfigs = isActiveOrderDetailBatch(source)
                ? List.of()
                : buildBatchTaskConfigs(route, routeProcesses, activeRouteVersion);
        newAttempt.setTaskTotal(taskConfigs.size());
        batchExecutionMapper.insert(newAttempt);
        List<MesProEdhrBatchExecutionOriginDO> sourceOrigins =
                batchExecutionOriginMapper.selectListByBatchExecutionId(source.getId());
        for (MesProEdhrBatchExecutionOriginDO sourceOrigin : sourceOrigins) {
            batchExecutionOriginMapper.insert(MesProEdhrBatchExecutionOriginDO.builder()
                    .tenantId(sourceOrigin.getTenantId())
                    .batchExecutionId(newAttempt.getId())
                    .entryType(sourceOrigin.getEntryType())
                    .originKey(sourceOrigin.getOriginKey())
                    .activeOrderId(sourceOrigin.getActiveOrderId())
                    .workOrderId(sourceOrigin.getWorkOrderId())
                    .completionTransactionId(sourceOrigin.getCompletionTransactionId())
                    .completionVersion(sourceOrigin.getCompletionVersion())
                    .completionBackfillReceiptId(sourceOrigin.getCompletionBackfillReceiptId())
                    .completionBackfillReceiptHash(sourceOrigin.getCompletionBackfillReceiptHash())
                    .pickListBindingId(sourceOrigin.getPickListBindingId())
                    .pickListId(sourceOrigin.getPickListId())
                    .pickListBindingVersion(sourceOrigin.getPickListBindingVersion())
                    .hasActualLoss(sourceOrigin.getHasActualLoss())
                    .sourceSnapshotHash(sourceOrigin.getSourceSnapshotHash())
                    .batchProvisionReceiptId(sourceOrigin.getBatchProvisionReceiptId())
                    .batchProvisionStatus(sourceOrigin.getBatchProvisionStatus())
                    .sourceCredentialId(sourceOrigin.getSourceCredentialId())
                    .sourceCredentialHash(sourceOrigin.getSourceCredentialHash())
                    .sourceBundleHash(sourceOrigin.getSourceBundleHash())
                    .idempotencyKey(sourceOrigin.getIdempotencyKey() + ":ATTEMPT:" + attemptNo)
                    .relationStatus(sourceOrigin.getRelationStatus())
                    .relationReason(sourceOrigin.getRelationReason())
                    .capturedBy(sourceOrigin.getCapturedBy())
                    .capturedAt(sourceOrigin.getCapturedAt())
                    .build());
        }
        if (!isActiveOrderDetailBatch(source)) {
            createDefaultDossierItems(newAttempt);
        }

        List<MesProEdhrBatchExecutionTaskDO> insertedTasks = new ArrayList<>();
        for (BatchTaskConfig taskConfig : taskConfigs) {
            MesProEdhrBatchExecutionTaskDO task = toTaskDO(newAttempt.getId(), taskConfig,
                    reexecuteProvisionCommand.getSourceSnapshotHash());
            applyFormalLossRequirement(task, reexecuteProvisionCommand);
            batchTaskMapper.insert(task);
            insertedTasks.add(task);
        }
        createFormCenterInstancesForInsertedTasks(newAttempt, insertedTasks);
        freezeBatchSharedExecutions(newAttempt, insertedTasks);
        batchExecutionMapper.updateById(newAttempt);
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(source.getId())
                .setSupersededByBatchExecutionId(newAttempt.getId()));
        recordChangeEventMapper.updateById(new MesProEdhrRecordChangeEventDO()
                .setId(event.getId())
                .setNewExecutionId(newAttempt.getId())
                .setNewHeadHash(newAttempt.getAggregateHash()));

        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(newAttempt.getId());
        workTaskService.createInitialFillTask(latest);
        MesProEdhrBatchProvisioningRecordDO provisioningRecord = createProvisioningRecord(
                latest, reexecuteProvisionCommand);
        EdhrBatchExecutionRespVO result = toResp(latest);
        JSONObject reexecuteAudit = new JSONObject(true);
        reexecuteAudit.put("activeOrderId", reexecuteProvisionCommand.getActiveOrderId());
        reexecuteAudit.put("sourceSnapshotHash", reexecuteProvisionCommand.getSourceSnapshotHash());
        reexecuteAudit.put("sourceRejectedBatchExecutionId", source.getId());
        reexecuteAudit.put("attemptNo", attemptNo);
        reexecuteAudit.put("reason", reason);
        reexecuteAudit.put("entry", JSON.parseObject(entryAuditMetadata(reexecuteProvisionCommand,
                provisioningRecord.getId())));
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(latest.getId()), CHANGE_TYPE_REEXECUTE,
                "质量拒收后同生产批号新执行尝试", latest.getId(), null, null, latest.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:create", "ALLOW",
                "SUCCESS", null, reexecuteProvisionCommand.getSourceSnapshotHash(), reexecuteAudit.toJSONString(), true);
        publishBatchProvisioned(latest, reexecuteProvisionCommand, provisioningRecord.getId());
        return result;
    }

    private int nextAttemptNo(MesProEdhrBatchExecutionDO source) {
        int maxAttemptNo = batchExecutionMapper
                .selectListByWorkOrderIdAndBatchCode(source.getWorkOrderId(), source.getBatchCode()).stream()
                .filter(batch -> Objects.equals(batch.getRouteId(), source.getRouteId()))
                .map(MesProEdhrBatchExecutionDO::getAttemptNo)
                .map(attemptNo -> attemptNo == null ? 1 : attemptNo)
                .max(Integer::compareTo)
                .orElse(1);
        return Math.max(2, maxAttemptNo + 1);
    }

    private String completionContextKey(MesBatchExecutionProvisionCommand command) {
        if (command.getActiveOrderId() == null || StrUtil.isBlank(command.getCompletionBackfillReceiptId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        return "ACTIVE_ORDER_COMPLETION:" + command.getActiveOrderId() + ":"
                + command.getCompletionBackfillReceiptId();
    }

    private MesProEdhrBatchExecutionDO findCompletionBatch(MesBatchExecutionProvisionCommand command) {
        var record = provisioningRecordMapper.selectByIdempotencyKey(
                TenantContextHolder.getRequiredTenantId(), command.getIdempotencyKey());
        if (record == null) {
            return null;
        }
        if (!Objects.equals(record.getEntryType(), command.getEntryType())
                || !Objects.equals(record.getEntryBusinessId(), command.getEntryBusinessId())
                || !Objects.equals(record.getSourceCredentialId(), command.getCompletionBackfillReceiptId())
                || !Objects.equals(record.getSourceCredentialHash(), command.getCompletionBackfillReceiptHash())
                || !Objects.equals(record.getSourceSnapshotHash(), command.getSourceSnapshotHash())) {
            throw new IllegalStateException("BATCH_PROVISIONING_IDEMPOTENCY_CONFLICT");
        }
        var batch = batchExecutionMapper.selectById(record.getBatchExecutionId());
        if (batch == null || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            throw new IllegalStateException("COMPLETION_PROVISIONED_BATCH_MISSING_OR_VOIDED");
        }
        return batch;
    }

    private String buildActiveContextKey(Long workOrderId, String batchCode, Long routeId) {
        return workOrderId + "|" + routeId + "|" + StrUtil.trim(batchCode);
    }

    private String buildActiveContextKey(Long workOrderId, String batchCode, Long routeId, Integer attemptNo) {
        String baseKey = buildActiveContextKey(workOrderId, batchCode, routeId);
        if (attemptNo == null || attemptNo <= 1) {
            return baseKey;
        }
        return baseKey + "|attempt=" + attemptNo;
    }

    private EdhrBatchExecutionRespVO openExistingBatch(MesProEdhrBatchExecutionDO existing) {
        return openExistingBatch(existing, null);
    }

    private EdhrBatchExecutionRespVO openExistingBatch(MesProEdhrBatchExecutionDO existing,
                                                       MesBatchExecutionProvisionCommand provisionCommand) {
        return openExistingBatch(existing, provisionCommand, "打开已有 eDHR 批次");
    }

    private EdhrBatchExecutionRespVO openExistingBatch(MesProEdhrBatchExecutionDO existing,
                                                       MesBatchExecutionProvisionCommand provisionCommand,
                                                       String auditReason) {
        if (provisionCommand != null) {
            requireExistingProvisioning(existing, provisionCommand);
        }
        String sourceMetadata = completionRecordAuditMetadata(existing, provisionCommand, null);
        syncIfActive(existing);
        existing = batchExecutionMapper.selectById(existing.getId());
        EdhrBatchExecutionRespVO result = toResp(existing);
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(existing.getId()), "OPEN",
                auditReason, existing.getId(), null, null, existing.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:create", "ALLOW",
                "SUCCESS", null, null, sourceMetadata, true);
        return result;
    }

    private void requireExistingProvisioning(MesProEdhrBatchExecutionDO existing,
                                              MesBatchExecutionProvisionCommand command) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (existing == null || existing.getId() == null) {
            throw new IllegalStateException("BATCH_PROVISIONING_RECORD_REQUIRED");
        }
        String batchStatus = existing == null ? null : existing.getProvisioningStatus();
        MesProEdhrBatchProvisioningRecordDO record = provisioningRecordMapper
                .selectByBatchExecutionId(tenantId, existing.getId());
        if (record == null) {
            throw new IllegalStateException("BATCH_PROVISIONING_RECORD_REQUIRED");
        }
        if (StrUtil.isBlank(batchStatus)) {
            throw new IllegalStateException("BATCH_PROVISIONING_RECORD_REQUIRED");
        }
        boolean supportedStatus = Set.of(
                MesBatchProvisioningStatus.BATCH_PROVISIONING.name(),
                MesBatchProvisioningStatus.BATCH_PROVISIONING_RETRYABLE.name(),
                MesBatchProvisioningStatus.BATCH_PROVISIONING_BLOCKED.name(),
                MesBatchProvisioningStatus.BATCH_READY.name()).contains(batchStatus);
        if (!supportedStatus) {
            throw new IllegalStateException("BATCH_PROVISIONING_RECORD_REQUIRED");
        }
        if (record == null || !Objects.equals(record.getBatchExecutionId(), existing.getId())
                || !Objects.equals(record.getTenantId(), tenantId)
                || !Objects.equals(record.getStatus(), batchStatus)
                || !Objects.equals(record.getEntryType(), command.getEntryType())
                || !Objects.equals(record.getSourceCredentialId(), command.getSourceCredentialId())
                || !Objects.equals(record.getSourceSnapshotHash(), command.getSourceSnapshotHash())
                || !Objects.equals(record.getSourceBundleHash(), command.getSourceBundleHash())
                || !Objects.equals(record.getSourceVersion(), command.getSourceVersion())
                || !Objects.equals(record.getIdempotencyKey(), command.getIdempotencyKey())) {
            throw new IllegalStateException("BATCH_PROVISIONING_IDEMPOTENCY_CONFLICT");
        }
    }

    private MesProWorkOrderDO validateSelectableWorkOrder(Long workOrderId) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(workOrderId);
        if (workOrder == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_WORK_ORDER_NOT_EXISTS);
        }
        if (Objects.equals(workOrder.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())
                || Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_WORK_ORDER_INVALID);
        }
        return workOrder;
    }

    private EdhrBatchExecutionRouteOptionRespVO toRouteOption(MesProRouteDO route) {
        return new EdhrBatchExecutionRouteOptionRespVO()
                .setRouteId(route.getId())
                .setRouteCode(route.getCode())
                .setRouteName(route.getName())
                .setBatchRouteEnabled(isBatchRouteEnabled(route.getId()));
    }

    private boolean isBatchRouteEnabled(Long routeId) {
        MesProRouteFlowConfigDO batchFlowConfig = routeFlowConfigMapper.selectByRouteIdAndUseType(routeId, "BATCH");
        return batchFlowConfig != null && Boolean.TRUE.equals(batchFlowConfig.getEnabled());
    }

    @Override
    public List<String> getScheduleCompletionMissingItems(EdhrScheduleCompletionCreateCommand command) {
        MesProWorkOrderDO workOrder = command == null || command.getWorkOrderId() == null
                ? null : workOrderMapper.selectById(command.getWorkOrderId());
        MesProRouteDO route = command == null || command.getRouteId() == null
                ? null : routeMapper.selectById(command.getRouteId());
        List<MesProRouteProcessDO> routeProcesses = route == null
                ? Collections.emptyList() : routeProcessMapper.selectListByRouteId(route.getId());
        return collectScheduleCompletionMissingItems(command, workOrder, route, routeProcesses);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO openOrCreateFromScheduleCompletion(EdhrScheduleCompletionCreateCommand command) {
        if (command == null) {
            throw exception(BAD_REQUEST);
        }
        if (StrUtil.isBlank(command.getSourceCredentialId())) {
            List<String> missingItems = getScheduleCompletionMissingItems(command);
            if (!missingItems.isEmpty()) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_SCHEDULE_PREREQUISITE_MISSING,
                        String.join("、", missingItems));
            }
        }
        MesBatchExecutionProvisionCommand provisionCommand = batchExecutionEntryContractService.validate(
                authoritativeContextResolver.resolve(toProvisionCommand(command), TenantContextHolder.getRequiredTenantId()));
        applyAuthoritativeContext(command, provisionCommand);
        requireEntryType(command.getEntryType(), "ACTIVE_ORDER_SCHEDULED", "SCHEDULED");
        if (command.getRouteId() == null) {
            command.setRouteId(provisionCommand.getRouteId());
        }
        if (command.getRouteVersionId() == null) {
            command.setRouteVersionId(provisionCommand.getRouteVersionId());
        }
        List<String> missingItems = getScheduleCompletionMissingItems(command);
        if (!missingItems.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SCHEDULE_PREREQUISITE_MISSING,
                    String.join("、", missingItems));
        }

        MesProEdhrBatchExecutionDO existing = batchExecutionMapper.selectByContext(
                command.getWorkOrderId(), command.getBatchCode().trim(), command.getRouteId());
        if (existing != null) {
            validateScheduleCompletionExistingContext(existing, command);
            return openExistingBatch(existing, provisionCommand, "排产完成复用已有 eDHR 批次");
        }
        EdhrBatchExecutionOpenOrCreateReqVO openRequest = new EdhrBatchExecutionOpenOrCreateReqVO()
                .setWorkOrderId(command.getWorkOrderId())
                .setWorkOrderCode(command.getWorkOrderCode())
                .setBatchCode(command.getBatchCode())
                .setRouteId(command.getRouteId())
                .setRemark(StrUtil.blankToDefault(command.getRemark(), "排产完成自动创建"))
                .setEntryType(command.getEntryType())
                .setEntryBusinessId(command.getEntryBusinessId())
                .setSourceCredentialType(command.getSourceCredentialType())
                .setSourceCredentialId(command.getSourceCredentialId())
                .setSourceRelationId(command.getSourceRelationId())
                .setSourceContextHash(command.getSourceContextHash())
                .setTenantId(command.getTenantId())
                .setActiveOrderId(command.getActiveOrderId())
                .setPickListBindingId(command.getPickListBindingId())
                .setPickListId(command.getPickListId())
                .setPickListSources(command.getPickListSources())
                .setBindingVersion(command.getBindingVersion())
                .setBatchPickListRelationId(command.getBatchPickListRelationId())
                .setSourceSnapshotHash(command.getSourceSnapshotHash())
                .setRouteVersionId(command.getRouteVersionId())
                .setIdempotencyKey(command.getIdempotencyKey())
                .setExpectedSourceVersion(command.getExpectedSourceVersion())
                .setCompletionTransactionId(command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command.getCompletionVersion())
                .setSourceVersion(command.getSourceVersion())
                .setSourceBundleHash(command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setPickListHeaderSnapshotHash(command.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(command.getPickListLineSnapshotHash())
                .setSourceEvidence(command.getSourceEvidence())
                .setPayloadHash(command.getPayloadHash())
                .setCompletionBackfillReceipt(command.getCompletionBackfillReceipt())
                .setIndependentReceipt(command.getIndependentReceipt());
        applyAuthoritativeContext(openRequest, provisionCommand);
        return openOrCreateInternal(openRequest, provisionCommand, true);
    }

    private MesBatchExecutionProvisionCommand toProvisionCommand(MesProEdhrProductionReleaseBatchCommand command) {
        return new MesBatchExecutionProvisionCommand()
                .setEntryType(command == null ? null : command.getEntryType())
                .setEntryBusinessId(command == null ? null : command.getEntryBusinessId())
                .setSourceCredentialType(command == null ? null : command.getSourceCredentialType())
                .setSourceCredentialId(command == null ? null : command.getSourceCredentialId())
                .setSourceRelationId(command == null ? null : command.getSourceRelationId())
                .setSourceContextHash(command == null ? null : command.getSourceContextHash())
                .setTenantId(command == null ? null : command.getTenantId())
                .setActiveOrderId(command == null ? null : command.getActiveOrderId())
                .setWorkOrderId(command == null ? null : command.getWorkOrderId())
                .setWorkOrderCode(command == null ? null : command.getWorkOrderCode())
                .setBatchCode(command == null ? null : command.getBatchCode())
                .setRouteId(command == null ? null : command.getRouteId())
                .setPickListBindingId(command == null ? null : command.getPickListBindingId())
                .setPickListId(command == null ? null : command.getPickListId())
                .setPickListSources(command == null ? null : command.getPickListSources())
                .setBindingVersion(command == null ? null : command.getBindingVersion())
                .setBatchPickListRelationId(command == null ? null : command.getBatchPickListRelationId())
                .setSourceSnapshotHash(command == null ? null : command.getSourceSnapshotHash())
                .setRouteVersionId(command == null ? null : command.getRouteVersionId())
                .setIdempotencyKey(command == null ? null : command.getIdempotencyKey())
                .setExpectedSourceVersion(command == null ? null : command.getExpectedSourceVersion())
                .setCompletionTransactionId(command == null ? null : command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command == null ? null : command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command == null ? null : command.getCompletionVersion())
                .setSourceVersion(command == null ? null : command.getSourceVersion())
                .setSourceBundleHash(command == null ? null : command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command == null ? null : command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command == null ? null : command.getCompletionBackfillReceiptHash())
                .setPickListHeaderSnapshotHash(command == null ? null : command.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(command == null ? null : command.getPickListLineSnapshotHash())
                .setSourceEvidence(command == null ? null : command.getSourceEvidence())
                .setPayloadHash(command == null ? null : command.getPayloadHash());
    }

    private MesBatchExecutionProvisionCommand toProvisionCommand(EdhrScheduleCompletionCreateCommand command) {
        return new MesBatchExecutionProvisionCommand()
                .setEntryType(command == null ? null : command.getEntryType())
                .setEntryBusinessId(command == null ? null : command.getEntryBusinessId())
                .setSourceCredentialType(command == null ? null : command.getSourceCredentialType())
                .setSourceCredentialId(command == null ? null : command.getSourceCredentialId())
                .setSourceRelationId(command == null ? null : command.getSourceRelationId())
                .setSourceContextHash(command == null ? null : command.getSourceContextHash())
                .setTenantId(command == null ? null : command.getTenantId())
                .setActiveOrderId(command == null ? null : command.getActiveOrderId())
                .setWorkOrderId(command == null ? null : command.getWorkOrderId())
                .setWorkOrderCode(command == null ? null : command.getWorkOrderCode())
                .setBatchCode(command == null ? null : command.getBatchCode())
                .setRouteId(command == null ? null : command.getRouteId() != null
                        ? command.getRouteId() : scheduleReceiptRouteId(command))
                .setPickListBindingId(command == null ? null : command.getPickListBindingId())
                .setPickListId(command == null ? null : command.getPickListId())
                .setPickListSources(command == null ? null : command.getPickListSources())
                .setBindingVersion(command == null ? null : command.getBindingVersion())
                .setBatchPickListRelationId(command == null ? null : command.getBatchPickListRelationId())
                .setSourceSnapshotHash(command == null ? null : command.getSourceSnapshotHash())
                .setRouteVersionId(command == null ? null : command.getRouteVersionId() != null
                        ? command.getRouteVersionId() : scheduleReceiptRouteVersionId(command))
                .setIdempotencyKey(command == null ? null : command.getIdempotencyKey())
                .setExpectedSourceVersion(command == null ? null : command.getExpectedSourceVersion())
                .setCompletionTransactionId(command == null ? null : command.getCompletionTransactionId())
                .setExpectedActiveOrderVersion(command == null ? null : command.getExpectedActiveOrderVersion())
                .setCompletionVersion(command == null ? null : command.getCompletionVersion())
                .setSourceVersion(command == null ? null : command.getSourceVersion())
                .setSourceBundleHash(command == null ? null : command.getSourceBundleHash())
                .setCompletionBackfillReceiptId(command == null ? null : command.getCompletionBackfillReceiptId())
                .setCompletionBackfillReceiptHash(command == null ? null : command.getCompletionBackfillReceiptHash())
                .setPickListHeaderSnapshotHash(command == null ? null : command.getPickListHeaderSnapshotHash())
                .setPickListLineSnapshotHash(command == null ? null : command.getPickListLineSnapshotHash())
                .setSourceEvidence(command == null ? null : command.getSourceEvidence())
                .setPayloadHash(command == null ? null : command.getPayloadHash());
    }

    private Long scheduleReceiptRouteId(EdhrScheduleCompletionCreateCommand command) {
        if (command.getCompletionBackfillReceipt() != null) {
            return command.getCompletionBackfillReceipt().getRouteId();
        }
        return null;
    }

    private Long scheduleReceiptRouteVersionId(EdhrScheduleCompletionCreateCommand command) {
        if (command.getCompletionBackfillReceipt() != null) {
            return command.getCompletionBackfillReceipt().getRouteVersionId();
        }
        return null;
    }

    private Long resolveRouteId(Long expectedRouteId, MesProWorkOrderDO workOrder,
                                MesBatchExecutionProvisionCommand provisionCommand, String batchCode) {
        List<MesProRouteDO> productRoutes = resolveEnabledProductRoutes(workOrder);
        Map<Long, MesProRouteDO> enabledRouteMap = productRoutes.stream()
                .collect(Collectors.toMap(MesProRouteDO::getId, item -> item, (left, right) -> left,
                        LinkedHashMap::new));
        if (expectedRouteId != null) {
            MesProRouteDO expectedRoute = enabledRouteMap.get(expectedRouteId);
            if (expectedRoute == null) {
                expectedRoute = routeMapper.selectById(expectedRouteId);
                String requestedRouteCode = expectedRoute == null ? null : expectedRoute.getCode();
                boolean sameProductRouteCode = expectedRoute != null
                        && CommonStatusEnum.isEnable(expectedRoute.getStatus())
                        && StrUtil.isNotBlank(requestedRouteCode)
                        && productRoutes.stream().anyMatch(route -> Objects.equals(route.getCode(), requestedRouteCode));
                if (sameProductRouteCode) {
                    return expectedRoute.getId();
                }
                org.slf4j.LoggerFactory.getLogger(MesProEdhrBatchExecutionServiceImpl.class).warn(
                        "EDHR_BATCH_ROUTE_MISMATCH traceId={} stage=resolveRouteId entryType={} workOrderId={} workOrderCode={} productId={} activeOrderId={} batchCode={} requestedRouteId={} workOrderEnabledRouteIds={}",
                        cn.iocoder.yudao.framework.common.util.monitor.TracerUtils.getTraceId(),
                        provisionCommand.getEntryType(), workOrder.getId(), workOrder.getCode(),
                        workOrder.getProductId(), provisionCommand.getActiveOrderId(), batchCode,
                        expectedRouteId, enabledRouteMap.keySet());
                throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_MISMATCH,
                        formatRouteMismatch(productRoutes, expectedRoute));
            }
            return expectedRoute.getId();
        }
        if (productRoutes.size() > 1) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_DUPLICATE,
                    formatRouteCodes(productRoutes));
        }
        return productRoutes.get(0).getId();
    }

    private List<MesProRouteDO> resolveEnabledProductRoutes(MesProWorkOrderDO workOrder) {
        if (workOrder.getProductId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_BINDING_REQUIRED);
        }
        var pin = routeProductMapper.selectOrderPin(workOrder.getId());
        List<Long> productRouteIds = pin != null ? List.of(pin.requireVersion(workOrder.getProductId(),
                routeVersionMapper.selectById(pin.getRouteVersionId())).getRouteId()) : routeProductMapper.selectListByItemId(workOrder.getProductId()).stream()
                .map(MesProRouteProductDO::getRouteId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (productRouteIds.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_BINDING_REQUIRED);
        }
        List<MesProRouteDO> productRoutes = routeMapper.selectList(MesProRouteDO::getId, productRouteIds).stream()
                .filter(route -> CommonStatusEnum.isEnable(route.getStatus()))
                .filter(route -> route.getId() != null)
                .sorted(Comparator.comparing(MesProRouteDO::getId))
                .toList();
        if (productRoutes.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PRODUCT_ROUTE_BINDING_REQUIRED);
        }
        return productRoutes;
    }

    private String formatRouteCodes(List<MesProRouteDO> routes) {
        return routes.stream()
                .map(route -> StrUtil.blankToDefault(route.getCode(), String.valueOf(route.getId())))
                .collect(Collectors.joining("、"));
    }

    private String formatRouteMismatch(List<MesProRouteDO> resolvedRoutes, MesProRouteDO expectedRoute) {
        String resolved = resolvedRoutes.isEmpty()
                ? "无"
                : resolvedRoutes.stream().map(this::routeDisplay).collect(Collectors.joining("、"));
        String expected = expectedRoute == null ? "无" : routeDisplay(expectedRoute);
        return "产品对应路线=" + resolved + "，请求路线=" + expected;
    }

    private String routeDisplay(MesProRouteDO route) {
        return StrUtil.blankToDefault(route.getCode(), String.valueOf(route.getId()));
    }

    private List<String> collectScheduleCompletionMissingItems(EdhrScheduleCompletionCreateCommand command,
                                                              MesProWorkOrderDO workOrder,
                                                              MesProRouteDO route,
                                                              List<MesProRouteProcessDO> routeProcesses) {
        List<String> missingItems = new ArrayList<>();
        if (command == null || command.getWorkOrderId() == null || workOrder == null) {
            missingItems.add("工单");
        }
        if (command == null || StrUtil.isBlank(command.getBatchCode())) {
            missingItems.add("批次号");
        }
        Long commandProductId = command == null ? null : command.getProductId();
        Long workOrderProductId = workOrder == null ? null : workOrder.getProductId();
        if (commandProductId == null && workOrderProductId == null) {
            missingItems.add("产品");
        }
        if (command == null || command.getRouteId() == null || route == null) {
            missingItems.add("工艺路线");
        }
        if (route != null && routeProcesses.isEmpty()) {
            missingItems.add("工序");
        }
        InitialBatchRecordContext firstBatchRecordContext = route == null || routeProcesses.isEmpty()
                ? null : resolveFirstBatchRecordContext(command, route, routeProcesses, missingItems);
        if (firstBatchRecordContext != null && !hasInitialFillAssignmentSource(firstBatchRecordContext)) {
            missingItems.add("首任务责任来源/候选池");
        }
        return missingItems.stream().distinct().toList();
    }

    private InitialBatchRecordContext resolveFirstBatchRecordContext(EdhrScheduleCompletionCreateCommand command,
                                                                     MesProRouteDO route,
                                                                     List<MesProRouteProcessDO> routeProcesses,
                                                                     List<String> missingItems) {
        MesProRouteVersionDO routeVersion = command == null || command.getRouteVersionId() == null
                ? null : routeVersionMapper.selectById(command.getRouteVersionId());
        if (routeVersion != null
                && Objects.equals(routeVersion.getRouteId(), route.getId())
                && hasFrozenBatchTaskConfigSnapshot(routeVersion.getRouteSnapshotJson())) {
            return resolveFirstFrozenBatchRecordContext(route, routeProcesses, routeVersion, missingItems);
        }
        return resolveFirstBatchRecordContext(route.getId(), routeProcesses, missingItems);
    }

    private InitialBatchRecordContext resolveFirstFrozenBatchRecordContext(MesProRouteDO route,
                                                                           List<MesProRouteProcessDO> routeProcesses,
                                                                           MesProRouteVersionDO routeVersion,
                                                                           List<String> missingItems) {
        try {
            return buildBatchTaskConfigs(route, routeProcesses, routeVersion).stream()
                    .filter(config -> config.specialNodeType() == null)
                    .filter(config -> config.routeProcess() != null && config.batchRecord() != null)
                    .filter(config -> StrUtil.isNotBlank(config.batchRecord().getBatchRecordReportId()))
                    .filter(config -> config.batchRecord().getReportSort() != null
                            && config.batchRecord().getReportSort() > 0)
                    .min(Comparator.comparing((BatchTaskConfig config) -> config.routeProcess().getSort(),
                                    Comparator.nullsLast(Integer::compareTo))
                            .thenComparing(config -> config.batchRecord().getReportSort(),
                                    Comparator.nullsLast(Integer::compareTo))
                            .thenComparing(config -> config.batchRecord().getId(),
                                    Comparator.nullsLast(Long::compareTo)))
                    .map(config -> new InitialBatchRecordContext(config.routeProcess(), config.batchRecord()))
                    .orElse(null);
        } catch (ServiceException ex) {
            if (PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED.getCode() != ex.getCode()) {
                throw ex;
            }
            missingItems.add("工序与批记录绑定");
            return null;
        }
    }

    private InitialBatchRecordContext resolveFirstBatchRecordContext(Long routeId,
                                                                     List<MesProRouteProcessDO> routeProcesses,
                                                                     List<String> missingItems) {
        String batchUseType = MesProRouteFlowConfigTypeEnum.BATCH.getType();
        if (!hasBatchFlowConfigContext(routeId, batchUseType)) {
            missingItems.add("工艺流程批记录配置");
            missingItems.add("工序与批记录绑定");
            return null;
        }
        Map<Long, MesProRouteProcessDO> routeProcessMap = routeProcesses.stream()
                .collect(Collectors.toMap(MesProRouteProcessDO::getId, item -> item, (left, right) -> left));
        List<MesProRouteFlowProcessConfigDO> enabledConfigs =
                routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(routeId, batchUseType).stream()
                        .toList();
        Map<Long, MesProRouteFlowProcessConfigDO> enabledConfigMap = enabledConfigs.stream()
                .filter(config -> config.getId() != null)
                .collect(Collectors.toMap(MesProRouteFlowProcessConfigDO::getId, item -> item,
                        (left, right) -> left, LinkedHashMap::new));
        Map<Long, Long> currentRouteProcessIdBySnapshot =
                resolveCurrentRouteProcessIdBySnapshot(routeId, routeProcessMap, enabledConfigs);
        List<MesProRouteFlowProcessBatchRecordDO> batchRecords =
                routeFlowProcessBatchRecordMapper.selectListByRouteProcessIdsAndUseType(
                                currentRouteProcessIdBySnapshot.keySet(), batchUseType).stream()
                        .filter(record -> isOwnedByEnabledProcessConfig(record, enabledConfigMap, batchUseType))
                        .toList();
        Set<Long> boundRouteProcessIds = batchRecords.stream()
                .filter(record -> StrUtil.isNotBlank(record.getBatchRecordReportId()))
                .filter(record -> record.getReportSort() != null && record.getReportSort() > 0)
                .map(MesProRouteFlowProcessBatchRecordDO::getRouteProcessId)
                .map(currentRouteProcessIdBySnapshot::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (enabledConfigs.isEmpty() || batchRecords.isEmpty() || boundRouteProcessIds.isEmpty()) {
            missingItems.add("工序与批记录绑定");
            return null;
        }
        MesProRouteProcessDO firstRouteProcess = routeProcessMap.values().stream()
                .filter(process -> boundRouteProcessIds.contains(process.getId()))
                .sorted(Comparator.comparing(MesProRouteProcessDO::getSort, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesProRouteProcessDO::getId, Comparator.nullsLast(Long::compareTo)))
                .findFirst()
                .orElse(null);
        if (firstRouteProcess == null) {
            return null;
        }
        MesProRouteFlowProcessBatchRecordDO firstBinding = batchRecords.stream()
                .filter(record -> StrUtil.isNotBlank(record.getBatchRecordReportId()))
                .filter(record -> record.getReportSort() != null && record.getReportSort() > 0)
                .filter(record -> Objects.equals(currentRouteProcessIdBySnapshot.get(record.getRouteProcessId()),
                        firstRouteProcess.getId()))
                .sorted(Comparator.comparing(MesProRouteFlowProcessBatchRecordDO::getReportSort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesProRouteFlowProcessBatchRecordDO::getId,
                                Comparator.nullsLast(Long::compareTo)))
                .findFirst()
                .orElse(null);
        return firstBinding == null ? null : new InitialBatchRecordContext(firstRouteProcess, firstBinding);
    }

    private boolean hasInitialFillAssignmentRule(Long routeProcessId) {
        MesProEdhrWorkTaskAssignmentRuleDO rule =
                workTaskAssignmentRuleMapper.selectEnabledByRouteProcessAndType(routeProcessId, WORK_TASK_TYPE_FILL);
        if (rule == null) {
            return false;
        }
        String sourceType = StrUtil.blankToDefault(rule.getCandidateSourceType(), "USER");
        if ("USER".equals(sourceType)) {
            return rule.getCandidateSourceId() != null || rule.getAssigneeUserId() != null;
        }
        return rule.getCandidateSourceId() != null;
    }

    private boolean hasInitialFillAssignmentSource(InitialBatchRecordContext context) {
        if (context == null || context.routeProcess() == null || context.routeProcess().getId() == null) {
            return false;
        }
        if (hasInitialFillAssignmentRule(context.routeProcess().getId())) {
            return true;
        }
        if (hasInitialProcessFormFillCandidateSource(context.routeProcess().getId(), context.routeBinding())) {
            return true;
        }
        return hasRouteBindingCandidateSource(context.routeBinding());
    }

    private boolean hasInitialProcessFormFillCandidateSource(Long routeProcessId,
                                                            MesProRouteFlowProcessBatchRecordDO routeBinding) {
        String bindingKey = resolveRouteBindingKey(routeBinding);
        if (routeProcessId == null || StrUtil.isBlank(bindingKey)) {
            return false;
        }
        return processFormPermissionRuleMapper.selectEnabledFillRulesForRouteOrReport(
                        routeProcessId, bindingKey, routeBinding.getBatchRecordVersionId()).stream()
                .anyMatch(this::hasProcessFormCandidateSource);
    }

    private String resolveRouteBindingKey(MesProRouteFlowProcessBatchRecordDO routeBinding) {
        if (routeBinding == null) {
            return null;
        }
        return StrUtil.blankToDefault(StrUtil.trim(routeBinding.getBatchRecordReportId()),
                StrUtil.trim(routeBinding.getFormBindingKey()));
    }

    private boolean hasProcessFormCandidateSource(MesProEdhrProcessFormPermissionRuleDO rule) {
        return rule != null && StrUtil.isNotBlank(rule.getCandidateSourceType())
                && StrUtil.isNotBlank(rule.getCandidateSourceIds());
    }

    private boolean hasRouteBindingCandidateSource(MesProRouteFlowProcessBatchRecordDO routeBinding) {
        return routeBinding != null
                && StrUtil.isNotBlank(routeBinding.getCandidateSourceType())
                && StrUtil.isNotBlank(routeBinding.getCandidateSourceIds());
    }

    private record InitialBatchRecordContext(MesProRouteProcessDO routeProcess,
                                             MesProRouteFlowProcessBatchRecordDO routeBinding) {
    }

    private void validateScheduleCompletionExistingContext(MesProEdhrBatchExecutionDO existing,
                                                           EdhrScheduleCompletionCreateCommand command) {
        List<String> conflicts = new ArrayList<>();
        if (command.getProductId() != null && existing.getProductId() != null
                && !Objects.equals(command.getProductId(), existing.getProductId())) {
            conflicts.add("产品");
        }
        if (command.getRouteVersionId() != null && existing.getRouteVersionId() != null
                && !Objects.equals(command.getRouteVersionId(), existing.getRouteVersionId())) {
            conflicts.add("工艺路线版本");
        }
        if (!conflicts.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SCHEDULE_PREREQUISITE_MISSING,
                    "已存在批次上下文冲突：" + String.join("、", conflicts));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO skipSpecialNode(Long taskId, String reason, String password,
                                                    List<MesProEdhrSpecialNodeAttachment> attachments) {
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAction(taskId);
        rejectProductionReleaseReportMutation(task, "skip");
        boolean specialNodeSkip = SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task));
        boolean optionalRouteFormSkip = isOptionalRouteFormTask(task);
        if (!specialNodeSkip && !optionalRouteFormSkip) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        if (StrUtil.isBlank(reason) || StrUtil.isBlank(password)) {
            throw exception(BAD_REQUEST, specialNodeSkip
                    ? "特殊节点跳过必须填写原因和签名密码"
                    : "可选表单跳过必须填写原因和签名密码");
        }
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(task.getBatchExecutionId());
        Long actorId = currentUserId();
        MesProEdhrWorkTaskDO optionalWorkTask = null;
        if (specialNodeSkip) {
            validateCurrentUserIsSpecialNodeFiller(task, batch, actorId);
        } else {
            optionalWorkTask = validateOptionalRouteFormSkipWorkTask(task, actorId);
        }
        String signatureAction = specialNodeSkip ? "SPECIAL_NODE_SKIP" : "ROUTE_FORM_OPTIONAL_SKIP";
        String actionName = specialNodeSkip ? "跳过 eDHR 特殊工序" : "跳过 eDHR 可选路线表单";
        validateBatchSignaturePassword(batch, actorId, password, signatureAction,
                actionName, "mes:pro-edhr-batch-execution:update");
        LocalDateTime operatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments =
                persistSpecialNodeAttachments(task, attachments, operatedAt);
        String skipReason = StrUtil.trim(reason);
        String aggregateHash = DigestUtil.sha256Hex(task.getBatchExecutionId() + ":" + task.getId() + ":"
                + skipReason + ":" + password);
        Long signatureId = signatureService.recordBatchActionSignature(actorId, task.getBatchExecutionId(), password,
                skipReason, signatureAction, actionName, aggregateHash);
        JSONObject payload = new JSONObject();
        payload.put("skippedBy", actorId);
        payload.put("skippedAt", operatedAt.toString());
        payload.put("skipReason", skipReason);
        payload.put("skipSignatureId", signatureId);
        payload.put("skipSignatureHash", aggregateHash);
        payload.put("skipTaskType", specialNodeSkip ? "SPECIAL_NODE" : "OPTIONAL_ROUTE_FORM");
        if (optionalWorkTask != null) {
            payload.put("workTaskId", optionalWorkTask.getId());
        }
        putSpecialNodePayloadAttachments(payload, task, persistedAttachments);
        task.setStatus(TASK_STATUS_SKIPPED)
                .setSkippedBy(actorId)
                .setSkippedAt(operatedAt)
                .setSpecialPayloadJson(payload.toJSONString());
        batchTaskMapper.updateById(task);
        if (optionalWorkTask != null) {
            workTaskService.completeOptionalFillTaskBySkip(optionalWorkTask.getId(), skipReason);
        }
        if (specialNodeSkip) {
            workTaskService.createNextFillAfterSpecialNodeResolved(task);
        }
        syncBatchStatus(batch);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(task.getBatchExecutionId());
        recordOperationAudit("BATCH_EXECUTION_TASK", String.valueOf(task.getId()), "SKIP",
                actionName, task.getBatchExecutionId(), task.getExecutionId(), task.getId(),
                batch.getRouteId(), task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS", null, null,
                payload.toJSONString(), true);
        return toResp(latest);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO completeSpecialNode(Long taskId, String sterilizationBatchNo) {
        return completeSpecialNode(taskId, sterilizationBatchNo, List.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO completeSpecialNode(Long taskId, String sterilizationBatchNo,
                                                        List<MesProEdhrSpecialNodeAttachment> attachments) {
        // 灭菌报告选择填写完成时，灭菌批次必填。
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAction(taskId);
        rejectProductionReleaseReportMutation(task, "legacy complete");
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(task.getBatchExecutionId());
        Long actorId = currentUserId();
        validateCurrentUserIsSpecialNodeFiller(task, batch, actorId);
        String nodeType = resolveNodeType(task);
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(nodeType)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        if (NODE_TYPE_STERILIZATION_REPORT.equals(nodeType) && StrUtil.isBlank(sterilizationBatchNo)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STERILIZATION_BATCH_REQUIRED);
        }
        LocalDateTime operatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments =
                persistSpecialNodeAttachments(task, attachments, operatedAt);
        JSONObject payload = new JSONObject();
        payload.put("completedBy", actorId);
        payload.put("completedAt", operatedAt.toString());
        if (NODE_TYPE_STERILIZATION_REPORT.equals(nodeType)) {
            payload.put("sterilizationBatchNo", sterilizationBatchNo.trim());
        }
        putSpecialNodePayloadAttachments(payload, task, persistedAttachments);
        task.setStatus(TASK_STATUS_APPROVED)
                .setApprovedAt(operatedAt)
                .setSpecialPayloadJson(payload.isEmpty() ? null : payload.toJSONString());
        batchTaskMapper.updateById(task);
        workTaskService.createNextFillAfterSpecialNodeResolved(task);
        syncBatchStatus(batch);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(task.getBatchExecutionId());
        recordOperationAudit("BATCH_EXECUTION_TASK", String.valueOf(task.getId()), "COMPLETE",
                "完成 eDHR 特殊工序", task.getBatchExecutionId(), task.getExecutionId(), task.getId(),
                batch.getRouteId(), task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS", null, null,
                payload.toJSONString(), true);
        return toResp(latest);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProductionReleaseReportNodeEvidence completeProductionReleaseReportNode(
            Long taskId, Long actorUserId, String sterilizationBatchNo,
            List<MesProEdhrSpecialNodeAttachment> attachments) {
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAction(taskId);
        validateBatchForSpecialAttachmentSave(task.getBatchExecutionId());
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectReleaseReportByBatchTaskId(taskId);
        if (workTask == null || !Objects.equals(actorUserId, currentUserId())
                || !isAssignedOrCandidate(workTask, actorUserId)) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE,
                    "current user is not a frozen candidate for this release report task");
        }
        String nodeType = resolveNodeType(task);
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(nodeType)) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_NODE_NOT_PROCESSABLE,
                    "release report node type is invalid");
        }
        if (attachments == null || attachments.isEmpty()) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_ATTACHMENT_REQUIRED,
                    "release report completion requires at least one attachment");
        }
        if (NODE_TYPE_STERILIZATION_REPORT.equals(nodeType) && StrUtil.isBlank(sterilizationBatchNo)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STERILIZATION_BATCH_REQUIRED);
        }
        LocalDateTime operatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments =
                persistSpecialNodeAttachments(task, attachments, operatedAt);
        MesProductionReleaseReportNodeEvidence evidence = new MesProductionReleaseReportNodeEvidence()
                .setBatchExecutionId(task.getBatchExecutionId())
                .setBatchTaskId(task.getId())
                .setNodeType(nodeType)
                .setSterilizationBatchNo(NODE_TYPE_STERILIZATION_REPORT.equals(nodeType)
                        ? StrUtil.trim(sterilizationBatchNo) : null)
                .setActiveAttachmentVersion(1)
                .setAttachmentIds(persistedAttachments.stream()
                        .map(MesProBatchRecordExecutionAttachmentDO::getId).toList())
                .setAttachmentHashes(persistedAttachments.stream()
                        .map(MesProBatchRecordExecutionAttachmentDO::getSha256).toList());
        JSONObject payload = JSON.parseObject(evidence.toPayloadJson());
        payload.put("completedBy", actorUserId);
        payload.put("completedAt", operatedAt.toString());
        if (NODE_TYPE_STERILIZATION_REPORT.equals(nodeType)) {
            payload.put("sterilizationBatchNo", StrUtil.trim(sterilizationBatchNo));
        }
        task.setStatus(TASK_STATUS_APPROVED)
                .setApprovedAt(operatedAt)
                .setSpecialPayloadJson(payload.toJSONString());
        if (batchTaskMapper.updateById(task) != 1) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_NODE_NOT_PROCESSABLE,
                    "release report node was completed concurrently");
        }
        syncBatchStatus(validateBatchExists(task.getBatchExecutionId()));
        recordOperationAudit("BATCH_EXECUTION_TASK", String.valueOf(task.getId()), "COMPLETE_RELEASE_REPORT",
                "完成生产放行报告节点", task.getBatchExecutionId(), task.getExecutionId(), task.getId(),
                null, task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS", null, null,
                payload.toJSONString(), true);
        return evidence;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProductionReleaseReportNodeEvidence completePreReleaseDossierNode(
            Long taskId, Long actorUserId, String sterilizationBatchNo,
            List<MesProEdhrSpecialNodeAttachment> attachments) {
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAction(taskId);
        if (workTaskMapper.selectReleaseReportByBatchTaskId(taskId) != null
                || !Objects.equals(actorUserId, currentUserId())) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION,
                    "pre-release dossier upload cannot mutate a locked production release report task");
        }
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(task.getBatchExecutionId());
        validateCurrentUserIsSpecialNodeFiller(task, batch, actorUserId);
        String nodeType = resolveNodeType(task);
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(nodeType)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        if (attachments == null || attachments.isEmpty()) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_ATTACHMENT_REQUIRED,
                    "pre-release dossier node requires at least one formal attachment");
        }
        if (NODE_TYPE_STERILIZATION_REPORT.equals(nodeType) && StrUtil.isBlank(sterilizationBatchNo)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STERILIZATION_BATCH_REQUIRED);
        }
        LocalDateTime operatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments =
                persistSpecialNodeAttachments(task, attachments, operatedAt);
        Integer activeAttachmentVersion = persistedAttachments.stream()
                .map(MesProBatchRecordExecutionAttachmentDO::getVersionNo)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(1);
        MesProductionReleaseReportNodeEvidence evidence = new MesProductionReleaseReportNodeEvidence()
                .setBatchExecutionId(task.getBatchExecutionId())
                .setBatchTaskId(task.getId())
                .setNodeType(nodeType)
                .setSterilizationBatchNo(NODE_TYPE_STERILIZATION_REPORT.equals(nodeType)
                        ? StrUtil.trim(sterilizationBatchNo) : null)
                .setActiveAttachmentVersion(activeAttachmentVersion)
                .setAttachmentIds(persistedAttachments.stream()
                        .map(MesProBatchRecordExecutionAttachmentDO::getId).toList())
                .setAttachmentHashes(persistedAttachments.stream()
                        .map(MesProBatchRecordExecutionAttachmentDO::getSha256).toList());
        JSONObject payload = JSON.parseObject(evidence.toPayloadJson());
        payload.put("completedBy", actorUserId);
        payload.put("completedAt", operatedAt.toString());
        putSpecialNodePayloadAttachments(payload, task, persistedAttachments);
        task.setStatus(TASK_STATUS_APPROVED)
                .setApprovedAt(operatedAt)
                .setSpecialPayloadJson(payload.toJSONString());
        if (batchTaskMapper.updateById(task) != 1) {
            throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_NODE_NOT_PROCESSABLE,
                    "pre-release dossier node was completed concurrently");
        }
        syncBatchStatus(batch);
        recordOperationAudit("BATCH_EXECUTION_TASK", String.valueOf(task.getId()), "COMPLETE_PRE_RELEASE_DOSSIER",
                "完成 eDHR 预放行资料节点", task.getBatchExecutionId(), task.getExecutionId(), task.getId(),
                batch.getRouteId(), task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS", null, null,
                payload.toJSONString(), true);
        return evidence;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrSpecialNodeAttachmentPrepareUploadResult prepareSpecialNodeAttachmentUpload(
            MesProEdhrSpecialNodeAttachmentPrepareUploadCommand command) {
        return prepareSpecialNodeAttachmentUpload(command, null, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrSpecialNodeAttachmentPrepareUploadResult prepareProductionReleaseReportAttachmentUpload(
            MesProEdhrSpecialNodeAttachmentPrepareUploadCommand command, Long actorUserId) {
        return prepareSpecialNodeAttachmentUpload(command, actorUserId, true);
    }

    private MesProEdhrSpecialNodeAttachmentPrepareUploadResult prepareSpecialNodeAttachmentUpload(
            MesProEdhrSpecialNodeAttachmentPrepareUploadCommand command,
            Long actorUserId,
            boolean productionReleaseReport) {
        requireSpecialNodeAttachmentPrepareUploadCommand(command);
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAttachmentUpload(command.getTaskId());
        if (productionReleaseReport) {
            MesProEdhrWorkTaskDO workTask = workTaskMapper.selectReleaseReportByBatchTaskId(task.getId());
            if (workTask == null || !Objects.equals(actorUserId, currentUserId())
                    || !isAssignedOrCandidate(workTask, actorUserId)) {
                throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE,
                        "current user is not a frozen candidate for this release report task");
            }
        } else {
            rejectProductionReleaseReportMutation(task, "legacy prepare upload");
            MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(task.getBatchExecutionId());
            validateCurrentUserIsSpecialNodeFiller(task, batch, currentUserId());
        }
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        String directory = "edhr/special-nodes/" + task.getBatchExecutionId() + "/" + task.getId() + "/attachments";
        String sha256 = DigestUtil.sha256Hex(command.getContent());
        String preparePayloadHash = null;
        if (productionReleaseReport) {
            String idempotencyKey = MesReleaseFlowIdempotency.requireKey(command.getIdempotencyKey());
            preparePayloadHash = MesReleaseFlowIdempotency.payloadHash(
                    String.valueOf(task.getId()), normalizeSpecialNodeAttachmentFileName(command.getFileName()),
                    StrUtil.trim(command.getContentType()), sha256);
            String normalizedFileName = normalizeSpecialNodeAttachmentFileName(command.getFileName());
            List<MesProBatchRecordExecutionAttachmentDO> pendingAttachments =
                    resolvePendingSpecialNodeAttachmentRecords(task.getId());
            String idempotencyPrefix = "RELEASE_REPORT_PREPARE:" + idempotencyKey + ":";
            MesProBatchRecordExecutionAttachmentDO sameKey = pendingAttachments.stream()
                    .filter(attachment -> attachment.getReasonText() != null
                            && attachment.getReasonText().startsWith(idempotencyPrefix))
                    .findFirst()
                    .orElse(null);
            if (sameKey != null && !Objects.equals(idempotencyPrefix + preparePayloadHash,
                    sameKey.getReasonText())) {
                throw productionReleaseReportBlocker(task,
                        MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                        "prepare upload idempotency key was used with different file evidence");
            }
            if (sameKey != null) {
                return toPrepareUploadResult(task, sameKey);
            }
            MesProBatchRecordExecutionAttachmentDO replay = pendingAttachments.stream()
                    .filter(attachment -> Objects.equals(normalizedFileName,
                            normalizeSpecialNodeAttachmentFileName(attachment.getFileName())))
                    .filter(attachment -> Objects.equals(sha256, attachment.getSha256()))
                    .findFirst()
                    .orElse(null);
            if (replay != null) {
                throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_ATTACHMENT_LOCKED,
                        "the same pending release report attachment is already bound to another request key");
            }
            if (pendingAttachments.stream().anyMatch(attachment -> Objects.equals(normalizedFileName,
                    normalizeSpecialNodeAttachmentFileName(attachment.getFileName())))) {
                throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.REPORT_ATTACHMENT_LOCKED,
                        "a pending release report attachment cannot be overwritten by file name");
            }
        }
        Long fileId = fileService.createFileAndReturnId(command.getContent(), StrUtil.trim(command.getFileName()),
                directory, StrUtil.trim(command.getContentType()));
        FileDO file = fileService.getFile(fileId);
        requireSpecialNodeFileMetadata(file);
        String storageRetentionJson = "{\"fileId\":" + file.getId()
                + ",\"storageConfigId\":" + file.getConfigId()
                + ",\"storagePath\":\"" + file.getPath()
                + "\",\"sha256\":\"" + sha256 + "\"}";
        String storageRetentionHash = MesProBatchRecordExecutionFieldAuditHasher.sha256(
                SPECIAL_NODE_ATTACHMENT_RETENTION_PREFIX
                        + MesProBatchRecordExecutionFieldAuditHasher.canonicalizeJsonString(storageRetentionJson));
        MesProEdhrSpecialNodeAttachmentPrepareUploadResult result =
                MesProEdhrSpecialNodeAttachmentPrepareUploadResult.builder()
                        .uploadToken(SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX + ":" + task.getId() + ":" + file.getId() + ":" + sha256)
                        .fileId(file.getId())
                        .fileUrl(file.getUrl())
                        .storageConfigId(file.getConfigId())
                        .storagePath(file.getPath())
                        .fileName(file.getName())
                        .contentType(file.getType())
                        .fileSize(file.getSize())
                        .sha256(sha256)
                        .storageRetentionJson(storageRetentionJson)
                        .storageRetentionHash(storageRetentionHash)
                        .build();
        MesProBatchRecordExecutionAttachmentDO pendingAttachment = productionReleaseReport
                ? insertSpecialNodeAttachment(task, toSpecialNodeAttachment(result),
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), SPECIAL_NODE_ATTACHMENT_ACTION_PENDING,
                "SPECIAL_NODE_PENDING:" + result.getFileId())
                : upsertPendingSpecialNodeAttachment(task, toSpecialNodeAttachment(result),
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        if (productionReleaseReport) {
            pendingAttachment.setReasonText("RELEASE_REPORT_PREPARE:" + command.getIdempotencyKey()
                    + ":" + preparePayloadHash);
            if (attachmentMapper.updateById(pendingAttachment) != 1) {
                throw productionReleaseReportBlocker(task,
                        MesReleaseFlowBlockerType.REPORT_ATTACHMENT_REQUIRED,
                        "prepared release report attachment idempotency evidence could not be stored");
            }
        }
        recordAttachmentPrepareUploadAudit(task, pendingAttachment, result);
        return result;
    }

    private MesProEdhrSpecialNodeAttachmentPrepareUploadResult toPrepareUploadResult(
            MesProEdhrBatchExecutionTaskDO task,
            MesProBatchRecordExecutionAttachmentDO attachment) {
        return MesProEdhrSpecialNodeAttachmentPrepareUploadResult.builder()
                .uploadToken(SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX + ":" + task.getId()
                        + ":" + attachment.getFileId() + ":" + attachment.getSha256())
                .fileId(attachment.getFileId())
                .fileUrl(attachment.getFileUrl())
                .storageConfigId(attachment.getStorageConfigId())
                .storagePath(attachment.getStoragePath())
                .fileName(attachment.getFileName())
                .contentType(attachment.getContentType())
                .fileSize(attachment.getFileSize())
                .sha256(attachment.getSha256())
                .storageRetentionJson(attachment.getStorageRetentionJson())
                .storageRetentionHash(attachment.getStorageRetentionHash())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePendingSpecialNodeAttachment(Long taskId, MesProEdhrSpecialNodeAttachment attachment,
                                                   String reason) {
        MesProEdhrBatchExecutionTaskDO task = validateTaskForSpecialAttachmentUpload(taskId);
        rejectProductionReleaseReportMutation(task, "delete pending attachment");
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(task.getBatchExecutionId());
        validateCurrentUserIsSpecialNodeFiller(task, batch, currentUserId());
        validateSpecialNodeAttachment(task, attachment);
        String auditReason = requireSpecialNodeAttachmentAuditReason(reason);
        List<MesProBatchRecordExecutionAttachmentDO> deletedAttachments =
                deletePendingSpecialNodeAttachment(task, attachment, true);
        for (MesProBatchRecordExecutionAttachmentDO deletedAttachment : deletedAttachments) {
            recordPendingAttachmentDeleteAudit(task, deletedAttachment, auditReason);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO savePendingSpecialNodeAttachments(Long batchExecutionId, String reason) {
        MesProEdhrBatchExecutionDO batch = validateBatchForSpecialAttachmentSave(batchExecutionId);
        MesProEdhrBatchExecutionTaskDO releaseReportTask = batchTaskMapper.selectListByBatchExecutionId(batch.getId())
                .stream()
                .filter(task -> workTaskMapper.selectReleaseReportByBatchTaskId(task.getId()) != null)
                .findFirst()
                .orElse(null);
        if (releaseReportTask != null) {
            throw productionReleaseReportBlocker(releaseReportTask,
                    MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION,
                    "save pending is not supported for production release report attachments");
        }
        Long actorId = currentUserId();
        String auditReason = requireSpecialNodeAttachmentAuditReason(reason);
        LocalDateTime operatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<MesProBatchRecordExecutionAttachmentDO> allPendingAttachments = new ArrayList<>();
        List<MesProBatchRecordExecutionAttachmentDO> allPersistedAttachments = new ArrayList<>();
        List<Map<String, Object>> taskPayloads = new ArrayList<>();
        for (MesProEdhrBatchExecutionTaskDO task : batchTaskMapper.selectListByBatchExecutionId(batch.getId())) {
            if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task))) {
                continue;
            }
            List<MesProBatchRecordExecutionAttachmentDO> pendingAttachments =
                    resolvePendingSpecialNodeAttachmentRecords(task.getId());
            if (pendingAttachments.isEmpty()) {
                continue;
            }
            validateCurrentUserIsSpecialNodeFiller(task, batch, actorId);
            String beforePayloadJson = StrUtil.nullToEmpty(task.getSpecialPayloadJson());
            List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments = persistSpecialNodeAttachments(
                    task,
                    pendingAttachments.stream()
                            .map(attachment -> toSpecialNodeAttachment(task, attachment))
                            .toList(),
                    operatedAt);
            if (persistedAttachments.isEmpty()) {
                continue;
            }
            JSONObject payload = parseSpecialNodePayloadObject(task);
            putSpecialNodePayloadAttachments(payload, task, persistedAttachments);
            task.setSpecialPayloadJson(payload.toJSONString());
            batchTaskMapper.updateById(task);
            allPendingAttachments.addAll(pendingAttachments);
            allPersistedAttachments.addAll(persistedAttachments);
            Map<String, Object> taskPayload = new LinkedHashMap<>();
            taskPayload.put("batchTaskId", task.getId());
            taskPayload.put("nodeType", resolveNodeType(task));
            taskPayload.put("beforePayloadHash", hashAuditPayload(beforePayloadJson));
            taskPayload.put("afterPayloadHash", hashAuditPayload(task.getSpecialPayloadJson()));
            taskPayload.put("pendingAttachments", pendingAttachments.stream()
                    .map(this::toAttachmentAuditPayload)
                    .toList());
            taskPayload.put("persistedAttachments", persistedAttachments.stream()
                    .map(this::toAttachmentAuditPayload)
                    .toList());
            taskPayloads.add(taskPayload);
        }
        if (!allPersistedAttachments.isEmpty()) {
            recordAttachmentSavePendingAudit(batch, auditReason, allPendingAttachments, allPersistedAttachments, taskPayloads);
        }
        return get(batch.getId());
    }

    private void requireSpecialNodeAttachmentPrepareUploadCommand(
            MesProEdhrSpecialNodeAttachmentPrepareUploadCommand command) {
        if (command == null
                || command.getTaskId() == null
                || StrUtil.isBlank(command.getFileName())
                || StrUtil.isBlank(command.getContentType())
                || command.getContent() == null
                || command.getContent().length == 0) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
    }

    private List<MesProBatchRecordExecutionAttachmentDO> persistSpecialNodeAttachments(
            MesProEdhrBatchExecutionTaskDO task,
            List<MesProEdhrSpecialNodeAttachment> attachments,
            LocalDateTime operatedAt) {
        if (attachments == null || attachments.isEmpty()) {
            return List.of();
        }
        List<MesProBatchRecordExecutionAttachmentDO> persisted = new ArrayList<>();
        for (MesProEdhrSpecialNodeAttachment attachment : attachments) {
            deletePendingSpecialNodeAttachment(task, attachment, false);
            deletePendingSpecialNodeAttachmentsByFileName(task.getId(), attachment.getFileName());
            persisted.add(insertSpecialNodeAttachment(task, attachment, operatedAt));
        }
        return persisted;
    }

    private MesProBatchRecordExecutionAttachmentDO insertSpecialNodeAttachment(
            MesProEdhrBatchExecutionTaskDO task,
            MesProEdhrSpecialNodeAttachment attachment,
            LocalDateTime operatedAt) {
        return insertSpecialNodeAttachment(task, attachment, operatedAt,
                SPECIAL_NODE_ATTACHMENT_ACTION_ADD, "SPECIAL_NODE:" + attachment.getFileId());
    }

    private MesProBatchRecordExecutionAttachmentDO insertSpecialNodeAttachment(
            MesProEdhrBatchExecutionTaskDO task,
            MesProEdhrSpecialNodeAttachment attachment,
            LocalDateTime operatedAt,
            String attachmentAction,
            String groupKey) {
        validateSpecialNodeAttachment(task, attachment);
        String nodeType = resolveNodeType(task);
        String fieldPath = "specialNode." + nodeType;
        MesProBatchRecordExecutionAttachmentDO latest = attachmentMapper.selectLatestByExecutionFieldGroup(
                SPECIAL_NODE_ATTACHMENT_EXECUTION_ID, fieldPath, nodeType, groupKey);
        String previousHash = latest == null ? MesProBatchRecordExecutionFieldAuditHasher.GENESIS_HEAD_HASH
                : latest.getAttachmentHash();
        int versionNo = latest == null ? 1 : latest.getVersionNo() + 1;
        MesProBatchRecordExecutionAttachmentDO record = MesProBatchRecordExecutionAttachmentDO.builder()
                .executionId(SPECIAL_NODE_ATTACHMENT_EXECUTION_ID)
                .batchExecutionId(task.getBatchExecutionId())
                .batchTaskId(task.getId())
                .workTaskId(null)
                .rowIndex(0)
                .columnIndex(0)
                .fieldKey(nodeType)
                .fieldPath(fieldPath)
                .fieldLabel(StrUtil.blankToDefault(task.getProcessName(), nodeType))
                .attachmentType(resolveSpecialNodeAttachmentType(attachment.getContentType()))
                .attachmentGroupKey(groupKey)
                .attachmentAction(attachmentAction)
                .versionNo(versionNo)
                .fileId(attachment.getFileId())
                .fileUrl(StrUtil.trim(attachment.getFileUrl()))
                .storageConfigId(attachment.getStorageConfigId())
                .storagePath(StrUtil.trim(attachment.getStoragePath()))
                .fileName(StrUtil.trim(attachment.getFileName()))
                .contentType(StrUtil.trim(attachment.getContentType()))
                .fileSize(attachment.getFileSize())
                .sha256(StrUtil.trim(attachment.getSha256()))
                .storageRetentionJson(StrUtil.trim(attachment.getStorageRetentionJson()))
                .storageRetentionHash(StrUtil.trim(attachment.getStorageRetentionHash()))
                .previousAttachmentHash(previousHash)
                .operatorId(currentUserId())
                .operatorName(String.valueOf(currentUserId()))
                .operatedAt(operatedAt)
                .reasonCategory(SPECIAL_NODE_ATTACHMENT_REASON_CATEGORY)
                .reasonText(StrUtil.blankToDefault(task.getProcessName(), nodeType) + "特殊节点附件")
                .build();
        record.setAttachmentHash(hashSpecialNodeAttachment(record));
        attachmentMapper.insert(record);
        return record;
    }

    private MesProBatchRecordExecutionAttachmentDO upsertPendingSpecialNodeAttachment(
            MesProEdhrBatchExecutionTaskDO task,
            MesProEdhrSpecialNodeAttachment attachment,
            LocalDateTime operatedAt) {
        List<MesProBatchRecordExecutionAttachmentDO> replacedAttachments =
                deletePendingSpecialNodeAttachmentsByFileName(task.getId(), attachment.getFileName());
        for (MesProBatchRecordExecutionAttachmentDO replacedAttachment : replacedAttachments) {
            recordPendingAttachmentDeleteAudit(task, replacedAttachment, "同名待提交特殊节点附件被新预登记替换");
        }
        return insertSpecialNodeAttachment(task, attachment, operatedAt,
                SPECIAL_NODE_ATTACHMENT_ACTION_PENDING, "SPECIAL_NODE_PENDING:" + attachment.getFileId());
    }

    private List<MesProBatchRecordExecutionAttachmentDO> deletePendingSpecialNodeAttachment(
            MesProEdhrBatchExecutionTaskDO task,
            MesProEdhrSpecialNodeAttachment attachment,
            boolean failIfMissing) {
        List<MesProBatchRecordExecutionAttachmentDO> matchedAttachments =
                attachmentMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProBatchRecordExecutionAttachmentDO>()
                .eq(MesProBatchRecordExecutionAttachmentDO::getBatchTaskId, task.getId())
                .eq(MesProBatchRecordExecutionAttachmentDO::getExecutionId, SPECIAL_NODE_ATTACHMENT_EXECUTION_ID)
                .eq(MesProBatchRecordExecutionAttachmentDO::getAttachmentAction, SPECIAL_NODE_ATTACHMENT_ACTION_PENDING)
                .eq(MesProBatchRecordExecutionAttachmentDO::getFileId, attachment.getFileId())
                .eq(MesProBatchRecordExecutionAttachmentDO::getSha256, StrUtil.trim(attachment.getSha256())));
        for (MesProBatchRecordExecutionAttachmentDO matchedAttachment : matchedAttachments) {
            attachmentMapper.deleteById(matchedAttachment.getId());
        }
        if (failIfMissing && matchedAttachments.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        return matchedAttachments;
    }

    private List<MesProBatchRecordExecutionAttachmentDO> deletePendingSpecialNodeAttachmentsByFileName(Long taskId,
                                                                                                      String fileName) {
        String normalizedFileName = normalizeSpecialNodeAttachmentFileName(fileName);
        if (StrUtil.isBlank(normalizedFileName)) {
            return List.of();
        }
        List<MesProBatchRecordExecutionAttachmentDO> matchedAttachments = resolvePendingSpecialNodeAttachmentRecords(taskId).stream()
                .filter(attachment -> Objects.equals(normalizedFileName,
                        normalizeSpecialNodeAttachmentFileName(attachment.getFileName())))
                .toList();
        matchedAttachments.forEach(attachment -> attachmentMapper.deleteById(attachment.getId()));
        return matchedAttachments;
    }

    private List<MesProBatchRecordExecutionAttachmentDO> resolvePendingSpecialNodeAttachmentRecords(Long taskId) {
        Map<String, MesProBatchRecordExecutionAttachmentDO> latestByFileName = new LinkedHashMap<>();
        attachmentMapper.selectListByBatchTaskId(taskId).stream()
                .filter(attachment -> Objects.equals(attachment.getExecutionId(), SPECIAL_NODE_ATTACHMENT_EXECUTION_ID))
                .filter(attachment -> Objects.equals(attachment.getAttachmentAction(), SPECIAL_NODE_ATTACHMENT_ACTION_PENDING))
                .sorted(Comparator
                        .comparing(MesProBatchRecordExecutionAttachmentDO::getOperatedAt,
                                Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparing(MesProBatchRecordExecutionAttachmentDO::getId,
                                Comparator.nullsLast(Long::compareTo)))
                .forEach(attachment -> latestByFileName.put(
                        normalizeSpecialNodeAttachmentFileName(attachment.getFileName()), attachment));
        return latestByFileName.values().stream().toList();
    }

    private List<EdhrBatchExecutionSpecialNodeAttachmentVO> resolvePendingSpecialNodeAttachments(
            MesProEdhrBatchExecutionTaskDO task) {
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task))) {
            return List.of();
        }
        return resolvePendingSpecialNodeAttachmentRecords(task.getId()).stream()
                .map(attachment -> new EdhrBatchExecutionSpecialNodeAttachmentVO()
                        .setUploadToken(SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX + ":" + task.getId()
                                + ":" + attachment.getFileId() + ":" + attachment.getSha256())
                        .setFileId(attachment.getFileId())
                        .setFileUrl(attachment.getFileUrl())
                        .setStorageConfigId(attachment.getStorageConfigId())
                        .setStoragePath(attachment.getStoragePath())
                        .setFileName(attachment.getFileName())
                        .setContentType(attachment.getContentType())
                        .setFileSize(attachment.getFileSize())
                        .setSha256(attachment.getSha256())
                        .setStorageRetentionJson(attachment.getStorageRetentionJson())
                        .setStorageRetentionHash(attachment.getStorageRetentionHash()))
                .toList();
    }

    private MesProEdhrSpecialNodeAttachment toSpecialNodeAttachment(
            MesProEdhrSpecialNodeAttachmentPrepareUploadResult result) {
        return new MesProEdhrSpecialNodeAttachment()
                .setUploadToken(result.getUploadToken())
                .setFileId(result.getFileId())
                .setFileUrl(result.getFileUrl())
                .setStorageConfigId(result.getStorageConfigId())
                .setStoragePath(result.getStoragePath())
                .setFileName(result.getFileName())
                .setContentType(result.getContentType())
                .setFileSize(result.getFileSize())
                .setSha256(result.getSha256())
                .setStorageRetentionJson(result.getStorageRetentionJson())
                .setStorageRetentionHash(result.getStorageRetentionHash());
    }

    private MesProEdhrSpecialNodeAttachment toSpecialNodeAttachment(
            MesProEdhrBatchExecutionTaskDO task,
            MesProBatchRecordExecutionAttachmentDO attachment) {
        return new MesProEdhrSpecialNodeAttachment()
                .setUploadToken(SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX + ":" + task.getId()
                        + ":" + attachment.getFileId() + ":" + attachment.getSha256())
                .setFileId(attachment.getFileId())
                .setFileUrl(attachment.getFileUrl())
                .setStorageConfigId(attachment.getStorageConfigId())
                .setStoragePath(attachment.getStoragePath())
                .setFileName(attachment.getFileName())
                .setContentType(attachment.getContentType())
                .setFileSize(attachment.getFileSize())
                .setSha256(attachment.getSha256())
                .setStorageRetentionJson(attachment.getStorageRetentionJson())
                .setStorageRetentionHash(attachment.getStorageRetentionHash());
    }

    private String normalizeSpecialNodeAttachmentFileName(String fileName) {
        return StrUtil.blankToDefault(fileName, "").trim().toLowerCase(Locale.ROOT);
    }

    private boolean isBookedSpecialNodeAttachment(MesProBatchRecordExecutionAttachmentDO attachment) {
        return Objects.equals(attachment.getExecutionId(), SPECIAL_NODE_ATTACHMENT_EXECUTION_ID)
                && Objects.equals(attachment.getAttachmentAction(), SPECIAL_NODE_ATTACHMENT_ACTION_ADD);
    }

    private void validateSpecialNodeAttachment(MesProEdhrBatchExecutionTaskDO task,
                                               MesProEdhrSpecialNodeAttachment attachment) {
        if (attachment == null
                || attachment.getFileId() == null
                || attachment.getStorageConfigId() == null
                || attachment.getFileSize() == null
                || attachment.getFileSize() <= 0
                || StrUtil.isBlank(attachment.getUploadToken())
                || StrUtil.isBlank(attachment.getFileUrl())
                || StrUtil.isBlank(attachment.getStoragePath())
                || StrUtil.isBlank(attachment.getFileName())
                || StrUtil.isBlank(attachment.getContentType())
                || StrUtil.isBlank(attachment.getSha256())
                || !SHA256_PATTERN.matcher(StrUtil.trim(attachment.getSha256())).matches()
                || StrUtil.isBlank(attachment.getStorageRetentionJson())
                || StrUtil.isBlank(attachment.getStorageRetentionHash())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        String sha256 = StrUtil.trim(attachment.getSha256());
        String expectedToken = SPECIAL_NODE_ATTACHMENT_UPLOAD_PREFIX + ":" + task.getId()
                + ":" + attachment.getFileId() + ":" + sha256;
        if (!Objects.equals(expectedToken, StrUtil.trim(attachment.getUploadToken()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        String expectedRetentionHash = MesProBatchRecordExecutionFieldAuditHasher.sha256(
                SPECIAL_NODE_ATTACHMENT_RETENTION_PREFIX
                        + MesProBatchRecordExecutionFieldAuditHasher.canonicalizeJsonString(
                        StrUtil.trim(attachment.getStorageRetentionJson())));
        if (!Objects.equals(expectedRetentionHash, StrUtil.trim(attachment.getStorageRetentionHash()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        FileDO file = fileService.getFile(attachment.getFileId());
        requireSpecialNodeFileMetadata(file);
        if (!Objects.equals(file.getConfigId(), attachment.getStorageConfigId())
                || !Objects.equals(file.getPath(), StrUtil.trim(attachment.getStoragePath()))
                || !Objects.equals(file.getUrl(), StrUtil.trim(attachment.getFileUrl()))
                || !Objects.equals(file.getName(), StrUtil.trim(attachment.getFileName()))
                || !Objects.equals(file.getType(), StrUtil.trim(attachment.getContentType()))
                || !Objects.equals(file.getSize(), attachment.getFileSize())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
    }

    private void requireSpecialNodeFileMetadata(FileDO file) {
        if (file == null
                || file.getId() == null
                || file.getConfigId() == null
                || StrUtil.isBlank(file.getPath())
                || StrUtil.isBlank(file.getUrl())
                || StrUtil.isBlank(file.getName())
                || StrUtil.isBlank(file.getType())
                || file.getSize() == null
                || file.getSize() <= 0) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
    }

    private String resolveSpecialNodeAttachmentType(String contentType) {
        return StrUtil.startWithIgnoreCase(StrUtil.trim(contentType), "image/") ? "IMAGE" : "FILE";
    }

    private void putSpecialNodePayloadAttachments(JSONObject payload, MesProEdhrBatchExecutionTaskDO task,
                                                   List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments) {
        JSONArray attachments = resolveSpecialNodePayloadAttachmentArray(task);
        persistedAttachments.stream()
                .map(this::toSpecialNodeAttachmentPayload)
                .forEach(attachments::add);
        if (!attachments.isEmpty()) {
            payload.put("attachments", attachments);
        }
    }

    private JSONArray resolveSpecialNodePayloadAttachmentArray(MesProEdhrBatchExecutionTaskDO task) {
        JSONArray attachments = new JSONArray();
        JSONArray existingAttachments = parseSpecialNodePayloadObject(task).getJSONArray("attachments");
        if (existingAttachments != null) {
            attachments.addAll(existingAttachments);
        }
        return attachments;
    }

    private JSONObject parseSpecialNodePayloadObject(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null || StrUtil.isBlank(task.getSpecialPayloadJson())) {
            return new JSONObject();
        }
        JSONObject payload = JSON.parseObject(task.getSpecialPayloadJson());
        return payload == null ? new JSONObject() : payload;
    }

    private Map<String, Object> toSpecialNodeAttachmentPayload(MesProBatchRecordExecutionAttachmentDO attachment) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fileId", attachment.getFileId());
        payload.put("fileUrl", attachment.getFileUrl());
        payload.put("storageConfigId", attachment.getStorageConfigId());
        payload.put("storagePath", attachment.getStoragePath());
        payload.put("fileName", attachment.getFileName());
        payload.put("contentType", attachment.getContentType());
        payload.put("fileSize", attachment.getFileSize());
        payload.put("sha256", attachment.getSha256());
        payload.put("storageRetentionHash", attachment.getStorageRetentionHash());
        payload.put("attachmentHash", attachment.getAttachmentHash());
        payload.put("operatedAt", attachment.getOperatedAt());
        return payload;
    }

    private String hashSpecialNodeAttachment(MesProBatchRecordExecutionAttachmentDO attachment) {
        return MesProEdhrSpecialNodeAttachmentHasher.attachmentHash(attachment);
    }

    private void validateCurrentUserIsSpecialNodeFiller(MesProEdhrBatchExecutionTaskDO task,
                                                        MesProEdhrBatchExecutionDO batch,
                                                        Long currentUserId) {
        if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        List<Long> fillableUserIds = resolveSpecialNodeFillableUserIds(batch, task);
        if (currentUserId == null || !fillableUserIds.contains(currentUserId)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_OWNER_INVALID, currentUserId);
        }
    }

    private Map<Long, List<Long>> buildSpecialNodeFillableUserIdsMap(MesProEdhrBatchExecutionDO batch,
                                                                     List<MesProEdhrBatchExecutionTaskDO> tasks) {
        List<MesProEdhrBatchExecutionTaskDO> specialTasks = tasks.stream()
                .filter(task -> SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task)))
                .toList();
        if (specialTasks.isEmpty()) {
            return Map.of();
        }
        Map<String, SpecialNodeAttachmentOwnerConfig> ownerConfigMap = resolveSpecialNodeAttachmentOwnerConfigMap(batch);
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : specialTasks) {
            result.put(task.getId(), resolveSpecialNodeFillableUserIds(task, ownerConfigMap));
        }
        return result;
    }

    private List<Long> resolveSpecialNodeFillableUserIds(MesProEdhrBatchExecutionDO batch,
                                                         MesProEdhrBatchExecutionTaskDO task) {
        return resolveSpecialNodeFillableUserIds(task, resolveSpecialNodeAttachmentOwnerConfigMap(batch));
    }

    private List<Long> resolveSpecialNodeFillableUserIds(MesProEdhrBatchExecutionTaskDO task,
                                                         Map<String, SpecialNodeAttachmentOwnerConfig> ownerConfigMap) {
        String nodeType = resolveNodeType(task);
        SpecialNodeAttachmentOwnerConfig ownerConfig = ownerConfigMap.get(nodeType);
        if (ownerConfig == null) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, nodeType);
        }
        return resolveSpecialNodeOwnerUserIds(ownerConfig);
    }

    private Map<String, SpecialNodeAttachmentOwnerConfig> resolveSpecialNodeAttachmentOwnerConfigMap(
            MesProEdhrBatchExecutionDO batch) {
        JSONObject snapshot = parseFrozenRouteSnapshot(batch == null ? null : batch.getRouteSnapshotJson());
        JSONObject configSnapshots = requireFrozenObject(snapshot, "configSnapshots");
        JSONArray owners = configSnapshots.getJSONArray(BATCH_RECORD_ATTACHMENT_OWNERS_KEY);
        if (owners == null || owners.isEmpty()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, BATCH_RECORD_ATTACHMENT_OWNERS_KEY);
        }
        Map<String, SpecialNodeAttachmentOwnerConfig> result = new LinkedHashMap<>();
        for (Object value : owners) {
            if (!(value instanceof JSONObject item)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, BATCH_RECORD_ATTACHMENT_OWNERS_KEY);
            }
            String attachmentCode = StrUtil.trim(item.getString("attachmentCode"));
            if (!SKIPPABLE_SPECIAL_NODE_TYPES.contains(attachmentCode)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, attachmentCode);
            }
            String sourceType = StrUtil.trim(item.getString("candidateSourceType"));
            List<Long> sourceIds = parseSpecialNodeOwnerSourceIds(item.get("candidateSourceIds"));
            if (StrUtil.isBlank(sourceType) || sourceIds.isEmpty()
                    || result.putIfAbsent(attachmentCode,
                    new SpecialNodeAttachmentOwnerConfig(attachmentCode, sourceType, sourceIds)) != null) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, attachmentCode);
            }
        }
        for (String nodeType : SKIPPABLE_SPECIAL_NODE_TYPES) {
            if (!result.containsKey(nodeType)) {
                throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, nodeType);
            }
        }
        return result;
    }

    private List<Long> parseSpecialNodeOwnerSourceIds(Object rawValue) {
        String normalized = toFrozenCandidateSourceIds(rawValue);
        if (StrUtil.isBlank(normalized)) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String item : normalized.split(",")) {
            if (StrUtil.isBlank(item)) {
                continue;
            }
            Long id = Long.valueOf(StrUtil.trim(item));
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }

    private List<Long> resolveSpecialNodeOwnerUserIds(SpecialNodeAttachmentOwnerConfig ownerConfig) {
        String sourceType = ownerConfig.candidateSourceType();
        List<Long> sourceIds = ownerConfig.candidateSourceIds();
        List<Long> userIds;
        if (CANDIDATE_SOURCE_TYPE_USER.equals(sourceType) || CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            userIds = sourceIds;
        } else if (CANDIDATE_SOURCE_TYPE_ROLE.equals(sourceType) || CANDIDATE_SOURCE_TYPE_ROLE_GROUP.equals(sourceType)) {
            Set<Long> roleUserIds = Objects.requireNonNull(
                    permissionApi.getUserRoleIdListByRoleIds(new LinkedHashSet<>(sourceIds)),
                    "EDHR_SPECIAL_NODE_OWNER_ROLE_USER_IDS_REQUIRED: attachmentCode=" + ownerConfig.attachmentCode());
            userIds = roleUserIds.stream().filter(Objects::nonNull).sorted().toList();
        } else {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID,
                    ownerConfig.attachmentCode() + ":" + sourceType);
        }
        if (userIds.isEmpty()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, ownerConfig.attachmentCode());
        }
        Map<Long, AdminUserRespDTO> userMap = Objects.requireNonNull(
                adminUserApi.getUserMap(new LinkedHashSet<>(userIds)),
                "EDHR_SPECIAL_NODE_OWNER_USER_MAP_REQUIRED: attachmentCode=" + ownerConfig.attachmentCode());
        List<Long> enabledUserIds = userIds.stream()
                .distinct()
                .filter(userId -> {
                    AdminUserRespDTO user = userMap.get(userId);
                    return user != null && CommonStatusEnum.isEnable(user.getStatus());
                })
                .toList();
        if (enabledUserIds.size() != userIds.stream().distinct().count()) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_BATCH_ATTACHMENT_OWNER_INVALID, ownerConfig.attachmentCode());
        }
        return enabledUserIds;
    }
    private MesProEdhrBatchExecutionTaskDO validateTaskForSpecialAction(Long taskId) {
        MesProEdhrBatchExecutionTaskDO task = validateSpecialNodeTaskBeforeRelease(taskId);
        if (Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)
                || Objects.equals(task.getStatus(), TASK_STATUS_SKIPPED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        return task;
    }

    private MesProEdhrBatchExecutionTaskDO validateTaskForSpecialAttachmentUpload(Long taskId) {
        MesProEdhrBatchExecutionTaskDO task = batchTaskMapper.selectByIdForUpdate(taskId);
        if (task == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS);
        }
        validateBatchForSpecialAttachmentSave(task.getBatchExecutionId());
        if (Objects.equals(task.getStatus(), TASK_STATUS_BLOCKED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        return task;
    }

    private MesProEdhrBatchExecutionDO validateBatchForSpecialAttachmentSave(Long batchExecutionId) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(batchExecutionId);
        validateBatchNotFrozenForSpecialAttachmentSave(batch);
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        MesProEdhrReleaseTransactionDO releaseTransaction =
                releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        if (releaseTransaction != null
                && MesProEdhrReleaseServiceImpl.STATUS_RELEASED.equals(releaseTransaction.getReleaseStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        return batch;
    }

    private void validateBatchNotFrozenForSpecialAttachmentSave(MesProEdhrBatchExecutionDO batch) {
        if(batch!=null) marketReleaseAccess.requireWritable(batch.getId());
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "eDHR批次操作");
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_FROZEN)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
    }

    private MesProEdhrBatchExecutionTaskDO validateSpecialNodeTaskBeforeRelease(Long taskId) {
        MesProEdhrBatchExecutionTaskDO task = batchTaskMapper.selectByIdForUpdate(taskId);
        if (task == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS);
        }
        MesProEdhrBatchExecutionDO batch = validateBatchExists(task.getBatchExecutionId());
        marketReleaseAccess.requireWritable(batch.getId());
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_FROZEN)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (isOrdinarySpecialAttachmentNode(task)) {
            if (selectPendingBatchVoidChange(batch.getId()) != null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_PENDING_VOID_ACTION_LOCKED);
            }
            validateBatchForSpecialAttachmentSave(batch.getId());
        } else {
            requireBatchActionUnlocked(batch.getId());
        }
        return task;
    }

    private boolean isOrdinarySpecialAttachmentNode(MesProEdhrBatchExecutionTaskDO task) {
        return task != null && SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task))
                && workTaskMapper.selectReleaseReportByBatchTaskId(task.getId()) == null;
    }

    private MesProEdhrWorkTaskDO validateOptionalRouteFormSkipWorkTask(MesProEdhrBatchExecutionTaskDO task,
                                                                       Long actorId) {
        if (!isOptionalRouteFormTask(task)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectActiveByBatchTaskAndType(task.getId(), WORK_TASK_TYPE_FILL);
        if (workTask == null) {
            workTask = workTaskMapper.selectActiveByBatchTaskAndType(task.getId(), WORK_TASK_TYPE_REWORK);
        }
        if (!isAssignedOrCandidate(workTask, actorId)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
        }
        return workTask;
    }

    private MesProEdhrBatchExecutionTaskDO toTaskDO(Long batchExecutionId, BatchTaskConfig taskConfig) {
        return toTaskDO(batchExecutionId, taskConfig, null);
    }

    private MesProEdhrBatchExecutionTaskDO toTaskDO(Long batchExecutionId, BatchTaskConfig taskConfig,
                                                     String materialSourceSnapshotHash) {
        if (taskConfig.specialNodeType() != null) {
            if (StrUtil.isBlank(materialSourceSnapshotHash)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            return new MesProEdhrBatchExecutionTaskDO()
                    .setBatchExecutionId(batchExecutionId)
                    .setNodeType(taskConfig.specialNodeType())
                    .setRouteProcessSort(taskConfig.specialSort())
                    .setProcessCode(taskConfig.specialNodeType())
                    .setProcessName(taskConfig.specialNodeName())
                    .setBatchRecordSort(0)
                    .setExecutionMode(EXECUTION_MODE_SEQUENTIAL)
                    .setMaterialSourceSnapshotHash(materialSourceSnapshotHash)
                    .setStatus(TASK_STATUS_WAITING)
                    .setRequiredFlag(Boolean.TRUE)
                    .setBlockerCode(null)
                    .setBlockerMessage(null);
        }
        MesProRouteProcessDO routeProcess = taskConfig.routeProcess();
        MesProProcessDO process = taskConfig.process();
        MesProRouteFlowProcessBatchRecordDO batchRecord = taskConfig.batchRecord();
        boolean dynamicRouteForm = isDynamicRouteFormBinding(batchRecord);
        ResolvedBatchRecordReport resolvedReport = dynamicRouteForm
                ? new ResolvedBatchRecordReport(null, null, null, null)
                : resolveTaskBatchRecordReport(batchRecord, taskConfig.report());
        MesProBatchRecordReportDO report = resolvedReport.report();
        FormTemplateVersionDO templateVersion = dynamicRouteForm ? resolveRuntimeTemplateVersion(batchRecord) : null;
        String slotConfigSnapshotHash = resolveSlotConfigSnapshotHash(batchRecord);
        String formSlotType = resolveRouteFormSlotType(batchRecord.getFormSlotType());
        String recordCategory = normalizeRouteRecordCategory(batchRecord.getRecordCategory(), formSlotType,
                batchRecord.getOwnerRoleKey());
        String validationProfile = normalizeRouteValidationProfile(batchRecord.getValidationProfile(), recordCategory);
        String ownerRoleKey = normalizeRouteOwnerRoleKey(batchRecord.getOwnerRoleKey(), formSlotType);
        String archiveVisibility = normalizeRouteArchiveVisibility(batchRecord.getArchiveVisibility());
        Boolean recordbookEnabled = resolveRouteRecordbookEnabled(batchRecord.getRecordbookEnabled(), recordCategory);
        boolean requiredTask = isRequiredRoutePolicy(batchRecord.getRequiredPolicy());
        return new MesProEdhrBatchExecutionTaskDO()
                .setBatchExecutionId(batchExecutionId)
                .setNodeType(NODE_TYPE_ROUTE_FORM)
                .setRouteProcessId(routeProcess.getId())
                .setPredecessorRouteProcessId(taskConfig.predecessorRouteProcessId())
                .setRootProcessFlag(taskConfig.predecessorRouteProcessId() == null)
                .setRouteProcessSort(routeProcess.getSort())
                .setProcessId(routeProcess.getProcessId())
                .setProcessCode(process == null ? null : process.getCode())
                .setProcessName(process == null ? null : process.getName())
                .setBatchRecordReportId(resolvedReport.reportId())
                .setBatchRecordReportName(dynamicRouteForm
                        ? StrUtil.blankToDefault(batchRecord.getFormTemplateNameSnapshot(), null)
                        : resolveTaskBatchRecordReportName(batchRecord, report))
                .setBatchRecordDefinitionId(resolvedReport.definitionId())
                .setBatchRecordVersionId(resolvedReport.versionId())
                .setMaterialSourceSnapshotHash(materialSourceSnapshotHash)
                .setBatchRecordSort(batchRecord.getReportSort())
                .setInstanceScope(resolveInstanceScope(batchRecord.getInstanceScope()))
                .setSharedFormKey(StrUtil.blankToDefault(StrUtil.trim(batchRecord.getSharedFormKey()), null))
                .setFillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(batchRecord.getFillableScopeJson()), null))
                .setExecutionMode(taskConfig.executionMode())
                .setFormSlotType(formSlotType)
                .setFormBindingKey(batchRecord.getFormBindingKey())
                .setFormTemplateId(batchRecord.getFormTemplateId())
                .setFormTemplateNameSnapshot(dynamicRouteForm ? StrUtil.blankToDefault(
                        StrUtil.trim(templateVersion.getTemplateName()), batchRecord.getFormTemplateNameSnapshot())
                        : batchRecord.getFormTemplateNameSnapshot())
                .setFormTemplateVersionId(dynamicRouteForm ? templateVersion.getId()
                        : batchRecord.getLastPublishedTemplateVersionId())
                .setFormTemplateVersionNo(dynamicRouteForm ? StrUtil.trim(templateVersion.getVersionNo())
                        : batchRecord.getLastPublishedTemplateVersionNo())
                .setRecordCategory(recordCategory)
                .setValidationProfile(validationProfile)
                .setRecordbookEnabled(recordbookEnabled)
                .setPermissionScopeId(batchRecord.getPermissionScopeId())
                .setRouteBindingId(batchRecord.getId())
                .setRouteBindingSnapshotHash(batchRecord.getRecordCategorySnapshotHash())
                .setRequiredPolicy(batchRecord.getRequiredPolicy())
                .setRequiredConditionJson(batchRecord.getRequiredConditionJson())
                .setOwnerRoleKey(ownerRoleKey)
                .setArchiveVisibility(archiveVisibility)
                .setSlotConfigSnapshotHash(slotConfigSnapshotHash)
                .setStatus(TASK_STATUS_WAITING)
                .setRequiredFlag(requiredTask)
                .setBlockerCode(null)
                .setBlockerMessage(null);
    }

    private void applyFormalLossRequirement(MesProEdhrBatchExecutionTaskDO task,
                                            MesBatchExecutionProvisionCommand command) {
        if (MesProEdhrConditionalLossRequirement.isConditionalLoss(task)) {
            Boolean actual = MesProEdhrConditionalLossRequirement.processDecision(task, command.getCompletionBackfillReceipt());
            task.setRequiredFlag(MesProEdhrConditionalLossRequirement.required(task, actual));
        }
    }

    private boolean isCurrentlyRequired(MesProEdhrBatchExecutionTaskDO task) {
        if (!MesProEdhrConditionalLossRequirement.isConditionalLoss(task)) {
            return !Boolean.FALSE.equals(task.getRequiredFlag());
        }
        if (Boolean.FALSE.equals(task.getRequiredFlag())) {
            return MesProEdhrConditionalLossRequirement.required(task, false);
        }
        return MesProEdhrConditionalLossRequirement.required(task,
                MesProEdhrConditionalLossRequirement.formalDecision(
                        batchExecutionOriginMapper.selectListByBatchExecutionId(task.getBatchExecutionId())));
    }

    private boolean isLossNotApplicable(MesProEdhrBatchExecutionTaskDO task) {
        return MesProEdhrConditionalLossRequirement.isConditionalLoss(task) && !isCurrentlyRequired(task);
    }

    private boolean isRequiredRoutePolicy(String requiredPolicy) {
        return !"OPTIONAL".equals(StrUtil.trim(requiredPolicy));
    }

    private boolean isDynamicRouteFormBinding(MesProRouteFlowProcessBatchRecordDO batchRecord) {
        return batchRecord != null
                && StrUtil.isBlank(batchRecord.getBatchRecordReportId())
                && StrUtil.isNotBlank(batchRecord.getFormBindingKey())
                && batchRecord.getFormTemplateId() != null;
    }

    private boolean isDynamicRouteFormTask(MesProEdhrBatchExecutionTaskDO task) {
        return task != null
                && NODE_TYPE_ROUTE_FORM.equals(resolveNodeType(task))
                && StrUtil.isBlank(task.getBatchRecordReportId())
                && StrUtil.isNotBlank(task.getFormBindingKey())
                && task.getFormTemplateId() != null;
    }

    private FormTemplateVersionDO resolveRuntimeTemplateVersion(MesProRouteFlowProcessBatchRecordDO batchRecord) {
        if (batchRecord == null || batchRecord.getFormTemplateId() == null) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_REQUIRED);
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        FormTemplateVersionDO publishedVersion = batchRecord.getLastPublishedTemplateVersionId() == null
                ? null : formTemplateVersionMapper.selectById(batchRecord.getLastPublishedTemplateVersionId());
        if (publishedVersion == null || publishedVersion.getId() == null
                || !Objects.equals(tenantId, publishedVersion.getTenantId())
                || !Objects.equals(batchRecord.getFormTemplateId(), publishedVersion.getTemplateId())
                || !"PUBLISHED".equals(StrUtil.trim(publishedVersion.getStatus()))
                || StrUtil.isBlank(publishedVersion.getVersionNo())) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_PUBLISHED_VERSION_NOT_EXISTS,
                    batchRecord.getFormTemplateId());
        }
        return publishedVersion;
    }

    private void createFormCenterInstancesForInsertedTasks(MesProEdhrBatchExecutionDO batch,
                                                           List<MesProEdhrBatchExecutionTaskDO> insertedTasks) {
        if (insertedTasks == null || insertedTasks.isEmpty()) {
            return;
        }
        Map<String, List<MesProEdhrBatchExecutionTaskDO>> sharedTaskMap = collectBatchSharedTasks(insertedTasks, true);
        Set<Long> sharedTaskIds = sharedTaskMap.values().stream()
                .flatMap(List::stream)
                .map(MesProEdhrBatchExecutionTaskDO::getId)
                .collect(Collectors.toSet());
        for (MesProEdhrBatchExecutionTaskDO task : insertedTasks) {
            if (!isLossNotApplicable(task) && isDynamicRouteFormTask(task) && !sharedTaskIds.contains(task.getId())) {
                createFormCenterInstanceForTask(batch, task);
            }
        }
        for (Map.Entry<String, List<MesProEdhrBatchExecutionTaskDO>> entry : sharedTaskMap.entrySet()) {
            createBatchSharedFormCenterInstanceForTasks(batch, entry.getKey(), entry.getValue());
        }
    }

    private Map<String, List<MesProEdhrBatchExecutionTaskDO>> collectBatchSharedTasks(
            List<MesProEdhrBatchExecutionTaskDO> tasks, boolean dynamicRouteFormOnly) {
        Map<String, List<MesProEdhrBatchExecutionTaskDO>> sharedTaskMap = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (isLossNotApplicable(task) || !isBatchSharedTask(task)) {
                continue;
            }
            if (dynamicRouteFormOnly != isDynamicRouteFormTask(task)) {
                continue;
            }
            String sharedFormKey = StrUtil.trim(task.getSharedFormKey());
            if (StrUtil.isBlank(sharedFormKey)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            sharedTaskMap.computeIfAbsent(sharedFormKey, key -> new ArrayList<>()).add(task);
        }
        return sharedTaskMap;
    }

    private void createBatchSharedFormCenterInstanceForTasks(MesProEdhrBatchExecutionDO batch, String sharedFormKey,
                                                             List<MesProEdhrBatchExecutionTaskDO> tasks) {
        validateSameSharedFormCenterIdentity(sharedFormKey, tasks);
        MesProEdhrBatchExecutionTaskDO representative = tasks.get(0);
        Long instanceId = createFormCenterInstanceForTask(batch, representative,
                "EDHR_ROUTE_FORM_SHARED:" + batch.getId() + ":" + sharedFormKey + ":"
                        + representative.getFormTemplateId() + ":" + representative.getFormTemplateVersionId());
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (Objects.equals(task.getId(), representative.getId())) {
                continue;
            }
            task.setFormCenterInstanceId(instanceId);
            batchTaskMapper.updateById(new MesProEdhrBatchExecutionTaskDO()
                    .setId(task.getId())
                    .setFormCenterInstanceId(instanceId));
        }
        validateSameSharedFormInstance(sharedFormKey, tasks);
    }

    private Long createFormCenterInstanceForTask(MesProEdhrBatchExecutionDO batch,
                                                 MesProEdhrBatchExecutionTaskDO task) {
        if (!isDynamicRouteFormTask(task)) {
            return null;
        }
        return createFormCenterInstanceForTask(batch, task,
                "EDHR_ROUTE_FORM:" + batch.getId() + ":" + task.getId() + ":" + task.getFormBindingKey());
    }

    private Long createFormCenterInstanceForTask(MesProEdhrBatchExecutionDO batch,
                                                 MesProEdhrBatchExecutionTaskDO task,
                                                 String idempotencyKey) {
        if (!isDynamicRouteFormTask(task)) {
            return null;
        }
        if (batch == null || batch.getRouteVersionId() == null || task.getId() == null
                || StrUtil.isBlank(task.getFormBindingKey())
                || task.getFormTemplateId() == null || task.getFormTemplateVersionId() == null
                || StrUtil.isBlank(idempotencyKey)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        FormInstanceCreateReqVO reqVO = new FormInstanceCreateReqVO();
        reqVO.setContext(buildRouteFormActionContext(batch, task));
        reqVO.setIdempotencyKey(idempotencyKey);
        Map<String, Object> baseFormData = new LinkedHashMap<>(Map.of(
                "batchExecutionId", batch.getId(),
                "batchTaskId", task.getId(),
                "routeProcessId", task.getRouteProcessId(),
                "formBindingKey", task.getFormBindingKey(),
                "formTemplateId", task.getFormTemplateId(),
                "formTemplateVersionId", task.getFormTemplateVersionId(),
                "formTemplateVersionNo", task.getFormTemplateVersionNo()));
        reqVO.setFormData(cellLinkService.buildFormTemplateVersionPrefillData(
                task.getFormTemplateVersionId(), batch.getWorkOrderId(), batch.getBatchCode(), baseFormData));
        FormInstanceRespVO instance = formCenterRuntimeService.createInstance(reqVO, currentUserId());
        if (instance == null || instance.getId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        task.setFormCenterInstanceId(instance.getId());
        batchTaskMapper.updateById(new MesProEdhrBatchExecutionTaskDO()
                .setId(task.getId())
                .setFormCenterInstanceId(instance.getId()));
        return instance.getId();
    }

    private void autoPersistDynamicRouteFormPrefill(MesProEdhrBatchExecutionDO batch,
                                                    MesProEdhrBatchExecutionTaskDO task) {
        if (!isDynamicRouteFormTask(task) || task.getFormCenterInstanceId() == null) {
            return;
        }
        FormActionInstanceDO instance = formActionInstanceMapper.selectById(task.getFormCenterInstanceId());
        if (instance == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        if (!Objects.equals(FormInstanceStatus.DRAFT.name(), instance.getStatus())
                && !Objects.equals(FormInstanceStatus.REWORKING.name(), instance.getStatus())) {
            return;
        }
        Map<String, Object> currentFormData = parseFormCenterFormData(instance.getFormDataJson());
        Map<String, Object> prefilledFormData = cellLinkService.buildFormTemplateVersionPrefillData(
                task.getFormTemplateVersionId(), batch.getWorkOrderId(), batch.getBatchCode(), currentFormData);
        if (Objects.equals(currentFormData, prefilledFormData)) {
            return;
        }
        FormInstanceDraftReqVO draftReqVO = new FormInstanceDraftReqVO();
        draftReqVO.setFormData(prefilledFormData);
        formCenterRuntimeService.saveDraft(task.getFormCenterInstanceId(), draftReqVO, currentUserId());
    }

    private Map<String, Object> parseFormCenterFormData(String formDataJson) {
        if (StrUtil.isBlank(formDataJson)) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(JSON.parseObject(formDataJson));
    }

    private BusinessActionContextReqVO buildRouteFormActionContext(MesProEdhrBatchExecutionDO batch,
                                                                   MesProEdhrBatchExecutionTaskDO task) {
        BusinessActionContextReqVO context = new BusinessActionContextReqVO();
        context.setDataDomain(FORM_POLICY_DATA_DOMAIN);
        context.setSystemCode(FORM_POLICY_SYSTEM_CODE);
        context.setObjectType(FORM_POLICY_OBJECT_TYPE);
        context.setObjectId(String.valueOf(task.getId()));
        context.setObjectVersion(String.valueOf(batch.getRouteVersionId()));
        context.setActionCode(MesProRouteVersionPublishProjectionServiceImpl.routeFormActionCode(
                batch.getRouteVersionId(), task.getFormBindingKey()));
        context.setObjectState(FORM_POLICY_OBJECT_STATE);
        context.setProductCode(batch.getProductCode());
        return context;
    }

    private boolean isOptionalRouteFormTask(MesProEdhrBatchExecutionTaskDO task) {
        return isRouteForm(task) && "OPTIONAL".equals(StrUtil.trim(task.getRequiredPolicy()));
    }

    private String resolveSlotConfigSnapshotHash(MesProRouteFlowProcessBatchRecordDO batchRecord) {
        if (batchRecord == null) {
            return null;
        }
        if (StrUtil.isNotBlank(batchRecord.getSlotConfigSnapshotHash())) {
            return batchRecord.getSlotConfigSnapshotHash();
        }
        return DigestUtil.sha256Hex(String.join("|",
                nullToEmpty(batchRecord.getRouteId()),
                nullToEmpty(batchRecord.getRouteProcessId()),
                StrUtil.nullToEmpty(batchRecord.getBatchRecordReportId()),
                StrUtil.nullToEmpty(batchRecord.getFormSlotType()),
                StrUtil.nullToEmpty(batchRecord.getRecordCategory()),
                StrUtil.nullToEmpty(batchRecord.getValidationProfile()),
                nullToEmpty(batchRecord.getPermissionScopeId()),
                StrUtil.nullToEmpty(batchRecord.getRequiredPolicy()),
                StrUtil.nullToEmpty(batchRecord.getRequiredConditionJson()),
                StrUtil.nullToEmpty(batchRecord.getOwnerRoleKey()),
                StrUtil.nullToEmpty(batchRecord.getArchiveVisibility()),
                nullToEmpty(batchRecord.getReportSort()),
                StrUtil.nullToEmpty(resolveInstanceScope(batchRecord.getInstanceScope())),
                StrUtil.nullToEmpty(batchRecord.getSharedFormKey()),
                StrUtil.nullToEmpty(batchRecord.getFillableScopeJson())));
    }

    private void freezeBatchSharedExecutions(MesProEdhrBatchExecutionDO batch,
                                             List<MesProEdhrBatchExecutionTaskDO> insertedTasks) {
        Map<String, List<MesProEdhrBatchExecutionTaskDO>> sharedTaskMap = collectBatchSharedTasks(insertedTasks, false);
        for (Map.Entry<String, List<MesProEdhrBatchExecutionTaskDO>> entry : sharedTaskMap.entrySet()) {
            freezeTraditionalBatchSharedExecution(batch, entry.getValue());
            validateSameSharedExecution(entry.getKey(), entry.getValue());
        }
    }

    private void validateSameSharedFormCenterIdentity(String sharedFormKey, List<MesProEdhrBatchExecutionTaskDO> tasks) {
        if (StrUtil.isBlank(sharedFormKey) || tasks.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<Long> templateIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getFormTemplateId)
                .collect(Collectors.toSet());
        Set<Long> templateVersionIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getFormTemplateVersionId)
                .collect(Collectors.toSet());
        boolean bindingKeyMissing = tasks.stream()
                .anyMatch(task -> StrUtil.isBlank(task.getFormBindingKey()));
        if (templateIds.size() != 1 || templateIds.contains(null)
                || templateVersionIds.size() != 1 || templateVersionIds.contains(null)
                || bindingKeyMissing) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
    }

    private void validateSameSharedBatchRecordIdentity(String sharedFormKey, List<MesProEdhrBatchExecutionTaskDO> tasks) {
        if (StrUtil.isBlank(sharedFormKey) || tasks.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<String> reportIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getBatchRecordReportId)
                .collect(Collectors.toSet());
        Set<Long> versionIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getBatchRecordVersionId)
                .collect(Collectors.toSet());
        if (reportIds.size() != 1 || reportIds.contains(null)
                || versionIds.size() != 1 || versionIds.contains(null)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
    }

    private void validateSameSharedFormInstance(String sharedFormKey, List<MesProEdhrBatchExecutionTaskDO> tasks) {
        if (StrUtil.isBlank(sharedFormKey) || tasks.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<Long> instanceIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getFormCenterInstanceId)
                .collect(Collectors.toSet());
        if (instanceIds.size() != 1 || instanceIds.contains(null)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
    }

    private void validateSameSharedExecution(String sharedFormKey, List<MesProEdhrBatchExecutionTaskDO> tasks) {
        if (StrUtil.isBlank(sharedFormKey) || tasks.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<Long> executionIds = tasks.stream().map(MesProEdhrBatchExecutionTaskDO::getExecutionId)
                .collect(Collectors.toSet());
        if (executionIds.size() != 1 || executionIds.contains(null)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    private void freezeTraditionalBatchSharedExecution(MesProEdhrBatchExecutionDO batch,
                                                       List<MesProEdhrBatchExecutionTaskDO> sharedTasks) {
        List<MesProEdhrBatchExecutionTaskDO> traditionalTasks = sharedTasks.stream()
                .filter(task -> StrUtil.isNotBlank(task.getBatchRecordReportId()))
                .toList();
        if (traditionalTasks.isEmpty()) {
            return;
        }
        Set<String> reportIds = traditionalTasks.stream()
                .map(MesProEdhrBatchExecutionTaskDO::getBatchRecordReportId)
                .collect(Collectors.toSet());
        if (traditionalTasks.size() != sharedTasks.size() || reportIds.size() != 1) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        MesProEdhrBatchExecutionTaskDO representative = traditionalTasks.get(0);
        MesProBatchRecordExecutionOpenOrCreateByContextRespVO execution =
                singleExecutionService.openOrCreateByContext(buildOpenOrCreateExecutionReq(batch, representative));
        if (execution == null || execution.getId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        for (MesProEdhrBatchExecutionTaskDO task : traditionalTasks) {
            task.setExecutionId(execution.getId())
                    .setBatchRecordDefinitionId(resolveTaskValue(task.getBatchRecordDefinitionId(),
                            execution.getBatchRecordDefinitionId()))
                    .setBatchRecordVersionId(resolveTaskValue(task.getBatchRecordVersionId(),
                            execution.getBatchRecordVersionId()));
            batchTaskMapper.updateById(new MesProEdhrBatchExecutionTaskDO()
                    .setId(task.getId())
                    .setExecutionId(task.getExecutionId())
                    .setBatchRecordDefinitionId(task.getBatchRecordDefinitionId())
                    .setBatchRecordVersionId(task.getBatchRecordVersionId()));
        }
    }

    private String nullToEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionTaskOpenRespVO openTask(EdhrBatchExecutionTaskOpenReqVO reqVO) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(reqVO.getBatchExecutionId());
        syncBatchStatus(batch);
        batch = batchExecutionMapper.selectById(batch.getId());
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_FROZEN)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        MesProEdhrBatchExecutionTaskDO task = batchTaskMapper.selectByIdForUpdate(reqVO.getTaskId());
        if (task == null || !Objects.equals(task.getBatchExecutionId(), batch.getId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS);
        }
        requireBatchActionUnlockedForOpenTask(batch.getId(), task);
        if (Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)) {
            EdhrBatchExecutionTaskOpenRespVO preReleaseOpenResp =
                    openPreReleaseSubmittedOrdinaryTaskIfAllowed(batch, task, reqVO);
            if (preReleaseOpenResp != null) {
                return preReleaseOpenResp;
            }
            EdhrBatchExecutionTaskOpenRespVO preCloseDynamicRouteFormOpenResp =
                    openPreCloseSubmittedDynamicRouteFormIfAllowed(batch, task, reqVO);
            if (preCloseDynamicRouteFormOpenResp != null) {
                return preCloseDynamicRouteFormOpenResp;
            }
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (Objects.equals(task.getStatus(), TASK_STATUS_SKIPPED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (isSpecialNode(task)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_BLOCKED);
        }
        if (Objects.equals(task.getStatus(), TASK_STATUS_BLOCKED)
                || !isCurrentlyRequired(task)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_BLOCKED);
        }
        List<MesProEdhrBatchExecutionTaskDO> allTasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        Map<Long, Set<Long>> predecessorRouteProcessIdMap = buildTaskPredecessorRouteProcessIdMap(batch, allTasks);
        TaskGate taskGate = resolveTaskGate(task, allTasks, predecessorRouteProcessIdMap);
        if (!taskGate.available()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_BLOCKED);
        }
        MesProEdhrWorkTaskDO openWorkTask = resolveOpenWorkTask(task.getId());
        requireOpenWorkTaskContext(reqVO, openWorkTask);
        Long permissionScopeId = resolveTaskPermissionScopeId(task);
        requireTaskFillAbility(batch, task, openWorkTask, permissionScopeId, reqVO.getAssistUserId());
        BatchRecordCellLinkAutoPersistResult cellLinkAutoPersist = null;
        if (isDynamicRouteFormTask(task)) {
            if (!hasCompleteFormCenterRouteContext(task)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            if (completeAlreadyEffectiveBatchSharedRouteFormTask(task, openWorkTask)) {
                task = batchTaskMapper.selectById(task.getId());
                openWorkTask = resolveOpenWorkTask(task.getId());
            }
            autoPersistDynamicRouteFormPrefill(batch, task);
        } else {
            cellLinkAutoPersist = openOrBindTraditionalBatchRecordExecution(batch, task, openWorkTask);
            requireTaskOpenContext(task);
            if (cellLinkAutoPersist == null && task.getExecutionId() != null) {
                cellLinkAutoPersist = cellLinkAutoPersistService.autoPersist(
                        new BatchRecordCellLinkAutoPersistCommand()
                                .setExecutionId(task.getExecutionId())
                                .setWorkTaskId(openWorkTask == null ? null : openWorkTask.getId())
                                .setTrigger("TASK_OPEN"));
            }
        }
        if (Objects.equals(task.getStatus(), TASK_STATUS_WAITING)) {
            task.setStatus(TASK_STATUS_DRAFT)
                    .setOpenedBy(currentUserId())
                    .setOpenedAt(LocalDateTime.now());
            batchTaskMapper.updateById(task);
            if (openWorkTask == null) {
                openWorkTask = resolveOpenWorkTask(task.getId());
            }
        }
        if (task.getExecutionId() != null) {
            workTaskService.bindExecution(task.getId(), task.getExecutionId());
        }
        return buildTaskOpenResp(batch, task, openWorkTask, permissionScopeId, cellLinkAutoPersist,
                reqVO.getAssistUserId());
    }

    private EdhrBatchExecutionTaskOpenRespVO openPreReleaseSubmittedOrdinaryTaskIfAllowed(
            MesProEdhrBatchExecutionDO batch,
            MesProEdhrBatchExecutionTaskDO task,
            EdhrBatchExecutionTaskOpenReqVO reqVO) {
        if (task.getExecutionId() == null || isSpecialNode(task)) {
            return null;
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        if (execution == null
                || !Objects.equals(execution.getStatus(),
                MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_FILL_COMPLETED)) {
            return null;
        }
        MesProEdhrPreReleaseEditabilityService.MesProEdhrPreReleaseEditability editability =
                hasGoldenFingerActionBypass()
                        ? preReleaseEditabilityService.requireSubmittedOrdinaryGoldenFingerEditable(
                        execution, reqVO.getWorkTaskId())
                        : preReleaseEditabilityService.requireSubmittedOrdinaryEditable(
                        execution, reqVO.getWorkTaskId());
        Long permissionScopeId = resolveTaskPermissionScopeId(task);
        requireTaskFillAbility(batch, task, editability.workTask(), permissionScopeId, reqVO.getAssistUserId());
        return buildTaskOpenResp(batch, task, editability.workTask(), permissionScopeId, null,
                reqVO.getAssistUserId());
    }

    private EdhrBatchExecutionTaskOpenRespVO openPreCloseSubmittedDynamicRouteFormIfAllowed(
            MesProEdhrBatchExecutionDO batch,
            MesProEdhrBatchExecutionTaskDO task,
            EdhrBatchExecutionTaskOpenReqVO reqVO) {
        if (!isDynamicRouteFormTask(task)) {
            return null;
        }
        if (!hasCompleteFormCenterRouteContext(task)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        MesProEdhrWorkTaskDO workTask = requirePreCloseRouteFormFillWorkTask(reqVO.getWorkTaskId(), task);
        Long permissionScopeId = resolveTaskPermissionScopeId(task);
        requireTaskFillAbility(batch, task, workTask, permissionScopeId, reqVO.getAssistUserId());
        return buildTaskOpenResp(batch, task, workTask, permissionScopeId, null,
                reqVO.getAssistUserId());
    }

    private MesProEdhrWorkTaskDO requirePreCloseRouteFormFillWorkTask(
            Long workTaskId,
            MesProEdhrBatchExecutionTaskDO task) {
        if (workTaskId == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
        }
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectById(workTaskId);
        if (workTask == null
                || !Objects.equals(workTask.getBatchExecutionId(), task.getBatchExecutionId())
                || !Objects.equals(workTask.getBatchTaskId(), task.getId())
                || !isFillOrReworkWorkTask(workTask)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
        }
        if (!PRE_CLOSE_ROUTE_FORM_FILL_STATUSES.contains(workTask.getStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        return workTask;
    }

    private EdhrBatchExecutionTaskOpenRespVO buildTaskOpenResp(MesProEdhrBatchExecutionDO batch,
                                                               MesProEdhrBatchExecutionTaskDO task,
                                                               MesProEdhrWorkTaskDO openWorkTask,
                                                               Long permissionScopeId,
                                                               BatchRecordCellLinkAutoPersistResult cellLinkAutoPersist,
                                                               Long requestedAssistUserId) {
        Boolean effectiveRecordbookEnabled = recordbookGlobalSettingService.resolveEffectiveRecordbookEnabled(task.getRecordbookEnabled(), task.getRecordCategory());
        FormTemplateVersionDO formTemplateVersion = resolveOpenTaskFormTemplateVersion(task);
        String formTemplateJimuSchemaJson = formTemplateVersion == null ? null : formTemplateVersion.getJimuSchemaJson();
        List<FormRecognizedField> formTemplateRecognizedFields = formTemplateVersion == null
                ? null : parseOpenTaskFormTemplateRecognizedFields(formTemplateVersion);
        Map<String, Object> executionPageQuery = new LinkedHashMap<>();
        executionPageQuery.put("id", task.getExecutionId());
        executionPageQuery.put("batchExecutionId", batch.getId());
        executionPageQuery.put("batchTaskId", task.getId());
        executionPageQuery.put("batchCode", batch.getBatchCode());
        executionPageQuery.put("batchRecordDefinitionId", task.getBatchRecordDefinitionId());
        executionPageQuery.put("batchRecordVersionId", task.getBatchRecordVersionId());
        executionPageQuery.put("recordCategory", task.getRecordCategory());
        executionPageQuery.put("validationProfile", task.getValidationProfile());
        executionPageQuery.put("recordbookEnabled", effectiveRecordbookEnabled);
        executionPageQuery.put("permissionScopeId", permissionScopeId);
        executionPageQuery.put("routeBindingId", task.getRouteBindingId());
        executionPageQuery.put("routeBindingSnapshotHash", task.getRouteBindingSnapshotHash());
        executionPageQuery.put("formSlotType", task.getFormSlotType());
        executionPageQuery.put("formBindingKey", task.getFormBindingKey());
        executionPageQuery.put("formTemplateId", task.getFormTemplateId());
        executionPageQuery.put("formTemplateName", task.getFormTemplateNameSnapshot());
        executionPageQuery.put("formTemplateVersionId", task.getFormTemplateVersionId());
        executionPageQuery.put("formTemplateVersionNo", task.getFormTemplateVersionNo());
        executionPageQuery.put("formTemplateJimuSchemaJson", formTemplateJimuSchemaJson);
        executionPageQuery.put("formTemplateRecognizedFields", formTemplateRecognizedFields);
        executionPageQuery.put("formCenterInstanceId", task.getFormCenterInstanceId());
        executionPageQuery.put("instanceScope", resolveInstanceScope(task.getInstanceScope()));
        executionPageQuery.put("sharedFormKey", task.getSharedFormKey());
        executionPageQuery.put("fillableScopeJson", task.getFillableScopeJson());
        executionPageQuery.put("requiredPolicy", task.getRequiredPolicy());
        executionPageQuery.put("requiredConditionJson", task.getRequiredConditionJson());
        executionPageQuery.put("ownerRoleKey", task.getOwnerRoleKey());
        executionPageQuery.put("archiveVisibility", task.getArchiveVisibility());
        executionPageQuery.put("slotConfigSnapshotHash", task.getSlotConfigSnapshotHash());
        Long workTaskId = openWorkTask == null ? null : openWorkTask.getId();
        if (workTaskId != null) {
            executionPageQuery.put("workTaskId", workTaskId);
        }
        Long assistUserId = resolveAssistUserIdForOpenTask(openWorkTask, requestedAssistUserId);
        if (assistUserId != null) {
            executionPageQuery.put("assistUserId", assistUserId);
        }
        executionPageQuery.put("assistRows", resolveVisibleAssistRows(task, openWorkTask, assistUserId));
        EdhrBatchExecutionTaskOpenRespVO result = new EdhrBatchExecutionTaskOpenRespVO()
                .setTaskId(task.getId())
                .setExecutionId(task.getExecutionId())
                .setWorkTaskId(workTaskId)
                .setAssistUserId(assistUserId)
                .setRouteProcessId(task.getRouteProcessId())
                .setBatchRecordReportId(task.getBatchRecordReportId())
                .setBatchRecordDefinitionId(task.getBatchRecordDefinitionId())
                .setBatchRecordVersionId(task.getBatchRecordVersionId())
                .setBatchRecordSort(task.getBatchRecordSort())
                .setInstanceScope(resolveInstanceScope(task.getInstanceScope()))
                .setSharedFormKey(task.getSharedFormKey())
                .setFillableScopeJson(task.getFillableScopeJson())
                .setExecutionMode(task.getExecutionMode())
                .setFormSlotType(task.getFormSlotType())
                .setFormBindingKey(task.getFormBindingKey())
                .setFormTemplateId(task.getFormTemplateId())
                .setFormTemplateName(task.getFormTemplateNameSnapshot())
                .setFormTemplateVersionId(task.getFormTemplateVersionId())
                .setFormTemplateVersionNo(task.getFormTemplateVersionNo())
                .setFormTemplateJimuSchemaJson(formTemplateJimuSchemaJson)
                .setFormTemplateRecognizedFields(formTemplateRecognizedFields)
                .setFormCenterInstanceId(task.getFormCenterInstanceId())
                .setRecordCategory(task.getRecordCategory())
                .setValidationProfile(task.getValidationProfile())
                .setRecordbookEnabled(effectiveRecordbookEnabled)
                .setPermissionScopeId(permissionScopeId)
                .setRouteBindingId(task.getRouteBindingId())
                .setRouteBindingSnapshotHash(task.getRouteBindingSnapshotHash())
                .setRequiredPolicy(task.getRequiredPolicy())
                .setRequiredConditionJson(task.getRequiredConditionJson())
                .setOwnerRoleKey(task.getOwnerRoleKey())
                .setArchiveVisibility(task.getArchiveVisibility())
                .setSlotConfigSnapshotHash(task.getSlotConfigSnapshotHash())
                .setStatus(task.getStatus())
                .setExecutionPageQuery(executionPageQuery)
                .setCellLinkAutoPersist(cellLinkAutoPersist);
        recordOperationAudit("BATCH_EXECUTION_TASK", String.valueOf(task.getId()), "OPEN",
                "打开 eDHR 工序任务", batch.getId(), task.getExecutionId(), workTaskId, batch.getRouteId(),
                task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS", null, null,
                JSON.toJSONString(executionPageQuery));
        return result;
    }

    private FormTemplateVersionDO resolveOpenTaskFormTemplateVersion(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null || task.getFormTemplateId() == null) {
            return null;
        }
        if (task.getFormTemplateVersionId() == null || StrUtil.isBlank(task.getFormTemplateVersionNo())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        FormTemplateVersionDO templateVersion = formTemplateVersionMapper.selectById(task.getFormTemplateVersionId());
        Long currentTenantId = TenantContextHolder.getRequiredTenantId();
        if (templateVersion == null
                || !Objects.equals(templateVersion.getTenantId(), currentTenantId)
                || !Objects.equals(task.getFormTemplateId(), templateVersion.getTemplateId())
                || !StrUtil.equals(StrUtil.trim(templateVersion.getVersionNo()), StrUtil.trim(task.getFormTemplateVersionNo()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        return templateVersion;
    }

    private List<FormRecognizedField> parseOpenTaskFormTemplateRecognizedFields(FormTemplateVersionDO templateVersion) {
        if (templateVersion == null || StrUtil.isBlank(templateVersion.getRecognizedSchemaJson())) {
            return List.of();
        }
        List<FormRecognizedField> fields = JsonUtils.parseArray(templateVersion.getRecognizedSchemaJson(),
                FormRecognizedField.class);
        if (fields == null || fields.stream().anyMatch(field -> field == null
                || StrUtil.isBlank(field.getFieldCode())
                || StrUtil.isBlank(field.getFieldType()))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        return fields;
    }

    private Long resolveAssistUserIdForOpenTask(MesProEdhrWorkTaskDO openWorkTask, Long requestedAssistUserId) {
        if (requestedAssistUserId == null) {
            return isFillOrReworkWorkTask(openWorkTask) ? currentUserId() : null;
        }
        if (!isFillOrReworkWorkTask(openWorkTask)
                || !isAssignedOrCandidate(openWorkTask, requestedAssistUserId)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
        }
        return requestedAssistUserId;
    }

    private JSONArray resolveVisibleAssistRows(MesProEdhrBatchExecutionTaskDO task,
                                                MesProEdhrWorkTaskDO openWorkTask,
                                                Long assistUserId) {
        if (openWorkTask == null
                || !ENTITLEMENT_SOURCE_TYPE_FILLER.equals(StrUtil.trim(openWorkTask.getResponsibilitySourceType()))) {
            return new JSONArray();
        }
        List<AssistVisibleScope> visibleScopes = resolveVisibleAssistScopes(openWorkTask, assistUserId);
        if (isDynamicRouteFormTask(task)) {
            return resolveDynamicRouteFormVisibleAssistRows(task, visibleScopes);
        }
        MesProBatchRecordExecutionDO execution = task.getExecutionId() == null
                ? null : executionMapper.selectById(task.getExecutionId());
        if (execution == null || StrUtil.isBlank(execution.getExecutionSnapshotJson())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        try {
            JSONObject snapshot = JSON.parseObject(execution.getExecutionSnapshotJson());
            JSONArray assistRows = snapshot == null ? null : snapshot.getJSONArray("assistRows");
            JSONArray visibleRows = new JSONArray();
            if (assistRows == null || assistRows.isEmpty()) {
                return visibleRows;
            }
            Integer snapshotSourceTableIndex = resolveSnapshotSourceTableIndex(snapshot);
            for (int i = 0; i < assistRows.size(); i++) {
                JSONObject assistRow = assistRows.getJSONObject(i);
                if (assistRow == null) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
                }
                if (visibleScopes.stream().anyMatch(scope ->
                        assistRowVisibleInScope(assistRow, scope, snapshotSourceTableIndex))) {
                    visibleRows.add(JSON.parseObject(assistRow.toJSONString()));
                }
            }
            return visibleRows;
        } catch (RuntimeException ex) {
            if (ex instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    private JSONArray resolveDynamicRouteFormVisibleAssistRows(MesProEdhrBatchExecutionTaskDO task,
                                                               List<AssistVisibleScope> visibleScopes) {
        if (task == null || task.getFormTemplateVersionId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        FormTemplateVersionDO templateVersion = formTemplateVersionMapper.selectById(task.getFormTemplateVersionId());
        if (templateVersion == null || !Objects.equals(task.getFormTemplateId(), templateVersion.getTemplateId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        JSONArray visibleRows = new JSONArray();
        if (StrUtil.isBlank(templateVersion.getJimuSchemaJson())) {
            return visibleRows;
        }
        try {
            JSONObject schema = JSON.parseObject(templateVersion.getJimuSchemaJson());
            JSONArray assistRows = schema == null
                    ? null : schema.getJSONArray(MesProBatchRecordCellRuleSupport.ASSIST_ROWS_KEY);
            if (assistRows == null || assistRows.isEmpty()) {
                return visibleRows;
            }
            for (int i = 0; i < assistRows.size(); i++) {
                JSONObject assistRow = assistRows.getJSONObject(i);
                if (assistRow == null) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
                }
                if (visibleScopes.stream().anyMatch(scope ->
                        assistRowVisibleInScope(assistRow, scope, 0))) {
                    visibleRows.add(JSON.parseObject(assistRow.toJSONString()));
                }
            }
            return visibleRows;
        } catch (RuntimeException ex) {
            if (ex instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    private List<AssistVisibleScope> resolveVisibleAssistScopes(MesProEdhrWorkTaskDO workTask,
                                                                Long currentUserId) {
        if (currentUserId == null || StrUtil.isBlank(workTask.getResponsibilityScopeJson())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        try {
            JSONObject root = JSON.parseObject(workTask.getResponsibilityScopeJson());
            JSONArray scopes = root == null ? null : root.getJSONArray("scopes");
            if (scopes == null || scopes.isEmpty()) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            List<AssistVisibleScope> visibleScopes = new ArrayList<>();
            for (int i = 0; i < scopes.size(); i++) {
                JSONObject scope = scopes.getJSONObject(i);
                if (scope == null || StrUtil.isBlank(scope.getString("scopeKey"))
                        || scope.getJSONObject("fillableScope") == null) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
                }
                JSONArray resolvedUserIds = scope.getJSONArray("resolvedUserIds");
                if (resolvedUserIds == null || resolvedUserIds.isEmpty()) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
                }
                if (containsUserId(resolvedUserIds, currentUserId)) {
                    visibleScopes.add(new AssistVisibleScope(
                            StrUtil.trim(scope.getString("scopeKey")),
                            scope.getJSONObject("fillableScope")));
                }
            }
            if (visibleScopes.isEmpty()) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            return visibleScopes;
        } catch (RuntimeException ex) {
            if (ex instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    private boolean assistRowVisibleInScope(JSONObject assistRow,
                                            AssistVisibleScope visibleScope,
                                            Integer snapshotSourceTableIndex) {
        if (Objects.equals(visibleScope.scopeKey(), StrUtil.trim(assistRow.getString("rowKey")))) {
            return true;
        }
        if (!Objects.equals(RESPONSIBILITY_SCOPE_KEY_ALL, visibleScope.scopeKey())) {
            return false;
        }
        JSONArray fields = assistRow.getJSONArray("fields");
        if (fields == null || fields.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        for (int i = 0; i < fields.size(); i++) {
            JSONObject field = fields.getJSONObject(i);
            if (field == null || field.getInteger("rowIndex") == null || field.getInteger("columnIndex") == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            if (assistFieldVisibleInScope(field, visibleScope.fillableScope(), snapshotSourceTableIndex)) {
                return true;
            }
        }
        return false;
    }

    private boolean assistFieldVisibleInScope(JSONObject field,
                                              JSONObject fillableScope,
                                              Integer snapshotSourceTableIndex) {
        Integer rowIndex = field.getInteger("rowIndex");
        Integer columnIndex = field.getInteger("columnIndex");
        Integer sourceTableIndex = field.getInteger("sourceTableIndex");
        if (sourceTableIndex == null) {
            sourceTableIndex = snapshotSourceTableIndex;
        }
        if (sourceTableIndex == null || rowIndex == null || columnIndex == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        JSONArray cells = fillableScope == null ? null : fillableScope.getJSONArray("cells");
        JSONArray ranges = fillableScope == null ? null : fillableScope.getJSONArray("ranges");
        boolean hasCells = cells != null && !cells.isEmpty();
        boolean hasRanges = ranges != null && !ranges.isEmpty();
        if (hasCells == hasRanges) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        if (hasCells) {
            return assistFieldInCells(cells, sourceTableIndex, rowIndex, columnIndex);
        }
        return assistFieldInRanges(ranges, sourceTableIndex, rowIndex);
    }

    private boolean assistFieldInCells(JSONArray cells,
                                       Integer sourceTableIndex,
                                       Integer rowIndex,
                                       Integer columnIndex) {
        for (int i = 0; i < cells.size(); i++) {
            JSONObject cell = cells.getJSONObject(i);
            if (cell == null || cell.getInteger("sourceTableIndex") == null
                    || cell.getInteger("rowIndex") == null || cell.getInteger("columnIndex") == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            if (Objects.equals(sourceTableIndex, cell.getInteger("sourceTableIndex"))
                    && Objects.equals(rowIndex, cell.getInteger("rowIndex"))
                    && Objects.equals(columnIndex, cell.getInteger("columnIndex"))) {
                return true;
            }
        }
        return false;
    }

    private boolean assistFieldInRanges(JSONArray ranges,
                                        Integer sourceTableIndex,
                                        Integer rowIndex) {
        for (int i = 0; i < ranges.size(); i++) {
            JSONObject range = ranges.getJSONObject(i);
            Integer startRow = range == null ? null : range.getInteger("startRow");
            Integer endRow = range == null ? null : range.getInteger("endRow");
            if (range == null || range.getInteger("sourceTableIndex") == null
                    || startRow == null || endRow == null || startRow > endRow) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            if (Objects.equals(sourceTableIndex, range.getInteger("sourceTableIndex"))
                    && rowIndex >= startRow && rowIndex <= endRow) {
                return true;
            }
        }
        return false;
    }

    private Integer resolveSnapshotSourceTableIndex(JSONObject snapshot) {
        JSONObject meta = snapshot == null ? null : snapshot.getJSONObject("meta");
        return meta == null ? null : meta.getInteger("sourceTableIndex");
    }

    private boolean containsUserId(JSONArray userIds, Long expectedUserId) {
        for (int i = 0; i < userIds.size(); i++) {
            if (Objects.equals(userIds.getLong(i), expectedUserId)) {
                return true;
            }
        }
        return false;
    }

    private void requireTaskOpenContext(MesProEdhrBatchExecutionTaskDO task) {
        if (isBatchSharedTask(task) && task.getExecutionId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        if (StrUtil.isNotBlank(task.getBatchRecordReportId())) {
            if (task.getExecutionId() == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            return;
        }
        if (!hasCompleteFormCenterRouteContext(task)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
    }

    private boolean hasFormCenterRouteContext(MesProEdhrBatchExecutionTaskDO task) {
        return task != null && (task.getFormCenterInstanceId() != null
                || task.getFormTemplateId() != null
                || task.getFormTemplateVersionId() != null
                || StrUtil.isNotBlank(task.getFormBindingKey()));
    }

    private boolean hasCompleteFormCenterRouteContext(MesProEdhrBatchExecutionTaskDO task) {
        return task != null
                && task.getFormCenterInstanceId() != null
                && task.getFormTemplateId() != null
                && task.getFormTemplateVersionId() != null
                && StrUtil.isNotBlank(task.getFormBindingKey());
    }

    private boolean completeAlreadyEffectiveBatchSharedRouteFormTask(MesProEdhrBatchExecutionTaskDO task,
                                                                    MesProEdhrWorkTaskDO openWorkTask) {
        if (!isBatchSharedTask(task) || openWorkTask == null || task.getFormCenterInstanceId() == null) {
            return false;
        }
        if (!Objects.equals(task.getStatus(), TASK_STATUS_WAITING)
                && !Objects.equals(task.getStatus(), TASK_STATUS_DRAFT)
                && !Objects.equals(task.getStatus(), TASK_STATUS_REWORK_REQUIRED)) {
            return false;
        }
        FormActionInstanceDO instance = formActionInstanceMapper.selectById(task.getFormCenterInstanceId());
        if (instance == null || !Objects.equals(FormInstanceStatus.EFFECTIVE.name(), instance.getStatus())) {
            return false;
        }
        workTaskService.completeRouteFormFillAndCreateNextFill(task.getId(), currentUserId());
        return true;
    }

    private BatchRecordCellLinkAutoPersistResult openOrBindTraditionalBatchRecordExecution(MesProEdhrBatchExecutionDO batch,
                                                                                           MesProEdhrBatchExecutionTaskDO task,
                                                                                           MesProEdhrWorkTaskDO openWorkTask) {
        if (StrUtil.isBlank(task.getBatchRecordReportId())) {
            return null;
        }
        if (task.getExecutionId() == null) {
            MesProBatchRecordExecutionOpenOrCreateByContextRespVO execution =
                    singleExecutionService.openOrCreateByContext(buildOpenOrCreateExecutionReq(batch, task));
            BatchRecordCellLinkAutoPersistResult cellLinkAutoPersist = execution == null
                    ? null : execution.getCellLinkAutoPersist();
            if (execution == null || execution.getId() == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
            }
            if (isBatchSharedTask(task)) {
                bindBatchSharedTraditionalExecution(batch.getId(), task, execution);
            } else {
                bindTraditionalExecution(task, execution);
                persistTraditionalExecutionBinding(task);
            }
            completionSourceBackfillService.materialize(batch, task);
            return cellLinkAutoPersist;
        }
        completionSourceBackfillService.materialize(batch, task);
        return null;
    }

    private void bindBatchSharedTraditionalExecution(Long batchExecutionId,
                                                     MesProEdhrBatchExecutionTaskDO openedTask,
                                                     MesProBatchRecordExecutionOpenOrCreateByContextRespVO execution) {
        String sharedFormKey = StrUtil.trim(openedTask.getSharedFormKey());
        if (StrUtil.isBlank(sharedFormKey)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        List<MesProEdhrBatchExecutionTaskDO> sharedTasks = batchTaskMapper
                .selectListByBatchExecutionId(batchExecutionId).stream()
                .filter(this::isBatchSharedTask)
                .filter(task -> StrUtil.isNotBlank(task.getBatchRecordReportId()))
                .filter(task -> Objects.equals(sharedFormKey, StrUtil.trim(task.getSharedFormKey())))
                .toList();
        if (sharedTasks.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        for (MesProEdhrBatchExecutionTaskDO sharedTask : sharedTasks) {
            bindTraditionalExecution(sharedTask, execution);
            persistTraditionalExecutionBinding(sharedTask);
            if (Objects.equals(sharedTask.getId(), openedTask.getId())) {
                bindTraditionalExecution(openedTask, execution);
            }
        }
    }

    private void bindTraditionalExecution(MesProEdhrBatchExecutionTaskDO task,
                                          MesProBatchRecordExecutionOpenOrCreateByContextRespVO execution) {
        task.setExecutionId(execution.getId())
                .setBatchRecordDefinitionId(resolveTaskValue(task.getBatchRecordDefinitionId(),
                        execution.getBatchRecordDefinitionId()))
                .setBatchRecordVersionId(resolveTaskValue(task.getBatchRecordVersionId(),
                        execution.getBatchRecordVersionId()));
    }

    private void persistTraditionalExecutionBinding(MesProEdhrBatchExecutionTaskDO task) {
        batchTaskMapper.updateById(new MesProEdhrBatchExecutionTaskDO()
                .setId(task.getId())
                .setExecutionId(task.getExecutionId())
                .setBatchRecordDefinitionId(task.getBatchRecordDefinitionId())
                .setBatchRecordVersionId(task.getBatchRecordVersionId()));
    }

    private MesProBatchRecordExecutionOpenOrCreateByContextReqVO buildOpenOrCreateExecutionReq(
            MesProEdhrBatchExecutionDO batch,
            MesProEdhrBatchExecutionTaskDO task) {
        return new MesProBatchRecordExecutionOpenOrCreateByContextReqVO()
                .setWorkOrderId(batch.getWorkOrderId())
                .setRouteId(batch.getRouteId())
                .setBatchExecutionId(batch.getId())
                .setProcessId(task.getProcessId())
                .setRouteProcessId(task.getRouteProcessId())
                .setTaskId(task.getId())
                .setWorkstationId(null)
                .setBatchRecordReportId(task.getBatchRecordReportId())
                .setInstanceScope(resolveInstanceScope(task.getInstanceScope()))
                .setSharedFormKey(task.getSharedFormKey())
                .setFormSlotType(resolveRouteFormSlotType(task.getFormSlotType()))
                .setRecordCategory(task.getRecordCategory())
                .setValidationProfile(task.getValidationProfile())
                .setRecordbookEnabled(recordbookGlobalSettingService.resolveEffectiveRecordbookEnabled(
                        task.getRecordbookEnabled(), task.getRecordCategory()))
                .setPermissionScopeId(task.getPermissionScopeId())
                .setRouteBindingId(task.getRouteBindingId())
                .setRouteBindingSnapshotHash(task.getRouteBindingSnapshotHash())
                .setArchiveVisibility(task.getArchiveVisibility())
                .setSlotConfigSnapshotHash(task.getSlotConfigSnapshotHash())
                .setBatchCode(batch.getBatchCode());
    }

    private Long resolveTaskPermissionScopeId(MesProEdhrBatchExecutionTaskDO task) {
        return task.getPermissionScopeId();
    }

    private MesProEdhrWorkTaskDO resolveOpenWorkTask(Long batchTaskId) {
        MesProEdhrWorkTaskDO workTask = workTaskMapper.selectActiveByBatchTaskAndType(batchTaskId, WORK_TASK_TYPE_FILL);
        if (workTask == null) {
            workTask = workTaskMapper.selectActiveByBatchTaskAndType(batchTaskId, WORK_TASK_TYPE_REWORK);
        }
        return workTask;
    }

    private void requireOpenWorkTaskContext(EdhrBatchExecutionTaskOpenReqVO reqVO, MesProEdhrWorkTaskDO openWorkTask) {
        if (!isFillOrReworkWorkTask(openWorkTask)) {
            return;
        }
        if (reqVO.getWorkTaskId() == null || !Objects.equals(reqVO.getWorkTaskId(), openWorkTask.getId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
        }
    }

    private void requireTaskFillAbility(MesProEdhrBatchExecutionDO batch, MesProEdhrBatchExecutionTaskDO task,
                                        MesProEdhrWorkTaskDO workTask, Long permissionScopeId,
                                        Long assistUserId) {
        Long currentUserId = currentUserId();
        if (isFillOrReworkWorkTask(workTask)
                && !hasGoldenFingerActionBypass()
                && !isAssignedOrCandidate(workTask, currentUserId)) {
            if (!canCurrentProcessFillerOpenAssistWorkTask(batch, task, workTask, assistUserId, currentUserId)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_VISIBLE);
            }
        }
        if (permissionScopeId == null) {
            return;
        }
        permissionGateService.requireAbility(new MesProEdhrPermissionGateCommand()
                .setScopeId(permissionScopeId)
                .setObjectType("BATCH_EXECUTION_TASK")
                .setObjectId(String.valueOf(task.getId()))
                .setAbility("FILL")
                .setBatchExecutionId(batch.getId())
                .setWorkTaskId(workTask == null ? null : workTask.getId())
                .setRouteId(batch.getRouteId())
                .setRouteProcessId(task.getRouteProcessId())
                .setReportId(task.getBatchRecordReportId())
                .setRecordCategory(task.getRecordCategory())
                .setPermissionCode("mes:pro-edhr-batch-execution:update")
                .setActionName("打开 eDHR 工序任务"));
    }

    private boolean canCurrentProcessFillerOpenAssistWorkTask(MesProEdhrBatchExecutionDO batch,
                                                              MesProEdhrBatchExecutionTaskDO task,
                                                              MesProEdhrWorkTaskDO targetWorkTask,
                                                              Long assistUserId,
                                                              Long currentUserId) {
        if (!isFillOrReworkWorkTask(targetWorkTask)
                || assistUserId == null
                || !isAssignedOrCandidate(targetWorkTask, assistUserId)
                || !Objects.equals(targetWorkTask.getBatchExecutionId(), batch.getId())
                || !Objects.equals(targetWorkTask.getBatchTaskId(), task.getId())
                || task.getRouteProcessId() == null) {
            return false;
        }
        return workTaskMapper.selectActiveListByBatchExecutionId(batch.getId()).stream()
                .filter(this::isFillOrReworkWorkTask)
                .filter(workTask -> !Objects.equals(workTask.getBatchTaskId(), task.getId()))
                .filter(workTask -> Objects.equals(workTask.getRouteProcessId(), task.getRouteProcessId()))
                .anyMatch(workTask -> isAssignedOrCandidate(workTask, currentUserId));
    }

    private boolean isFillOrReworkWorkTask(MesProEdhrWorkTaskDO workTask) {
        return workTask != null
                && (WORK_TASK_TYPE_FILL.equals(workTask.getTaskType())
                || WORK_TASK_TYPE_REWORK.equals(workTask.getTaskType()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO syncStatus(Long id) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(id);
        syncBatchStatus(batch);
        reconcileResolvedSpecialNodeAdvance(id);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(id);
        EdhrBatchExecutionRespVO result = toResp(latest);
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(id), "SYNC",
                "同步 eDHR 批次状态", id, null, null, latest.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:update", "ALLOW",
                "SUCCESS", null, null, null, true);
        return result;
    }

    private void reconcileResolvedSpecialNodeAdvance(Long batchExecutionId) {
        batchTaskMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                .filter(this::isSpecialNode)
                .filter(task -> SKIPPABLE_SPECIAL_NODE_TYPES.contains(resolveNodeType(task)))
                .filter(this::isTaskApproved)
                .sorted(Comparator.comparing(MesProEdhrBatchExecutionTaskDO::getRouteProcessSort,
                                Comparator.nullsFirst(Integer::compareTo))
                        .thenComparing(MesProEdhrBatchExecutionTaskDO::getId,
                                Comparator.nullsFirst(Long::compareTo)))
                .forEach(workTaskService::createNextFillAfterSpecialNodeResolved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionReviewTimelineRespVO getReviewTimeline(Long id) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(id);
        recoverMissingRouteFormTasksBeforePageRendering(batch);
        syncIfActive(batch);
        batch = batchExecutionMapper.selectById(batch.getId());
        MesProEdhrReleaseTransactionDO releaseTransaction =
                releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        List<MesProEdhrBatchExecutionTaskDO> tasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        batchExecutionVisibilityService.requireVisibleBatch(batch, tasks, currentUserId());
        List<MesProEdhrBatchExecutionSignatureDO> signatures =
                batchSignatureMapper.selectListByBatchExecutionId(batch.getId());
        List<MesProEdhrBatchExecutionArchiveDO> archives =
                batchArchiveMapper.selectListByBatchExecutionId(batch.getId());
        List<MesProEdhrBatchDossierItemDO> dossierItems =
                dossierItemMapper.selectListByBatchExecutionId(batch.getId());
        Map<Long, TaskGate> taskGateMap = buildReviewTimelineTaskGateMap(batch, tasks);
        List<String> taskIds = tasks.stream()
                .map(MesProEdhrBatchExecutionTaskDO::getId)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();
        List<MesProEdhrFlowEventDO> flowEvents =
                flowEventMapper.selectListByTaskIds(taskIds, FLOW_EVENT_TYPE_FLOW_INTERVENTION);
        boolean readonlyReviewTimeline = batch != null && !isActiveBatch(batch);
        List<EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview> executionReviews = tasks.stream()
                .map(task -> toExecutionReview(task, readonlyReviewTimeline))
                .filter(Objects::nonNull)
                .toList();
        List<EdhrBatchExecutionReviewTimelineRespVO.ApprovalRecord> approvalRecords = executionReviews.stream()
                .map(EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview::getApprovalSummary)
                .filter(Objects::nonNull)
                .filter(summary -> summary.getApprovedRecord() != null)
                .map(summary -> summary.getApprovedRecord())
                .toList();
        return new EdhrBatchExecutionReviewTimelineRespVO()
                .setBatchExecutionId(batch.getId())
                .setBatchEvents(List.of(new EdhrBatchExecutionReviewTimelineRespVO.BatchEvent()
                        .setBatchExecutionId(batch.getId())
                        .setBatchExecutionCode(batch.getBatchExecutionCode())
                        .setStatus(batch.getStatus())
                        .setAggregateHash(batch.getAggregateHash())
                        .setClosedBy(batch.getClosedBy())
                        .setClosedAt(batch.getClosedAt())
                        .setCloseSignatureId(batch.getCloseSignatureId())
                        .setRejectSignatureId(batch.getRejectSignatureId())
                        .setRejectedBy(batch.getRejectedBy())
                        .setRejectedAt(batch.getRejectedAt())
                        .setRejectReason(batch.getRejectReason())
                        .setCreateTime(batch.getCreateTime())))
                .setTaskEvents(tasks.stream().map(task -> toTaskEvent(task, taskGateMap.get(task.getId()))).toList())
                .setSignatureRecords(signatures.stream().map(this::toSignatureRecord).toList())
                .setApprovalRecords(approvalRecords)
                .setFlowEvents(flowEvents.stream().map(this::toFlowEvent).toList())
                .setReleaseEvents(buildReviewTimelineReleaseEvents(releaseTransaction))
                .setArchiveVersions(archives.stream().map(this::toArchiveResp).toList())
                .setDossierItems(dossierItems.stream().map(this::toTimelineDossierItem).toList())
                .setExecutionReviews(executionReviews);
    }

    private List<EdhrBatchExecutionReviewTimelineRespVO.ReleaseEvent> buildReviewTimelineReleaseEvents(
            MesProEdhrReleaseTransactionDO releaseTransaction) {
        if (releaseTransaction == null || releaseTransaction.getId() == null) {
            return List.of();
        }
        List<MesProEdhrReleaseTransactionEventDO> events = releaseTransactionEventMapper.selectList(
                new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProEdhrReleaseTransactionEventDO>()
                        .eq(MesProEdhrReleaseTransactionEventDO::getReleaseTransactionId,
                                releaseTransaction.getId())
                        .orderByAsc(MesProEdhrReleaseTransactionEventDO::getOccurredAt)
                        .orderByAsc(MesProEdhrReleaseTransactionEventDO::getId));
        if (events.isEmpty()) {
            return List.of();
        }
        Set<Long> actorIds = events.stream()
                .map(MesProEdhrReleaseTransactionEventDO::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, AdminUserRespDTO> actorMap = actorIds.isEmpty()
                ? Map.of()
                : Objects.requireNonNull(adminUserApi.getUserMap(actorIds),
                        "EDHR review timeline release actors are required");
        return events.stream().map(event -> {
            AdminUserRespDTO actor = event.getActorUserId() == null
                    ? null : Objects.requireNonNull(actorMap.get(event.getActorUserId()),
                            "EDHR review timeline release actor is required");
            return new EdhrBatchExecutionReviewTimelineRespVO.ReleaseEvent()
                    .setId(event.getId())
                    .setEventType(event.getEventType())
                    .setFromStatus(event.getFromStatus())
                    .setToStatus(event.getToStatus())
                    .setActorUserId(event.getActorUserId())
                    .setActorName(actor == null ? null : requireActorNickname(actor, "timelineReleaseActor"))
                    .setReason(event.getReason())
                    .setOpinion(event.getOpinion())
                    .setSignoffEvidenceHash(event.getSignoffEvidenceHash())
                    .setEvidenceHash(event.getEvidenceHash())
                    .setOccurredAt(event.getOccurredAt());
        }).toList();
    }

    private Map<Long, TaskGate> buildReviewTimelineTaskGateMap(MesProEdhrBatchExecutionDO batch,
                                                               List<MesProEdhrBatchExecutionTaskDO> tasks) {
        if (batch != null && !isActiveBatch(batch)) {
            return tasks.stream()
                    .filter(task -> task.getId() != null)
                    .collect(Collectors.toMap(MesProEdhrBatchExecutionTaskDO::getId,
                            task -> readonlyReviewTimelineGate(),
                            (left, right) -> left,
                            LinkedHashMap::new));
        }
        return buildTaskGateMap(batch, tasks);
    }

    private TaskGate readonlyReviewTimelineGate() {
        return new TaskGate(false, "历史批次只读");
    }

    @Override
    public EdhrBatchExecutionTaskPreviewRespVO previewTask(Long batchExecutionId, Long taskId) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(batchExecutionId);
        List<MesProEdhrBatchExecutionTaskDO> tasks =
                batchTaskMapper.selectListByBatchExecutionId(batchExecutionId);
        MesProEdhrBatchExecutionTaskDO task = tasks.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), taskId))
                .findFirst()
                .orElseThrow(() -> exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS));
        batchExecutionVisibilityService.requireVisibleBatch(batch, tasks, currentUserId());
        MesProEdhrCompletionSourceBackfillService.ReadResult sourceMaterialization =
                completionSourceBackfillService.preview(batch, task);
        if (task.getExecutionId() != null) {
            EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview review = toExecutionReview(task);
            if (review == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_NOT_EXISTS);
            }
            if (Integer.valueOf(MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT).equals(review.getStatus())) {
                String visibleCells = sourceMaterialization != null
                        && "APPLIED".equals(sourceMaterialization.evidence().getStatus())
                        ? sourceMaterialization.cellValuesJson() : "[]";
                review.getFormViewModel().setCellValuesJson(visibleCells).setRemark(null).setSignatureCellMarkers(List.of());
            }
            return new EdhrBatchExecutionTaskPreviewRespVO()
                    .setBatchExecutionId(batchExecutionId)
                    .setTaskId(taskId)
                    .setExecutionId(task.getExecutionId())
                    .setTaskStatus(task.getStatus())
                    .setExecutionCreated(true)
                    .setFormViewModel(review.getFormViewModel())
                    .setCompletionSourceMaterialization(sourceMaterialization == null ? null : sourceMaterialization.evidence());
        }
        if (isDynamicRouteFormTask(task)) {
            return buildDynamicRouteFormTaskPreview(batchExecutionId, task);
        }
        if (StrUtil.isBlank(task.getBatchRecordReportId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        MesProBatchRecordReportDO report = reportMapper.selectByReportId(task.getBatchRecordReportId());
        if (report == null) {
            throw exception(MesProBatchRecordReportErrorCodeConstants.PRO_BATCH_RECORD_REPORT_NOT_EXISTS);
        }
        String reportJson = jimuReportGateway.getReportJson(report.getReportId());
        if (StrUtil.isBlank(reportJson)) {
            throw exception(MesProBatchRecordReportErrorCodeConstants.PRO_BATCH_RECORD_REPORT_LINKED_REPORT_MISSING,
                    report.getReportId());
        }
        MesProBatchRecordRuntimeSnapshotSupport.RuntimeSnapshot runtimeSnapshot =
                runtimeSnapshotSupport.buildRuntimeSnapshot(report, reportJson);
        return new EdhrBatchExecutionTaskPreviewRespVO()
                .setBatchExecutionId(batchExecutionId)
                .setTaskId(taskId)
                .setTaskStatus(task.getStatus())
                .setExecutionCreated(false)
                .setCompletionSourceMaterialization(sourceMaterialization == null ? null : sourceMaterialization.evidence())
                .setFormViewModel(new EdhrBatchExecutionReviewTimelineRespVO.FormViewModel()
                        .setSheetLayoutJson(runtimeSnapshot.sheetLayoutJson())
                        .setMetaJson(runtimeSnapshot.metaJson())
                        .setExecutionSnapshotJson(runtimeSnapshot.executionSnapshotJson())
                        .setCellValuesJson("[]")
                        .setSignatureCellMarkers(extractSignatureCellMarkers(runtimeSnapshot.sheetLayoutJson())));
    }

    private EdhrBatchExecutionTaskPreviewRespVO buildDynamicRouteFormTaskPreview(
            Long batchExecutionId,
            MesProEdhrBatchExecutionTaskDO task) {
        FormTemplateVersionDO templateVersion = requireDynamicRouteFormPreviewTemplate(task);
        String sheetLayoutJson = buildDynamicRouteFormPreviewSheetLayout(templateVersion);
        return new EdhrBatchExecutionTaskPreviewRespVO()
                .setBatchExecutionId(batchExecutionId)
                .setTaskId(task.getId())
                .setTaskStatus(task.getStatus())
                .setExecutionCreated(false)
                .setFormViewModel(new EdhrBatchExecutionReviewTimelineRespVO.FormViewModel()
                        .setSheetLayoutJson(sheetLayoutJson)
                        .setMetaJson(buildDynamicRouteFormPreviewMetaJson(task, templateVersion))
                        .setExecutionSnapshotJson(JSON.toJSONString(Map.of("fields", List.of())))
                        .setCellValuesJson("[]")
                        .setRemark(templateVersion.getRemark())
                        .setSignatureCellMarkers(extractSignatureCellMarkers(sheetLayoutJson)));
    }

    private FormTemplateVersionDO requireDynamicRouteFormPreviewTemplate(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null
                || task.getFormTemplateId() == null
                || task.getFormTemplateVersionId() == null
                || StrUtil.isBlank(task.getFormTemplateVersionNo())
                || StrUtil.isBlank(task.getFormBindingKey())
                || task.getFormCenterInstanceId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_TASK_CONTEXT_REQUIRED);
        }
        FormTemplateVersionDO templateVersion = formTemplateVersionMapper.selectById(task.getFormTemplateVersionId());
        if (templateVersion == null
                || !Objects.equals(TenantContextHolder.getRequiredTenantId(), templateVersion.getTenantId())
                || !Objects.equals(task.getFormTemplateId(), templateVersion.getTemplateId())
                || !"PUBLISHED".equals(StrUtil.trim(templateVersion.getStatus()))
                || !Objects.equals(StrUtil.trim(task.getFormTemplateVersionNo()),
                StrUtil.trim(templateVersion.getVersionNo()))) {
            throw exception(PRO_ROUTE_FLOW_CONFIG_FORM_TEMPLATE_PUBLISHED_VERSION_NOT_EXISTS,
                    task.getFormTemplateId());
        }
        return templateVersion;
    }

    private String buildDynamicRouteFormPreviewSheetLayout(FormTemplateVersionDO templateVersion) {
        if (templateVersion == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        try {
            if (StrUtil.isNotBlank(templateVersion.getJimuSchemaJson())) {
                String jimuSheetLayout = buildDynamicRouteFormJimuPreviewSheetLayout(
                        templateVersion.getJimuSchemaJson());
                if (StrUtil.isNotBlank(jimuSheetLayout)) {
                    return jimuSheetLayout;
                }
            }
            return buildDynamicRouteFormRecognizedFieldsSheetLayout(templateVersion);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
    }

    private String buildDynamicRouteFormJimuPreviewSheetLayout(String jimuSchemaJson) {
        JSONObject schema = JSON.parseObject(jimuSchemaJson);
        if (schema == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        String sheetLayoutJson = resolveDynamicRouteFormSheetLayoutJson(schema);
        if (StrUtil.isBlank(sheetLayoutJson)) {
            if (schema.containsKey("cellRules") || schema.containsKey("signatureCellMarkers")) {
                throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
            }
            return null;
        }
        JSONArray rules = schema.getJSONArray("cellRules");
        JSONArray markers = schema.getJSONArray("signatureCellMarkers");
        JSONArray effectiveRules = rules == null ? new JSONArray() : rules;
        JSONArray effectiveMarkers = buildDynamicRouteFormSignatureMarkers(effectiveRules);
        if (markers != null) {
            // Explicit per-cell signature configuration takes precedence over rule-derived markers.
            effectiveMarkers.addAll(markers);
        }
        return mergeDynamicRouteFormRulesIntoSheetLayout(
                sheetLayoutJson,
                effectiveRules,
                effectiveMarkers);
    }

    private String resolveDynamicRouteFormSheetLayoutJson(JSONObject schema) {
        Object sheetLayout = schema.get("sheetLayoutJson");
        if (sheetLayout instanceof String text) {
            return text;
        }
        if (sheetLayout instanceof JSONObject object) {
            return JSON.toJSONString(object);
        }
        if (sheetLayout != null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        Object layout = schema.get("layout");
        if (layout instanceof String text) {
            return text;
        }
        if (layout instanceof JSONObject object) {
            return JSON.toJSONString(object);
        }
        if (layout != null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        return schema.getJSONObject("rows") == null ? null : JSON.toJSONString(schema);
    }

    private String buildDynamicRouteFormRecognizedFieldsSheetLayout(FormTemplateVersionDO templateVersion) {
        if (StrUtil.isBlank(templateVersion.getRecognizedSchemaJson())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        JSONArray recognizedFields = JSON.parseArray(templateVersion.getRecognizedSchemaJson());
        if (recognizedFields == null || recognizedFields.isEmpty()) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        JSONArray rules = buildDynamicRouteFormRecognizedFieldRules(recognizedFields);
        JSONArray markers = buildDynamicRouteFormSignatureMarkers(rules);
        JSONObject layout = buildDynamicRouteFormRecognizedFieldsBaseLayout(templateVersion, rules);
        return mergeDynamicRouteFormRulesIntoSheetLayout(JSON.toJSONString(layout), rules, markers);
    }

    private JSONArray buildDynamicRouteFormRecognizedFieldRules(JSONArray recognizedFields) {
        JSONArray rules = new JSONArray();
        for (int index = 0; index < recognizedFields.size(); index++) {
            JSONObject field = toDynamicRouteFormJsonObject(recognizedFields.get(index));
            String label = StrUtil.blankToDefault(StrUtil.trim(field.getString("label")),
                    StrUtil.trim(field.getString("fieldCode")));
            if (StrUtil.isBlank(label)) {
                throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
            }
            int labelColumnIndex = index % 2 == 0 ? 0 : 2;
            int inputColumnIndex = labelColumnIndex + 1;
            JSONObject rule = new JSONObject();
            rule.put("rowIndex", index / 2 + 3);
            rule.put("columnIndex", inputColumnIndex);
            rule.put("valueType", dynamicRouteFormRecognizedFieldValueType(field.getString("fieldType")));
            rule.put("componentFlag", dynamicRouteFormRecognizedFieldComponentFlag(field.getString("fieldType")));
            rule.put("required", Boolean.TRUE.equals(field.getBoolean("required")));
            rule.put("label", label);
            rule.put("placeholder", dynamicRouteFormRecognizedFieldPlaceholder(field));
            rule.put("source", "AUTO");
            rule.put("reviewed", false);
            rules.add(rule);
        }
        return rules;
    }

    private JSONArray buildDynamicRouteFormSignatureMarkers(JSONArray rules) {
        JSONArray markers = new JSONArray();
        for (Object rawRule : rules) {
            JSONObject rule = toDynamicRouteFormJsonObject(rawRule);
            String valueType = StrUtil.trimToEmpty(rule.getString("valueType"));
            String componentFlag = StrUtil.trimToEmpty(rule.getString("componentFlag")).toLowerCase(Locale.ROOT);
            if (!"SIGNATURE".equals(valueType) && !componentFlag.contains("signature")) {
                continue;
            }
            JSONObject marker = new JSONObject();
            marker.put("rowIndex", rule.getInteger("rowIndex"));
            marker.put("columnIndex", rule.getInteger("columnIndex"));
            marker.put("enabled", true);
            marker.put("actionType", "FORM_REVIEW");
            marker.put("label", StrUtil.blankToDefault(rule.getString("label"), "签名"));
            marker.put("signatureCellKey", dynamicRouteFormCellKey(rule));
            markers.add(marker);
        }
        return markers;
    }

    private JSONObject buildDynamicRouteFormRecognizedFieldsBaseLayout(
            FormTemplateVersionDO templateVersion, JSONArray rules) {
        JSONObject layout = new JSONObject();
        JSONObject cols = new JSONObject();
        cols.put("0", JSON.parseObject("{\"width\":140}"));
        cols.put("1", JSON.parseObject("{\"width\":220}"));
        cols.put("2", JSON.parseObject("{\"width\":140}"));
        cols.put("3", JSON.parseObject("{\"width\":220}"));
        layout.put("cols", cols);
        JSONObject rows = new JSONObject();
        rows.put("0", dynamicRouteFormPreviewRow(28, Map.of(
                "0", dynamicRouteFormPreviewTextCell(templateVersion.getTemplateName(), List.of(0, 1)),
                "2", dynamicRouteFormPreviewTextCell("记录编号", null),
                "3", dynamicRouteFormPreviewTextCell("TPL-" + templateVersion.getTemplateId(), null))));
        rows.put("1", dynamicRouteFormPreviewRow(28, Map.of(
                "0", dynamicRouteFormPreviewTextCell("版本", null),
                "1", dynamicRouteFormPreviewTextCell(templateVersion.getVersionNo(), null),
                "2", dynamicRouteFormPreviewTextCell("版本状态", null),
                "3", dynamicRouteFormPreviewTextCell(
                        dynamicRouteFormTemplateStatusLabel(templateVersion.getStatus()), null))));
        rows.put("2", dynamicRouteFormPreviewRow(26, Map.of(
                "0", dynamicRouteFormPreviewTextCell("识别字段", List.of(0, 3)))));
        for (Object rawRule : rules) {
            JSONObject rule = toDynamicRouteFormJsonObject(rawRule);
            String rowKey = String.valueOf(rule.getInteger("rowIndex"));
            JSONObject row = rows.getJSONObject(rowKey);
            if (row == null) {
                row = dynamicRouteFormPreviewRow(36, Map.of());
                rows.put(rowKey, row);
            }
            JSONObject cells = row.getJSONObject("cells");
            int labelColumnIndex = Math.max(0, rule.getInteger("columnIndex") - 1);
            String labelText = rule.getString("label") + (Boolean.TRUE.equals(rule.getBoolean("required")) ? " *" : "");
            cells.put(String.valueOf(labelColumnIndex), dynamicRouteFormPreviewTextCell(labelText, null));
        }
        layout.put("rows", rows);
        return layout;
    }

    private JSONObject dynamicRouteFormPreviewRow(int height, Map<String, JSONObject> cells) {
        JSONObject row = new JSONObject();
        row.put("height", height);
        JSONObject cellMap = new JSONObject();
        cellMap.putAll(cells);
        row.put("cells", cellMap);
        return row;
    }

    private JSONObject dynamicRouteFormPreviewTextCell(String text, List<Integer> merge) {
        JSONObject cell = new JSONObject();
        cell.put("text", StrUtil.blankToDefault(text, ""));
        if (merge != null) {
            cell.put("merge", merge);
        }
        return cell;
    }

    private String dynamicRouteFormTemplateStatusLabel(String status) {
        return switch (StrUtil.trimToEmpty(status)) {
            case "DRAFT" -> "草稿";
            case "PUBLISHED" -> "已发布";
            case "DISABLED" -> "已停用";
            case "OBSOLETE" -> "已作废";
            default -> StrUtil.blankToDefault(status, "");
        };
    }

    private String dynamicRouteFormRecognizedFieldValueType(String fieldType) {
        String normalized = StrUtil.trimToEmpty(fieldType).toLowerCase(Locale.ROOT);
        String compact = normalized.replaceAll("[\\s_-]+", "");
        if (isDynamicRouteFormSignatureFieldType(normalized) || isDynamicRouteFormSignatureFieldType(normalized, compact)) {
            return "SIGNATURE";
        }
        return switch (normalized) {
            case "number" -> "NUMBER";
            case "input-number" -> "NUMBER";
            case "digit" -> "NUMBER";
            case "decimal" -> "NUMBER";
            case "数字" -> "NUMBER";
            case "date" -> "DATE";
            case "日期" -> "DATE";
            case "datetime" -> "DATETIME";
            case "date-time" -> "DATETIME";
            case "时间" -> "DATETIME";
            case "日期时间" -> "DATETIME";
            case "checkbox" -> "BOOLEAN";
            case "switch" -> "BOOLEAN";
            case "boolean" -> "BOOLEAN";
            default -> "STRING";
        };
    }

    private String dynamicRouteFormRecognizedFieldComponentFlag(String fieldType) {
        String normalized = StrUtil.trimToEmpty(fieldType).toLowerCase(Locale.ROOT);
        String compact = normalized.replaceAll("[\\s_-]+", "");
        if (isDynamicRouteFormSignatureFieldType(normalized, compact)) {
            return "signature";
        }
        return switch (normalized) {
            case "number" -> "input-number";
            case "input-number" -> "input-number";
            case "digit" -> "input-number";
            case "decimal" -> "input-number";
            case "数字" -> "input-number";
            case "date" -> "date";
            case "日期" -> "date";
            case "datetime" -> "datetime";
            case "date-time" -> "datetime";
            case "时间" -> "datetime";
            case "日期时间" -> "datetime";
            case "checkbox" -> "checkbox";
            case "switch" -> "checkbox";
            case "boolean" -> "checkbox";
            case "textarea" -> "input-textarea";
            case "input-textarea" -> "input-textarea";
            case "multiline" -> "input-textarea";
            case "radio-group" -> "radio-group";
            case "option-group" -> "radio-group";
            case "single-choice" -> "radio-group";
            case "radiogroup" -> "radio-group";
            case "optiongroup" -> "radio-group";
            case "singlechoice" -> "radio-group";
            case "单选" -> "radio-group";
            case "select" -> "select";
            case "dropdown" -> "select";
            case "下拉" -> "select";
            case "选择" -> "select";
            case "upload-file" -> "upload-file";
            case "file" -> "upload-file";
            case "附件" -> "upload-file";
            case "文件" -> "upload-file";
            case "upload-image" -> "upload-image";
            case "image" -> "upload-image";
            case "图片" -> "upload-image";
            case "upload-images" -> "upload-images";
            case "image-list" -> "upload-images";
            default -> "input-text";
        };
    }

    private boolean isDynamicRouteFormSignatureFieldType(String normalizedFieldType, String compactFieldType) {
        return "signature".equals(normalizedFieldType)
                || "electronic-signature".equals(normalizedFieldType)
                || "e-signature".equals(normalizedFieldType)
                || "sign".equals(normalizedFieldType)
                || "electronicsignature".equals(compactFieldType)
                || "esignature".equals(compactFieldType)
                || normalizedFieldType.contains("签名")
                || normalizedFieldType.contains("签字");
    }

    private boolean isDynamicRouteFormSignatureFieldType(String normalizedFieldType) {
        return isDynamicRouteFormSignatureFieldType(
                normalizedFieldType, StrUtil.trimToEmpty(normalizedFieldType).replaceAll("[\\s_-]+", ""));
    }

    private String dynamicRouteFormRecognizedFieldPlaceholder(JSONObject field) {
        String componentFlag = dynamicRouteFormRecognizedFieldComponentFlag(field.getString("fieldType"));
        return switch (componentFlag) {
            case "checkbox" -> "□";
            case "signature" -> "请签名";
            case "date" -> "请选择日期";
            case "datetime" -> "请选择日期";
            case "radio-group" -> "请选择";
            case "select" -> "请选择";
            case "upload-file" -> "请上传";
            case "upload-image" -> "请上传";
            case "upload-images" -> "请上传";
            default -> "请输入";
        };
    }

    private String mergeDynamicRouteFormRulesIntoSheetLayout(String sheetLayoutJson, JSONArray rules, JSONArray markers) {
        JSONObject layout = JSON.parseObject(sheetLayoutJson);
        JSONObject rows = layout == null ? null : layout.getJSONObject("rows");
        if (rows == null || rows.isEmpty()) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        for (String rowKey : rows.keySet()) {
            JSONObject row = rows.getJSONObject(rowKey);
            JSONObject cells = row == null ? null : row.getJSONObject("cells");
            if (cells == null) {
                continue;
            }
            for (String columnKey : cells.keySet()) {
                JSONObject cell = cells.getJSONObject(columnKey);
                if (cell == null) {
                    continue;
                }
                cell.remove("fillForm");
                cell.remove("edhrCellRule");
                cell.remove("edhrSignature");
            }
        }
        Map<String, JSONObject> markerMap = collectDynamicRouteFormMarkerMap(markers);
        for (Object rawRule : rules) {
            JSONObject rule = toDynamicRouteFormJsonObject(rawRule);
            String key = dynamicRouteFormCellKey(rule);
            JSONObject cell = ensureDynamicRouteFormLayoutCell(rows, key);
            JSONObject mergedCell = new JSONObject();
            mergedCell.putAll(cell);
            mergedCell.put("fillForm", cloneDynamicRouteFormJsonObject(rule));
            mergedCell.put("edhrCellRule", cloneDynamicRouteFormJsonObject(rule));
            JSONObject marker = markerMap.get(key);
            if (marker != null) {
                mergedCell.put("edhrSignature", cloneDynamicRouteFormJsonObject(marker));
            }
            putDynamicRouteFormLayoutCell(rows, key, mergedCell);
        }
        for (JSONObject marker : markerMap.values()) {
            String key = dynamicRouteFormCellKey(marker);
            JSONObject cell = ensureDynamicRouteFormLayoutCell(rows, key);
            JSONObject mergedCell = new JSONObject();
            mergedCell.putAll(cell);
            mergedCell.put("edhrSignature", cloneDynamicRouteFormJsonObject(marker));
            putDynamicRouteFormLayoutCell(rows, key, mergedCell);
        }
        return JSON.toJSONString(layout);
    }

    private Map<String, JSONObject> collectDynamicRouteFormMarkerMap(JSONArray markers) {
        Map<String, JSONObject> markerMap = new LinkedHashMap<>();
        for (Object rawMarker : markers) {
            JSONObject marker = toDynamicRouteFormJsonObject(rawMarker);
            markerMap.put(dynamicRouteFormCellKey(marker), marker);
        }
        return markerMap;
    }

    private JSONObject toDynamicRouteFormJsonObject(Object rawValue) {
        if (rawValue instanceof JSONObject object) {
            return object;
        }
        if (rawValue == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        JSONObject object = JSON.parseObject(JSON.toJSONString(rawValue));
        if (object == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        return object;
    }

    private JSONObject cloneDynamicRouteFormJsonObject(JSONObject source) {
        return JSON.parseObject(JSON.toJSONString(source));
    }

    private String dynamicRouteFormCellKey(JSONObject value) {
        Integer rowIndex = value == null ? null : value.getInteger("rowIndex");
        Integer columnIndex = value == null ? null : value.getInteger("columnIndex");
        if (rowIndex == null || columnIndex == null) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_APPROVAL_SNAPSHOT_INVALID);
        }
        return rowIndex + ":" + columnIndex;
    }

    private JSONObject ensureDynamicRouteFormLayoutCell(JSONObject rows, String cellKey) {
        String[] indexes = cellKey.split(":");
        JSONObject row = rows.getJSONObject(indexes[0]);
        if (row == null) {
            row = new JSONObject();
            row.put("height", 36);
            row.put("cells", new JSONObject());
            rows.put(indexes[0], row);
        }
        JSONObject cells = row.getJSONObject("cells");
        if (cells == null) {
            cells = new JSONObject();
            row.put("cells", cells);
        }
        JSONObject cell = cells.getJSONObject(indexes[1]);
        return cell == null ? new JSONObject() : cell;
    }

    private void putDynamicRouteFormLayoutCell(JSONObject rows, String cellKey, JSONObject cell) {
        String[] indexes = cellKey.split(":");
        JSONObject row = rows.getJSONObject(indexes[0]);
        JSONObject cells = row.getJSONObject("cells");
        cells.put(indexes[1], cell);
    }

    private String buildDynamicRouteFormPreviewMetaJson(
            MesProEdhrBatchExecutionTaskDO task,
            FormTemplateVersionDO templateVersion) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("tableTitle", StrUtil.blankToDefault(templateVersion.getTemplateName(), task.getBatchRecordReportName()));
        meta.put("templateId", templateVersion.getTemplateId());
        meta.put("templateName", templateVersion.getTemplateName());
        meta.put("templateVersionId", templateVersion.getId());
        meta.put("templateVersionNo", templateVersion.getVersionNo());
        meta.put("formBindingKey", task.getFormBindingKey());
        meta.put("formCenterInstanceId", task.getFormCenterInstanceId());
        return JSON.toJSONString(meta);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionRespVO qualityReject(EdhrBatchExecutionQualityRejectReqVO reqVO) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(reqVO.getId());
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        requireBatchActionUnlocked(batch.getId());
        if (StrUtil.isBlank(reqVO.getReason()) || StrUtil.isBlank(reqVO.getPassword())) {
            throw exception(BAD_REQUEST, "质量终态拒收必须填写原因和签名密码");
        }
        Long actorId = currentUserId();
        validateBatchSignaturePassword(batch, actorId, reqVO.getPassword(), "QUALITY_REJECT",
                "质量终态拒收 eDHR 批次", "mes:pro-edhr-batch-execution:quality-reject");
        requireQualityRejectPrecheckStage(batch);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String reason = StrUtil.trim(reqVO.getReason());
        String aggregateHash = DigestUtil.sha256Hex(batch.getId() + ":QUALITY_REJECT:" + reason);
        BatchSignatureTimeEvidence signatureTimeEvidence =
                buildBatchSignatureTimeEvidence(batch.getId(), "QUALITY_REJECT", actorId, now,
                        reqVO.getSignatureTime());
        Long signatureId = signatureService.recordBatchActionSignature(actorId, batch.getId(), reqVO.getPassword(),
                reason, "QUALITY_REJECT", "质量终态拒收 eDHR 批次", aggregateHash);

        batch.setStatus(BATCH_STATUS_REJECTED)
                .setRejectSignatureId(signatureId)
                .setRejectedBy(actorId)
                .setRejectedAt(now)
                .setRejectReason(reason)
                .setAggregateHash(aggregateHash);
        batchExecutionMapper.updateById(batch);
        workTaskService.cancelActiveTasksByBatch(batch.getId(), "质量终态拒收：" + reason);
        EdhrBatchExecutionRespVO result = toResp(batch);
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(batch.getId()), "QUALITY_REJECT",
                "质量终态拒收 eDHR 批次", batch.getId(), null, null, batch.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution:quality-reject", "ALLOW",
                "SUCCESS", null, aggregateHash, JSON.toJSONString(Map.of("reason", reason)), true);
        return result;
    }

    private void requireQualityRejectPrecheckStage(MesProEdhrBatchExecutionDO batch) {
        if (!Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        MesProEdhrReleaseTransactionDO releaseTransaction =
                releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        if (releaseTransaction == null) {
            return;
        }
        String releaseStatus = releaseTransaction.getReleaseStatus();
        if (MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED.equals(releaseStatus)
                || MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL.equals(releaseStatus)
                || MesProEdhrReleaseServiceImpl.STATUS_RELEASED.equals(releaseStatus)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
    }

    private void validateBatchSignaturePassword(MesProEdhrBatchExecutionDO batch, Long actorId, String password,
                                                String operationType, String actionName, String permissionCode) {
        if (StrUtil.isBlank(password)) {
            recordSignaturePasswordFailure(batch, operationType, actionName, permissionCode,
                    "签名凭据不能为空");
            throw exception(BAD_REQUEST, actionName + "必须填写签名密码");
        }
        try {
            adminUserApi.reauthenticateForSignature(actorId, password);
        } catch (RuntimeException ex) {
            recordSignaturePasswordFailure(batch, operationType, actionName, permissionCode,
                    StrUtil.blankToDefault(ex.getMessage(), "签名密码校验失败"));
            throw ex;
        }
    }

    private void recordSignaturePasswordFailure(MesProEdhrBatchExecutionDO batch, String operationType,
                                                String actionName, String permissionCode, String failureReason) {
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(batch.getId()), operationType,
                actionName, batch.getId(), null, null, batch.getRouteId(), null,
                null, null, permissionCode, "DENY", "FAILED",
                batch.getAggregateHash(), null, JSON.toJSONString(Map.of("failureReason", value(failureReason))));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EdhrBatchExecutionArchiveRespVO generateArchive(EdhrBatchExecutionArchiveGenerateReqVO reqVO) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(reqVO.getBatchExecutionId());
        requireBatchActionUnlocked(batch.getId());
        MesProEdhrWorkTaskDO archiveTask = workTaskService.validateArchiveTask(reqVO.getWorkTaskId(), batch.getId());
        if (!Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)
                && !Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_NOT_CLOSED);
        }
        List<MesProEdhrBatchExecutionArchiveDO> existing = batchArchiveMapper.selectListByBatchExecutionId(batch.getId());
        int nextVersion = existing.isEmpty() ? 1 : existing.get(0).getArchiveVersion() + 1;
        LocalDateTime generatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String manifest = buildArchiveManifest(batch, generatedAt);
        byte[] pdfBytes = buildPdfBytes(manifest);
        requirePdfA1b(pdfBytes);
        String fileName = batch.getBatchCode() + "-edhr-final.pdf";
        String contentHash = DigestUtil.sha256Hex(pdfBytes);
        StorageRetentionEvidence storageEvidence = persistBatchArchiveFile(
                pdfBytes, fileName, contentHash);
        requireBatchArchiveStorageEvidence(storageEvidence, contentHash);
        MesProEdhrBatchExecutionArchiveDO archive = new MesProEdhrBatchExecutionArchiveDO()
                .setBatchExecutionId(batch.getId())
                .setArtifactType(StrUtil.blankToDefault(reqVO.getArtifactType(), ARTIFACT_TYPE_BATCH_FINAL_PDF))
                .setArchiveVersion(nextVersion)
                .setArchiveStatus(ARCHIVE_STATUS_SEALED)
                .setFileName(fileName)
                .setContentType(BATCH_ARCHIVE_CONTENT_TYPE)
                .setFileSize((long) pdfBytes.length)
                .setFilePath(storageEvidence.getPath())
                .setFileId(storageEvidence.getFileId())
                .setStorageRetentionJson(toBatchArchiveStorageRetentionJson(storageEvidence, contentHash))
                .setContentHash(contentHash)
                .setPdfaProfile(MesProEdhrPdfAValidator.PROFILE)
                .setPdfaValidationStatus(MesProEdhrPdfAValidator.STATUS_VALID)
                .setPdfaValidatedAt(generatedAt)
                .setSourceManifestJson(manifest)
                .setGeneratedBy(currentUserId())
                .setGeneratedAt(generatedAt);
        batchArchiveMapper.insert(archive);
        if (!Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)) {
            batch.setStatus(BATCH_STATUS_ARCHIVED);
            batchExecutionMapper.updateById(batch);
        }
        workTaskService.completeArchiveTask(archiveTask.getId(), batch.getId());
        EdhrBatchExecutionArchiveRespVO result = toArchiveResp(archive);
        recordOperationAudit("BATCH_ARCHIVE", String.valueOf(archive.getId()), "ARCHIVE",
                "生成 eDHR 批次最终归档", batch.getId(), null, archiveTask.getId(), batch.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution-archive:create", "ALLOW",
                "SUCCESS", null, archive.getContentHash(), null, true);
        return result;
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ,
            rollbackFor = Exception.class)
    public EdhrBatchExecutionArchiveDownloadRespVO renderPrintPdf(Long batchExecutionId) {
        MesProEdhrBatchExecutionDO batch = validateBatchExists(batchExecutionId);
        MesProEdhrReleaseTransactionDO release = releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        JSONObject source = activeOrderPrintSource.requireSource(batch, release);
        if (selectPendingBatchVoidChange(batch.getId()) != null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PENDING_VOID_ACTION_LOCKED);
        }
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "打印或导出正式记录PDF");
        LocalDateTime generatedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        JSONObject manifest = JSON.parseObject(buildArchiveManifest(batch, generatedAt));
        manifest.put("activeOrderSource", source);
        byte[] content = buildPdfBytes(manifest.toJSONString());
        requirePdfA1b(content);
        String contentHash = DigestUtil.sha256Hex(content);
        JSONObject metadata = new JSONObject()
                .fluentPut("completionReceiptId", source.getLong("completionReceiptId"))
                .fluentPut("completionReceiptHash", source.getString("completionReceiptHash"))
                .fluentPut("sourceSnapshotHash", source.getString("sourceSnapshotHash"))
                .fluentPut("pdfaProfile", MesProEdhrPdfAValidator.PROFILE)
                .fluentPut("generatedAt", generatedAt.toString());
        recordOperationAudit("BATCH_EXECUTION", String.valueOf(batch.getId()), "PRINT_PDF",
                "生成正式记录打印版PDF", batch.getId(), null, null, batch.getRouteId(), null,
                null, null, "mes:pro-edhr-batch-execution-archive:download", "ALLOW",
                "SUCCESS", null, contentHash, metadata.toJSONString(), true);
        return new EdhrBatchExecutionArchiveDownloadRespVO()
                .setFileName(batch.getBatchCode() + "-edhr-print.pdf")
                .setContentType(BATCH_ARCHIVE_CONTENT_TYPE)
                .setFileSize((long) content.length)
                .setContent(content);
    }

    @Override
    public EdhrBatchExecutionArchiveRespVO getLatestArchive(Long batchExecutionId) {
        marketReleaseAccess.requireReadable(batchExecutionId);
        List<MesProEdhrBatchExecutionArchiveDO> archives = batchArchiveMapper.selectListByBatchExecutionId(batchExecutionId);
        if (archives.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_NOT_EXISTS);
        }
        return toArchiveResp(archives.get(0));
    }

    @Override
    public EdhrBatchExecutionArchiveDownloadRespVO downloadArchive(Long id) {
        MesProEdhrBatchExecutionArchiveDO archive = batchArchiveMapper.selectById(id);
        if (archive == null || Boolean.TRUE.equals(archive.getDeleted())
                || !ARCHIVE_STATUS_SEALED.equals(archive.getArchiveStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_NOT_EXISTS);
        }
        marketReleaseAccess.requireReadable(archive.getBatchExecutionId());
        requireStoredPdfAArchive(archive);
        BatchArchiveStorageMetadata metadata = parseBatchArchiveStorageMetadata(archive);
        StorageRetentionPolicy storagePolicy = toStorageRetentionPolicy(metadata);
        requireCurrentStorageEvidence(archive, metadata, storagePolicy);
        byte[] content = readStoredBatchArchive(archive, storagePolicy);
        if (!Objects.equals(archive.getContentHash(), DigestUtil.sha256Hex(content))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_CHECKSUM_MISMATCH);
        }
        EdhrBatchExecutionArchiveDownloadRespVO result = new EdhrBatchExecutionArchiveDownloadRespVO()
                .setFileName(archive.getFileName())
                .setContentType(archive.getContentType())
                .setFileSize((long) content.length)
                .setContent(content);
        recordOperationAudit("BATCH_ARCHIVE", String.valueOf(archive.getId()), "DOWNLOAD",
                "下载 eDHR 批次最终归档", archive.getBatchExecutionId(), null, null, null, null,
                null, null, "mes:pro-edhr-batch-execution-archive:download", "ALLOW",
                "SUCCESS", archive.getContentHash(), archive.getContentHash(), null);
        return result;
    }

    private void requirePdfA1b(byte[] pdfBytes) {
        try {
            pdfAValidator.validateOrThrow(pdfBytes);
        } catch (RuntimeException ex) {
            ServiceException failure = exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_PDFA_INVALID, ex.getMessage());
            failure.initCause(ex);
            throw failure;
        }
    }

    private StorageRetentionEvidence persistBatchArchiveFile(byte[] content, String fileName, String contentHash) {
        try {
            StorageRetentionPolicy policy = protectedStorage.requireUploadPolicy(contentHash);
            return fileService.createFileWithStorageRetention(protectedStorage.getFileConfigId(),
                    content, fileName, BATCH_ARCHIVE_DIRECTORY, BATCH_ARCHIVE_CONTENT_TYPE, policy);
        } catch (Exception ex) {
            ServiceException failure = exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_FAILED);
            failure.initCause(ex);
            throw failure;
        }
    }

    private void requireBatchArchiveStorageEvidence(StorageRetentionEvidence evidence, String contentHash) {
        if (!isCompleteStorageEvidence(evidence)
                || !Objects.equals(contentHash, evidence.getChecksumSha256())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID);
        }
    }

    private boolean isCompleteStorageEvidence(StorageRetentionEvidence evidence) {
        return evidence != null
                && evidence.getFileId() != null
                && StrUtil.isNotBlank(evidence.getBucket())
                && StrUtil.isNotBlank(evidence.getPath())
                && StrUtil.isNotBlank(evidence.getKey())
                && StrUtil.isNotBlank(evidence.getObjectVersionId())
                && StrUtil.isNotBlank(evidence.getRetentionMode())
                && evidence.getRetainUntil() != null
                && STORAGE_LEGAL_HOLD_ON.equalsIgnoreCase(evidence.getLegalHoldStatus())
                && evidence.getVerifiedAt() != null
                && StrUtil.isNotBlank(evidence.getChecksumSha256());
    }

    private String toBatchArchiveStorageRetentionJson(StorageRetentionEvidence evidence, String contentHash) {
        JSONObject json = new JSONObject();
        json.put("objectLock", Boolean.TRUE);
        json.put("legalHold", Boolean.TRUE);
        json.put("fileId", evidence.getFileId());
        json.put("bucket", evidence.getBucket());
        json.put("path", evidence.getPath());
        json.put("key", evidence.getKey());
        json.put("objectVersionId", evidence.getObjectVersionId());
        json.put("retentionMode", evidence.getRetentionMode());
        json.put("retainUntil", evidence.getRetainUntil().toString());
        json.put("legalHoldStatus", evidence.getLegalHoldStatus());
        json.put("verifiedAt", evidence.getVerifiedAt().toString());
        json.put("sha256", contentHash);
        return json.toJSONString();
    }

    private void requireStoredPdfAArchive(MesProEdhrBatchExecutionArchiveDO archive) {
        if (archive.getFileId() == null
                || StrUtil.isBlank(archive.getStorageRetentionJson())
                || StrUtil.isBlank(archive.getContentHash())
                || StrUtil.isBlank(archive.getPdfaProfile())
                || StrUtil.isBlank(archive.getPdfaValidationStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
        }
        if (!MesProEdhrPdfAValidator.PROFILE.equals(archive.getPdfaProfile())
                || !MesProEdhrPdfAValidator.STATUS_VALID.equals(archive.getPdfaValidationStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_PDFA_INVALID,
                    "归档合规类型或校验状态无效");
        }
    }

    private BatchArchiveStorageMetadata parseBatchArchiveStorageMetadata(
            MesProEdhrBatchExecutionArchiveDO archive) {
        try {
            JSONObject json = JSON.parseObject(archive.getStorageRetentionJson());
            BatchArchiveStorageMetadata metadata = new BatchArchiveStorageMetadata(
                    json.getLong("fileId"),
                    json.getString("bucket"),
                    json.getString("path"),
                    json.getString("key"),
                    json.getString("objectVersionId"),
                    json.getString("retentionMode"),
                    Instant.parse(json.getString("retainUntil")),
                    json.getString("legalHoldStatus"),
                    Instant.parse(json.getString("verifiedAt")),
                    json.getString("sha256"));
            if (!isCompleteStorageMetadata(metadata)
                    || !Objects.equals(archive.getFileId(), metadata.fileId())
                    || !Objects.equals(archive.getContentHash(), metadata.sha256())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID);
            }
            return metadata;
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            ServiceException failure = exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID);
            failure.initCause(ex);
            throw failure;
        }
    }

    private boolean isCompleteStorageMetadata(BatchArchiveStorageMetadata metadata) {
        return metadata.fileId() != null
                && StrUtil.isNotBlank(metadata.bucket())
                && StrUtil.isNotBlank(metadata.path())
                && StrUtil.isNotBlank(metadata.key())
                && StrUtil.isNotBlank(metadata.objectVersionId())
                && StrUtil.isNotBlank(metadata.retentionMode())
                && metadata.retainUntil() != null
                && STORAGE_LEGAL_HOLD_ON.equalsIgnoreCase(metadata.legalHoldStatus())
                && metadata.verifiedAt() != null
                && StrUtil.isNotBlank(metadata.sha256());
    }

    private StorageRetentionPolicy toStorageRetentionPolicy(BatchArchiveStorageMetadata metadata) {
        return new StorageRetentionPolicy()
                .setObjectLockRequired(Boolean.TRUE)
                .setRetentionMode(metadata.retentionMode())
                .setRetainUntil(metadata.retainUntil())
                .setLegalHoldRequired(Boolean.TRUE)
                .setObjectVersionId(metadata.objectVersionId())
                .setChecksumSha256(metadata.sha256());
    }

    private void requireCurrentStorageEvidence(MesProEdhrBatchExecutionArchiveDO archive,
                                               BatchArchiveStorageMetadata metadata,
                                               StorageRetentionPolicy policy) {
        try {
            StorageRetentionEvidence current = fileService.requireStorageRetentionEvidence(archive.getFileId(), policy);
            if (!isCompleteStorageEvidence(current)
                    || !Objects.equals(metadata.fileId(), current.getFileId())
                    || !Objects.equals(metadata.bucket(), current.getBucket())
                    || !Objects.equals(metadata.path(), current.getPath())
                    || !Objects.equals(metadata.key(), current.getKey())
                    || !Objects.equals(metadata.objectVersionId(), current.getObjectVersionId())
                    || !Objects.equals(metadata.retentionMode(), current.getRetentionMode())
                    || !Objects.equals(metadata.retainUntil(), current.getRetainUntil())
                    || !Objects.equals(metadata.legalHoldStatus(), current.getLegalHoldStatus())
                    || !Objects.equals(metadata.sha256(), current.getChecksumSha256())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID);
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            ServiceException failure = exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_EVIDENCE_INVALID);
            failure.initCause(ex);
            throw failure;
        }
    }

    private byte[] readStoredBatchArchive(MesProEdhrBatchExecutionArchiveDO archive,
                                          StorageRetentionPolicy policy) {
        try {
            byte[] content = fileService.getFileContentWithStorageRetention(archive.getFileId(), policy);
            if (content == null || content.length == 0) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_CHECKSUM_MISMATCH);
            }
            return content;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            ServiceException failure = exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_STORAGE_FAILED);
            failure.initCause(ex);
            throw failure;
        }
    }

    private record BatchArchiveStorageMetadata(Long fileId,
                                               String bucket,
                                               String path,
                                               String key,
                                               String objectVersionId,
                                               String retentionMode,
                                               Instant retainUntil,
                                               String legalHoldStatus,
                                               Instant verifiedAt,
                                               String sha256) {
    }

    private MesProEdhrBatchExecutionDO validateBatchExists(Long id) {
        marketReleaseAccess.requireReadable(id);
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(id);
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return batch;
    }

    private void createDefaultDossierItems(MesProEdhrBatchExecutionDO batch) {
        dossierItemMapper.insert(new MesProEdhrBatchDossierItemDO()
                .setBatchExecutionId(batch.getId())
                .setItemType(DOSSIER_ITEM_TYPE_FINAL_INSPECTION)
                .setItemKey(DOSSIER_ITEM_KEY_FINAL_INSPECTION)
                .setItemName(DOSSIER_ITEM_NAME_FINAL_INSPECTION)
                .setRequiredFlag(Boolean.TRUE)
                .setItemStatus(DOSSIER_ITEM_STATUS_PENDING));
    }

    private List<BatchTaskConfig> buildBatchTaskConfigs(MesProRouteDO route, List<MesProRouteProcessDO> routeProcesses) {
        return withSpecialBatchTaskConfigs(resolveBatchTaskConfigs(route, routeProcesses));
    }

    private List<BatchTaskConfig> buildBatchTaskConfigs(MesProEdhrBatchExecutionDO batch,
                                                        MesProRouteDO route,
                                                        List<MesProRouteProcessDO> routeProcesses) {
        return withSpecialBatchTaskConfigs(resolveBatchTaskConfigs(batch, route, routeProcesses));
    }

    private List<BatchTaskConfig> buildBatchTaskConfigs(MesProRouteDO route,
                                                        List<MesProRouteProcessDO> routeProcesses,
                                                        MesProRouteVersionDO activeRouteVersion) {
        if (activeRouteVersion != null
                && hasFrozenBatchTaskConfigSnapshot(activeRouteVersion.getRouteSnapshotJson())) {
            MesProEdhrBatchExecutionDO frozenContext = new MesProEdhrBatchExecutionDO()
                    .setRouteId(route.getId())
                    .setRouteVersionId(activeRouteVersion.getId())
                    .setRouteVersionNo(activeRouteVersion.getVersionNo())
                    .setRouteSnapshotJson(activeRouteVersion.getRouteSnapshotJson());
            return withSpecialBatchTaskConfigs(resolveFrozenBatchTaskConfigs(frozenContext));
        }
        return buildBatchTaskConfigs(route, routeProcesses);
    }

    private boolean hasFrozenBatchTaskConfigSnapshot(String routeSnapshotJson) {
        JSONObject snapshot = parseFrozenRouteSnapshot(routeSnapshotJson);
        if (snapshot == null) {
            return false;
        }
        JSONObject configSnapshots = snapshot.getJSONObject("configSnapshots");
        if (configSnapshots == null) {
            return false;
        }
        JSONObject flowGraph = configSnapshots.getJSONObject("flowGraph");
        JSONArray flowNodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        JSONArray batchUseConfigs = configSnapshots.getJSONArray("batchUseConfigs");
        return flowNodes != null && !flowNodes.isEmpty()
                && batchUseConfigs != null && !batchUseConfigs.isEmpty();
    }

    private List<BatchTaskConfig> withSpecialBatchTaskConfigs(List<BatchTaskConfig> routeConfigs) {
        List<BatchTaskConfig> taskConfigs = new ArrayList<>();
        taskConfigs.add(BatchTaskConfig.special(
                NODE_TYPE_INCOMING_INSPECTION_REPORT, "来料检报告", SPECIAL_SORT_INCOMING_INSPECTION));
        taskConfigs.addAll(routeConfigs);
        taskConfigs.add(BatchTaskConfig.special(
                NODE_TYPE_STERILIZATION_REPORT, "灭菌报告", SPECIAL_SORT_STERILIZATION));
        taskConfigs.add(BatchTaskConfig.special(
                NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT, "成品检报告",
                SPECIAL_SORT_FINISHED_PRODUCT_INSPECTION_REPORT));
        taskConfigs.add(BatchTaskConfig.special(
                NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD, "成品检记录",
                SPECIAL_SORT_FINISHED_PRODUCT_INSPECTION_RECORD));
        return taskConfigs;
    }

    private List<BatchTaskConfig> resolveBatchTaskConfigs(MesProRouteDO route,
                                                          List<MesProRouteProcessDO> routeProcesses) {
        if (routeProcesses.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        String batchUseType = MesProRouteFlowConfigTypeEnum.BATCH.getType();
        if (!hasBatchFlowConfigContext(route.getId(), batchUseType)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Map<Long, MesProRouteProcessDO> routeProcessMap = routeProcesses.stream()
                .collect(Collectors.toMap(MesProRouteProcessDO::getId, item -> item, (left, right) -> left,
                        LinkedHashMap::new));
        List<MesProRouteFlowProcessConfigDO> enabledConfigs =
                routeFlowProcessConfigMapper.selectListByRouteIdAndUseType(route.getId(), batchUseType).stream()
                        .toList();
        if (enabledConfigs.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Map<Long, Long> currentRouteProcessIdBySnapshot =
                resolveCurrentRouteProcessIdBySnapshot(route.getId(), routeProcessMap, enabledConfigs);
        Map<Long, MesProRouteFlowProcessConfigDO> enabledConfigMap = enabledConfigs.stream()
                .filter(config -> config.getId() != null)
                .collect(Collectors.toMap(MesProRouteFlowProcessConfigDO::getId, item -> item,
                        (left, right) -> left, LinkedHashMap::new));
        Map<Long, MesProRouteFlowProcessConfigDO> configMap =
                buildCurrentRouteProcessConfigMap(enabledConfigs, currentRouteProcessIdBySnapshot);
        List<MesProRouteFlowProcessBatchRecordDO> batchRecords =
                routeFlowProcessBatchRecordMapper.selectListByRouteProcessIdsAndUseType(
                                currentRouteProcessIdBySnapshot.keySet(), batchUseType).stream()
                        .filter(record -> isOwnedByEnabledProcessConfig(record, enabledConfigMap, batchUseType))
                        .toList();
        if (batchRecords.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<String> reportIds = batchRecords.stream()
                .filter(record -> !isDynamicRouteFormBinding(record))
                .map(MesProRouteFlowProcessBatchRecordDO::getBatchRecordReportId)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, MesProBatchRecordReportDO> reportMap = reportIds.isEmpty() ? Collections.emptyMap()
                : reportMapper.selectListByReportIds(reportIds).stream()
                .collect(Collectors.toMap(MesProBatchRecordReportDO::getReportId, item -> item, (left, right) -> left));
        if (reportMap.size() != reportIds.size()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        List<ResolvedRouteFormBinding> resolvedBatchRecords = batchRecords.stream()
                .map(record -> resolveRouteFormBinding(record, reportMap))
                .toList();
        Map<Long, List<ResolvedRouteFormBinding>> recordMap = resolvedBatchRecords.stream()
                .collect(Collectors.groupingBy(
                        resolution -> currentRouteProcessIdBySnapshot.get(resolution.record().getRouteProcessId()),
                        LinkedHashMap::new, Collectors.toList()));
        List<MesProRouteProcessDO> resolvedRouteProcesses = currentRouteProcessIdBySnapshot.values().stream()
                .distinct()
                .map(routeProcessMap::get)
                .toList();
        if (resolvedRouteProcesses.stream().anyMatch(Objects::isNull)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Set<Long> processIds = resolvedRouteProcesses.stream()
                .map(MesProRouteProcessDO::getProcessId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, MesProProcessDO> processMap = processIds.isEmpty() ? Collections.emptyMap()
                : processMapper.selectBatchIds(processIds).stream()
                        .collect(Collectors.toMap(MesProProcessDO::getId, item -> item, (left, right) -> left));
        Map<Long, Long> predecessorMap = buildRouteProcessPredecessorMap(route.getId(), resolvedRouteProcesses);
        List<BatchTaskConfig> taskConfigs = new ArrayList<>();
        List<MesProRouteProcessDO> orderedRouteProcesses = resolvedRouteProcesses.stream()
                .sorted(Comparator.comparing(MesProRouteProcessDO::getSort, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesProRouteProcessDO::getId, Comparator.nullsLast(Long::compareTo)))
                .toList();
        for (MesProRouteProcessDO routeProcess : orderedRouteProcesses) {
            MesProRouteFlowProcessConfigDO config = configMap.get(routeProcess.getId());
            if (config == null) {
                continue;
            }
            String executionMode = resolveBatchExecutionMode(config.getExecutionMode());
            List<ResolvedRouteFormBinding> records =
                    recordMap.getOrDefault(routeProcess.getId(), Collections.emptyList()).stream()
                            .sorted(Comparator.comparing((ResolvedRouteFormBinding resolution) ->
                                                    resolution.record().getReportSort(),
                                            Comparator.nullsLast(Integer::compareTo))
                                    .thenComparing(resolution -> resolution.record().getId(),
                                            Comparator.nullsLast(Long::compareTo)))
                            .toList();
            if (records.isEmpty()) {
                continue;
            }
            boolean hasOrdinaryBatchRecord = records.stream()
                    .anyMatch(resolution -> !isDynamicRouteFormBinding(resolution.record()));
            if (hasOrdinaryBatchRecord) {
                boolean mainFormConfigured = records.stream()
                        .map(ResolvedRouteFormBinding::record)
                        .filter(record -> !isDynamicRouteFormBinding(record))
                        .anyMatch(record -> FORM_SLOT_MAIN.equals(normalizeFormSlotType(record.getFormSlotType())));
                if (!mainFormConfigured) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
                }
            }
            for (ResolvedRouteFormBinding resolution : records) {
                taskConfigs.add(new BatchTaskConfig(routeProcess, processMap.get(routeProcess.getProcessId()),
                        resolution.record(), resolution.report(), executionMode, predecessorMap.get(routeProcess.getId()),
                        null, null, null));
            }
        }
        if (taskConfigs.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return includeProductInfoMemberTaskConfigs(collapseOrderProcessInspectionTasks(taskConfigs));
    }

    private ResolvedRouteFormBinding resolveRouteFormBinding(
            MesProRouteFlowProcessBatchRecordDO record,
            Map<String, MesProBatchRecordReportDO> reportMap) {
        if (isDynamicRouteFormBinding(record)) {
            validateDynamicRouteFormBinding(record);
            return new ResolvedRouteFormBinding(record, null);
        }
        validateRouteFormBinding(record);
        return resolveFrozenRouteFormBinding(record, reportMap);
    }

    private ResolvedRouteFormBinding resolveFrozenRouteFormBinding(
            MesProRouteFlowProcessBatchRecordDO record,
            Map<String, MesProBatchRecordReportDO> boundReportMap) {
        MesProBatchRecordReportDO boundReport = boundReportMap.get(record.getBatchRecordReportId());
        if (boundReport == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Long definitionId = record.getBatchRecordDefinitionId();
        Long versionId = record.getBatchRecordVersionId();
        Long reportDefinitionId = boundReport.getBatchRecordDefinitionId();
        Long reportVersionId = boundReport.getBatchRecordVersionId();
        if (reportDefinitionId == null || reportVersionId == null
                || (definitionId != null && !Objects.equals(definitionId, reportDefinitionId))
                || (versionId != null && !Objects.equals(versionId, reportVersionId))) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return new ResolvedRouteFormBinding(copyRouteBindingWithResolvedReport(record, boundReport,
                MesProBatchRecordVersionDO.builder().id(reportVersionId).build()), boundReport);
    }

    private String normalizeFormSlotType(String formSlotType) {
        return StrUtil.blankToDefault(StrUtil.trim(formSlotType), FORM_SLOT_MAIN);
    }

    private MesProRouteFlowProcessBatchRecordDO copyRouteBindingWithResolvedReport(
            MesProRouteFlowProcessBatchRecordDO record,
            MesProBatchRecordReportDO report,
            MesProBatchRecordVersionDO version) {
        String formSlotType = normalizeFormSlotType(StrUtil.blankToDefault(record.getFormSlotType(),
                report.getFormSlotType()));
        String ownerRoleKey = normalizeRouteOwnerRoleKey(record.getOwnerRoleKey(), formSlotType);
        String recordCategory = normalizeRouteRecordCategory(record.getRecordCategory(), formSlotType, ownerRoleKey);
        String validationProfile = normalizeRouteValidationProfile(record.getValidationProfile(), recordCategory);
        return MesProRouteFlowProcessBatchRecordDO.builder()
                .id(record.getId())
                .routeFlowProcessConfigId(record.getRouteFlowProcessConfigId())
                .routeId(record.getRouteId())
                .routeProcessId(record.getRouteProcessId())
                .useType(record.getUseType())
                .batchRecordReportId(report.getReportId())
                .batchRecordDefinitionId(report.getBatchRecordDefinitionId())
                .batchRecordVersionId(version.getId())
                .formSlotType(formSlotType)
                .formBindingKey(record.getFormBindingKey())
                .formTemplateId(record.getFormTemplateId())
                .formTemplateNameSnapshot(record.getFormTemplateNameSnapshot())
                .lastPublishedTemplateVersionId(record.getLastPublishedTemplateVersionId())
                .lastPublishedTemplateVersionNo(record.getLastPublishedTemplateVersionNo())
                .instanceScope(resolveInstanceScope(record.getInstanceScope()))
                .sharedFormKey(StrUtil.blankToDefault(StrUtil.trim(record.getSharedFormKey()), null))
                .fillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(record.getFillableScopeJson()), null))
                .recordCategory(recordCategory)
                .validationProfile(validationProfile)
                .recordbookEnabled(resolveFrozenRecordbookEnabled(record.getRecordbookEnabled(), recordCategory))
                .permissionScopeId(record.getPermissionScopeId())
                .recordCategorySnapshotHash(record.getRecordCategorySnapshotHash())
                .requiredPolicy(record.getRequiredPolicy())
                .requiredConditionJson(record.getRequiredConditionJson())
                .ownerRoleKey(ownerRoleKey)
                .archiveVisibility(record.getArchiveVisibility())
                .slotConfigSnapshotHash(record.getSlotConfigSnapshotHash())
                .candidateSourceType(record.getCandidateSourceType())
                .candidateSourceIds(record.getCandidateSourceIds())
                .candidateSourceNames(record.getCandidateSourceNames())
                .reportSort(record.getReportSort())
                .remark(record.getRemark())
                .build();
    }

    private List<BatchTaskConfig> resolveBatchTaskConfigs(MesProEdhrBatchExecutionDO batch,
                                                          MesProRouteDO route,
                                                          List<MesProRouteProcessDO> routeProcesses) {
        if (batch.getRouteVersionId() != null) {
            return resolveFrozenBatchTaskConfigs(batch);
        }
        return resolveBatchTaskConfigs(route, routeProcesses);
    }

    private List<BatchTaskConfig> collapseOrderProcessInspectionTasks(List<BatchTaskConfig> taskConfigs) {
        Set<Long> retained = cn.iocoder.yudao.module.mes.service.pro.route.MesOrderProcessInspectionBindings
                .collapse(taskConfigs.stream().map(BatchTaskConfig::batchRecord).filter(Objects::nonNull).toList())
                .stream().map(MesProRouteFlowProcessBatchRecordDO::getId).collect(Collectors.toSet());
        return taskConfigs.stream().filter(config -> config.batchRecord() == null
                || retained.contains(config.batchRecord().getId())).toList();
    }

    private List<BatchTaskConfig> resolveFrozenBatchTaskConfigs(MesProEdhrBatchExecutionDO batch) {
        JSONObject snapshot = parseFrozenRouteSnapshot(batch.getRouteSnapshotJson());
        JSONObject configSnapshots = requireFrozenObject(snapshot, "configSnapshots");
        JSONObject flowGraph = requireFrozenObject(configSnapshots, "flowGraph");
        List<JSONObject> flowNodes = requireFrozenObjectArray(flowGraph, "nodes");
        List<JSONObject> batchUseConfigs = requireFrozenObjectArray(configSnapshots, "batchUseConfigs");
        if (flowNodes.isEmpty() || batchUseConfigs.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Map<Long, JSONObject> nodeByRouteProcessId = new LinkedHashMap<>();
        Map<Integer, JSONObject> nodeBySort = new LinkedHashMap<>();
        for (JSONObject node : flowNodes) {
            Long routeProcessId = node.getLong("routeProcessId");
            Integer sort = node.getInteger("sort");
            if (routeProcessId != null) {
                nodeByRouteProcessId.put(routeProcessId, node);
            }
            if (sort != null) {
                nodeBySort.put(sort, node);
            }
        }
        Map<Long, Long> predecessorMap = buildFrozenRouteProcessPredecessorMap(flowGraph, nodeByRouteProcessId, nodeBySort);
        Set<Long> processIds = flowNodes.stream()
                .map(node -> node.getLong("processId"))
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, MesProProcessDO> processMap = processIds.isEmpty() ? Collections.emptyMap()
                : processMapper.selectBatchIds(processIds).stream()
                .collect(Collectors.toMap(MesProProcessDO::getId, item -> item, (left, right) -> left));
        Set<String> reportIds = new LinkedHashSet<>();
        List<FrozenBatchUseConfig> flattenedConfigs = new ArrayList<>();
        for (JSONObject processConfig : batchUseConfigs) {
            JSONObject node = resolveFrozenRouteProcessNode(processConfig, nodeByRouteProcessId, nodeBySort);
            for (JSONObject bindingConfig : resolveFrozenBatchRecordBindings(processConfig)) {
                String reportId = resolveFrozenReportIdOrNull(bindingConfig);
                if (StrUtil.isNotBlank(reportId)) {
                    reportIds.add(reportId);
                }
                flattenedConfigs.add(new FrozenBatchUseConfig(processConfig, node, bindingConfig,
                        reportId));
            }
        }
        if (flattenedConfigs.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Map<String, MesProBatchRecordReportDO> reportMap = reportIds.isEmpty() ? Collections.emptyMap()
                : reportMapper.selectListByReportIds(reportIds).stream()
                .collect(Collectors.toMap(MesProBatchRecordReportDO::getReportId, item -> item, (left, right) -> left));
        if (reportMap.size() != reportIds.size()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        List<BatchTaskConfig> taskConfigs = flattenedConfigs.stream()
                .sorted(Comparator.comparing(FrozenBatchUseConfig::routeProcessSort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(FrozenBatchUseConfig::reportSort, Comparator.nullsLast(Integer::compareTo)))
                .map(config -> toFrozenBatchTaskConfig(batch, config, processMap, reportMap, predecessorMap))
                .toList();
        if (taskConfigs.isEmpty()) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return includeProductInfoMemberTaskConfigs(collapseOrderProcessInspectionTasks(taskConfigs));
    }

    private List<BatchTaskConfig> includeProductInfoMemberTaskConfigs(List<BatchTaskConfig> taskConfigs) {
        if (taskConfigs.isEmpty()) {
            return taskConfigs;
        }
        Set<String> existingReportIds = taskConfigs.stream()
                .filter(config -> config.batchRecord() != null)
                .filter(config -> !isDynamicRouteFormBinding(config.batchRecord()))
                .map(config -> config.report() == null
                        ? config.batchRecord().getBatchRecordReportId()
                        : config.report().getReportId())
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> addedProductInfoKeys = new LinkedHashSet<>();
        List<BatchTaskConfig> result = new ArrayList<>();
        for (BatchTaskConfig taskConfig : taskConfigs) {
            result.add(taskConfig);
            BatchTaskConfig productInfoConfig = buildProductInfoMemberTaskConfig(
                    taskConfig, existingReportIds, addedProductInfoKeys);
            if (productInfoConfig != null) {
                result.add(productInfoConfig);
                existingReportIds.add(productInfoConfig.report().getReportId());
            }
        }
        return result;
    }

    private BatchTaskConfig buildProductInfoMemberTaskConfig(
            BatchTaskConfig sourceConfig,
            Set<String> existingReportIds,
            Set<String> addedProductInfoKeys) {
        if (sourceConfig.specialNodeType() != null
                || sourceConfig.batchRecord() == null
                || isDynamicRouteFormBinding(sourceConfig.batchRecord())) {
            return null;
        }
        MesProBatchRecordReportDO sourceReport = sourceConfig.report();
        Long definitionId = sourceReport == null
                ? sourceConfig.batchRecord().getBatchRecordDefinitionId()
                : sourceReport.getBatchRecordDefinitionId();
        Long versionId = sourceReport == null
                ? sourceConfig.batchRecord().getBatchRecordVersionId()
                : sourceReport.getBatchRecordVersionId();
        if (definitionId == null || versionId == null) {
            return null;
        }
        String productInfoKey = definitionId + ":" + versionId;
        if (addedProductInfoKeys.contains(productInfoKey)) {
            return null;
        }
        MesProBatchRecordReportDO productInfoReport = resolveProductInfoMemberReport(definitionId, versionId);
        if (productInfoReport == null || existingReportIds.contains(productInfoReport.getReportId())) {
            return null;
        }
        addedProductInfoKeys.add(productInfoKey);
        MesProRouteFlowProcessBatchRecordDO productInfoRecord = copyRouteBindingWithResolvedReport(
                sourceConfig.batchRecord(), productInfoReport, MesProBatchRecordVersionDO.builder()
                        .id(versionId)
                        .build());
        productInfoRecord.setReportSort(resolveProductInfoMemberSort())
                .setRemark("批记录固定产品信息表单");
        return new BatchTaskConfig(sourceConfig.routeProcess(), sourceConfig.process(), productInfoRecord,
                productInfoReport, sourceConfig.executionMode(), sourceConfig.predecessorRouteProcessId(),
                null, null, null);
    }

    private Integer resolveProductInfoMemberSort() {
        return PRODUCT_INFO_MEMBER_BATCH_RECORD_SORT;
    }

    private MesProBatchRecordReportDO resolveProductInfoMemberReport(Long definitionId, Long versionId) {
        List<MesProBatchRecordReportDO> matches = reportMapper
                .selectListByDefinitionIdAndVersionId(definitionId, versionId).stream()
                .filter(report -> FORM_SLOT_MAIN.equals(normalizeFormSlotType(report.getFormSlotType())))
                .filter(this::isProductInfoMemberReport)
                .toList();
        if (matches.size() > 1) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    private boolean isProductInfoMemberReport(MesProBatchRecordReportDO report) {
        return containsProductInfoTitle(report.getTableTitle())
                || containsProductInfoTitle(report.getReportName());
    }

    private boolean containsProductInfoTitle(String text) {
        String normalized = StrUtil.trim(text);
        if (StrUtil.isBlank(normalized)) {
            return false;
        }
        normalized = normalized.replaceAll("\\s+", "");
        return normalized.contains("产品信息")
                || normalized.toLowerCase(Locale.ROOT).contains("productinformation");
    }

    private JSONObject parseFrozenRouteSnapshot(String routeSnapshotJson) {
        if (StrUtil.isBlank(routeSnapshotJson)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        try {
            return JSON.parseObject(routeSnapshotJson);
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
    }

    private JSONObject requireFrozenObject(JSONObject parent, String key) {
        JSONObject object = parent == null ? null : parent.getJSONObject(key);
        if (object == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return object;
    }

    private List<JSONObject> requireFrozenObjectArray(JSONObject parent, String key) {
        JSONArray array = parent == null ? null : parent.getJSONArray(key);
        if (array == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        List<JSONObject> result = new ArrayList<>();
        for (Object value : array) {
            if (!(value instanceof JSONObject object)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            result.add(object);
        }
        return result;
    }

    private Map<Long, Long> buildFrozenRouteProcessPredecessorMap(
            JSONObject flowGraph,
            Map<Long, JSONObject> nodeByRouteProcessId,
            Map<Integer, JSONObject> nodeBySort) {
        return toSinglePredecessorMap(buildFrozenRouteProcessPredecessorSetMap(
                flowGraph, nodeByRouteProcessId, nodeBySort, nodeByRouteProcessId.keySet()));
    }

    private Map<Long, Set<Long>> buildFrozenRouteProcessPredecessorSetMap(
            JSONObject flowGraph,
            Map<Long, JSONObject> nodeByRouteProcessId,
            Map<Integer, JSONObject> nodeBySort,
            Set<Long> routeProcessIds) {
        Map<Long, Set<Long>> outgoingMap = new LinkedHashMap<>();
        Map<Long, Set<Long>> incomingMap = new LinkedHashMap<>();
        routeProcessIds.forEach(id -> {
            outgoingMap.put(id, new LinkedHashSet<>());
            incomingMap.put(id, new LinkedHashSet<>());
        });
        JSONArray edges = flowGraph.getJSONArray("edges");
        if (edges == null || edges.isEmpty()) {
            validateRouteProcessFlow(routeProcessIds, outgoingMap, incomingMap, true);
            return incomingMap;
        }
        Set<String> seenEdges = new LinkedHashSet<>();
        for (Object value : edges) {
            if (!(value instanceof JSONObject edge)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            Long sourceRouteProcessId = resolveFrozenEdgeRouteProcessId(edge,
                    "sourceRouteProcessId", "sourceSort", nodeByRouteProcessId, nodeBySort);
            Long targetRouteProcessId = resolveFrozenEdgeRouteProcessId(edge,
                    "targetRouteProcessId", "targetSort", nodeByRouteProcessId, nodeBySort);
            if (sourceRouteProcessId == null || targetRouteProcessId == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            boolean sourceIncluded = routeProcessIds.contains(sourceRouteProcessId);
            boolean targetIncluded = routeProcessIds.contains(targetRouteProcessId);
            if (!sourceIncluded || !targetIncluded) {
                continue;
            }
            if (Objects.equals(sourceRouteProcessId, targetRouteProcessId)
                    || !seenEdges.add(sourceRouteProcessId + "->" + targetRouteProcessId)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            outgoingMap.get(sourceRouteProcessId).add(targetRouteProcessId);
            incomingMap.get(targetRouteProcessId).add(sourceRouteProcessId);
        }
        validateRouteProcessFlow(routeProcessIds, outgoingMap, incomingMap, true);
        return incomingMap;
    }

    private Long resolveFrozenEdgeRouteProcessId(JSONObject edge,
                                                String idKey,
                                                String sortKey,
                                                Map<Long, JSONObject> nodeByRouteProcessId,
                                                Map<Integer, JSONObject> nodeBySort) {
        Long routeProcessId = edge.getLong(idKey);
        if (routeProcessId != null && nodeByRouteProcessId.containsKey(routeProcessId)) {
            return routeProcessId;
        }
        Integer sort = edge.getInteger(sortKey);
        JSONObject node = sort == null ? null : nodeBySort.get(sort);
        return node == null ? null : node.getLong("routeProcessId");
    }

    private JSONObject resolveFrozenRouteProcessNode(JSONObject processConfig,
                                                     Map<Long, JSONObject> nodeByRouteProcessId,
                                                     Map<Integer, JSONObject> nodeBySort) {
        Long routeProcessId = processConfig.getLong("routeProcessId");
        if (routeProcessId != null && nodeByRouteProcessId.containsKey(routeProcessId)) {
            return nodeByRouteProcessId.get(routeProcessId);
        }
        Integer sort = processConfig.getInteger("sort");
        JSONObject node = sort == null ? null : nodeBySort.get(sort);
        if (node == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return node;
    }

    private List<JSONObject> resolveFrozenBatchRecordBindings(JSONObject processConfig) {
        List<JSONObject> result = new ArrayList<>();
        result.addAll(resolveFrozenBindingArray(processConfig, "batchRecordReports"));
        result.addAll(resolveFrozenBindingArray(processConfig, "formBindings"));
        if (result.isEmpty()
                && (StrUtil.isNotBlank(resolveFrozenReportIdOrNull(processConfig))
                || processConfig.getLong("formTemplateId") != null)) {
            result.add(processConfig);
        }
        return result;
    }

    private List<JSONObject> resolveFrozenBindingArray(JSONObject processConfig, String key) {
        JSONArray bindings = processConfig.getJSONArray(key);
        if (bindings == null || bindings.isEmpty()) {
            return List.of();
        }
        List<JSONObject> result = new ArrayList<>();
        for (Object value : bindings) {
            if (!(value instanceof JSONObject binding)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            result.add(binding);
        }
        return result;
    }

    private String resolveFrozenReportIdOrNull(JSONObject reportConfig) {
        if (reportConfig == null) {
            return null;
        }
        return StrUtil.blankToDefault(reportConfig.getString("batchRecordReportId"),
                reportConfig.getString("reportId"));
    }

    private BatchTaskConfig toFrozenBatchTaskConfig(
            MesProEdhrBatchExecutionDO batch,
            FrozenBatchUseConfig config,
            Map<Long, MesProProcessDO> processMap,
            Map<String, MesProBatchRecordReportDO> reportMap,
            Map<Long, Long> predecessorMap) {
        JSONObject processConfig = config.processConfig();
        JSONObject node = config.node();
        Long routeProcessId = node.getLong("routeProcessId");
        Integer sort = node.getInteger("sort");
        Long processId = node.getLong("processId");
        if (routeProcessId == null || sort == null || processId == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .id(routeProcessId)
                .routeId(batch.getRouteId())
                .processId(processId)
                .sort(sort)
                .keyFlag(node.getBoolean("keyFlag"))
                .checkFlag(node.getBoolean("checkFlag"))
                .build();
        MesProProcessDO process = processMap.get(processId);
        if (process == null) {
            process = MesProProcessDO.builder()
                    .id(processId)
                    .code(StrUtil.blankToDefault(node.getString("processCode"), processConfig.getString("processCode")))
                    .name(StrUtil.blankToDefault(node.getString("processName"), processConfig.getString("processName")))
                    .build();
        }
        MesProRouteFlowProcessBatchRecordDO batchRecord = toFrozenBatchRecordDO(
                batch, routeProcess, processConfig, config.reportConfig(), config.reportId());
        if (isDynamicRouteFormBinding(batchRecord)) {
            validateDynamicRouteFormBinding(batchRecord);
            return new BatchTaskConfig(routeProcess, process, batchRecord, null,
                    resolveBatchExecutionMode(processConfig.getString("executionMode")),
                    predecessorMap.get(routeProcessId), null, null, null);
        }
        validateRouteFormBinding(batchRecord);
        ResolvedRouteFormBinding resolvedBinding = resolveFrozenRouteFormBinding(batchRecord, reportMap);
        return new BatchTaskConfig(routeProcess, process, resolvedBinding.record(), resolvedBinding.report(),
                resolveBatchExecutionMode(processConfig.getString("executionMode")),
                predecessorMap.get(routeProcessId), null, null, null);
    }

    private MesProRouteFlowProcessBatchRecordDO toFrozenBatchRecordDO(
            MesProEdhrBatchExecutionDO batch,
            MesProRouteProcessDO routeProcess,
            JSONObject processConfig,
            JSONObject bindingConfig,
            String reportId) {
        String formSlotType = resolveRouteFormSlotType(bindingConfig.getString("formSlotType"));
        String ownerRoleKey = normalizeRouteOwnerRoleKey(bindingConfig.getString("ownerRoleKey"), formSlotType);
        String recordCategory = normalizeRouteRecordCategory(bindingConfig.getString("recordCategory"), formSlotType,
                bindingConfig.getString("ownerRoleKey"));
        String validationProfile = normalizeRouteValidationProfile(bindingConfig.getString("validationProfile"),
                recordCategory);
        Boolean recordbookEnabled = resolveRouteRecordbookEnabled(bindingConfig.getBoolean("recordbookEnabled"),
                recordCategory);
        String requiredPolicy = normalizeRouteRequiredPolicy(bindingConfig.getString("requiredPolicy"));
        String archiveVisibility = normalizeRouteArchiveVisibility(bindingConfig.getString("archiveVisibility"));
        return MesProRouteFlowProcessBatchRecordDO.builder()
                .id(bindingConfig.getLong("routeBindingId"))
                .routeId(batch.getRouteId())
                .routeProcessId(routeProcess.getId())
                .useType(MesProRouteFlowConfigTypeEnum.BATCH.getType())
                .batchRecordReportId(reportId)
                .batchRecordDefinitionId(bindingConfig.getLong("batchRecordDefinitionId"))
                .batchRecordVersionId(bindingConfig.getLong("batchRecordVersionId"))
                .formSlotType(formSlotType)
                .formBindingKey(bindingConfig.getString("formBindingKey"))
                .formTemplateId(bindingConfig.getLong("formTemplateId"))
                .formTemplateNameSnapshot(bindingConfig.getString("formTemplateName"))
                .lastPublishedTemplateVersionId(bindingConfig.getLong("lastPublishedTemplateVersionId"))
                .lastPublishedTemplateVersionNo(bindingConfig.getString("lastPublishedTemplateVersionNo"))
                .instanceScope(resolveInstanceScope(bindingConfig.getString("instanceScope")))
                .sharedFormKey(StrUtil.blankToDefault(StrUtil.trim(bindingConfig.getString("sharedFormKey")), null))
                .fillableScopeJson(StrUtil.blankToDefault(StrUtil.trim(bindingConfig.getString("fillableScopeJson")), null))
                .recordCategory(recordCategory)
                .validationProfile(validationProfile)
                .recordbookEnabled(resolveFrozenRecordbookEnabled(bindingConfig.getBoolean("recordbookEnabled"), recordCategory))
                .permissionScopeId(bindingConfig.getLong("permissionScopeId"))
                .recordCategorySnapshotHash(bindingConfig.getString("recordCategorySnapshotHash"))
                .requiredPolicy(requiredPolicy)
                .requiredConditionJson(bindingConfig.getString("requiredConditionJson"))
                .ownerRoleKey(ownerRoleKey)
                .archiveVisibility(archiveVisibility)
                .slotConfigSnapshotHash(bindingConfig.getString("slotConfigSnapshotHash"))
                .candidateSourceType(bindingConfig.getString("candidateSourceType"))
                .candidateSourceIds(toFrozenCandidateSourceIds(bindingConfig.get("candidateSourceIds")))
                .candidateSourceNames(toFrozenCandidateSourceNames(bindingConfig.get("candidateSourceNames")))
                .reportSort(bindingConfig.getInteger("reportSort") == null ? 1 : bindingConfig.getInteger("reportSort"))
                .remark(StrUtil.blankToDefault(bindingConfig.getString("remark"), processConfig.getString("remark")))
                .build();
    }

    private String toFrozenCandidateSourceIds(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        List<?> values;
        if (rawValue instanceof JSONArray array) {
            values = array;
        } else if (rawValue instanceof List<?> list) {
            values = list;
        } else {
            String text = StrUtil.trim(String.valueOf(rawValue));
            if (StrUtil.isBlank(text)) {
                return null;
            }
            if (!text.startsWith("[")) {
                return text;
            }
            values = JSON.parseArray(text);
        }
        String joined = values.stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .map(StrUtil::trim)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.joining(","));
        return StrUtil.blankToDefault(joined, null);
    }

    private String toFrozenCandidateSourceNames(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        if (rawValue instanceof JSONArray || rawValue instanceof List<?>) {
            return JSON.toJSONString(rawValue);
        }
        String text = StrUtil.trim(String.valueOf(rawValue));
        return StrUtil.blankToDefault(text, null);
    }

    private Map<Long, Long> resolveCurrentRouteProcessIdBySnapshot(
            Long routeId,
            Map<Long, MesProRouteProcessDO> currentRouteProcessMap,
            List<MesProRouteFlowProcessConfigDO> processConfigs) {
        Map<Long, Long> result = new LinkedHashMap<>();
        for (MesProRouteFlowProcessConfigDO config : processConfigs) {
            Long snapshotRouteProcessId = config.getRouteProcessId();
            if (snapshotRouteProcessId == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            MesProRouteProcessDO frozenRouteProcess = currentRouteProcessMap.get(snapshotRouteProcessId);
            if (frozenRouteProcess == null) {
                frozenRouteProcess =
                        routeProcessService.resolveFrozenRouteProcess(snapshotRouteProcessId, routeId, null);
                if (frozenRouteProcess != null && frozenRouteProcess.getId() != null) {
                    currentRouteProcessMap.putIfAbsent(frozenRouteProcess.getId(), frozenRouteProcess);
                }
            }
            if (frozenRouteProcess == null
                    || frozenRouteProcess.getId() == null
                    || !Objects.equals(routeId, frozenRouteProcess.getRouteId())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            Long previous = result.putIfAbsent(snapshotRouteProcessId, frozenRouteProcess.getId());
            if (previous != null && !Objects.equals(previous, frozenRouteProcess.getId())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
        }
        return result;
    }

    private Map<Long, MesProRouteFlowProcessConfigDO> buildCurrentRouteProcessConfigMap(
            List<MesProRouteFlowProcessConfigDO> processConfigs,
            Map<Long, Long> currentRouteProcessIdBySnapshot) {
        Map<Long, MesProRouteFlowProcessConfigDO> result = new LinkedHashMap<>();
        for (MesProRouteFlowProcessConfigDO config : processConfigs) {
            Long currentRouteProcessId = currentRouteProcessIdBySnapshot.get(config.getRouteProcessId());
            if (currentRouteProcessId == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            MesProRouteFlowProcessConfigDO previous = result.putIfAbsent(currentRouteProcessId, config);
            if (previous != null && !Objects.equals(previous.getId(), config.getId())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
        }
        return result;
    }

    private void validateRouteFormBinding(MesProRouteFlowProcessBatchRecordDO record) {
        if (record == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        String formSlotType = normalizeFormSlotType(record.getFormSlotType());
        String ownerRoleKey = normalizeRouteOwnerRoleKey(record.getOwnerRoleKey(), formSlotType);
        String recordCategory = normalizeRouteRecordCategory(record.getRecordCategory(), formSlotType,
                record.getOwnerRoleKey());
        String validationProfile = normalizeRouteValidationProfile(record.getValidationProfile(), recordCategory);
        String requiredPolicy = normalizeRouteRequiredPolicy(record.getRequiredPolicy());
        String archiveVisibility = normalizeRouteArchiveVisibility(record.getArchiveVisibility());
        if (StrUtil.isBlank(record.getBatchRecordReportId())
                || record.getReportSort() == null || record.getReportSort() <= 0
                || !ROUTE_FORM_SLOT_TYPES.contains(formSlotType)
                || StrUtil.isBlank(recordCategory) || !ROUTE_RECORD_CATEGORIES.contains(recordCategory)
                || StrUtil.isBlank(validationProfile) || !ROUTE_VALIDATION_PROFILES.contains(validationProfile)
                || StrUtil.isBlank(requiredPolicy) || !ROUTE_REQUIRED_POLICIES.contains(requiredPolicy)
                || StrUtil.isBlank(ownerRoleKey)
                || StrUtil.isBlank(archiveVisibility) || !ROUTE_ARCHIVE_VISIBILITIES.contains(archiveVisibility)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        record.setFormSlotType(formSlotType)
                .setOwnerRoleKey(ownerRoleKey)
                .setRecordCategory(recordCategory)
                .setValidationProfile(validationProfile)
                .setRequiredPolicy(requiredPolicy)
                .setArchiveVisibility(archiveVisibility)
                .setInstanceScope(resolveInstanceScope(record.getInstanceScope()));
        if (INSTANCE_SCOPE_BATCH_SHARED.equals(record.getInstanceScope())) {
            if (StrUtil.isBlank(record.getSharedFormKey()) || StrUtil.isBlank(record.getFillableScopeJson())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            validateFillableScopeJson(record.getFillableScopeJson());
        }
    }

    private void validateDynamicRouteFormBinding(MesProRouteFlowProcessBatchRecordDO record) {
        if (record == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        String formSlotType = resolveRouteFormSlotType(record.getFormSlotType());
        String ownerRoleKey = normalizeRouteOwnerRoleKey(record.getOwnerRoleKey(), formSlotType);
        String recordCategory = normalizeRouteRecordCategory(record.getRecordCategory(), formSlotType,
                record.getOwnerRoleKey());
        String validationProfile = normalizeRouteValidationProfile(record.getValidationProfile(), recordCategory);
        String requiredPolicy = normalizeRouteRequiredPolicy(record.getRequiredPolicy());
        String archiveVisibility = normalizeRouteArchiveVisibility(record.getArchiveVisibility());
        if (record.getFormTemplateId() == null
                || StrUtil.isBlank(record.getFormBindingKey())
                || StrUtil.isBlank(record.getFormTemplateNameSnapshot())
                || record.getLastPublishedTemplateVersionId() == null
                || StrUtil.isBlank(record.getLastPublishedTemplateVersionNo())
                || record.getReportSort() == null || record.getReportSort() <= 0
                || StrUtil.isBlank(formSlotType) || !ROUTE_FORM_SLOT_TYPES.contains(formSlotType)
                || StrUtil.isBlank(recordCategory) || !ROUTE_RECORD_CATEGORIES.contains(recordCategory)
                || StrUtil.isBlank(validationProfile) || !ROUTE_VALIDATION_PROFILES.contains(validationProfile)
                || StrUtil.isBlank(requiredPolicy) || !ROUTE_REQUIRED_POLICIES.contains(requiredPolicy)
                || StrUtil.isBlank(ownerRoleKey)
                || StrUtil.isBlank(archiveVisibility) || !ROUTE_ARCHIVE_VISIBILITIES.contains(archiveVisibility)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        String instanceScope = resolveInstanceScope(record.getInstanceScope());
        if (INSTANCE_SCOPE_BATCH_SHARED.equals(instanceScope)) {
            if (StrUtil.isBlank(record.getSharedFormKey()) || StrUtil.isBlank(record.getFillableScopeJson())) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            validateFillableScopeJson(record.getFillableScopeJson());
        }
        record.setOwnerRoleKey(ownerRoleKey)
                .setRecordCategory(recordCategory)
                .setValidationProfile(validationProfile)
                .setRequiredPolicy(requiredPolicy)
                .setArchiveVisibility(archiveVisibility)
                .setInstanceScope(instanceScope);
    }

    private String normalizeRouteRecordCategory(String recordCategory, String formSlotType, String ownerRoleKey) {
        String category = StrUtil.trim(recordCategory);
        if (StrUtil.isBlank(category)
                || isExtraRouteFormSlot(formSlotType)
                && RECORD_CATEGORY_BATCH.equals(category)
                && (StrUtil.isBlank(ownerRoleKey) || OWNER_ROLE_PRODUCTION.equals(ownerRoleKey))) {
            return defaultRouteRecordCategory(formSlotType);
        }
        return category;
    }

    private String normalizeRouteValidationProfile(String validationProfile, String recordCategory) {
        String profile = StrUtil.trim(validationProfile);
        String expectedProfile = defaultRouteValidationProfile(recordCategory);
        if (StrUtil.isBlank(profile)
                || RECORD_CATEGORY_INTERNAL.equals(recordCategory) && VALIDATION_PROFILE_BATCH.equals(profile)) {
            return expectedProfile;
        }
        return profile;
    }

    private String normalizeRouteRequiredPolicy(String requiredPolicy) {
        return StrUtil.blankToDefault(StrUtil.trim(requiredPolicy), REQUIRED_POLICY_REQUIRED);
    }

    private String normalizeRouteOwnerRoleKey(String ownerRoleKey, String formSlotType) {
        String roleKey = StrUtil.trim(ownerRoleKey);
        if (StrUtil.isBlank(roleKey)
                || isExtraRouteFormSlot(formSlotType) && OWNER_ROLE_PRODUCTION.equals(roleKey)) {
            return defaultRouteOwnerRoleKey(formSlotType);
        }
        return roleKey;
    }

    private String normalizeRouteArchiveVisibility(String archiveVisibility) {
        return StrUtil.blankToDefault(StrUtil.trim(archiveVisibility), ARCHIVE_VISIBILITY_FINAL_DHR);
    }

    private String resolveRouteFormSlotType(String formSlotType) {
        String trimmed = StrUtil.trim(formSlotType);
        if (StrUtil.isBlank(trimmed) || !ROUTE_FORM_SLOT_TYPES.contains(trimmed)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return trimmed;
    }

    private Boolean resolveRouteRecordbookEnabled(Boolean recordbookEnabled, String recordCategory) {
        if (RECORD_CATEGORY_INTERNAL.equals(StrUtil.trim(recordCategory))) {
            return Boolean.FALSE;
        }
        return recordbookEnabled == null ? Boolean.TRUE : recordbookEnabled;
    }

    private ResolvedBatchRecordReport resolveTaskBatchRecordReport(MesProRouteFlowProcessBatchRecordDO batchRecord,
                                                                   MesProBatchRecordReportDO report) {
        if (batchRecord == null || StrUtil.isBlank(batchRecord.getBatchRecordReportId())) {
            return new ResolvedBatchRecordReport(report, report == null ? null : report.getReportId(),
                    report == null ? null : report.getBatchRecordDefinitionId(),
                    report == null ? null : report.getBatchRecordVersionId());
        }
        MesProBatchRecordReportDO boundReport = report == null
                ? reportMapper.selectByReportId(StrUtil.trim(batchRecord.getBatchRecordReportId()))
                : report;
        if (boundReport == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        Long definitionId = batchRecord.getBatchRecordDefinitionId();
        Long versionId = batchRecord.getBatchRecordVersionId();
        if (definitionId == null || versionId == null
                || !Objects.equals(definitionId, boundReport.getBatchRecordDefinitionId())
                || !Objects.equals(versionId, boundReport.getBatchRecordVersionId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return new ResolvedBatchRecordReport(boundReport, boundReport.getReportId(), definitionId, versionId);
    }

    private String resolveTaskBatchRecordReportName(MesProRouteFlowProcessBatchRecordDO batchRecord,
                                                    MesProBatchRecordReportDO report) {
        String reportName = report == null ? null : report.getReportName();
        return StrUtil.blankToDefault(StrUtil.trim(reportName), batchRecord.getFormTemplateNameSnapshot());
    }

    private Long resolveTaskValue(Long preferredValue, Long secondaryValue) {
        return preferredValue == null ? secondaryValue : preferredValue;
    }

    private String defaultRouteRecordCategory(String formSlotType) {
        return isExtraRouteFormSlot(formSlotType) ? RECORD_CATEGORY_INTERNAL : RECORD_CATEGORY_BATCH;
    }

    private String defaultRouteValidationProfile(String recordCategory) {
        return RECORD_CATEGORY_INTERNAL.equals(recordCategory) ? VALIDATION_PROFILE_INTERNAL : VALIDATION_PROFILE_BATCH;
    }

    private Boolean resolveFrozenRecordbookEnabled(Boolean recordbookEnabled, String recordCategory) {
        if (RECORD_CATEGORY_INTERNAL.equals(recordCategory)) {
            return Boolean.FALSE;
        }
        return recordbookEnabled == null ? Boolean.TRUE : recordbookEnabled;
    }

    private String defaultRouteOwnerRoleKey(String formSlotType) {
        if (SLOT_TYPE_PROCESS_INSPECTION.equals(formSlotType)) {
            return OWNER_ROLE_QUALITY;
        }
        if (SLOT_TYPE_PARAMETER_RECORD.equals(formSlotType)) {
            return OWNER_ROLE_EQUIPMENT;
        }
        return OWNER_ROLE_PRODUCTION;
    }

    private boolean isExtraRouteFormSlot(String formSlotType) {
        return !FORM_SLOT_MAIN.equals(formSlotType);
    }

    private String resolveInstanceScope(String instanceScope) {
        String scope = StrUtil.blankToDefault(StrUtil.trim(instanceScope), INSTANCE_SCOPE_PROCESS);
        if (!ROUTE_INSTANCE_SCOPES.contains(scope)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return scope;
    }

    private boolean isBatchSharedTask(MesProEdhrBatchExecutionTaskDO task) {
        return task != null && INSTANCE_SCOPE_BATCH_SHARED.equals(resolveInstanceScope(task.getInstanceScope()));
    }

    private void validateFillableScopeJson(String fillableScopeJson) {
        try {
            Object parsed = JSON.parse(fillableScopeJson);
            if (!JSON.toJSONString(parsed).contains("\"sourceTableIndex\"")) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
        } catch (RuntimeException ex) {
            if (ex instanceof cn.iocoder.yudao.framework.common.exception.ServiceException) {
                throw ex;
            }
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
    }

    private Map<Long, Long> buildRouteProcessPredecessorMap(
            Long routeId, List<MesProRouteProcessDO> routeProcesses) {
        Set<Long> routeProcessIds = routeProcesses.stream()
                .map(MesProRouteProcessDO::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return toSinglePredecessorMap(buildRouteProcessPredecessorSetMap(routeId, routeProcessIds));
    }

    private Map<Long, Set<Long>> buildRouteProcessPredecessorSetMap(Long routeId, Set<Long> routeProcessIds) {
        Map<Long, Set<Long>> outgoingMap = new LinkedHashMap<>();
        Map<Long, Set<Long>> incomingMap = new LinkedHashMap<>();
        routeProcessIds.forEach(id -> {
            outgoingMap.put(id, new LinkedHashSet<>());
            incomingMap.put(id, new LinkedHashSet<>());
        });
        Set<String> seenEdges = new LinkedHashSet<>();
        for (MesProRouteProcessFlowEdgeDO edge : routeProcessFlowEdgeMapper.selectListByRouteId(routeId)) {
            Long sourceRouteProcessId = edge.getSourceRouteProcessId();
            Long targetRouteProcessId = edge.getTargetRouteProcessId();
            boolean sourceIncluded = routeProcessIds.contains(sourceRouteProcessId);
            boolean targetIncluded = routeProcessIds.contains(targetRouteProcessId);
            if (!sourceIncluded || !targetIncluded) {
                continue;
            }
            if (Objects.equals(sourceRouteProcessId, targetRouteProcessId)
                    || !seenEdges.add(sourceRouteProcessId + "->" + targetRouteProcessId)) {
                throw exception(PRO_ROUTE_PROCESS_FLOW_INVALID);
            }
            outgoingMap.get(sourceRouteProcessId).add(targetRouteProcessId);
            incomingMap.get(targetRouteProcessId).add(sourceRouteProcessId);
        }
        validateRouteProcessFlow(routeProcessIds, outgoingMap, incomingMap, false);
        return incomingMap;
    }

    private Map<Long, Long> toSinglePredecessorMap(Map<Long, Set<Long>> predecessorSetMap) {
        Map<Long, Long> predecessorMap = new LinkedHashMap<>();
        predecessorSetMap.forEach((routeProcessId, predecessorIds) -> {
            if (predecessorIds.size() == 1) {
                predecessorMap.put(routeProcessId, predecessorIds.iterator().next());
            }
        });
        return predecessorMap;
    }

    private void validateRouteProcessFlow(Set<Long> routeProcessIds,
                                          Map<Long, Set<Long>> outgoingMap,
                                          Map<Long, Set<Long>> incomingMap,
                                          boolean frozenSnapshot) {
        boolean hasIsolatedRouteProcess = routeProcessIds.size() > 1 && routeProcessIds.stream()
                .anyMatch(id -> incomingMap.get(id).isEmpty() && outgoingMap.get(id).isEmpty());
        if (hasIsolatedRouteProcess || hasRouteProcessCycle(routeProcessIds, outgoingMap)) {
            throwInvalidRouteProcessFlow(frozenSnapshot);
        }
        Set<Long> rootRouteProcessIds = routeProcessIds.stream()
                .filter(id -> incomingMap.get(id).isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (rootRouteProcessIds.isEmpty()) {
            throwInvalidRouteProcessFlow(frozenSnapshot);
        }
        Set<Long> reachableRouteProcessIds = new LinkedHashSet<>();
        rootRouteProcessIds.forEach(rootRouteProcessId ->
                reachableRouteProcessIds.addAll(reachableRouteProcessIds(rootRouteProcessId, outgoingMap)));
        if (reachableRouteProcessIds.size() != routeProcessIds.size()) {
            throwInvalidRouteProcessFlow(frozenSnapshot);
        }
    }

    private void throwInvalidRouteProcessFlow(boolean frozenSnapshot) {
        if (frozenSnapshot) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        throw exception(PRO_ROUTE_PROCESS_FLOW_INVALID);
    }

    private boolean hasRouteProcessCycle(Set<Long> routeProcessIds, Map<Long, Set<Long>> outgoingMap) {
        Set<Long> visiting = new LinkedHashSet<>();
        Set<Long> visited = new LinkedHashSet<>();
        for (Long routeProcessId : routeProcessIds) {
            if (hasRouteProcessCycle(routeProcessId, outgoingMap, visiting, visited)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRouteProcessCycle(Long routeProcessId, Map<Long, Set<Long>> outgoingMap,
                                         Set<Long> visiting, Set<Long> visited) {
        if (visited.contains(routeProcessId)) {
            return false;
        }
        if (!visiting.add(routeProcessId)) {
            return true;
        }
        for (Long targetRouteProcessId : outgoingMap.getOrDefault(routeProcessId, Set.of())) {
            if (hasRouteProcessCycle(targetRouteProcessId, outgoingMap, visiting, visited)) {
                return true;
            }
        }
        visiting.remove(routeProcessId);
        visited.add(routeProcessId);
        return false;
    }

    private Set<Long> reachableRouteProcessIds(Long rootRouteProcessId, Map<Long, Set<Long>> outgoingMap) {
        Set<Long> visited = new LinkedHashSet<>();
        Queue<Long> queue = new ArrayDeque<>();
        visited.add(rootRouteProcessId);
        queue.add(rootRouteProcessId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            for (Long target : outgoingMap.getOrDefault(current, Set.of())) {
                if (visited.add(target)) {
                    queue.add(target);
                }
            }
        }
        return visited;
    }

    private boolean hasBatchFlowConfigContext(Long routeId, String batchUseType) {
        MesProRouteFlowConfigDO flowConfig = routeFlowConfigMapper.selectByRouteIdAndUseType(routeId, batchUseType);
        return flowConfig == null || MesProRouteFlowContextMatcher.isFlowContext(flowConfig, routeId, batchUseType);
    }

    private boolean isOwnedByEnabledProcessConfig(
            MesProRouteFlowProcessBatchRecordDO record,
            Map<Long, MesProRouteFlowProcessConfigDO> enabledConfigMap,
            String batchUseType) {
        return record != null && isOwnedByProcessConfig(
                record, enabledConfigMap.get(record.getRouteFlowProcessConfigId()), batchUseType);
    }

    private boolean isOwnedByProcessConfig(MesProRouteFlowProcessBatchRecordDO record,
                                           MesProRouteFlowProcessConfigDO processConfig,
                                           String batchUseType) {
        return record != null && processConfig != null
                && Objects.equals(batchUseType, record.getUseType())
                && Objects.equals(batchUseType, processConfig.getUseType())
                && Objects.equals(record.getRouteFlowProcessConfigId(), processConfig.getId())
                && Objects.equals(record.getRouteId(), processConfig.getRouteId())
                && Objects.equals(record.getRouteProcessId(), processConfig.getRouteProcessId());
    }

    private String resolveBatchExecutionMode(String executionMode) {
        String normalized = StrUtil.trim(executionMode);
        if (Objects.equals(EXECUTION_MODE_SEQUENTIAL, normalized)) {
            return EXECUTION_MODE_SEQUENTIAL;
        }
        if (Objects.equals(EXECUTION_MODE_PARALLEL, normalized)) {
            return EXECUTION_MODE_PARALLEL;
        }
        throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
    }

    private void syncBatchStatus(MesProEdhrBatchExecutionDO batch) {
        List<MesProEdhrBatchExecutionTaskDO> tasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        int approved = 0;
        int blocked = 0;
        int requiredTotal = 0;
        boolean anyStarted = false;
        boolean anyReworkRequired = false;
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            boolean requiredTask = isCurrentlyRequired(task);
            if (requiredTask) {
                requiredTotal++;
            }
            if (!Objects.equals(task.getStatus(), TASK_STATUS_SKIPPED) && task.getExecutionId() != null) {
                MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
                if (execution != null) {
                    task.setStatus(mapExecutionStatus(execution));
                    if (Objects.equals(task.getStatus(), TASK_STATUS_SUBMITTED)) {
                        task.setSubmittedAt(execution.getSubmittedAt());
                    }
                    if (Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)) {
                        task.setApprovedAt(execution.getApprovedAt());
                    }
                    batchTaskMapper.updateById(task);
                }
            }
            if (requiredTask && isTaskApproved(task)) {
                approved++;
            }
            if (requiredTask && Objects.equals(task.getStatus(), TASK_STATUS_BLOCKED)) {
                blocked++;
            }
            if (requiredTask && !Objects.equals(task.getStatus(), TASK_STATUS_WAITING)) {
                anyStarted = true;
            }
            if (requiredTask && Objects.equals(task.getStatus(), TASK_STATUS_REWORK_REQUIRED)) {
                anyReworkRequired = true;
            }
        }
        int status = blocked > 0 ? BATCH_STATUS_IN_PROGRESS
                : anyReworkRequired ? BATCH_STATUS_REWORK_REQUIRED
                : approved == requiredTotal && requiredTotal > 0 ? BATCH_STATUS_READY_TO_CLOSE
                : anyStarted ? BATCH_STATUS_IN_PROGRESS : BATCH_STATUS_CREATED;
        if (Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_FROZEN)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            status = batch.getStatus();
        }
        batch.setTaskTotal(requiredTotal)
                .setTaskApprovedCount(approved)
                .setBlockedCount(blocked)
                .setStatus(status);
        batchExecutionMapper.updateById(batch);
    }

    private Map<Long, TaskGate> buildTaskGateMap(MesProEdhrBatchExecutionDO batch,
                                                 List<MesProEdhrBatchExecutionTaskDO> tasks) {
        Map<Long, TaskGate> result = new LinkedHashMap<>();
        Map<Long, Set<Long>> predecessorRouteProcessIdMap = buildTaskPredecessorRouteProcessIdMap(batch, tasks);
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            result.put(task.getId(), resolveTaskGate(task, tasks, predecessorRouteProcessIdMap));
        }
        return result;
    }

    private Map<Long, Set<Long>> buildTaskPredecessorRouteProcessIdMap(
            MesProEdhrBatchExecutionDO batch,
            List<MesProEdhrBatchExecutionTaskDO> tasks) {
        Set<Long> routeProcessIds = tasks.stream()
                .filter(this::isRouteForm)
                .map(MesProEdhrBatchExecutionTaskDO::getRouteProcessId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (routeProcessIds.isEmpty()) {
            return Collections.emptyMap();
        }
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        if (!isActiveBatch(batch)) {
            return buildPersistedTaskPredecessorRouteProcessIdMap(tasks);
        }
        if (batch.getRouteVersionId() != null) {
            JSONObject snapshot = parseFrozenRouteSnapshot(batch.getRouteSnapshotJson());
            JSONObject configSnapshots = requireFrozenObject(snapshot, "configSnapshots");
            JSONObject flowGraph = requireFrozenObject(configSnapshots, "flowGraph");
            Map<Long, JSONObject> nodeByRouteProcessId = new LinkedHashMap<>();
            Map<Integer, JSONObject> nodeBySort = new LinkedHashMap<>();
            for (JSONObject node : requireFrozenObjectArray(flowGraph, "nodes")) {
                Long routeProcessId = node.getLong("routeProcessId");
                Integer sort = node.getInteger("sort");
                if (routeProcessId != null) {
                    nodeByRouteProcessId.put(routeProcessId, node);
                }
                if (sort != null) {
                    nodeBySort.put(sort, node);
                }
            }
            if (!nodeByRouteProcessId.keySet().containsAll(routeProcessIds)) {
                if (hasCurrentBatchProcessConfigForRouteProcessIds(batch.getRouteId(), routeProcessIds)) {
                    return buildRouteProcessPredecessorSetMap(batch.getRouteId(), routeProcessIds);
                }
                throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
            }
            return buildFrozenRouteProcessPredecessorSetMap(
                    flowGraph, nodeByRouteProcessId, nodeBySort, routeProcessIds);
        }
        if (batch.getRouteId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_DEFAULT_REPORT_REQUIRED);
        }
        return buildRouteProcessPredecessorSetMap(batch.getRouteId(), routeProcessIds);
    }

    private Map<Long, Set<Long>> buildPersistedTaskPredecessorRouteProcessIdMap(
            List<MesProEdhrBatchExecutionTaskDO> tasks) {
        Map<Long, Set<Long>> result = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (!isRouteForm(task) || task.getRouteProcessId() == null) {
                continue;
            }
            Set<Long> predecessors = result.computeIfAbsent(task.getRouteProcessId(),
                    ignored -> new LinkedHashSet<>());
            if (task.getPredecessorRouteProcessId() != null) {
                predecessors.add(task.getPredecessorRouteProcessId());
            }
        }
        return result;
    }

    private boolean hasCurrentBatchProcessConfigForRouteProcessIds(Long routeId, Set<Long> routeProcessIds) {
        if (routeId == null || routeProcessIds == null || routeProcessIds.isEmpty()) {
            return false;
        }
        Set<Long> currentConfigRouteProcessIds = routeFlowProcessConfigMapper
                .selectListByRouteIdAndUseType(routeId, MesProRouteFlowConfigTypeEnum.BATCH.getType()).stream()
                .map(MesProRouteFlowProcessConfigDO::getRouteProcessId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return currentConfigRouteProcessIds.containsAll(routeProcessIds);
    }

    private TaskGate resolveTaskGate(MesProEdhrBatchExecutionTaskDO task,
                                     List<MesProEdhrBatchExecutionTaskDO> allTasks) {
        Map<Long, Set<Long>> predecessorRouteProcessIdMap = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO candidate : allTasks) {
            if (!isRouteForm(candidate) || candidate.getRouteProcessId() == null) {
                continue;
            }
            Set<Long> predecessors = predecessorRouteProcessIdMap.computeIfAbsent(
                    candidate.getRouteProcessId(), ignored -> new LinkedHashSet<>());
            if (candidate.getPredecessorRouteProcessId() != null) {
                predecessors.add(candidate.getPredecessorRouteProcessId());
            }
        }
        return resolveTaskGate(task, allTasks, predecessorRouteProcessIdMap);
    }

    private TaskGate resolveTaskGate(MesProEdhrBatchExecutionTaskDO task,
                                     List<MesProEdhrBatchExecutionTaskDO> allTasks,
                                     Map<Long, Set<Long>> predecessorRouteProcessIdMap) {
        if (Objects.equals(task.getStatus(), TASK_STATUS_BLOCKED)
                || (!isCurrentlyRequired(task) && !isOptionalRouteFormTask(task))
                || (isRouteForm(task) && StrUtil.isBlank(task.getBatchRecordReportId())
                && !hasFormCenterRouteContext(task))) {
            return new TaskGate(false, StrUtil.blankToDefault(task.getBlockerMessage(), "批记录任务被阻塞"));
        }
        boolean previousProcessesApproved;
        if (isRouteForm(task)) {
            Set<Long> predecessorRouteProcessIds = predecessorRouteProcessIdMap.get(task.getRouteProcessId());
            if (task.getRouteProcessId() == null || predecessorRouteProcessIds == null) {
                return new TaskGate(false, "工序缺少直接前置关系快照");
            }
            if (Objects.equals(EXECUTION_MODE_SEQUENTIAL, task.getExecutionMode())
                    && !isOptionalRouteFormTask(task)
                    && !isDynamicRouteFormTask(task)) {
                List<MesProEdhrBatchExecutionTaskDO> previousSameProcessTasks = allTasks.stream()
                        .filter(candidate -> Objects.equals(candidate.getRouteProcessId(), task.getRouteProcessId()))
                        .filter(candidate -> !Objects.equals(candidate.getId(), task.getId()))
                        .filter(this::isCurrentlyRequired)
                        .filter(this::isRouteForm)
                        .filter(candidate -> compareBatchRecordOrder(candidate, task) < 0)
                        .toList();
                if (previousSameProcessTasks.stream().anyMatch(candidate -> !isTaskApproved(candidate))) {
                    return new TaskGate(false, "前一张批记录未填写完成");
                }
            }
            if (predecessorRouteProcessIds.isEmpty()) {
                previousProcessesApproved = true;
            } else {
                previousProcessesApproved = predecessorRouteProcessIds.stream()
                        .allMatch(predecessorRouteProcessId -> isPredecessorRouteProcessApproved(
                                predecessorRouteProcessId, allTasks));
            }
        } else {
            previousProcessesApproved = allTasks.stream()
                    .filter(this::isRouteForm)
                    .filter(this::isCurrentlyRequired)
                    .filter(candidate -> isRouteFormBeforeOrAtSpecialNode(candidate, task))
                    .allMatch(this::isTaskApproved);
        }
        if (!previousProcessesApproved) {
            return new TaskGate(false, isRouteForm(task)
                    ? "直接前置工序批记录未全部填写完成"
                    : "请先完成全部必需工序记录");
        }
        return new TaskGate(true, null);
    }

    private boolean isPredecessorRouteProcessApproved(Long predecessorRouteProcessId,
                                                      List<MesProEdhrBatchExecutionTaskDO> allTasks) {
        List<MesProEdhrBatchExecutionTaskDO> predecessorTasks = allTasks.stream()
                .filter(candidate -> Objects.equals(candidate.getRouteProcessId(), predecessorRouteProcessId))
                .filter(this::isCurrentlyRequired)
                .filter(this::isRouteForm)
                .toList();
        return allTasks.stream().anyMatch(candidate -> Objects.equals(candidate.getRouteProcessId(), predecessorRouteProcessId)
                && isRouteForm(candidate)) && predecessorTasks.stream().allMatch(this::isTaskApproved);
    }

    private boolean isRouteFormBeforeOrAtSpecialNode(MesProEdhrBatchExecutionTaskDO routeFormTask,
                                                     MesProEdhrBatchExecutionTaskDO specialTask) {
        Integer specialSort = specialTask.getRouteProcessSort();
        if (specialSort == null) {
            return true;
        }
        Integer routeSort = routeFormTask.getRouteProcessSort();
        return routeSort == null || routeSort <= specialSort;
    }

    private boolean isTaskApproved(MesProEdhrBatchExecutionTaskDO task) {
        if (Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)) {
            return true;
        }
        if (!Objects.equals(task.getStatus(), TASK_STATUS_SKIPPED)) {
            return false;
        }
        return !"SKIPPABLE_CONTROLLED".equals(task.getRequiredPolicy())
                || (task.getSkippedBy() != null && task.getSkippedAt() != null);
    }

    private boolean isRouteForm(MesProEdhrBatchExecutionTaskDO task) {
        return NODE_TYPE_ROUTE_FORM.equals(resolveNodeType(task));
    }

    private boolean isSpecialNode(MesProEdhrBatchExecutionTaskDO task) {
        return !isRouteForm(task);
    }

    private String resolveNodeType(MesProEdhrBatchExecutionTaskDO task) {
        if (StrUtil.isNotBlank(task.getNodeType())) {
            return task.getNodeType();
        }
        return StrUtil.isBlank(task.getBatchRecordReportId()) ? task.getProcessCode() : NODE_TYPE_ROUTE_FORM;
    }

    private int compareRouteProcessOrder(MesProEdhrBatchExecutionTaskDO left,
                                         MesProEdhrBatchExecutionTaskDO right) {
        int sortCompare = Integer.compare(safeSort(left.getRouteProcessSort()), safeSort(right.getRouteProcessSort()));
        if (sortCompare != 0) {
            return sortCompare;
        }
        return Long.compare(left.getRouteProcessId() == null ? Long.MAX_VALUE : left.getRouteProcessId(),
                right.getRouteProcessId() == null ? Long.MAX_VALUE : right.getRouteProcessId());
    }

    private int compareBatchRecordOrder(MesProEdhrBatchExecutionTaskDO left,
                                        MesProEdhrBatchExecutionTaskDO right) {
        int sortCompare = Integer.compare(safeSort(left.getBatchRecordSort()), safeSort(right.getBatchRecordSort()));
        if (sortCompare != 0) {
            return sortCompare;
        }
        return Long.compare(left.getId() == null ? Long.MAX_VALUE : left.getId(),
                right.getId() == null ? Long.MAX_VALUE : right.getId());
    }

    private int safeSort(Integer sort) {
        return sort == null ? Integer.MAX_VALUE : sort;
    }

    private List<String> collectCloseBlockers(Long batchExecutionId) {
        List<String> blockers = new ArrayList<>();
        List<MesProEdhrRecordChangeEventDO> openChangeEvents = recordChangeEventMapper.selectList(
                new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProEdhrRecordChangeEventDO>()
                        .eq(MesProEdhrRecordChangeEventDO::getBatchExecutionId, batchExecutionId)
                        .in(MesProEdhrRecordChangeEventDO::getChangeStatus, OPEN_RECORD_CHANGE_STATUSES)
                        .orderByAsc(MesProEdhrRecordChangeEventDO::getId));
        for (MesProEdhrRecordChangeEventDO changeEvent : openChangeEvents) {
            blockers.add("存在待处理EDHR变更事件: " + changeEvent.getChangeType()
                    + "/" + changeEvent.getChangeStatus()
                    + "/" + changeEvent.getChangeCode());
        }
        List<MesProEdhrBatchExecutionTaskDO> tasks = batchTaskMapper.selectListByBatchExecutionId(batchExecutionId);
        if (tasks.isEmpty()) {
            blockers.add("批次没有工序任务");
            return blockers;
        }
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (!isCurrentlyRequired(task)) {
                continue;
            }
            if (Objects.equals(task.getStatus(), TASK_STATUS_BLOCKED)) {
                blockers.add(task.getProcessName() + ": " + task.getBlockerMessage());
                continue;
            }
            if (Objects.equals(task.getStatus(), TASK_STATUS_REWORK_REQUIRED)) {
                blockers.add(task.getProcessName() + ": 需返工修订");
                continue;
            }
            if (isSpecialNode(task)) {
                if (!isTaskApproved(task)) {
                    blockers.add(task.getProcessName() + ": 未完成或未跳过");
                }
                continue;
            }
            if (task.getExecutionId() == null) {
                blockers.add(task.getProcessName() + ": 未打开电子批记录");
                continue;
            }
            MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
            if (execution == null || !COMPLETED_FORM_EXECUTION_STATUSES.contains(execution.getStatus())
                    || !Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)) {
                blockers.add(task.getProcessName() + ": 未填写完成");
                continue;
            }
            if (StrUtil.isBlank(execution.getCellValuesHash()) || StrUtil.isBlank(execution.getFieldAuditHeadHash())
                    || !"VERIFIED".equals(execution.getDomainTraceStatus())) {
                blockers.add(task.getProcessName() + ": 审计链或主数据追溯未验证");
                continue;
            }
            Set<String> actions = executionSignatureMapper.selectListByExecutionId(task.getExecutionId()).stream()
                    .map(MesProBatchRecordExecutionSignatureDO::getActionType)
                    .collect(Collectors.toSet());
            if (!actions.containsAll(REQUIRED_FORM_SIGNATURES)) {
                blockers.add(task.getProcessName() + ": 缺少提交签名");
            }
            List<MesProBatchRecordExecutionAttachmentDO> attachments =
                    attachmentMapper.selectListByExecutionId(task.getExecutionId());
            MesProBatchRecordAttachmentRuleSupport.collectMissingRequiredAttachments(
                            execution.getExecutionSnapshotJson(), attachments)
                    .forEach(blocker -> blockers.add(task.getProcessName() + ": " + blocker));
        }
        return blockers;
    }

    private int mapExecutionStatus(MesProBatchRecordExecutionDO execution) {
        if (execution == null || execution.getStatus() == null) {
            return TASK_STATUS_DRAFT;
        }
        if (Objects.equals(execution.getStatus(), 2)
                || (Objects.equals(execution.getStatus(), 0) && execution.getSourceRejectedExecutionId() != null)) {
            return TASK_STATUS_REWORK_REQUIRED;
        }
        return switch (execution.getStatus()) {
            case 1 -> TASK_STATUS_SUBMITTED;
            case 3 -> TASK_STATUS_APPROVED;
            case 4 -> TASK_STATUS_APPROVED;
            default -> TASK_STATUS_DRAFT;
        };
    }

    /** List callers use batch state and actions; task/form capabilities are detail-only. */
    private EdhrBatchExecutionRespVO toListResp(MesProEdhrBatchExecutionDO latest,
                                               MesProEdhrBatchSummaryReader.Facts facts,
                                               Long currentUserId, boolean goldenFingerActionBypass) {
        var releaseTransaction = facts.release();
        String mainStage = batchStageResolver.resolveMainStageCode(latest, releaseTransaction);
        var pendingVoidChange = facts.pendingVoid();
        boolean pendingVoid = pendingVoidChange != null;
        boolean nonconformanceFrozen = facts.frozen();
        boolean pendingReleaseApproval = isReleasePendingApproval(releaseTransaction);
        return new EdhrBatchExecutionRespVO()
                .setId(latest.getId())
                .setBatchExecutionCode(latest.getBatchExecutionCode())
                .setWorkOrderId(latest.getWorkOrderId())
                .setWorkOrderCode(latest.getWorkOrderCode())
                .setActiveOrderId(facts.activeOrderId())
                .setBatchCode(latest.getBatchCode())
                .setCreateTime(latest.getCreateTime())
                .setUpdateTime(latest.getUpdateTime())
                .setAttemptNo(latest.getAttemptNo())
                .setSourceRejectedBatchExecutionId(latest.getSourceRejectedBatchExecutionId())
                .setSupersededByBatchExecutionId(latest.getSupersededByBatchExecutionId())
                .setReexecutedByChangeEventId(latest.getReexecutedByChangeEventId())
                .setProductId(latest.getProductId())
                .setProductCode(latest.getProductCode())
                .setProductName(latest.getProductName())
                .setRouteId(latest.getRouteId())
                .setRouteVersionId(latest.getRouteVersionId())
                .setRouteVersionNo(latest.getRouteVersionNo())
                .setRouteCode(latest.getRouteCode())
                .setRouteName(latest.getRouteName())
                .setStatus(latest.getStatus())
                .setTaskTotal(latest.getTaskTotal())
                .setTaskApprovedCount(latest.getTaskApprovedCount())
                .setBlockedCount(latest.getBlockedCount())
                .setMainStage(mainStage)
                .setMainStageLabel(batchStageResolver.resolveMainStageDisplayLabel(mainStage))
                .setStageOwnerRole(batchStageResolver.resolveStageOwnerRole(mainStage))
                .setStageBlockers(batchStageResolver.resolveStageBlockers(latest, releaseTransaction))
                .setReleaseActionLocked(!goldenFingerActionBypass && pendingReleaseApproval)
                .setReleaseActionLockReason(!goldenFingerActionBypass && pendingReleaseApproval
                        ? PENDING_RELEASE_ACTION_LOCK_REASON : null)
                .setProductionActionLocked(!goldenFingerActionBypass && nonconformanceFrozen)
                .setProductionActionLockReason(!goldenFingerActionBypass && nonconformanceFrozen
                        ? NONCONFORMANCE_FROZEN_ACTION_LOCK_REASON : null)
                .setPendingVoidChangeEventId(pendingVoidChange == null ? null : pendingVoidChange.getId())
                .setPendingVoidChangeCode(pendingVoidChange == null ? null : pendingVoidChange.getChangeCode())
                .setPendingVoidChangeStatus(pendingVoidChange == null ? null : pendingVoidChange.getChangeStatus())
                .setPendingVoidProcessInstanceId(pendingVoidChange == null ? null : pendingVoidChange.getBpmProcessInstanceId())
                .setPendingVoidRequestedBy(pendingVoidChange == null ? null : pendingVoidChange.getRequestedBy())
                .setPendingVoidRequestedAt(pendingVoidChange == null ? null : pendingVoidChange.getRequestedAt())
                .setCanWithdrawVoidRequest(pendingVoid
                        && Objects.equals(pendingVoidChange.getRequestedBy(), currentUserId)
                        && StrUtil.isNotBlank(pendingVoidChange.getBpmProcessInstanceId()))
                .setClosedBy(latest.getClosedBy())
                .setClosedAt(latest.getClosedAt())
                .setCloseSignatureId(latest.getCloseSignatureId())
                .setRejectSignatureId(latest.getRejectSignatureId())
                .setRejectedBy(latest.getRejectedBy())
                .setRejectedAt(latest.getRejectedAt())
                .setRejectReason(latest.getRejectReason())
                .setAggregateHash(latest.getAggregateHash())
                .setReleaseTransactionId(releaseTransaction == null ? null : releaseTransaction.getId())
                .setReleaseStatus(releaseTransaction == null ? null : releaseTransaction.getReleaseStatus())
                .setReleaseApprovedBy(releaseTransaction == null ? null : releaseTransaction.getApprovedBy())
                .setReleaseApprovedAt(releaseTransaction == null ? null : releaseTransaction.getApprovedAt())
                .setMarketReleaseAccess(facts.marketAccess());
    }

    private EdhrBatchExecutionRespVO toResp(MesProEdhrBatchExecutionDO batch) {
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        List<MesProEdhrBatchExecutionTaskDO> tasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        List<MesProEdhrWorkTaskDO> activeWorkTasks = workTaskMapper.selectActiveListByBatchExecutionId(batch.getId());
        if (isActiveBatch(latest) && shouldEnsureActiveRouteFormCompanionFillTasks(tasks, activeWorkTasks)) {
            workTaskService.createInitialFillTask(latest);
            tasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId());
            activeWorkTasks = workTaskMapper.selectActiveListByBatchExecutionId(batch.getId());
        }
        Map<Long, TaskGate> taskGateMap = buildTaskGateMap(latest, tasks);
        Map<Long, MesProEdhrWorkTaskDO> fillableWorkTaskMap = buildFillableWorkTaskMap(activeWorkTasks);
        Map<Long, List<MesProEdhrProcessFormPermissionRuleDO>> fillableProcessFormRuleMap =
                buildFillableProcessFormRuleMap(tasks, fillableWorkTaskMap);
        Map<Long, MesProEdhrWorkTaskAssignmentRuleDO> fillableRuleMap =
                buildFillableRuleMap(tasks, fillableWorkTaskMap, fillableProcessFormRuleMap);
        Map<Long, List<Long>> routeBindingFillableUserIdsMap = buildRouteBindingFillableUserIdsMap(
                tasks, fillableWorkTaskMap, fillableProcessFormRuleMap, fillableRuleMap);
        Map<Long, List<Long>> specialNodeFillableUserIdsMap = buildSpecialNodeFillableUserIdsMap(latest, tasks);
        Map<Long, AdminUserRespDTO> fillableUserMap = buildFillableUserMap(
                fillableWorkTaskMap.values(), fillableProcessFormRuleMap.values(), fillableRuleMap.values(),
                routeBindingFillableUserIdsMap.values(), specialNodeFillableUserIdsMap.values());
        Long currentUserId = currentUserId();
        Map<Long, String> batchRecordVersionNoMap = buildBatchRecordVersionNoMap(tasks);
        Map<Long, List<MesProEdhrWorkTaskDO>> activeWorkTasksByBatchTask =
                activeWorkTasks.stream()
                        .filter(workTask -> workTask.getBatchTaskId() != null)
                        .collect(Collectors.groupingBy(MesProEdhrWorkTaskDO::getBatchTaskId));
        boolean goldenFingerActionBypass = hasGoldenFingerActionBypass(currentUserId);
        List<String> blockers = goldenFingerActionBypass
                || Objects.equals(latest.getStatus(), BATCH_STATUS_CLOSED)
                || Objects.equals(latest.getStatus(), BATCH_STATUS_ARCHIVED) ? List.of() : collectCloseBlockers(batch.getId());
        var releaseTransaction = releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        if (!goldenFingerActionBypass
                && blockers.isEmpty()
                && !Objects.equals(latest.getStatus(), BATCH_STATUS_CLOSED)
                && !Objects.equals(latest.getStatus(), BATCH_STATUS_ARCHIVED)
                && !isReleasePrecheckPassed(releaseTransaction)) {
            blockers = List.of("放行预检未通过，需先执行并通过放行预检");
        }
        String mainStage = batchStageResolver.resolveMainStageCode(latest, releaseTransaction);
        MesProEdhrBatchExecutionTaskDO currentProcessTask =
                batchExecutionVisibilityService.resolveCurrentProcessTask(tasks);
        Map<String, List<EdhrBatchExecutionRespVO.CurrentProcessFiller>> currentProcessFillerMap =
                batchExecutionVisibilityService.resolveCurrentProcessFillerMap(currentProcessTask);
        MesProEdhrRecordChangeEventDO pendingVoidChange = selectPendingBatchVoidChange(latest.getId());
        boolean pendingVoid = pendingVoidChange != null;
        boolean voidedTerminal = Objects.equals(latest.getStatus(), BATCH_STATUS_VOIDED);
        boolean nonconformanceFrozen = nonconformanceReviewService.isBatchFrozen(latest.getId());
        boolean pendingReleaseApproval = isReleasePendingApproval(releaseTransaction);
        String actionLockReason = goldenFingerActionBypass ? null : pendingVoid ? PENDING_VOID_ACTION_LOCK_REASON
                : nonconformanceFrozen ? NONCONFORMANCE_FROZEN_ACTION_LOCK_REASON
                : pendingReleaseApproval ? PENDING_RELEASE_ACTION_LOCK_REASON
                : voidedTerminal ? VOIDED_ACTION_LOCK_REASON : null;
        return new EdhrBatchExecutionRespVO()
                .setId(latest.getId())
                .setBatchExecutionCode(latest.getBatchExecutionCode())
                .setWorkOrderId(latest.getWorkOrderId())
                .setWorkOrderCode(latest.getWorkOrderCode())
                .setActiveOrderId(resolveBatchActiveOrderId(latest.getId()))
                .setBatchCode(latest.getBatchCode())
                .setCreateTime(latest.getCreateTime())
                .setUpdateTime(latest.getUpdateTime())
                .setAttemptNo(latest.getAttemptNo())
                .setSourceRejectedBatchExecutionId(latest.getSourceRejectedBatchExecutionId())
                .setSupersededByBatchExecutionId(latest.getSupersededByBatchExecutionId())
                .setReexecutedByChangeEventId(latest.getReexecutedByChangeEventId())
                .setProductId(latest.getProductId())
                .setProductCode(latest.getProductCode())
                .setProductName(latest.getProductName())
                .setRouteId(latest.getRouteId())
                .setRouteVersionId(latest.getRouteVersionId())
                .setRouteVersionNo(latest.getRouteVersionNo())
                .setRouteCode(latest.getRouteCode())
                .setRouteName(latest.getRouteName())
                .setCurrentProcessRouteProcessId(currentProcessTask == null ? null : currentProcessTask.getRouteProcessId())
                .setCurrentProcessCode(currentProcessTask == null ? null : currentProcessTask.getProcessCode())
                .setCurrentProcessName(currentProcessTask == null ? null : currentProcessTask.getProcessName())
                .setCurrentProcessProductionFillers(
                        currentProcessFillerMap.getOrDefault(PROCESS_RULE_TYPE_FILL, List.of()))
                .setCurrentProcessEquipmentFillers(
                        currentProcessFillerMap.getOrDefault(PROCESS_RULE_TYPE_EQUIPMENT_FILL, List.of()))
                .setCurrentProcessQualityFillers(
                        currentProcessFillerMap.getOrDefault(PROCESS_RULE_TYPE_QUALITY_FILL, List.of()))
                .setStatus(latest.getStatus())
                .setTaskTotal(latest.getTaskTotal())
                .setTaskApprovedCount(latest.getTaskApprovedCount())
                .setBlockedCount(latest.getBlockedCount())
                .setMainStage(mainStage)
                .setMainStageLabel(batchStageResolver.resolveMainStageDisplayLabel(mainStage))
                .setStageOwnerRole(batchStageResolver.resolveStageOwnerRole(mainStage))
                .setStageBlockers(batchStageResolver.resolveStageBlockers(latest, releaseTransaction))
                .setCanClose(Boolean.FALSE)
                .setCanArchive(actionLockReason == null && (Objects.equals(latest.getStatus(), BATCH_STATUS_CLOSED)
                        || Objects.equals(latest.getStatus(), BATCH_STATUS_ARCHIVED))
                )
                .setCloseBlockers(blockers)
                .setReleaseActionLocked(!goldenFingerActionBypass && pendingReleaseApproval)
                .setReleaseActionLockReason(!goldenFingerActionBypass && pendingReleaseApproval
                        ? PENDING_RELEASE_ACTION_LOCK_REASON : null)
                .setProductionActionLocked(!goldenFingerActionBypass && nonconformanceFrozen)
                .setProductionActionLockReason(!goldenFingerActionBypass && nonconformanceFrozen
                        ? NONCONFORMANCE_FROZEN_ACTION_LOCK_REASON : null)
                .setTasks(tasks.stream()
                        .map(task -> toTaskResp(task, taskGateMap.get(task.getId()),
                                fillableWorkTaskMap.get(task.getId()),
                                fillableProcessFormRuleMap.get(task.getId()), fillableRuleMap.get(task.getId()),
                                routeBindingFillableUserIdsMap.get(task.getId()),
                                specialNodeFillableUserIdsMap.get(task.getId()), fillableUserMap,
                                batchRecordVersionNoMap,
                                activeWorkTasksByBatchTask.getOrDefault(task.getId(), List.of()), currentUserId,
                                actionLockReason))
                        .toList())
                .setPendingVoidChangeEventId(pendingVoidChange == null ? null : pendingVoidChange.getId())
                .setPendingVoidChangeCode(pendingVoidChange == null ? null : pendingVoidChange.getChangeCode())
                .setPendingVoidChangeStatus(pendingVoidChange == null ? null : pendingVoidChange.getChangeStatus())
                .setPendingVoidProcessInstanceId(pendingVoidChange == null ? null : pendingVoidChange.getBpmProcessInstanceId())
                .setPendingVoidRequestedBy(pendingVoidChange == null ? null : pendingVoidChange.getRequestedBy())
                .setPendingVoidRequestedAt(pendingVoidChange == null ? null : pendingVoidChange.getRequestedAt())
                .setCanWithdrawVoidRequest(pendingVoid
                        && Objects.equals(pendingVoidChange.getRequestedBy(), currentUserId)
                        && StrUtil.isNotBlank(pendingVoidChange.getBpmProcessInstanceId()))
                .setClosedBy(latest.getClosedBy())
                .setClosedAt(latest.getClosedAt())
                .setCloseSignatureId(latest.getCloseSignatureId())
                .setRejectSignatureId(latest.getRejectSignatureId())
                .setRejectedBy(latest.getRejectedBy())
                .setRejectedAt(latest.getRejectedAt())
                .setRejectReason(latest.getRejectReason())
                .setAggregateHash(latest.getAggregateHash())
                .setReleaseTransactionId(releaseTransaction == null ? null : releaseTransaction.getId())
                .setReleaseStatus(releaseTransaction == null ? null : releaseTransaction.getReleaseStatus())
                .setReleaseApprovedBy(releaseTransaction == null ? null : releaseTransaction.getApprovedBy())
                .setReleaseApprovedAt(releaseTransaction == null ? null : releaseTransaction.getApprovedAt())
                .setMarketReleaseAccess(marketReleaseAccess.get(batch.getId(),currentUserId()));
    }

    private Long resolveBatchActiveOrderId(Long batchExecutionId) {
        if (batchExecutionId == null) {
            return null;
        }
        List<Long> activeOrderIds = batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (activeOrderIds.size() > 1) {
            throw new IllegalStateException("批次执行存在多个不同的活跃订单来源：" + batchExecutionId);
        }
        if (!activeOrderIds.isEmpty()) {
            return activeOrderIds.get(0);
        }
        List<Long> auditActiveOrderIds = operationAuditEventMapper
                .selectSuccessfulListByBatchExecutionIdAndOperation(batchExecutionId, "OPEN")
                .stream()
                .map(this::activeOrderIdFromProvisionAudit)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (auditActiveOrderIds.size() > 1) {
            throw new IllegalStateException("批次执行存在多个不同的活跃订单审计来源：" + batchExecutionId);
        }
        return auditActiveOrderIds.isEmpty() ? null : auditActiveOrderIds.get(0);
    }

    private Long activeOrderIdFromProvisionAudit(MesProEdhrOperationAuditEventDO audit) {
        if (audit == null || StrUtil.isBlank(audit.getMetadataJson())) {
            return null;
        }
        JSONObject metadata = JSON.parseObject(audit.getMetadataJson());
        Object raw = metadata == null ? null : metadata.get("activeOrderId");
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            long value = number.longValue();
            return value > 0 ? value : null;
        }
        String text = String.valueOf(raw).trim();
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            long value = Long.parseLong(text);
            return value > 0 ? value : null;
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("批次执行活跃订单审计来源格式无效：" + audit.getId());
        }
    }

    private void requireReleaseActionUnlocked(Long batchExecutionId) {
        if (!hasGoldenFingerActionBypass()
                && isReleasePendingApproval(releaseTransactionMapper.selectByBatchExecutionId(batchExecutionId))) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
    }

    private void requireBatchActionUnlocked(Long batchExecutionId) {
        marketReleaseAccess.requireWritable(batchExecutionId);
        if (hasGoldenFingerActionBypass()) {
            return;
        }
        if (selectPendingBatchVoidChange(batchExecutionId) != null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PENDING_VOID_ACTION_LOCKED);
        }
        nonconformanceReviewService.ensureBatchNotFrozen(batchExecutionId, "eDHR批次操作");
        requireReleaseActionUnlocked(batchExecutionId);
    }

    private void requireBatchActionUnlockedForOpenTask(Long batchExecutionId,
                                                       MesProEdhrBatchExecutionTaskDO task) {
        marketReleaseAccess.requireWritable(batchExecutionId);
        if (hasGoldenFingerActionBypass()) {
            return;
        }
        if (selectPendingBatchVoidChange(batchExecutionId) != null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_PENDING_VOID_ACTION_LOCKED);
        }
        nonconformanceReviewService.ensureBatchNotFrozen(batchExecutionId, "eDHR批次操作");
        if (isReleasePendingApproval(releaseTransactionMapper.selectByBatchExecutionId(batchExecutionId))
                && !isSubmittedOrdinaryRouteFormTask(task)) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
    }

    private boolean shouldApplyBatchActionLock(String actionLockReason,
                                               MesProEdhrBatchExecutionTaskDO task,
                                               TaskActionContext actionContext) {
        if (PENDING_RELEASE_ACTION_LOCK_REASON.equals(actionLockReason)
                && isOrdinarySpecialAttachmentNode(task) && actionContext != null
                && "FILLER".equals(actionContext.currentUserRole())
                && !actionContext.allowedActions().isEmpty()) {
            return false;
        }
        return !PENDING_RELEASE_ACTION_LOCK_REASON.equals(actionLockReason)
                || actionContext == null
                || !isSubmittedOrdinaryRouteFormTask(task)
                || !actionContext.allowedActions().contains("OPEN_FORM");
    }

    private boolean isSubmittedOrdinaryRouteFormTask(MesProEdhrBatchExecutionTaskDO task) {
        return task != null
                && isRouteForm(task)
                && Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)
                && task.getExecutionId() != null;
    }

    private boolean isReleasePrecheckPassed(MesProEdhrReleaseTransactionDO releaseTransaction) {
        return releaseTransaction != null
                && MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_PASSED.equals(releaseTransaction.getReleaseStatus())
                && zero(releaseTransaction.getFailedCheckCount())
                && zero(releaseTransaction.getBlockingCheckCount());
    }

    private boolean zero(Integer value) {
        return value == null || value == 0;
    }

    private boolean hasGoldenFingerActionBypass() {
        return hasGoldenFingerActionBypass(currentUserId());
    }

    private boolean hasGoldenFingerActionBypass(Long userId) {
        return goldenFingerPermissionService != null
                && goldenFingerPermissionService.hasGoldenFingerPermission(userId);
    }

    private boolean isReleasePendingApproval(MesProEdhrReleaseTransactionDO releaseTransaction) {
        return releaseTransaction != null
                && MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL.equals(releaseTransaction.getReleaseStatus());
    }

    private MesProEdhrRecordChangeEventDO selectPendingBatchVoidChange(Long batchExecutionId) {
        if (batchExecutionId == null) {
            return null;
        }
        return recordChangeEventMapper.selectOne(
                new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProEdhrRecordChangeEventDO>()
                        .eq(MesProEdhrRecordChangeEventDO::getBatchExecutionId, batchExecutionId)
                        .eq(MesProEdhrRecordChangeEventDO::getTargetScope, TARGET_SCOPE_BATCH)
                        .eq(MesProEdhrRecordChangeEventDO::getChangeType, CHANGE_TYPE_VOID)
                        .eq(MesProEdhrRecordChangeEventDO::getChangeStatus, CHANGE_STATUS_SUBMITTED)
                        .last("LIMIT 1"));
    }

    private Map<Long, String> buildBatchRecordVersionNoMap(List<MesProEdhrBatchExecutionTaskDO> tasks) {
        Set<Long> versionIds = tasks.stream()
                .map(MesProEdhrBatchExecutionTaskDO::getBatchRecordVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (versionIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return batchRecordVersionMapper.selectBatchIds(versionIds).stream()
                .filter(version -> version.getId() != null)
                .filter(version -> StrUtil.isNotBlank(version.getVersionNo()))
                .collect(Collectors.toMap(
                        MesProBatchRecordVersionDO::getId,
                        version -> StrUtil.trim(version.getVersionNo()),
                        (left, right) -> left,
                        LinkedHashMap::new));
    }

    private MesProEdhrBatchExecutionDO recoverMissingRouteFormTasksBeforeRead(MesProEdhrBatchExecutionDO batch) {
        if (!isActiveBatch(batch) || MesStage4DossierUploadSimulationMarker.isStage4Simulation(batch)) {
            return batch;
        }
        List<MesProEdhrBatchExecutionTaskDO> existingTasks =
                batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        ensureRouteFormTasksPresent(batch, existingTasks);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        syncBatchStatus(latest);
        return batchExecutionMapper.selectById(batch.getId());
    }

    private void syncIfActive(MesProEdhrBatchExecutionDO batch) {
        if (isActiveBatch(batch) && !MesStage4DossierUploadSimulationMarker.isStage4Simulation(batch)) {
            ensureRouteFormTasksPresent(batch, batchTaskMapper.selectListByBatchExecutionId(batch.getId()));
            syncBatchStatus(batch);
        }
    }

    private boolean isActiveBatch(MesProEdhrBatchExecutionDO batch) {
        if (batch == null || Objects.equals(batch.getStatus(), BATCH_STATUS_CLOSED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), BATCH_STATUS_VOIDED)) {
            return false;
        }
        MesProEdhrReleaseTransactionDO release = releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        return release == null || !"RELEASED".equals(release.getReleaseStatus());
    }

    private void recoverMissingRouteFormTasksBeforePageRendering(MesProEdhrBatchExecutionDO batch) {
        if (!isActiveBatch(batch) || MesStage4DossierUploadSimulationMarker.isStage4Simulation(batch)
                || batch.getRouteId() == null
                || batch.getRouteVersionId() == null && StrUtil.isBlank(batch.getRouteSnapshotJson())) {
            return;
        }
        List<MesProEdhrBatchExecutionTaskDO> existingTasks =
                batchTaskMapper.selectListByBatchExecutionId(batch.getId());
        ensureRouteFormTasksPresent(batch, existingTasks);
    }

    private boolean isActiveOrderDetailBatch(MesProEdhrBatchExecutionDO batch) {
        // 使用同事务保存的建批凭证，不能依赖提交后才生成的追溯关联。
        MesProEdhrBatchProvisioningRecordDO record = provisioningRecordMapper.selectByBatchExecutionId(
                TenantContextHolder.getRequiredTenantId(), batch.getId());
        return record != null
                && MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(record.getEntryType());
    }

    private void ensureRouteFormTasksPresent(MesProEdhrBatchExecutionDO batch,
                                             List<MesProEdhrBatchExecutionTaskDO> existingTasks) {
        // 活跃工单来源明确时，读取、重开和同步均不得反向补建模板任务。
        if (isActiveOrderDetailBatch(batch)) {
            return;
        }
        if (existingTasks.stream().anyMatch(this::isRouteForm)) {
            List<MesProEdhrBatchExecutionTaskDO> insertedTasks =
                    insertMissingProductInfoMemberTasks(batch, existingTasks);
            if (!insertedTasks.isEmpty()) {
                MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
                workTaskService.createInitialFillTask(latest);
            }
            return;
        }
        if (batch.getRouteId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        MesProRouteDO route = routeMapper.selectById(batch.getRouteId());
        if (route == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ROUTE_NOT_EXISTS);
        }
        List<MesProRouteProcessDO> routeProcesses = routeProcessMapper.selectListByRouteId(route.getId());
        List<BatchTaskConfig> routeConfigs = resolveBatchTaskConfigs(batch, route, routeProcesses);
        List<MesProEdhrBatchExecutionTaskDO> insertedTasks = new ArrayList<>();
        for (BatchTaskConfig routeConfig : routeConfigs) {
            MesProEdhrBatchExecutionTaskDO task = toTaskDO(batch.getId(), routeConfig);
            batchTaskMapper.insert(task);
            insertedTasks.add(task);
        }
        createFormCenterInstancesForInsertedTasks(batch, insertedTasks);
        freezeBatchSharedExecutions(batch, insertedTasks);
        MesProEdhrBatchExecutionDO latest = batchExecutionMapper.selectById(batch.getId());
        workTaskService.createInitialFillTask(latest);
    }

    private List<MesProEdhrBatchExecutionTaskDO> insertMissingProductInfoMemberTasks(
            MesProEdhrBatchExecutionDO batch,
            List<MesProEdhrBatchExecutionTaskDO> existingTasks) {
        Set<String> existingReportIds = existingTasks.stream()
                .filter(this::isRouteForm)
                .map(MesProEdhrBatchExecutionTaskDO::getBatchRecordReportId)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> checkedVersionKeys = new LinkedHashSet<>();
        List<MesProEdhrBatchExecutionTaskDO> insertedTasks = new ArrayList<>();
        existingTasks.stream()
                .filter(this::isFormalMainBatchRecordTask)
                .sorted(this::compareRouteProcessAndBatchRecordOrder)
                .forEach(sourceTask -> {
                    Long definitionId = sourceTask.getBatchRecordDefinitionId();
                    Long versionId = sourceTask.getBatchRecordVersionId();
                    if (definitionId == null || versionId == null) {
                        return;
                    }
                    String productInfoKey = definitionId + ":" + versionId;
                    if (!checkedVersionKeys.add(productInfoKey)) {
                        return;
                    }
                    MesProBatchRecordReportDO productInfoReport =
                            resolveProductInfoMemberReport(definitionId, versionId);
                    if (productInfoReport == null
                            || existingReportIds.contains(productInfoReport.getReportId())) {
                        return;
                    }
                    MesProEdhrBatchExecutionTaskDO productInfoTask =
                            toRecoveredProductInfoTask(batch, sourceTask, productInfoReport);
                    batchTaskMapper.insert(productInfoTask);
                    insertedTasks.add(productInfoTask);
                    existingReportIds.add(productInfoReport.getReportId());
                });
        return insertedTasks;
    }

    private boolean isFormalMainBatchRecordTask(MesProEdhrBatchExecutionTaskDO task) {
        return isRouteForm(task)
                && StrUtil.isNotBlank(task.getBatchRecordReportId())
                && FORM_SLOT_MAIN.equals(normalizeFormSlotType(task.getFormSlotType()))
                && RECORD_CATEGORY_BATCH.equals(StrUtil.trim(task.getRecordCategory()));
    }

    private int compareRouteProcessAndBatchRecordOrder(MesProEdhrBatchExecutionTaskDO left,
                                                       MesProEdhrBatchExecutionTaskDO right) {
        int routeProcessCompare = compareRouteProcessOrder(left, right);
        if (routeProcessCompare != 0) {
            return routeProcessCompare;
        }
        return compareBatchRecordOrder(left, right);
    }

    private MesProEdhrBatchExecutionTaskDO toRecoveredProductInfoTask(
            MesProEdhrBatchExecutionDO batch,
            MesProEdhrBatchExecutionTaskDO sourceTask,
            MesProBatchRecordReportDO productInfoReport) {
        return new MesProEdhrBatchExecutionTaskDO()
                .setBatchExecutionId(batch.getId())
                .setNodeType(NODE_TYPE_ROUTE_FORM)
                .setRouteProcessId(sourceTask.getRouteProcessId())
                .setPredecessorRouteProcessId(sourceTask.getPredecessorRouteProcessId())
                .setRootProcessFlag(sourceTask.getRootProcessFlag())
                .setRouteProcessSort(sourceTask.getRouteProcessSort())
                .setProcessId(sourceTask.getProcessId())
                .setProcessCode(sourceTask.getProcessCode())
                .setProcessName(sourceTask.getProcessName())
                .setBatchRecordReportId(productInfoReport.getReportId())
                .setBatchRecordReportName(StrUtil.blankToDefault(
                        StrUtil.trim(productInfoReport.getReportName()), productInfoReport.getTableTitle()))
                .setBatchRecordDefinitionId(productInfoReport.getBatchRecordDefinitionId())
                .setBatchRecordVersionId(productInfoReport.getBatchRecordVersionId())
                .setBatchRecordSort(resolveProductInfoMemberSort())
                .setInstanceScope(resolveInstanceScope(sourceTask.getInstanceScope()))
                .setExecutionMode(sourceTask.getExecutionMode())
                .setFormSlotType(FORM_SLOT_MAIN)
                .setRecordCategory(RECORD_CATEGORY_BATCH)
                .setValidationProfile(VALIDATION_PROFILE_BATCH)
                .setRecordbookEnabled(sourceTask.getRecordbookEnabled())
                .setPermissionScopeId(sourceTask.getPermissionScopeId())
                .setRouteBindingId(sourceTask.getRouteBindingId())
                .setRouteBindingSnapshotHash(sourceTask.getRouteBindingSnapshotHash())
                .setRequiredPolicy(sourceTask.getRequiredPolicy())
                .setRequiredConditionJson(sourceTask.getRequiredConditionJson())
                .setOwnerRoleKey(sourceTask.getOwnerRoleKey())
                .setArchiveVisibility(sourceTask.getArchiveVisibility())
                .setSlotConfigSnapshotHash(sourceTask.getSlotConfigSnapshotHash())
                .setStatus(TASK_STATUS_WAITING)
                .setRequiredFlag(Boolean.TRUE)
                .setBlockerCode(null)
                .setBlockerMessage(null);
    }

    private EdhrBatchExecutionTaskRespVO toTaskResp(MesProEdhrBatchExecutionTaskDO task, TaskGate taskGate,
                                                    MesProEdhrWorkTaskDO fillableWorkTask,
                                                    List<MesProEdhrProcessFormPermissionRuleDO> fillableProcessFormRules,
                                                    MesProEdhrWorkTaskAssignmentRuleDO fillableRule,
                                                    List<Long> routeBindingFillableUserIds,
                                                    List<Long> specialNodeFillableUserIds,
                                                    Map<Long, AdminUserRespDTO> fillableUserMap,
                                                    Map<Long, String> batchRecordVersionNoMap,
                                                    List<MesProEdhrWorkTaskDO> activeWorkTasks,
                                                    Long currentUserId,
                                                    String actionLockReason) {
        TaskGate resolvedGate = taskGate == null ? new TaskGate(false, "任务门禁状态缺失") : taskGate;
        TaskActionContext actionContext = resolveTaskActionContext(task, resolvedGate, activeWorkTasks,
                currentUserId, specialNodeFillableUserIds);
        if (StrUtil.isNotBlank(actionLockReason)
                && shouldApplyBatchActionLock(actionLockReason, task, actionContext)) {
            actionContext = new TaskActionContext(actionContext.currentUserRole(), List.of(),
                    actionLockReason, actionContext.activeWorkTaskId(),
                    actionContext.activeWorkTaskType(), actionContext.actionUrl());
        }
        return new EdhrBatchExecutionTaskRespVO()
                .setId(task.getId())
                .setNodeType(resolveNodeType(task))
                .setRouteProcessId(task.getRouteProcessId())
                .setRouteProcessSort(task.getRouteProcessSort())
                .setProcessId(task.getProcessId())
                .setProcessCode(task.getProcessCode())
                .setProcessName(task.getProcessName())
                .setBatchRecordReportId(task.getBatchRecordReportId())
                .setBatchRecordReportName(task.getBatchRecordReportName())
                .setBatchRecordDefinitionId(task.getBatchRecordDefinitionId())
                .setBatchRecordVersionId(task.getBatchRecordVersionId())
                .setBatchRecordVersionNo(batchRecordVersionNoMap.get(task.getBatchRecordVersionId()))
                .setBatchRecordSort(task.getBatchRecordSort())
                .setInstanceScope(resolveInstanceScope(task.getInstanceScope()))
                .setSharedFormKey(task.getSharedFormKey())
                .setFillableScopeJson(task.getFillableScopeJson())
                .setExecutionMode(task.getExecutionMode())
                .setFormSlotType(task.getFormSlotType())
                .setFormBindingKey(task.getFormBindingKey())
                .setFormTemplateId(task.getFormTemplateId())
                .setFormTemplateName(task.getFormTemplateNameSnapshot())
                .setFormTemplateVersionId(task.getFormTemplateVersionId())
                .setFormTemplateVersionNo(task.getFormTemplateVersionNo())
                .setFormCenterInstanceId(task.getFormCenterInstanceId())
                .setRecordCategory(task.getRecordCategory())
                .setValidationProfile(task.getValidationProfile())
                .setRecordbookEnabled(recordbookGlobalSettingService.resolveEffectiveRecordbookEnabled(
                        task.getRecordbookEnabled(), task.getRecordCategory()))
                .setPermissionScopeId(task.getPermissionScopeId())
                .setRouteBindingId(task.getRouteBindingId())
                .setRouteBindingSnapshotHash(task.getRouteBindingSnapshotHash())
                .setRequiredPolicy(task.getRequiredPolicy())
                .setRequiredConditionJson(task.getRequiredConditionJson())
                .setOwnerRoleKey(task.getOwnerRoleKey())
                .setArchiveVisibility(task.getArchiveVisibility())
                .setSlotConfigSnapshotHash(task.getSlotConfigSnapshotHash())
                .setAvailable(resolvedGate.available())
                .setGateMessage(resolvedGate.message())
                .setCurrentUserRole(actionContext.currentUserRole())
                .setAllowedActions(actionContext.allowedActions())
                .setDisabledReason(actionContext.disabledReason())
                .setActiveWorkTaskId(actionContext.activeWorkTaskId())
                .setActiveWorkTaskType(actionContext.activeWorkTaskType())
                .setActiveWorkTaskActionUrl(actionContext.actionUrl())
                .setExecutionId(task.getExecutionId())
                .setStatus(task.getStatus())
                .setRequiredFlag(task.getRequiredFlag())
                .setBlockerCode(task.getBlockerCode())
                .setBlockerMessage(task.getBlockerMessage())
                .setOpenedAt(task.getOpenedAt())
                .setSubmittedAt(task.getSubmittedAt())
                .setApprovedAt(task.getApprovedAt())
                .setSkippedBy(task.getSkippedBy())
                .setSkippedAt(task.getSkippedAt())
                .setSpecialPayloadJson(task.getSpecialPayloadJson())
                .setPendingSpecialNodeAttachments(resolvePendingSpecialNodeAttachments(task))
                .setFillableUsers(resolveFillableUsers(fillableWorkTask, fillableProcessFormRules,
                        fillableRule, routeBindingFillableUserIds, specialNodeFillableUserIds, fillableUserMap));
    }

    private Map<Long, MesProEdhrWorkTaskDO> buildFillableWorkTaskMap(List<MesProEdhrWorkTaskDO> activeWorkTasks) {
        return activeWorkTasks.stream()
                .filter(task -> WORK_TASK_TYPE_FILL.equals(task.getTaskType())
                        || WORK_TASK_TYPE_REWORK.equals(task.getTaskType()))
                .filter(task -> task.getBatchTaskId() != null)
                .collect(Collectors.toMap(
                        MesProEdhrWorkTaskDO::getBatchTaskId,
                        task -> task,
                        (existing, replacement) -> existing,
                        LinkedHashMap::new));
    }

    private boolean shouldEnsureActiveRouteFormCompanionFillTasks(List<MesProEdhrBatchExecutionTaskDO> tasks,
                                                                  List<MesProEdhrWorkTaskDO> activeWorkTasks) {
        if (tasks == null || tasks.isEmpty() || activeWorkTasks == null || activeWorkTasks.isEmpty()) {
            return false;
        }
        Map<Long, MesProEdhrBatchExecutionTaskDO> taskMap = tasks.stream()
                .filter(task -> task.getId() != null)
                .collect(Collectors.toMap(
                        MesProEdhrBatchExecutionTaskDO::getId,
                        task -> task,
                        (existing, replacement) -> existing,
                        LinkedHashMap::new));
        Set<Long> activeBatchTaskIds = activeWorkTasks.stream()
                .filter(task -> WORK_TASK_TYPE_FILL.equals(task.getTaskType()))
                .map(MesProEdhrWorkTaskDO::getBatchTaskId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> activeRouteProcessIds = activeWorkTasks.stream()
                .filter(task -> WORK_TASK_TYPE_FILL.equals(task.getTaskType()))
                .map(task -> taskMap.get(task.getBatchTaskId()))
                .filter(Objects::nonNull)
                .filter(this::isRouteForm)
                .map(MesProEdhrBatchExecutionTaskDO::getRouteProcessId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (activeRouteProcessIds.isEmpty()) {
            return false;
        }
        return tasks.stream()
                .filter(task -> task.getId() != null)
                .filter(this::isRouteForm)
                .filter(task -> Objects.equals(task.getStatus(), TASK_STATUS_WAITING))
                .filter(task -> activeRouteProcessIds.contains(task.getRouteProcessId()))
                .anyMatch(task -> !activeBatchTaskIds.contains(task.getId()));
    }

    private Map<Long, MesProEdhrWorkTaskAssignmentRuleDO> buildFillableRuleMap(
            List<MesProEdhrBatchExecutionTaskDO> tasks,
            Map<Long, MesProEdhrWorkTaskDO> fillableWorkTaskMap,
            Map<Long, List<MesProEdhrProcessFormPermissionRuleDO>> fillableProcessFormRuleMap) {
        Map<Long, MesProEdhrWorkTaskAssignmentRuleDO> result = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (task.getId() == null || task.getRouteProcessId() == null
                    || fillableWorkTaskMap.containsKey(task.getId())
                    || fillableProcessFormRuleMap.containsKey(task.getId()) || !isRouteForm(task)) {
                continue;
            }
            MesProEdhrWorkTaskAssignmentRuleDO rule =
                    workTaskAssignmentRuleMapper.selectEnabledByRouteProcessAndType(
                            task.getRouteProcessId(), WORK_TASK_TYPE_FILL);
            if (rule != null) {
                result.put(task.getId(), rule);
            }
        }
        return result;
    }

    private Map<Long, List<MesProEdhrProcessFormPermissionRuleDO>> buildFillableProcessFormRuleMap(
            List<MesProEdhrBatchExecutionTaskDO> tasks, Map<Long, MesProEdhrWorkTaskDO> fillableWorkTaskMap) {
        Map<Long, List<MesProEdhrProcessFormPermissionRuleDO>> result = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (task.getId() == null || task.getRouteProcessId() == null
                    || fillableWorkTaskMap.containsKey(task.getId()) || !isRouteForm(task)) {
                continue;
            }
            String bindingKey = resolveProcessFormRuleBindingKey(task);
            if (StrUtil.isBlank(bindingKey)) {
                continue;
            }
            List<MesProEdhrProcessFormPermissionRuleDO> rules =
                    processFormPermissionRuleMapper.selectEnabledFillRulesForRouteOrReport(
                            task.getRouteProcessId(), bindingKey, task.getBatchRecordVersionId());
            if (!rules.isEmpty()) {
                result.put(task.getId(), rules);
            }
        }
        return result;
    }

    private Map<Long, List<Long>> buildRouteBindingFillableUserIdsMap(
            List<MesProEdhrBatchExecutionTaskDO> tasks,
            Map<Long, MesProEdhrWorkTaskDO> fillableWorkTaskMap,
            Map<Long, List<MesProEdhrProcessFormPermissionRuleDO>> fillableProcessFormRuleMap,
            Map<Long, MesProEdhrWorkTaskAssignmentRuleDO> fillableRuleMap) {
        Map<Long, Long> taskBindingIdMap = new LinkedHashMap<>();
        for (MesProEdhrBatchExecutionTaskDO task : tasks) {
            if (task.getId() == null || task.getRouteBindingId() == null
                    || fillableWorkTaskMap.containsKey(task.getId())
                    || fillableProcessFormRuleMap.containsKey(task.getId())
                    || fillableRuleMap.containsKey(task.getId()) || !isRouteForm(task)) {
                continue;
            }
            taskBindingIdMap.put(task.getId(), task.getRouteBindingId());
        }
        if (taskBindingIdMap.isEmpty()) {
            return Map.of();
        }
        Map<Long, MesProRouteFlowProcessBatchRecordDO> bindingMap =
                routeFlowProcessBatchRecordMapper.selectBatchIds(new LinkedHashSet<>(taskBindingIdMap.values()))
                        .stream()
                        .filter(Objects::nonNull)
                        .filter(binding -> binding.getId() != null)
                        .collect(Collectors.toMap(
                                MesProRouteFlowProcessBatchRecordDO::getId,
                                binding -> binding,
                                (existing, replacement) -> existing,
                                LinkedHashMap::new));
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        taskBindingIdMap.forEach((taskId, bindingId) -> {
            List<Long> userIds = resolveRouteBindingFillableUserIds(bindingMap.get(bindingId));
            if (!userIds.isEmpty()) {
                result.put(taskId, userIds);
            }
        });
        return result;
    }

    private Map<Long, AdminUserRespDTO> buildFillableUserMap(Iterable<MesProEdhrWorkTaskDO> workTasks,
                                                             Iterable<List<MesProEdhrProcessFormPermissionRuleDO>> processFormRuleGroups,
                                                             Iterable<MesProEdhrWorkTaskAssignmentRuleDO> rules,
                                                             Iterable<List<Long>> routeBindingUserIds,
                                                             Iterable<List<Long>> specialNodeUserIds) {
        Set<Long> userIds = new LinkedHashSet<>();
        for (MesProEdhrWorkTaskDO workTask : workTasks) {
            userIds.addAll(resolveFillableUserIds(workTask));
        }
        for (List<MesProEdhrProcessFormPermissionRuleDO> processFormRules : processFormRuleGroups) {
            userIds.addAll(resolveFillableUserIds(processFormRules));
        }
        for (MesProEdhrWorkTaskAssignmentRuleDO rule : rules) {
            userIds.addAll(resolveFillableUserIds(rule));
        }
        for (List<Long> bindingUserIds : routeBindingUserIds) {
            if (bindingUserIds != null) {
                userIds.addAll(bindingUserIds);
            }
        }
        for (List<Long> specialUserIds : specialNodeUserIds) {
            if (specialUserIds != null) {
                userIds.addAll(specialUserIds);
            }
        }
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return Objects.requireNonNull(adminUserApi.getUserMap(userIds),
                "EDHR_FILLABLE_USER_MAP_REQUIRED: admin user map is required");
    }

    private List<EdhrBatchExecutionTaskRespVO.FillableUser> resolveFillableUsers(
            MesProEdhrWorkTaskDO workTask, List<MesProEdhrProcessFormPermissionRuleDO> processFormRules,
            MesProEdhrWorkTaskAssignmentRuleDO rule, List<Long> routeBindingFillableUserIds,
            List<Long> specialNodeFillableUserIds, Map<Long, AdminUserRespDTO> userMap) {
        List<Long> userIds = workTask != null ? resolveFillableUserIds(workTask)
                : processFormRules != null && !processFormRules.isEmpty()
                ? resolveFillableUserIds(processFormRules)
                : rule != null ? resolveFillableUserIds(rule)
                : routeBindingFillableUserIds != null ? routeBindingFillableUserIds
                : specialNodeFillableUserIds == null ? List.of() : specialNodeFillableUserIds;
        return userIds.stream()
                .map(userId -> new EdhrBatchExecutionTaskRespVO.FillableUser()
                        .setUserId(userId)
                        .setDisplayName(resolveFillableUserDisplayName(userMap, userId)))
                .toList();
    }

    private List<Long> resolveFillableUserIds(List<MesProEdhrProcessFormPermissionRuleDO> rules) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new LinkedHashSet<>();
        for (MesProEdhrProcessFormPermissionRuleDO rule : rules) {
            userIds.addAll(resolveFillableUserIds(rule));
        }
        return List.copyOf(userIds);
    }

    private List<Long> resolveFillableUserIds(MesProEdhrWorkTaskDO workTask) {
        if (workTask == null) {
            return List.of();
        }
        Set<Long> userIds = new LinkedHashSet<>(
                MesProEdhrWorkTaskAuthorization.parseCandidateSnapshotUserIds(workTask.getCandidateUserSnapshot()));
        if (userIds.isEmpty() && workTask.getAssigneeUserId() != null) {
            userIds.add(workTask.getAssigneeUserId());
        }
        return List.copyOf(userIds);
    }

    private List<Long> resolveFillableUserIds(MesProEdhrProcessFormPermissionRuleDO rule) {
        if (rule == null) {
            return List.of();
        }
        MesProEdhrCandidateResolver.MesProEdhrCandidateContract candidate =
                Objects.requireNonNull(candidateResolver.resolveProcessFormRule(rule),
                        "EDHR_PROCESS_FORM_FILLABLE_CANDIDATE_REQUIRED: process form candidate is required");
        return MesProEdhrWorkTaskAuthorization.parseCandidateSnapshotUserIds(candidate.userSnapshot());
    }

    private String resolveProcessFormRuleBindingKey(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null) {
            return null;
        }
        return StrUtil.blankToDefault(StrUtil.trim(task.getBatchRecordReportId()),
                StrUtil.trim(task.getFormBindingKey()));
    }

    private List<Long> resolveRouteBindingFillableUserIds(MesProRouteFlowProcessBatchRecordDO binding) {
        if (binding == null) {
            return List.of();
        }
        String sourceType = StrUtil.trim(binding.getCandidateSourceType());
        List<Long> sourceIds = parseRouteBindingCandidateSourceIds(binding.getCandidateSourceIds());
        if (StrUtil.isBlank(sourceType) && sourceIds.isEmpty()) {
            return List.of();
        }
        if (StrUtil.isBlank(sourceType) || sourceIds.isEmpty()) {
            throw new IllegalStateException("EDHR_ROUTE_FORM_FILLER_SOURCE_REQUIRED: routeBindingId="
                    + binding.getId());
        }
        if (CANDIDATE_SOURCE_TYPE_USER.equals(sourceType) || CANDIDATE_SOURCE_TYPE_USERS.equals(sourceType)) {
            return sourceIds;
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE.equals(sourceType) || CANDIDATE_SOURCE_TYPE_ROLE_GROUP.equals(sourceType)) {
            Set<Long> userIds = Objects.requireNonNull(
                    permissionApi.getUserRoleIdListByRoleIds(new LinkedHashSet<>(sourceIds)),
                    "EDHR_ROUTE_FORM_FILLER_ROLE_USER_IDS_REQUIRED: routeBindingId=" + binding.getId());
            return userIds.stream().filter(Objects::nonNull).sorted().toList();
        }
        if (CANDIDATE_SOURCE_TYPE_DEPT.equals(sourceType) || CANDIDATE_SOURCE_TYPE_DEPT_GROUP.equals(sourceType)) {
            List<AdminUserRespDTO> users = Objects.requireNonNull(
                    adminUserApi.getUserListByDeptIds(new LinkedHashSet<>(sourceIds)),
                    "EDHR_ROUTE_FORM_FILLER_DEPT_USERS_REQUIRED: routeBindingId=" + binding.getId());
            return users.stream()
                    .filter(Objects::nonNull)
                    .filter(user -> user.getId() != null && CommonStatusEnum.isEnable(user.getStatus()))
                    .map(AdminUserRespDTO::getId)
                    .distinct()
                    .sorted()
                    .toList();
        }
        throw new IllegalStateException("EDHR_ROUTE_FORM_FILLER_SOURCE_INVALID: routeBindingId="
                + binding.getId() + ", sourceType=" + sourceType);
    }

    private List<Long> parseRouteBindingCandidateSourceIds(String rawIds) {
        String normalized = toFrozenCandidateSourceIds(rawIds);
        if (StrUtil.isBlank(normalized)) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String item : normalized.split(",")) {
            if (StrUtil.isBlank(item)) {
                continue;
            }
            Long id = Long.valueOf(StrUtil.trim(item));
            if (id > 0 && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }

    private List<Long> resolveFillableUserIds(MesProEdhrWorkTaskAssignmentRuleDO rule) {
        if (rule == null) {
            return List.of();
        }
        String sourceType = StrUtil.blankToDefault(rule.getCandidateSourceType(), CANDIDATE_SOURCE_TYPE_USER);
        Long sourceId = rule.getCandidateSourceId() == null ? rule.getAssigneeUserId() : rule.getCandidateSourceId();
        if (sourceId == null) {
            return List.of();
        }
        if (CANDIDATE_SOURCE_TYPE_USER.equals(sourceType)) {
            return List.of(sourceId);
        }
        if (CANDIDATE_SOURCE_TYPE_ROLE_GROUP.equals(sourceType)) {
            Set<Long> userIds = Objects.requireNonNull(permissionApi.getUserRoleIdListByRoleIds(Set.of(sourceId)),
                    "EDHR_FILLABLE_ROLE_USER_IDS_REQUIRED: role user ids are required");
            return userIds.stream().filter(Objects::nonNull).sorted().toList();
        }
        if (CANDIDATE_SOURCE_TYPE_DEPT_GROUP.equals(sourceType)) {
            List<AdminUserRespDTO> users = Objects.requireNonNull(adminUserApi.getUserListByDeptIds(Set.of(sourceId)),
                    "EDHR_FILLABLE_DEPT_USERS_REQUIRED: dept users are required");
            return users.stream()
                    .filter(Objects::nonNull)
                    .filter(user -> user.getId() != null && CommonStatusEnum.isEnable(user.getStatus()))
                    .map(AdminUserRespDTO::getId)
                    .distinct()
                    .sorted()
                    .toList();
        }
        throw new IllegalStateException("EDHR_FILLABLE_RULE_SOURCE_INVALID: ruleId=" + rule.getId()
                + ", sourceType=" + sourceType);
    }

    private String resolveFillableUserDisplayName(Map<Long, AdminUserRespDTO> userMap, Long userId) {
        AdminUserRespDTO user = userMap.get(userId);
        if (user == null) {
            return String.valueOf(userId);
        }
        return StrUtil.blankToDefault(user.getNickname(), String.valueOf(userId));
    }

    private TaskActionContext resolveTaskActionContext(MesProEdhrBatchExecutionTaskDO task, TaskGate taskGate,
                                                       List<MesProEdhrWorkTaskDO> activeWorkTasks,
                                                       Long currentUserId,
                                                       List<Long> specialNodeFillableUserIds) {
        MesProEdhrWorkTaskDO matchedTask = activeWorkTasks.stream()
                .filter(workTask -> isAssignedOrCandidate(workTask, currentUserId))
                .findFirst()
                .orElse(null);
        MesProEdhrWorkTaskDO visibleTask = matchedTask != null ? matchedTask
                : activeWorkTasks.stream().findFirst().orElse(null);
        if (visibleTask == null) {
            TaskActionContext specialNodeContext = resolveSpecialNodeCloseActionContext(task, taskGate,
                    specialNodeFillableUserIds, currentUserId);
            if (specialNodeContext != null) {
                return specialNodeContext;
            }
            TaskActionContext preReleaseContext = resolvePreReleaseSubmittedOrdinaryActionContext(task);
            if (preReleaseContext != null) {
                return preReleaseContext;
            }
            String disabledReason = taskGate.available() ? null : taskGate.message();
            return new TaskActionContext("UNRELATED", List.of(), disabledReason, null, null, null);
        }
        if (matchedTask == null) {
            return new TaskActionContext("UNRELATED", List.of(),
                    "当前用户不是该节点的" + roleLabelForTaskType(visibleTask.getTaskType()),
                    visibleTask.getId(), visibleTask.getTaskType(), visibleTask.getActionUrl());
        }
        if ((WORK_TASK_TYPE_FILL.equals(matchedTask.getTaskType()) || WORK_TASK_TYPE_REWORK.equals(matchedTask.getTaskType()))
                && !taskGate.available()) {
            return new TaskActionContext(roleForTaskType(matchedTask.getTaskType()), List.of(), taskGate.message(),
                    matchedTask.getId(), matchedTask.getTaskType(), matchedTask.getActionUrl());
        }
        return new TaskActionContext(roleForTaskType(matchedTask.getTaskType()),
                allowedActionsForTask(task, matchedTask.getTaskType()), null,
                matchedTask.getId(), matchedTask.getTaskType(), matchedTask.getActionUrl());
    }

    private TaskActionContext resolvePreReleaseSubmittedOrdinaryActionContext(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null || task.getExecutionId() == null || !isRouteForm(task)) {
            return null;
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        MesProEdhrPreReleaseEditabilityService.MesProEdhrPreReleaseEditability editability =
                preReleaseEditabilityService.resolveSubmittedOrdinaryEditableForCurrentUser(execution);
        MesProEdhrWorkTaskDO workTask = editability.workTask();
        if (!isFillOrReworkWorkTask(workTask)) {
            return null;
        }
        if (!editability.editable()) {
            return new TaskActionContext(roleForTaskType(workTask.getTaskType()), List.of(), editability.reason(),
                    workTask.getId(), workTask.getTaskType(), workTask.getActionUrl());
        }
        return new TaskActionContext(roleForTaskType(workTask.getTaskType()),
                allowedActionsForTask(task, workTask.getTaskType()), null,
                workTask.getId(), workTask.getTaskType(), workTask.getActionUrl());
    }

    private TaskActionContext resolveSpecialNodeCloseActionContext(MesProEdhrBatchExecutionTaskDO task,
                                                                   TaskGate taskGate,
                                                                   List<Long> specialNodeFillableUserIds,
                                                                   Long currentUserId) {
        if (!isSpecialBatchExecutionNode(task) || !isSpecialNodePending(task)) {
            return null;
        }
        if (specialNodeFillableUserIds == null || !specialNodeFillableUserIds.contains(currentUserId)) {
            return new TaskActionContext("UNRELATED", List.of(),
                    "当前用户不是该节点的批记录附件填写人", null, WORK_TASK_TYPE_CLOSE, null);
        }
        if (!taskGate.available()) {
            return new TaskActionContext("FILLER", List.of(), taskGate.message(),
                    null, WORK_TASK_TYPE_CLOSE, null);
        }
        return new TaskActionContext("FILLER", allowedActionsForTaskType(WORK_TASK_TYPE_CLOSE), null,
                null, WORK_TASK_TYPE_CLOSE, null);
    }

    private boolean isSpecialBatchExecutionNode(MesProEdhrBatchExecutionTaskDO task) {
        return task != null && StrUtil.isNotBlank(task.getNodeType())
                && !NODE_TYPE_ROUTE_FORM.equals(task.getNodeType());
    }

    private boolean isSpecialNodePending(MesProEdhrBatchExecutionTaskDO task) {
        return task != null
                && !Objects.equals(task.getStatus(), TASK_STATUS_APPROVED)
                && !Objects.equals(task.getStatus(), TASK_STATUS_SKIPPED);
    }

    private boolean isAssignedOrCandidate(MesProEdhrWorkTaskDO workTask, Long currentUserId) {
        return MesProEdhrWorkTaskAuthorization.isAssignedOrCandidate(workTask, currentUserId);
    }

    private void rejectProductionReleaseReportMutation(
            MesProEdhrBatchExecutionTaskDO task, String action) {
        if (task == null || workTaskMapper.selectReleaseReportByBatchTaskId(task.getId()) == null) {
            return;
        }
        throw productionReleaseReportBlocker(task, MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION,
                action + " is not supported for a locked production release report node");
    }

    private MesReleaseFlowBlockerException productionReleaseReportBlocker(
            MesProEdhrBatchExecutionTaskDO task,
            MesReleaseFlowBlockerType blockerType,
            String reason) {
        return new MesReleaseFlowBlockerException(reason, new MesReleaseFlowFailureRespVO()
                .setStage(MesReleaseFlowStage.SP_3)
                .setCurrentStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setBlockers(List.of(new MesReleaseFlowBlocker()
                        .setBlockerType(blockerType)
                        .setObjectType("RELEASE_REPORT_NODE")
                        .setObjectId(task == null ? null : String.valueOf(task.getId()))
                        .setReason(reason)
                        .setSuggestion("use the versioned production release report upload and complete commands"))));
    }

    private String roleForTaskType(String taskType) {
        if (WORK_TASK_TYPE_FILL.equals(taskType) || WORK_TASK_TYPE_REWORK.equals(taskType)) {
            return "FILLER";
        }
        if (WORK_TASK_TYPE_REVIEW.equals(taskType)) {
            return "REVIEWER";
        }
        if (WORK_TASK_TYPE_APPROVE.equals(taskType)) {
            return "APPROVER";
        }
        if (WORK_TASK_TYPE_CLOSE.equals(taskType)) {
            return "PRODUCTION_OWNER";
        }
        if (WORK_TASK_TYPE_ARCHIVE.equals(taskType)) {
            return "ARCHIVER";
        }
        return "UNRELATED";
    }

    private String roleLabelForTaskType(String taskType) {
        return switch (roleForTaskType(taskType)) {
            case "FILLER" -> "填写人";
            case "REVIEWER" -> "审核人";
            case "APPROVER" -> "批准人";
            case "PRODUCTION_OWNER" -> "生产负责人";
            case "ARCHIVER" -> "归档人";
            default -> "处理人";
        };
    }

    private List<String> allowedActionsForTaskType(String taskType) {
        if (WORK_TASK_TYPE_FILL.equals(taskType) || WORK_TASK_TYPE_REWORK.equals(taskType)) {
            return List.of("OPEN_FORM", "SAVE_FORM", "SUBMIT");
        }
        if (WORK_TASK_TYPE_REVIEW.equals(taskType)) {
            return List.of("REVIEW_APPROVE", "REVIEW_REJECT");
        }
        if (WORK_TASK_TYPE_APPROVE.equals(taskType)) {
            return List.of("APPROVE", "REJECT");
        }
        if (WORK_TASK_TYPE_CLOSE.equals(taskType)) {
            return List.of("CLOSE");
        }
        if (WORK_TASK_TYPE_ARCHIVE.equals(taskType)) {
            return List.of("ARCHIVE");
        }
        return List.of();
    }

    private List<String> allowedActionsForTask(MesProEdhrBatchExecutionTaskDO task, String taskType) {
        List<String> actions = allowedActionsForTaskType(taskType);
        if (!isOptionalRouteFormTask(task)
                || !(WORK_TASK_TYPE_FILL.equals(taskType) || WORK_TASK_TYPE_REWORK.equals(taskType))) {
            return actions;
        }
        List<String> optionalActions = new ArrayList<>(actions);
        optionalActions.add("SKIP");
        return optionalActions;
    }

    private EdhrBatchExecutionArchiveRespVO toArchiveResp(MesProEdhrBatchExecutionArchiveDO archive) {
        return new EdhrBatchExecutionArchiveRespVO()
                .setId(archive.getId())
                .setBatchExecutionId(archive.getBatchExecutionId())
                .setArtifactType(archive.getArtifactType())
                .setArchiveVersion(archive.getArchiveVersion())
                .setArchiveStatus(archive.getArchiveStatus())
                .setFileName(archive.getFileName())
                .setFileSize(archive.getFileSize())
                .setContentHash(archive.getContentHash())
                .setPdfaProfile(archive.getPdfaProfile())
                .setPdfaValidationStatus(archive.getPdfaValidationStatus())
                .setPdfaValidatedAt(archive.getPdfaValidatedAt())
                .setSourceManifestJson(archive.getSourceManifestJson())
                .setGeneratedAt(archive.getGeneratedAt());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.TaskEvent toTaskEvent(MesProEdhrBatchExecutionTaskDO task,
                                                                          TaskGate taskGate) {
        TaskGate resolvedGate = taskGate == null ? new TaskGate(false, "任务门禁状态缺失") : taskGate;
        return new EdhrBatchExecutionReviewTimelineRespVO.TaskEvent()
                .setTaskId(task.getId())
                .setRouteProcessSort(task.getRouteProcessSort())
                .setProcessCode(task.getProcessCode())
                .setProcessName(task.getProcessName())
                .setBatchRecordReportId(task.getBatchRecordReportId())
                .setBatchRecordReportName(task.getBatchRecordReportName())
                .setBatchRecordSort(task.getBatchRecordSort())
                .setExecutionMode(task.getExecutionMode())
                .setAvailable(resolvedGate.available())
                .setGateMessage(resolvedGate.message())
                .setExecutionId(task.getExecutionId())
                .setStatus(task.getStatus())
                .setBlockerCode(task.getBlockerCode())
                .setBlockerMessage(task.getBlockerMessage())
                .setSkippedBy(task.getSkippedBy())
                .setSkippedAt(task.getSkippedAt())
                .setSpecialPayloadJson(task.getSpecialPayloadJson())
                .setOpenedAt(task.getOpenedAt())
                .setSubmittedAt(task.getSubmittedAt())
                .setApprovedAt(task.getApprovedAt());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.DossierItem toTimelineDossierItem(
            MesProEdhrBatchDossierItemDO item) {
        return new EdhrBatchExecutionReviewTimelineRespVO.DossierItem()
                .setId(item.getId())
                .setItemType(item.getItemType())
                .setItemKey(item.getItemKey())
                .setItemName(item.getItemName())
                .setRequiredFlag(item.getRequiredFlag())
                .setItemStatus(item.getItemStatus())
                .setSourceDocType(item.getSourceDocType())
                .setSourceDocId(item.getSourceDocId())
                .setSourceDocCode(item.getSourceDocCode())
                .setSourceDocStatus(item.getSourceDocStatus())
                .setSourceDocResult(item.getSourceDocResult())
                .setSourceDocHash(item.getSourceDocHash())
                .setCompletedAt(item.getCompletedAt())
                .setVerifiedAt(item.getVerifiedAt());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.SignatureRecord toSignatureRecord(
            MesProEdhrBatchExecutionSignatureDO signature) {
        return new EdhrBatchExecutionReviewTimelineRespVO.SignatureRecord()
                .setId(signature.getId())
                .setActorId(signature.getActorId())
                .setActorName(signature.getActorName())
                .setActionType(signature.getActionType())
                .setSignatureMode(signature.getSignatureMode())
                .setPasswordVerified(signature.getPasswordVerified())
                .setComment(signature.getComment())
                .setAggregateHash(signature.getAggregateHash())
                .setSignedAt(signature.getSignedAt())
                .setSelectedSignedAt(signature.getSelectedSignedAt())
                .setSignatureDisplayAt(signature.getSignatureDisplayAt())
                .setSignatureTimeMode(signature.getSignatureTimeMode())
                .setSelectedTimeZone(signature.getSelectedTimeZone())
                .setSelectedTimeReason(signature.getSelectedTimeReason())
                .setSelectedTimePolicyVersion(signature.getSelectedTimePolicyVersion())
                .setSelectedTimeAuditHash(signature.getSelectedTimeAuditHash());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.FlowEvent toFlowEvent(MesProEdhrFlowEventDO event) {
        return new EdhrBatchExecutionReviewTimelineRespVO.FlowEvent()
                .setId(event.getId())
                .setInterventionId(event.getInterventionId())
                .setTaskId(event.getTaskId())
                .setNodeKey(event.getNodeKey())
                .setEventType(event.getEventType())
                .setAction(resolveFlowEventAction(event))
                .setFromStatus(event.getFromStatus())
                .setToStatus(event.getToStatus())
                .setActorUserId(event.getActorUserId())
                .setTargetUserId(event.getTargetUserId())
                .setPermissionCode(event.getPermissionCode())
                .setPermissionDecision(event.getPermissionDecision())
                .setReason(event.getReason())
                .setSignoffEvidenceHash(event.getSignoffEvidenceHash())
                .setIntegrityCheckResult(event.getIntegrityCheckResult())
                .setEventSnapshotJson(event.getEventSnapshotJson())
                .setEvidenceHash(event.getEvidenceHash())
                .setOccurredAt(event.getOccurredAt());
    }

    private String resolveFlowEventAction(MesProEdhrFlowEventDO event) {
        if (StrUtil.isBlank(event.getEventSnapshotJson())) {
            return null;
        }
        try {
            return JSON.parseObject(event.getEventSnapshotJson()).getString("action");
        } catch (Exception ignored) {
            return null;
        }
    }

    private EdhrBatchExecutionReviewTimelineRespVO.SignatureRecord toExecutionSignatureRecord(
            MesProBatchRecordExecutionSignatureDO signature, MesProBatchRecordExecutionDO execution) {
        return new EdhrBatchExecutionReviewTimelineRespVO.SignatureRecord()
                .setId(signature.getId())
                .setExecutionId(execution.getId())
                .setExecutionCode(execution.getExecutionCode())
                .setActorId(signature.getActorId())
                .setActorName(signature.getActorName())
                .setActorNicknameSnapshot(signature.getActorNicknameSnapshot())
                .setActorUsernameSnapshot(signature.getActorUsernameSnapshot())
                .setActionType(signature.getActionType())
                .setSignatureMode(signature.getSignatureMode())
                .setPasswordVerified(signature.getPasswordVerified())
                .setComment(StrUtil.blankToDefault(signature.getComment(), signature.getReason()))
                .setSignedAt(signature.getSignedAt())
                .setSelectedSignedAt(signature.getSelectedSignedAt())
                .setSignatureDisplayAt(signature.getSignatureDisplayAt())
                .setSignatureTimeMode(signature.getSignatureTimeMode())
                .setSelectedTimeZone(signature.getSelectedTimeZone())
                .setSelectedTimeReason(signature.getSelectedTimeReason())
                .setSelectedTimePolicyVersion(signature.getSelectedTimePolicyVersion())
                .setSelectedTimeAuditHash(signature.getSelectedTimeAuditHash())
                .setSignaturePurpose(signature.getSignaturePurpose())
                .setRecordHashSnapshot(signature.getRecordHashSnapshot());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview toExecutionReview(
            MesProEdhrBatchExecutionTaskDO task) {
        return toExecutionReview(task, false);
    }

    private EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview toExecutionReview(
            MesProEdhrBatchExecutionTaskDO task,
            boolean persistedExecutionOnly) {
        if (task.getExecutionId() == null) {
            return null;
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        if (execution == null) {
            return null;
        }
        List<MesProBatchRecordExecutionSignatureDO> executionSignatures =
                executionSignatureMapper.selectTimelineListByExecutionId(execution.getId());
        List<MesProBatchRecordExecutionFieldAuditBatchDO> auditBatches =
                fieldAuditBatchMapper.selectListByExecutionId(execution.getId());
        MesProBatchRecordApprovalSnapshotDO approvalSnapshot =
                approvalSnapshotMapper.selectByExecutionId(execution.getId());
        MesProBatchRecordDomainTraceSnapshotDO domainTraceSnapshot =
                domainTraceSnapshotMapper.selectLatestByExecutionId(execution.getId());
        List<MesProBatchRecordExecutionAttachmentDO> attachments =
                attachmentMapper.selectListByExecutionId(execution.getId());
        return new EdhrBatchExecutionReviewTimelineRespVO.ExecutionReview()
                .setTaskId(task.getId())
                .setRouteProcessSort(task.getRouteProcessSort())
                .setProcessCode(task.getProcessCode())
                .setProcessName(task.getProcessName())
                .setBatchRecordReportId(task.getBatchRecordReportId())
                .setBatchRecordReportName(task.getBatchRecordReportName())
                .setExecutionId(execution.getId())
                .setExecutionCode(execution.getExecutionCode())
                .setStatus(execution.getStatus())
                .setSubmittedAt(execution.getSubmittedAt())
                .setApprovedAt(execution.getApprovedAt())
                .setFormViewModel(new EdhrBatchExecutionReviewTimelineRespVO.FormViewModel()
                        .setSheetLayoutJson(execution.getSheetLayoutJson())
                        .setMetaJson(execution.getMetaJson())
                        .setExecutionSnapshotJson(execution.getExecutionSnapshotJson())
                        .setCellValuesJson(Objects.equals(execution.getStatus(), MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT)
                                ? "[]" : execution.getCellValuesJson())
                        .setRemark(Objects.equals(execution.getStatus(), MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT)
                                ? null : execution.getRemark())
                        .setSignatureCellMarkers(Objects.equals(execution.getStatus(), MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_DRAFT)
                                ? List.of() : resolveSignatureCellMarkers(execution, task, persistedExecutionOnly)))
                .setFieldAuditSummary(toFieldAuditSummary(execution, auditBatches))
                .setSignatureSummary(toSignatureSummary(executionSignatures))
                .setSignatureRecords(executionSignatures.stream()
                        .map(signature -> toExecutionSignatureRecord(signature, execution))
                        .toList())
                .setApprovalSummary(toApprovalSummary(task, execution, approvalSnapshot, executionSignatures))
                .setDomainTraceSummary(toDomainTraceSummary(execution, domainTraceSnapshot))
                .setAttachmentCount(attachments.size())
                .setAttachmentSummaries(attachments.stream().map(this::toTimelineAttachmentSummary).toList());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.AttachmentSummary toTimelineAttachmentSummary(
            MesProBatchRecordExecutionAttachmentDO attachment) {
        return new EdhrBatchExecutionReviewTimelineRespVO.AttachmentSummary()
                .setId(attachment.getId())
                .setExecutionId(attachment.getExecutionId())
                .setBatchTaskId(attachment.getBatchTaskId())
                .setWorkTaskId(attachment.getWorkTaskId())
                .setRowIndex(attachment.getRowIndex())
                .setColumnIndex(attachment.getColumnIndex())
                .setFieldKey(attachment.getFieldKey())
                .setFieldPath(attachment.getFieldPath())
                .setFieldLabel(attachment.getFieldLabel())
                .setAttachmentType(attachment.getAttachmentType())
                .setAttachmentGroupKey(attachment.getAttachmentGroupKey())
                .setAttachmentAction(attachment.getAttachmentAction())
                .setVersionNo(attachment.getVersionNo())
                .setFileId(attachment.getFileId())
                .setFileUrl(attachment.getFileUrl())
                .setStorageConfigId(attachment.getStorageConfigId())
                .setStoragePath(attachment.getStoragePath())
                .setFileName(attachment.getFileName())
                .setContentType(attachment.getContentType())
                .setFileSize(attachment.getFileSize())
                .setSha256(attachment.getSha256())
                .setStorageRetentionHash(attachment.getStorageRetentionHash())
                .setAuditBatchId(attachment.getAuditBatchId())
                .setSignatureId(attachment.getSignatureId())
                .setAttachmentHash(attachment.getAttachmentHash())
                .setOperatorId(attachment.getOperatorId())
                .setOperatorName(attachment.getOperatorName())
                .setOperatedAt(attachment.getOperatedAt());
    }

    private List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> resolveSignatureCellMarkers(
            MesProBatchRecordExecutionDO execution,
            MesProEdhrBatchExecutionTaskDO task) {
        return resolveSignatureCellMarkers(execution, task, false);
    }

    private List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> resolveSignatureCellMarkers(
            MesProBatchRecordExecutionDO execution,
            MesProEdhrBatchExecutionTaskDO task,
            boolean persistedExecutionOnly) {
        List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> snapshotMarkers =
                extractSignatureCellMarkers(execution.getExecutionSnapshotJson());
        if (!snapshotMarkers.isEmpty()) {
            return snapshotMarkers;
        }
        List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> layoutMarkers =
                extractSignatureCellMarkers(execution.getSheetLayoutJson());
        if (!layoutMarkers.isEmpty() || persistedExecutionOnly) {
            return layoutMarkers;
        }
        if (StrUtil.isBlank(task.getBatchRecordReportId())) {
            return List.of();
        }
        MesProBatchRecordReportDO report = reportMapper.selectByReportId(task.getBatchRecordReportId());
        if (report == null) {
            throw exception(MesProBatchRecordReportErrorCodeConstants.PRO_BATCH_RECORD_REPORT_NOT_EXISTS);
        }
        String reportJson = jimuReportGateway.getReportJson(report.getReportId());
        if (StrUtil.isBlank(reportJson)) {
            throw exception(MesProBatchRecordReportErrorCodeConstants.PRO_BATCH_RECORD_REPORT_LINKED_REPORT_MISSING,
                    report.getReportId());
        }
        return extractSignatureCellMarkers(reportJson);
    }

    private List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> extractSignatureCellMarkers(String rawJson) {
        if (StrUtil.isBlank(rawJson)) {
            return List.of();
        }
        JSONObject root = JSON.parseObject(rawJson);
        JSONObject layout = root.getJSONObject("layout");
        JSONObject rows = layout == null ? root.getJSONObject("rows") : layout.getJSONObject("rows");
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> markers = new ArrayList<>();
        for (String rowKey : rows.keySet()) {
            JSONObject row = rows.getJSONObject(rowKey);
            JSONObject cells = row == null ? null : row.getJSONObject("cells");
            if (cells == null) {
                continue;
            }
            for (String columnKey : cells.keySet()) {
                JSONObject cell = cells.getJSONObject(columnKey);
                JSONObject signature = cell == null ? null : cell.getJSONObject("edhrSignature");
                if (signature == null || !Boolean.TRUE.equals(signature.getBoolean("enabled"))) {
                    continue;
                }
                markers.add(new EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker()
                        .setRowIndex(Integer.valueOf(rowKey))
                        .setColumnIndex(Integer.valueOf(columnKey))
                        .setEnabled(true)
                        .setActionType(signature.getString("actionType"))
                        .setLabel(signature.getString("label"))
                        .setDisplayFormat(StrUtil.blankToDefault(signature.getString("displayFormat"),
                                DEFAULT_SIGNATURE_DISPLAY_FORMAT)));
            }
        }
        markers.sort((first, second) -> {
            int rowCompare = Integer.compare(first.getRowIndex(), second.getRowIndex());
            return rowCompare != 0 ? rowCompare : Integer.compare(first.getColumnIndex(), second.getColumnIndex());
        });
        return markers;
    }

    private EdhrBatchExecutionReviewTimelineRespVO.FieldAuditSummary toFieldAuditSummary(
            MesProBatchRecordExecutionDO execution,
            List<MesProBatchRecordExecutionFieldAuditBatchDO> auditBatches) {
        return new EdhrBatchExecutionReviewTimelineRespVO.FieldAuditSummary()
                .setBatchCount(auditBatches.size())
                .setRevision(execution.getFieldAuditRevision())
                .setLastBatchId(execution.getFieldAuditLastBatchId())
                .setHeadHash(execution.getFieldAuditHeadHash());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.SignatureSummary toSignatureSummary(
            List<MesProBatchRecordExecutionSignatureDO> signatures) {
        return new EdhrBatchExecutionReviewTimelineRespVO.SignatureSummary()
                .setTotalCount(signatures.size())
                .setFieldChangeCount((int) signatures.stream().filter(signature ->
                        "FIELD_CHANGE".equals(signature.getActionType())).count())
                .setFormReviewCount((int) signatures.stream().filter(signature ->
                        "FORM_REVIEW".equals(signature.getActionType())).count())
                .setSubmitCount((int) signatures.stream().filter(signature ->
                        "SUBMIT".equals(signature.getActionType())).count())
                .setApproveCount((int) signatures.stream().filter(signature ->
                        "APPROVE".equals(signature.getActionType())).count())
                .setLastSignedAt(signatures.isEmpty() ? null : signatures.get(signatures.size() - 1).getSignedAt());
    }

    private EdhrBatchExecutionReviewTimelineRespVO.ApprovalSummary toApprovalSummary(
            MesProEdhrBatchExecutionTaskDO task,
            MesProBatchRecordExecutionDO execution,
            MesProBatchRecordApprovalSnapshotDO approvalSnapshot,
            List<MesProBatchRecordExecutionSignatureDO> signatures) {
        EdhrBatchExecutionReviewTimelineRespVO.ApprovalRecord approvedRecord = signatures.stream()
                .filter(signature -> "APPROVE".equals(signature.getActionType()))
                .reduce((first, second) -> second)
                .map(signature -> new EdhrBatchExecutionReviewTimelineRespVO.ApprovalRecord()
                        .setExecutionId(execution.getId())
                        .setExecutionCode(execution.getExecutionCode())
                        .setProcessCode(task.getProcessCode())
                        .setProcessName(task.getProcessName())
                        .setActorName(signature.getActorName())
                        .setComment(signature.getComment())
                        .setBpmTaskId(signature.getBpmTaskId())
                        .setBpmTaskName(signature.getBpmTaskName())
                        .setApprovalResult(signature.getApprovalResult())
                        .setSignedAt(signature.getSignedAt()))
                .orElse(null);
        return new EdhrBatchExecutionReviewTimelineRespVO.ApprovalSummary()
                .setProcessInstanceId(execution.getProcessInstanceId())
                .setApprovalSnapshotStatus(approvalSnapshot == null ? null : approvalSnapshot.getApprovalStatus())
                .setCurrentBpmTaskId(approvalSnapshot == null ? null : approvalSnapshot.getCurrentBpmTaskId())
                .setApprovedRecord(approvedRecord);
    }

    private EdhrBatchExecutionReviewTimelineRespVO.DomainTraceSummary toDomainTraceSummary(
            MesProBatchRecordExecutionDO execution,
            MesProBatchRecordDomainTraceSnapshotDO snapshot) {
        return new EdhrBatchExecutionReviewTimelineRespVO.DomainTraceSummary()
                .setSnapshotId(execution.getDomainTraceSnapshotId())
                .setStatus(execution.getDomainTraceStatus())
                .setSnapshotHash(snapshot == null ? null : snapshot.getSnapshotHash())
                .setVerifiedAt(execution.getDomainTraceVerifiedAt());
    }

    private String buildArchiveManifest(MesProEdhrBatchExecutionDO batch, LocalDateTime generatedAt) {
        requireArchiveFrozenRouteIdentity(batch);
        Map<String, Object> manifest = new LinkedHashMap<>();
        List<MesProEdhrBatchExecutionTaskDO> tasks = batchTaskMapper.selectListByBatchExecutionId(batch.getId()).stream()
                .sorted(this::compareRouteProcessOrder)
                .toList();
        MesProEdhrReleaseTransactionDO releaseTransaction =
                releaseTransactionMapper.selectByBatchExecutionId(batch.getId());
        manifest.put("schemaVersion", PRINTABLE_ARCHIVE_SCHEMA_VERSION);
        manifest.put("batchExecutionId", batch.getId());
        manifest.put("batchCode", batch.getBatchCode());
        manifest.put("routeId", batch.getRouteId());
        manifest.put("routeVersionId", batch.getRouteVersionId());
        manifest.put("routeVersionNo", batch.getRouteVersionNo());
        manifest.put("routeCode", batch.getRouteCode());
        manifest.put("routeName", batch.getRouteName());
        manifest.put("aggregateHash", batch.getAggregateHash());
        manifest.put("generatedAt", generatedAt.toString());
        manifest.put("releaseTransactionSnapshot", toArchiveReleaseTransactionManifest(releaseTransaction));
        manifest.put("releaseEvents", buildArchiveReleaseEventManifests(releaseTransaction));
        manifest.put("tasks", buildArchiveTaskManifests(tasks));
        manifest.put("bodyForms", tasks.stream()
                .filter(this::isRouteForm)
                .filter(task -> task.getExecutionId() != null)
                .map(this::toPrintableBodyFormSnapshot)
                .toList());
        manifest.put("appendixSpecialNodes", tasks.stream()
                .filter(this::isSpecialNode)
                .map(this::toPrintableSpecialNodeSnapshot)
                .toList());
        manifest.put("dossierItems", dossierItemMapper.selectListByBatchExecutionId(batch.getId()).stream()
                .map(this::toArchiveDossierItemManifest)
                .toList());
        manifest.put("changeEvents", recordChangeEventMapper.selectList(
                        new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProEdhrRecordChangeEventDO>()
                                .eq(MesProEdhrRecordChangeEventDO::getBatchExecutionId, batch.getId())
                                .orderByAsc(MesProEdhrRecordChangeEventDO::getId))
                .stream()
                .map(event -> {
                    Map<String, Object> eventManifest = new LinkedHashMap<>();
                    eventManifest.put("id", event.getId());
                    eventManifest.put("changeCode", event.getChangeCode());
                    eventManifest.put("changeType", event.getChangeType());
                    eventManifest.put("changeStatus", event.getChangeStatus());
                    eventManifest.put("targetScope", event.getTargetScope());
                    eventManifest.put("executionId", event.getExecutionId());
                    eventManifest.put("previousStatus", event.getPreviousStatus());
                    eventManifest.put("newStatus", event.getNewStatus());
                    eventManifest.put("reasonCategory", event.getReasonCategory());
                    eventManifest.put("requestSignatureId", event.getRequestSignatureId());
                    eventManifest.put("approvalSignatureId", event.getApprovalSignatureId());
                    eventManifest.put("effectiveAt", event.getEffectiveAt());
                    return eventManifest;
                })
                .toList());
        return JSON.toJSONString(manifest);
    }

    private void requireArchiveFrozenRouteIdentity(MesProEdhrBatchExecutionDO batch) {
        if (batch.getRouteId() == null || batch.getRouteVersionId() == null
                || StrUtil.isBlank(batch.getRouteVersionNo()) || StrUtil.isBlank(batch.getRouteCode())
                || StrUtil.isBlank(batch.getRouteName()) || StrUtil.isBlank(batch.getRouteSnapshotJson())) {
            throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
        JSONObject routeSnapshot;
        try {
            routeSnapshot = JSON.parseObject(batch.getRouteSnapshotJson());
        } catch (RuntimeException ex) {
            throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
        if (routeSnapshot == null
                || !Objects.equals(batch.getRouteId(), routeSnapshot.getLong("routeId"))
                || !Objects.equals(batch.getRouteCode(), routeSnapshot.getString("routeCode"))
                || !Objects.equals(batch.getRouteName(), routeSnapshot.getString("routeName"))) {
            throw exception(MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_ROUTE_SNAPSHOT_REQUIRED);
        }
    }

    private record FrozenRouteIdentity(Long routeId, Long routeVersionId, String routeVersionNo,
                                       String routeCode, String routeName) {
    }

    private Map<String, Object> toArchiveReleaseTransactionManifest(MesProEdhrReleaseTransactionDO transaction) {
        if (transaction == null) {
            return null;
        }
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", transaction.getId());
        manifest.put("releaseCode", transaction.getReleaseCode());
        manifest.put("batchExecutionId", transaction.getBatchExecutionId());
        manifest.put("batchExecutionCode", transaction.getBatchExecutionCode());
        manifest.put("workOrderId", transaction.getWorkOrderId());
        manifest.put("workOrderCode", transaction.getWorkOrderCode());
        manifest.put("batchCode", transaction.getBatchCode());
        manifest.put("productId", transaction.getProductId());
        manifest.put("productCode", transaction.getProductCode());
        manifest.put("productName", transaction.getProductName());
        manifest.put("routeId", transaction.getRouteId());
        manifest.put("routeCode", transaction.getRouteCode());
        manifest.put("routeName", transaction.getRouteName());
        manifest.put("releaseStatus", transaction.getReleaseStatus());
        manifest.put("requiredCheckCount", transaction.getRequiredCheckCount());
        manifest.put("failedCheckCount", transaction.getFailedCheckCount());
        manifest.put("blockingCheckCount", transaction.getBlockingCheckCount());
        manifest.put("lastPrecheckAt", transaction.getLastPrecheckAt());
        manifest.put("submittedBy", transaction.getSubmittedBy());
        manifest.put("submittedAt", transaction.getSubmittedAt());
        manifest.put("approvedBy", transaction.getApprovedBy());
        manifest.put("approvedAt", transaction.getApprovedAt());
        manifest.put("approvalSignoffEvidenceHash", transaction.getApprovalSignoffEvidenceHash());
        manifest.put("approvalOpinion", transaction.getApprovalOpinion());
        manifest.put("rejectedBy", transaction.getRejectedBy());
        manifest.put("rejectedAt", transaction.getRejectedAt());
        manifest.put("rejectReason", transaction.getRejectReason());
        manifest.put("withdrawnBy", transaction.getWithdrawnBy());
        manifest.put("withdrawnAt", transaction.getWithdrawnAt());
        manifest.put("withdrawReason", transaction.getWithdrawReason());
        Set<Long> actorIds = new LinkedHashSet<>();
        if (transaction.getSubmittedBy() != null) {
            actorIds.add(transaction.getSubmittedBy());
        }
        if (transaction.getApprovedBy() != null) {
            actorIds.add(transaction.getApprovedBy());
        }
        if (transaction.getRejectedBy() != null) {
            actorIds.add(transaction.getRejectedBy());
        }
        if (transaction.getWithdrawnBy() != null) {
            actorIds.add(transaction.getWithdrawnBy());
        }
        if (!actorIds.isEmpty()) {
            Map<Long, AdminUserRespDTO> userMap = Objects.requireNonNull(adminUserApi.getUserMap(actorIds),
                    "EDHR archive release actor users are required");
            if (transaction.getSubmittedBy() != null) {
                AdminUserRespDTO user = Objects.requireNonNull(userMap.get(transaction.getSubmittedBy()),
                        "EDHR archive submittedBy user is required");
                manifest.put("submittedByName", requireActorNickname(user, "submittedBy"));
                manifest.put("submittedByUsername", user.getUsername());
            }
            if (transaction.getApprovedBy() != null) {
                AdminUserRespDTO user = Objects.requireNonNull(userMap.get(transaction.getApprovedBy()),
                        "EDHR archive approvedBy user is required");
                manifest.put("approvedByName", requireActorNickname(user, "approvedBy"));
                manifest.put("approvedByUsername", user.getUsername());
            }
            if (transaction.getRejectedBy() != null) {
                AdminUserRespDTO user = Objects.requireNonNull(userMap.get(transaction.getRejectedBy()),
                        "EDHR archive rejectedBy user is required");
                manifest.put("rejectedByName", requireActorNickname(user, "rejectedBy"));
                manifest.put("rejectedByUsername", user.getUsername());
            }
            if (transaction.getWithdrawnBy() != null) {
                AdminUserRespDTO user = Objects.requireNonNull(userMap.get(transaction.getWithdrawnBy()),
                        "EDHR archive withdrawnBy user is required");
                manifest.put("withdrawnByName", requireActorNickname(user, "withdrawnBy"));
                manifest.put("withdrawnByUsername", user.getUsername());
            }
        }
        return manifest;
    }

    private String requireActorNickname(AdminUserRespDTO user, String fieldName) {
        if (user == null || StrUtil.isBlank(user.getNickname())) {
            throw new IllegalStateException("EDHR archive " + fieldName + " nickname is required");
        }
        return user.getNickname();
    }

    private String requireSignatureActorName(Long actorId, String actionType) {
        AdminUserRespDTO user = adminUserApi.getUser(actorId);
        if (user == null || StrUtil.isBlank(user.getNickname())) {
            throw new IllegalStateException("EDHR batch signature actor name is required, actionType="
                    + actionType + ", actorId=" + value(actorId));
        }
        return user.getNickname();
    }

    private List<Map<String, Object>> buildArchiveReleaseEventManifests(
            MesProEdhrReleaseTransactionDO releaseTransaction) {
        if (releaseTransaction == null || releaseTransaction.getId() == null) {
            return List.of();
        }
        return releaseTransactionEventMapper.selectList(
                        new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProEdhrReleaseTransactionEventDO>()
                                .eq(MesProEdhrReleaseTransactionEventDO::getReleaseTransactionId,
                                        releaseTransaction.getId())
                                .orderByAsc(MesProEdhrReleaseTransactionEventDO::getOccurredAt)
                                .orderByAsc(MesProEdhrReleaseTransactionEventDO::getId))
                .stream()
                .map(this::toArchiveReleaseEventManifest)
                .toList();
    }

    private Map<String, Object> toArchiveReleaseEventManifest(MesProEdhrReleaseTransactionEventDO event) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", event.getId());
        manifest.put("releaseTransactionId", event.getReleaseTransactionId());
        manifest.put("eventType", event.getEventType());
        manifest.put("fromStatus", event.getFromStatus());
        manifest.put("toStatus", event.getToStatus());
        manifest.put("actorUserId", event.getActorUserId());
        manifest.put("reason", event.getReason());
        manifest.put("opinion", event.getOpinion());
        manifest.put("signoffEvidenceHash", event.getSignoffEvidenceHash());
        manifest.put("eventSnapshotJson", event.getEventSnapshotJson());
        manifest.put("evidenceHash", event.getEvidenceHash());
        manifest.put("occurredAt", event.getOccurredAt());
        return manifest;
    }

    private List<Map<String, Object>> buildArchiveTaskManifests(List<MesProEdhrBatchExecutionTaskDO> tasks) {
        return tasks.stream()
                .map(task -> {
                    Map<String, Object> taskManifest = new LinkedHashMap<>();
                    taskManifest.put("taskId", task.getId());
                    taskManifest.put("nodeType", resolveNodeType(task));
                    taskManifest.put("routeProcessId", task.getRouteProcessId());
                    taskManifest.put("executionId", task.getExecutionId());
                    taskManifest.put("formSlotType", task.getFormSlotType());
                    taskManifest.put("requiredPolicy", task.getRequiredPolicy());
                    taskManifest.put("requiredConditionJson", task.getRequiredConditionJson());
                    taskManifest.put("ownerRoleKey", task.getOwnerRoleKey());
                    taskManifest.put("archiveVisibility", task.getArchiveVisibility());
                    taskManifest.put("slotConfigSnapshotHash", task.getSlotConfigSnapshotHash());
                    taskManifest.put("processCode", task.getProcessCode());
                    taskManifest.put("processName", task.getProcessName());
                    taskManifest.put("batchRecordReportName", task.getBatchRecordReportName());
                    taskManifest.put("status", task.getStatus());
                    taskManifest.put("skippedBy", task.getSkippedBy());
                    taskManifest.put("skippedAt", task.getSkippedAt());
                    taskManifest.put("specialPayloadJson", task.getSpecialPayloadJson());
                    MesProBatchRecordExecutionDO execution = task.getExecutionId() == null
                            ? null : executionMapper.selectById(task.getExecutionId());
                    taskManifest.put("executionCode", execution == null ? null : execution.getExecutionCode());
                    taskManifest.put("domainTraceStatus", execution == null ? null : execution.getDomainTraceStatus());
                    taskManifest.put("domainTraceHash", execution == null ? null : execution.getDomainTraceHash());
                    taskManifest.put("fieldAuditRevision", execution == null ? null : execution.getFieldAuditRevision());
                    taskManifest.put("fieldAuditHeadHash", execution == null ? null : execution.getFieldAuditHeadHash());
                    taskManifest.put("signatures", task.getExecutionId() == null ? List.of()
                            : executionSignatureMapper.selectListByExecutionId(task.getExecutionId()).stream()
                            .map(signature -> {
                                Map<String, Object> signatureManifest = new LinkedHashMap<>();
                                signatureManifest.put("actionType", signature.getActionType());
                                signatureManifest.put("actorName", signature.getActorName());
                                signatureManifest.put("signedAt", signature.getSignedAt());
                                signatureManifest.put("approvalResult", signature.getApprovalResult());
                                return signatureManifest;
                            })
                            .toList());
                    MesProBatchRecordApprovalSnapshotDO approvalSnapshot = task.getExecutionId() == null
                            ? null : approvalSnapshotMapper.selectByExecutionId(task.getExecutionId());
                    taskManifest.put("approvalStatus", approvalSnapshot == null ? null : approvalSnapshot.getApprovalStatus());
                    taskManifest.put("approvalSnapshotHash", approvalSnapshot == null ? null : approvalSnapshot.getSnapshotHash());
                    List<MesProBatchRecordExecutionAttachmentDO> formAttachments = task.getExecutionId() == null
                            ? List.of() : attachmentMapper.selectListByExecutionId(task.getExecutionId());
                    List<MesProBatchRecordExecutionAttachmentDO> specialAttachments =
                            task.getExecutionId() == null ? attachmentMapper.selectListByBatchTaskId(task.getId()).stream()
                                    .filter(this::isBookedSpecialNodeAttachment)
                                    .toList() : List.of();
                    List<MesProBatchRecordExecutionAttachmentDO> attachments = new ArrayList<>(formAttachments);
                    attachments.addAll(specialAttachments);
                    taskManifest.put("attachmentCount", attachments.size());
                    taskManifest.put("attachmentManifests", attachments.stream()
                            .map(this::toArchiveAttachmentManifest)
                            .toList());
                    taskManifest.put("specialAttachmentCount", specialAttachments.size());
                    taskManifest.put("specialAttachments", specialAttachments.stream()
                            .map(this::toArchiveAttachmentManifest)
                            .toList());
                    taskManifest.put("attachmentRuleSummaries", buildArchiveAttachmentRuleSummaries(task));
                    return taskManifest;
                })
                .toList();
    }

    private Map<String, Object> toPrintableBodyFormSnapshot(MesProEdhrBatchExecutionTaskDO task) {
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        if (execution == null) {
            throw new IllegalStateException("eDHR batch archive printable snapshot missing execution: taskId=" + task.getId());
        }
        List<MesProBatchRecordExecutionSignatureDO> executionSignatures =
                executionSignatureMapper.selectTimelineListByExecutionId(execution.getId());
        List<MesProBatchRecordExecutionFieldAuditBatchDO> auditBatches =
                fieldAuditBatchMapper.selectListByExecutionId(execution.getId());
        MesProBatchRecordApprovalSnapshotDO approvalSnapshot =
                approvalSnapshotMapper.selectByExecutionId(execution.getId());
        MesProBatchRecordDomainTraceSnapshotDO domainTraceSnapshot =
                domainTraceSnapshotMapper.selectLatestByExecutionId(execution.getId());
        List<MesProBatchRecordExecutionAttachmentDO> attachments =
                attachmentMapper.selectListByExecutionId(execution.getId());
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", task.getId());
        snapshot.put("nodeType", resolveNodeType(task));
        snapshot.put("routeProcessId", task.getRouteProcessId());
        snapshot.put("routeProcessSort", task.getRouteProcessSort());
        snapshot.put("predecessorRouteProcessId", task.getPredecessorRouteProcessId());
        snapshot.put("rootProcessFlag", task.getRootProcessFlag());
        snapshot.put("processCode", task.getProcessCode());
        snapshot.put("processName", task.getProcessName());
        snapshot.put("batchRecordReportId", task.getBatchRecordReportId());
        snapshot.put("batchRecordReportName", task.getBatchRecordReportName());
        snapshot.put("executionId", execution.getId());
        snapshot.put("executionCode", execution.getExecutionCode());
        snapshot.put("status", execution.getStatus());
        snapshot.put("submittedAt", execution.getSubmittedAt());
        snapshot.put("approvedAt", execution.getApprovedAt());
        snapshot.put("sheetLayoutJson", execution.getSheetLayoutJson());
        snapshot.put("metaJson", execution.getMetaJson());
        snapshot.put("executionSnapshotJson", execution.getExecutionSnapshotJson());
        snapshot.put("cellValuesJson", execution.getCellValuesJson());
        snapshot.put("remark", execution.getRemark());
        snapshot.put("signatureCellMarkers", resolveArchiveSignatureCellMarkers(execution));
        snapshot.put("signatureSummary", toSignatureSummary(executionSignatures));
        snapshot.put("signatureRecords", executionSignatures.stream()
                .map(signature -> toExecutionSignatureRecord(signature, execution))
                .toList());
        snapshot.put("fieldAuditSummary", toFieldAuditSummary(execution, auditBatches));
        snapshot.put("approvalSummary", toApprovalSummary(task, execution, approvalSnapshot, executionSignatures));
        snapshot.put("domainTraceSummary", toDomainTraceSummary(execution, domainTraceSnapshot));
        snapshot.put("attachmentCount", attachments.size());
        snapshot.put("attachmentSummaries", attachments.stream()
                .map(this::toTimelineAttachmentSummary)
                .toList());
        snapshot.put("attachmentRuleSummaries", buildArchiveAttachmentRuleSummaries(task));
        return snapshot;
    }

    private List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> resolveArchiveSignatureCellMarkers(
            MesProBatchRecordExecutionDO execution) {
        List<EdhrBatchExecutionReviewTimelineRespVO.SignatureCellMarker> snapshotMarkers =
                extractSignatureCellMarkers(execution.getExecutionSnapshotJson());
        if (!snapshotMarkers.isEmpty()) {
            return snapshotMarkers;
        }
        return extractSignatureCellMarkers(execution.getSheetLayoutJson());
    }

    private Map<String, Object> toPrintableSpecialNodeSnapshot(MesProEdhrBatchExecutionTaskDO task) {
        JSONObject payload = StrUtil.isBlank(task.getSpecialPayloadJson()) ? new JSONObject()
                : JSON.parseObject(task.getSpecialPayloadJson());
        List<MesProBatchRecordExecutionAttachmentDO> specialAttachments =
                attachmentMapper.selectListByBatchTaskId(task.getId()).stream()
                        .filter(this::isBookedSpecialNodeAttachment)
                        .toList();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", task.getId());
        snapshot.put("nodeType", resolveNodeType(task));
        snapshot.put("routeProcessId", task.getRouteProcessId());
        snapshot.put("routeProcessSort", task.getRouteProcessSort());
        snapshot.put("predecessorRouteProcessId", task.getPredecessorRouteProcessId());
        snapshot.put("rootProcessFlag", task.getRootProcessFlag());
        snapshot.put("processCode", task.getProcessCode());
        snapshot.put("processName", task.getProcessName());
        snapshot.put("status", task.getStatus());
        snapshot.put("skippedBy", task.getSkippedBy());
        snapshot.put("skippedAt", task.getSkippedAt());
        snapshot.put("approvedAt", task.getApprovedAt());
        snapshot.put("operatorId", firstNonBlank(
                payload.get("skippedBy"),
                firstNonBlank(payload.get("completedBy"), task.getSkippedBy())));
        snapshot.put("operatedAt", firstNonBlank(
                payload.get("skippedAt"),
                firstNonBlank(payload.get("completedAt"),
                        firstNonBlank(task.getSkippedAt(), task.getApprovedAt()))));
        snapshot.put("specialPayloadJson", task.getSpecialPayloadJson());
        snapshot.put("specialAttachments", specialAttachments.stream()
                .map(this::toArchiveAttachmentManifest)
                .toList());
        snapshot.put("attachmentCount", specialAttachments.size());
        return snapshot;
    }

    private List<Map<String, Object>> buildArchiveAttachmentRuleSummaries(MesProEdhrBatchExecutionTaskDO task) {
        if (task.getExecutionId() == null) {
            return List.of();
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        if (execution == null || StrUtil.isBlank(execution.getExecutionSnapshotJson())) {
            return List.of();
        }
        JSONObject snapshot = JSON.parseObject(execution.getExecutionSnapshotJson());
        List<JSONObject> fields = snapshot.getJSONArray("fields") == null
                ? List.of() : snapshot.getJSONArray("fields").toJavaList(JSONObject.class);
        return fields.stream()
                .filter(field -> field.getJSONObject("attachmentRule") != null
                        && !field.getJSONObject("attachmentRule").isEmpty())
                .map(field -> toArchiveAttachmentRuleSummary(task, field))
                .toList();
    }

    private Map<String, Object> toArchiveAttachmentRuleSummary(MesProEdhrBatchExecutionTaskDO task, JSONObject field) {
        JSONObject attachmentRule = field.getJSONObject("attachmentRule");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("executionId", task.getExecutionId());
        summary.put("batchTaskId", task.getId());
        summary.put("fieldPath", field.getString("fieldPath"));
        summary.put("fieldKey", field.getString("fieldKey"));
        summary.put("label", field.getString("label"));
        summary.put("required", attachmentRule.getBoolean("required"));
        summary.put("minCount", attachmentRule.getInteger("minCount"));
        summary.put("maxCount", attachmentRule.getInteger("maxCount"));
        summary.put("attachmentType", attachmentRule.getString("attachmentType"));
        summary.put("groupKey", attachmentRule.getString("groupKey"));
        return summary;
    }

    private Map<String, Object> toArchiveDossierItemManifest(MesProEdhrBatchDossierItemDO item) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", item.getId());
        manifest.put("itemType", item.getItemType());
        manifest.put("itemKey", item.getItemKey());
        manifest.put("itemName", item.getItemName());
        manifest.put("requiredFlag", item.getRequiredFlag());
        manifest.put("itemStatus", item.getItemStatus());
        manifest.put("sourceDocType", item.getSourceDocType());
        manifest.put("sourceDocId", item.getSourceDocId());
        manifest.put("sourceDocCode", item.getSourceDocCode());
        manifest.put("sourceDocStatus", item.getSourceDocStatus());
        manifest.put("sourceDocResult", item.getSourceDocResult());
        manifest.put("sourceDocHash", item.getSourceDocHash());
        manifest.put("completedAt", item.getCompletedAt());
        manifest.put("verifiedAt", item.getVerifiedAt());
        return manifest;
    }

    private Map<String, Object> toArchiveAttachmentManifest(MesProBatchRecordExecutionAttachmentDO attachment) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("id", attachment.getId());
        manifest.put("executionId", attachment.getExecutionId());
        manifest.put("batchTaskId", attachment.getBatchTaskId());
        manifest.put("workTaskId", attachment.getWorkTaskId());
        manifest.put("rowIndex", attachment.getRowIndex());
        manifest.put("columnIndex", attachment.getColumnIndex());
        manifest.put("fieldKey", attachment.getFieldKey());
        manifest.put("fieldPath", attachment.getFieldPath());
        manifest.put("fieldLabel", attachment.getFieldLabel());
        manifest.put("attachmentType", attachment.getAttachmentType());
        manifest.put("attachmentGroupKey", attachment.getAttachmentGroupKey());
        manifest.put("attachmentAction", attachment.getAttachmentAction());
        manifest.put("versionNo", attachment.getVersionNo());
        manifest.put("fileId", attachment.getFileId());
        manifest.put("fileName", attachment.getFileName());
        manifest.put("contentType", attachment.getContentType());
        manifest.put("fileSize", attachment.getFileSize());
        manifest.put("sha256", attachment.getSha256());
        manifest.put("storageConfigId", attachment.getStorageConfigId());
        manifest.put("storagePath", attachment.getStoragePath());
        manifest.put("storageRetentionHash", attachment.getStorageRetentionHash());
        manifest.put("auditBatchId", attachment.getAuditBatchId());
        manifest.put("signatureId", attachment.getSignatureId());
        manifest.put("previousAttachmentHash", attachment.getPreviousAttachmentHash());
        manifest.put("attachmentHash", attachment.getAttachmentHash());
        manifest.put("operatorId", attachment.getOperatorId());
        manifest.put("operatorName", attachment.getOperatorName());
        manifest.put("operatedAt", attachment.getOperatedAt());
        return manifest;
    }

    private byte[] buildPdfBytes(String manifest) {
        ensurePrintableArchiveSnapshot(manifest);
        return MesProEdhrBatchArchivePrintablePdfRenderer.render(
                manifest, BATCH_ARCHIVE_PDF_FONT_PATH, BATCH_ARCHIVE_PDF_SYMBOL_FONT_PATH);
    }

    private void ensurePrintableArchiveSnapshot(String manifest) {
        if (StrUtil.isBlank(manifest)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
        }
        try {
            JSONObject snapshot = JSON.parseObject(manifest);
            if (snapshot == null || !PRINTABLE_ARCHIVE_SCHEMA_VERSION.equals(snapshot.getString("schemaVersion"))) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
            }
            if (snapshot.getJSONArray("bodyForms") == null || snapshot.getJSONArray("appendixSpecialNodes") == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
            }
            for (JSONObject form : jsonArrayObjects(snapshot, "bodyForms")) {
                if (StrUtil.isBlank(form.getString("sheetLayoutJson"))
                        || StrUtil.isBlank(form.getString("executionSnapshotJson"))
                        || StrUtil.isBlank(form.getString("cellValuesJson"))) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
                }
            }
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_ARCHIVE_REGENERATE_REQUIRED);
        }
    }

    private List<String> buildPdfLines(String manifest) {
        String safeManifest = StrUtil.nullToEmpty(manifest);
        String hash = DigestUtil.sha256Hex(safeManifest);
        List<String> lines = new ArrayList<>();
        lines.add("eDHR Batch Final Archive");
        lines.add("eDHR 批次最终归档 PDF");
        lines.add("");
        lines.add("批次摘要");
        appendJsonScalar(lines, safeManifest, "batchExecutionId", "批次ID");
        appendJsonScalar(lines, safeManifest, "batchCode", "批号");
        appendJsonScalar(lines, safeManifest, "routeId", "路线ID");
        appendJsonScalar(lines, safeManifest, "aggregateHash", "归档聚合哈希");
        lines.add("");
        lines.add("普通表单与特殊节点");
        appendTaskLines(lines, safeManifest);
        lines.add("");
        lines.add("签名记录");
        lines.add("审核/批准记录");
        appendSignatureLines(lines, safeManifest);
        lines.add("");
        lines.add("附件清单");
        appendAttachmentLines(lines, safeManifest);
        lines.add("");
        lines.add("卷宗项");
        appendDossierLines(lines, safeManifest);
        lines.add("");
        lines.add("返工/驳回/变更事件");
        appendChangeEventLines(lines, safeManifest);
        lines.add("");
        lines.add("审计追踪");
        lines.add("审计追踪来源: manifest json, aggregate hash, signature hash, approval snapshot hash, domain trace hash");
        lines.add("");
        lines.add("归档哈希");
        lines.add("manifest hash: " + hash);
        lines.add("manifest json: " + safeManifest);
        return lines;
    }

    private void appendJsonScalar(List<String> lines, String manifest, String key, String label) {
        Object value = firstJsonValue(manifest, key);
        if (value != null) {
            lines.add(label + ": " + value(value));
        }
    }

    private void appendTaskLines(List<String> lines, String manifest) {
        List<JSONObject> tasks = jsonArrayObjects(manifest, "tasks");
        if (tasks.isEmpty()) {
            lines.add("无任务");
            return;
        }
        for (JSONObject task : tasks) {
            lines.add("任务: taskId=" + value(task.get("taskId"))
                    + ", nodeType=" + value(task.get("nodeType"))
                    + ", processName=" + value(task.get("processName"))
                    + ", batchRecordReportName=" + value(task.get("batchRecordReportName"))
                    + ", executionId=" + value(task.get("executionId"))
                    + ", status=" + value(task.get("status")));
            String specialPayloadJson = task.getString("specialPayloadJson");
            if (StrUtil.isNotBlank(specialPayloadJson)) {
                lines.add("  specialPayloadJson: " + shortText(specialPayloadJson, 240));
            }
            if (Integer.valueOf(45).equals(task.getInteger("status")) || StrUtil.isNotBlank(specialPayloadJson)) {
                JSONObject skippedPayload = StrUtil.isBlank(specialPayloadJson) ? null : JSON.parseObject(specialPayloadJson);
                lines.add("  跳过: 操作人=" + value(firstNonBlank(task.get("skippedBy"), skippedPayload == null ? null : skippedPayload.get("skippedBy")))
                        + ", 操作时间=" + value(firstNonBlank(task.get("skippedAt"), skippedPayload == null ? null : skippedPayload.get("skippedAt"))));
            }
            lines.add("  approvalStatus: " + value(task.get("approvalStatus")));
            lines.add("  approvalSnapshotHash: " + value(task.get("approvalSnapshotHash")));
            lines.add("  attachmentCount: " + value(task.get("attachmentCount")));
            List<JSONObject> attachmentRules = jsonArrayObjects(task, "attachmentRuleSummaries");
            for (JSONObject rule : attachmentRules) {
                lines.add("  附件规则: fieldPath=" + value(rule.get("fieldPath"))
                        + ", fieldKey=" + value(rule.get("fieldKey"))
                        + ", label=" + value(rule.get("label"))
                        + ", required=" + value(rule.get("required"))
                        + ", minCount=" + value(rule.get("minCount"))
                        + ", maxCount=" + value(rule.get("maxCount"))
                        + ", attachmentType=" + value(rule.get("attachmentType"))
                        + ", groupKey=" + value(rule.get("groupKey")));
            }
            List<JSONObject> attachments = jsonArrayObjects(task, "attachmentManifests");
            for (JSONObject attachment : attachments) {
                lines.add("  附件: fileName=" + value(attachment.get("fileName"))
                        + ", fieldKey=" + value(attachment.get("fieldKey"))
                        + ", fieldLabel=" + value(attachment.get("fieldLabel"))
                        + ", attachmentType=" + value(attachment.get("attachmentType"))
                        + ", sha256=" + value(attachment.get("sha256"))
                        + ", attachmentHash=" + value(attachment.get("attachmentHash"))
                        + ", operatorName=" + value(attachment.get("operatorName")));
            }
        }
    }

    private void appendSignatureLines(List<String> lines, String manifest) {
        List<JSONObject> tasks = jsonArrayObjects(manifest, "tasks");
        if (tasks.isEmpty()) {
            lines.add("无签名");
            return;
        }
        for (JSONObject task : tasks) {
            List<JSONObject> signatures = jsonArrayObjects(task, "signatures");
            if (signatures.isEmpty()) {
                continue;
            }
            lines.add("任务 " + value(task.get("taskId")) + " 签名:");
            for (JSONObject signature : signatures) {
                lines.add("  actionType=" + value(signature.get("actionType"))
                        + ", actorName=" + value(signature.get("actorName"))
                        + ", signedAt=" + value(signature.get("signedAt"))
                        + ", approvalResult=" + value(signature.get("approvalResult")));
            }
        }
    }

    private void appendAttachmentLines(List<String> lines, String manifest) {
        List<JSONObject> tasks = jsonArrayObjects(manifest, "tasks");
        boolean hasAny = false;
        for (JSONObject task : tasks) {
            List<JSONObject> attachments = jsonArrayObjects(task, "attachmentManifests");
            if (attachments.isEmpty()) {
                continue;
            }
            hasAny = true;
            lines.add("任务 " + value(task.get("taskId")) + " 附件数: " + attachments.size());
            for (JSONObject attachment : attachments) {
                lines.add("  fileName=" + value(attachment.get("fileName"))
                        + ", fieldPath=" + value(attachment.get("fieldPath"))
                        + ", contentType=" + value(attachment.get("contentType"))
                        + ", fileSize=" + value(attachment.get("fileSize"))
                        + ", sha256=" + value(attachment.get("sha256"))
                        + ", attachmentHash=" + value(attachment.get("attachmentHash")));
            }
        }
        if (!hasAny) {
            lines.add("无附件");
        }
    }

    private void appendDossierLines(List<String> lines, String manifest) {
        List<JSONObject> dossierItems = jsonArrayObjects(manifest, "dossierItems");
        if (dossierItems.isEmpty()) {
            lines.add("无卷宗项");
            return;
        }
        for (JSONObject item : dossierItems) {
            lines.add("卷宗项: itemType=" + value(item.get("itemType"))
                    + ", itemKey=" + value(item.get("itemKey"))
                    + ", itemName=" + value(item.get("itemName"))
                    + ", itemStatus=" + value(item.get("itemStatus"))
                    + ", sourceDocCode=" + value(item.get("sourceDocCode"))
                    + ", sourceDocResult=" + value(item.get("sourceDocResult"))
                    + ", sourceDocHash=" + value(item.get("sourceDocHash"))
                    + ", completedAt=" + value(item.get("completedAt"))
                    + ", verifiedAt=" + value(item.get("verifiedAt")));
        }
    }

    private void appendChangeEventLines(List<String> lines, String manifest) {
        List<JSONObject> changeEvents = jsonArrayObjects(manifest, "changeEvents");
        if (changeEvents.isEmpty()) {
            lines.add("无变更事件");
            return;
        }
        for (JSONObject event : changeEvents) {
            lines.add("变更事件: changeCode=" + value(event.get("changeCode"))
                    + ", changeType=" + value(event.get("changeType"))
                    + ", changeStatus=" + value(event.get("changeStatus"))
                    + ", reasonCategory=" + value(event.get("reasonCategory"))
                    + ", effectiveAt=" + value(event.get("effectiveAt")));
        }
    }

    private List<JSONObject> jsonArrayObjects(String manifest, String key) {
        if (StrUtil.isBlank(manifest)) {
            return List.of();
        }
        try {
            JSONObject root = JSON.parseObject(manifest);
            return jsonArrayObjects(root, key);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private List<JSONObject> jsonArrayObjects(JSONObject root, String key) {
        if (root == null) {
            return List.of();
        }
        return root.getJSONArray(key) == null ? List.of() : root.getJSONArray(key).toJavaList(JSONObject.class);
    }

    private Object firstNonBlank(Object first, Object second) {
        if (!StrUtil.isBlankIfStr(first)) {
            return first;
        }
        return second;
    }

    private Object firstJsonValue(String manifest, String key) {
        if (StrUtil.isBlank(manifest)) {
            return null;
        }
        try {
            return JSON.parseObject(manifest).get(key);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String shortText(String value, int maxLength) {
        String source = StrUtil.nullToEmpty(value);
        if (source.length() <= maxLength) {
            return source;
        }
        return source.substring(0, maxLength) + "...";
    }

    private BatchSignatureTimeEvidence buildBatchSignatureTimeEvidence(
            Long batchExecutionId,
            String actionType,
            Long actorId,
            LocalDateTime signedAt,
            MesProBatchRecordExecutionSignatureTimeReqVO signatureTime) {
        LocalDateTime selectedSignedAt = signatureTime == null ? null : signatureTime.getSelectedSignedAt();
        String signatureTimeMode = SIGNATURE_TIME_MODE_SERVER;
        LocalDateTime displayAt = signedAt;
        String selectedTimeZone = DEFAULT_SIGNATURE_TIME_ZONE;
        String selectedTimeReason = "";
        if (selectedSignedAt != null || (signatureTime != null
                && (StrUtil.isNotBlank(signatureTime.getSelectedTimeZone())
                || StrUtil.isNotBlank(signatureTime.getSelectedTimeReason())))) {
            throw exception(BAD_REQUEST, "正式电子签名时间必须由系统自动生成，不允许人工选择或回填");
        }
        String auditHash = DigestUtil.sha256Hex(String.join("|",
                SIGNATURE_TIME_POLICY_VERSION,
                value(batchExecutionId),
                value(actionType),
                value(actorId),
                value(signedAt),
                signatureTimeMode,
                value(displayAt),
                value(null),
                value(selectedTimeZone),
                value(selectedTimeReason)));
        return new BatchSignatureTimeEvidence(
                null,
                displayAt,
                signatureTimeMode,
                selectedTimeZone,
                selectedTimeReason,
                SIGNATURE_TIME_POLICY_VERSION,
                auditHash);
    }

    private String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Long currentUserId() {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        return loginUserId == null ? 0L : loginUserId;
    }

    private String requireSpecialNodeAttachmentAuditReason(String rawReason) {
        String reason = StrUtil.trim(rawReason);
        if (StrUtil.isBlank(reason)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_SPECIAL_NODE_INVALID);
        }
        return reason;
    }

    private void recordAttachmentPrepareUploadAudit(MesProEdhrBatchExecutionTaskDO task,
                                                    MesProBatchRecordExecutionAttachmentDO pendingAttachment,
                                                    MesProEdhrSpecialNodeAttachmentPrepareUploadResult result) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("requestSource", "BATCH_EXECUTION_DETAIL");
        metadata.put("associatedSignatureId", "NOT_APPLICABLE");
        metadata.put("reason", "特殊节点附件上传预登记");
        metadata.put("batchTaskId", task.getId());
        metadata.put("nodeType", resolveNodeType(task));
        metadata.put("uploadToken", result.getUploadToken());
        metadata.put("fileId", result.getFileId());
        metadata.put("fileName", result.getFileName());
        metadata.put("fileSize", result.getFileSize());
        metadata.put("sha256", result.getSha256());
        metadata.put("storageConfigId", result.getStorageConfigId());
        metadata.put("storagePath", result.getStoragePath());
        metadata.put("storageRetentionHash", result.getStorageRetentionHash());
        metadata.put("previousAttachmentHash", pendingAttachment.getPreviousAttachmentHash());
        metadata.put("attachmentChainHeadHash", pendingAttachment.getAttachmentHash());
        metadata.put("pendingAttachment", toAttachmentAuditPayload(pendingAttachment));
        recordRegulatedOperationAudit("SPECIAL_NODE_ATTACHMENT", String.valueOf(pendingAttachment.getId()),
                "ATTACHMENT_PREPARE_UPLOAD", "特殊节点附件上传预登记",
                task.getBatchExecutionId(), SPECIAL_NODE_ATTACHMENT_EXECUTION_ID, null,
                null, task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS",
                pendingAttachment.getPreviousAttachmentHash(), pendingAttachment.getAttachmentHash(),
                JSON.toJSONString(metadata));
    }

    private void recordPendingAttachmentDeleteAudit(MesProEdhrBatchExecutionTaskDO task,
                                                    MesProBatchRecordExecutionAttachmentDO deletedAttachment,
                                                    String reason) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("requestSource", "BATCH_EXECUTION_DETAIL");
        metadata.put("associatedSignatureId", "NOT_APPLICABLE");
        metadata.put("reason", reason);
        metadata.put("batchTaskId", task.getId());
        metadata.put("nodeType", resolveNodeType(task));
        metadata.put("fileId", deletedAttachment.getFileId());
        metadata.put("fileName", deletedAttachment.getFileName());
        metadata.put("fileSize", deletedAttachment.getFileSize());
        metadata.put("sha256", deletedAttachment.getSha256());
        metadata.put("storageConfigId", deletedAttachment.getStorageConfigId());
        metadata.put("storagePath", deletedAttachment.getStoragePath());
        metadata.put("previousAttachmentHash", deletedAttachment.getPreviousAttachmentHash());
        metadata.put("attachmentChainHeadHash", deletedAttachment.getAttachmentHash());
        metadata.put("deletedAttachment", toAttachmentAuditPayload(deletedAttachment));
        recordRegulatedOperationAudit("SPECIAL_NODE_ATTACHMENT", String.valueOf(deletedAttachment.getId()),
                "ATTACHMENT_PENDING_DELETE", "删除待提交特殊节点附件",
                task.getBatchExecutionId(), deletedAttachment.getExecutionId(), null,
                null, task.getRouteProcessId(), task.getBatchRecordReportId(), task.getRecordCategory(),
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS",
                deletedAttachment.getAttachmentHash(), hashAuditPayload(metadata), JSON.toJSONString(metadata));
    }

    private void recordAttachmentSavePendingAudit(MesProEdhrBatchExecutionDO batch,
                                                  String reason,
                                                  List<MesProBatchRecordExecutionAttachmentDO> pendingAttachments,
                                                  List<MesProBatchRecordExecutionAttachmentDO> persistedAttachments,
                                                  List<Map<String, Object>> taskPayloads) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("requestSource", "BATCH_EXECUTION_DETAIL");
        metadata.put("associatedSignatureId", "NOT_APPLICABLE");
        metadata.put("reason", reason);
        metadata.put("batchExecutionId", batch.getId());
        metadata.put("pendingAttachmentCount", pendingAttachments.size());
        metadata.put("persistedAttachmentCount", persistedAttachments.size());
        metadata.put("pendingAttachments", pendingAttachments.stream()
                .map(this::toAttachmentAuditPayload)
                .toList());
        metadata.put("persistedAttachments", persistedAttachments.stream()
                .map(this::toAttachmentAuditPayload)
                .toList());
        metadata.put("taskPayloads", taskPayloads);
        metadata.put("beforeAttachmentHeadHash", pendingAttachments.isEmpty() ? null
                : pendingAttachments.get(pendingAttachments.size() - 1).getAttachmentHash());
        metadata.put("attachmentChainHeadHash", persistedAttachments.isEmpty() ? null
                : persistedAttachments.get(persistedAttachments.size() - 1).getAttachmentHash());
        recordRegulatedOperationAudit("BATCH_EXECUTION", String.valueOf(batch.getId()),
                "ATTACHMENT_SAVE_PENDING", "保存待提交特殊节点附件",
                batch.getId(), SPECIAL_NODE_ATTACHMENT_EXECUTION_ID, null,
                batch.getRouteId(), null, null, null,
                "mes:pro-edhr-batch-execution:update", "ALLOW", "SUCCESS",
                hashAuditPayload(pendingAttachments.stream().map(this::toAttachmentAuditPayload).toList()),
                hashAuditPayload(metadata), JSON.toJSONString(metadata));
    }

    private Map<String, Object> toAttachmentAuditPayload(MesProBatchRecordExecutionAttachmentDO attachment) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", attachment.getId());
        payload.put("batchExecutionId", attachment.getBatchExecutionId());
        payload.put("batchTaskId", attachment.getBatchTaskId());
        payload.put("executionId", attachment.getExecutionId());
        payload.put("workTaskId", attachment.getWorkTaskId());
        payload.put("fieldKey", attachment.getFieldKey());
        payload.put("fieldPath", attachment.getFieldPath());
        payload.put("fieldLabel", attachment.getFieldLabel());
        payload.put("attachmentType", attachment.getAttachmentType());
        payload.put("attachmentGroupKey", attachment.getAttachmentGroupKey());
        payload.put("attachmentAction", attachment.getAttachmentAction());
        payload.put("versionNo", attachment.getVersionNo());
        payload.put("fileId", attachment.getFileId());
        payload.put("fileName", attachment.getFileName());
        payload.put("fileSize", attachment.getFileSize());
        payload.put("sha256", attachment.getSha256());
        payload.put("storageConfigId", attachment.getStorageConfigId());
        payload.put("storagePath", attachment.getStoragePath());
        payload.put("storageRetentionHash", attachment.getStorageRetentionHash());
        payload.put("previousAttachmentHash", attachment.getPreviousAttachmentHash());
        payload.put("attachmentHash", attachment.getAttachmentHash());
        payload.put("operatorId", attachment.getOperatorId());
        payload.put("operatedAt", attachment.getOperatedAt());
        payload.put("reasonCategory", attachment.getReasonCategory());
        payload.put("reasonText", attachment.getReasonText());
        return payload;
    }

    private String hashAuditPayload(Object payload) {
        return MesProBatchRecordExecutionFieldAuditHasher.sha256(JSON.toJSONString(payload));
    }

    private void recordRegulatedOperationAudit(String objectType, String objectId, String operationType,
                                               String actionName, Long batchExecutionId, Long executionId,
                                               Long workTaskId, Long routeId, Long routeProcessId, String reportId,
                                               String recordCategory, String permissionCode, String permissionDecision,
                                               String resultStatus, String beforeSummaryHash, String afterSummaryHash,
                                               String metadataJson) {
        Long actorUserId = requireAuditActorUserId();
        String requestId = "EDHR-AUD-" + java.util.UUID.randomUUID();
        JSONObject metadata = JSON.parseObject(metadataJson);
        if (metadata == null) {
            throw new IllegalStateException("eDHR regulated audit metadata is required");
        }
        metadata.putIfAbsent("auditRequestId", requestId);
        metadata.putIfAbsent("idempotencyKey", requestId);
        metadata.putIfAbsent("associatedSignatureId", "NOT_APPLICABLE");
        metadata.putIfAbsent("permissionDecision", permissionDecision);
        metadata.putIfAbsent("resultStatus", resultStatus);
        operationAuditService.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId(requestId)
                .setObjectType(objectType)
                .setObjectId(objectId)
                .setBatchExecutionId(batchExecutionId)
                .setExecutionId(executionId)
                .setWorkTaskId(workTaskId)
                .setRouteId(routeId)
                .setRouteProcessId(routeProcessId)
                .setReportId(reportId)
                .setRecordCategory(recordCategory)
                .setOperationType(operationType)
                .setActionName(actionName)
                .setActorUserId(actorUserId)
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode(permissionCode)
                .setPermissionDecision(permissionDecision)
                .setResultStatus(resultStatus)
                .setBeforeSummaryHash(beforeSummaryHash)
                .setAfterSummaryHash(afterSummaryHash)
                .setMetadataJson(metadata.toJSONString()));
    }

    private Long requireAuditActorUserId() {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId == null) {
            throw exception(UNAUTHORIZED);
        }
        return loginUserId;
    }

    private void recordOperationAudit(String objectType, String objectId, String operationType, String actionName,
                                      Long batchExecutionId, Long executionId, Long workTaskId, Long routeId,
                                      Long routeProcessId, String reportId, String recordCategory,
                                      String permissionCode, String permissionDecision, String resultStatus,
                                      String beforeSummaryHash, String afterSummaryHash, String metadataJson) {
        recordOperationAudit(objectType, objectId, operationType, actionName, batchExecutionId, executionId,
                workTaskId, routeId, routeProcessId, reportId, recordCategory, permissionCode,
                permissionDecision, resultStatus, beforeSummaryHash, afterSummaryHash, metadataJson, false);
    }

    private void recordOperationAudit(String objectType, String objectId, String operationType, String actionName,
                                      Long batchExecutionId, Long executionId, Long workTaskId, Long routeId,
                                      Long routeProcessId, String reportId, String recordCategory,
                                      String permissionCode, String permissionDecision, String resultStatus,
                                      String beforeSummaryHash, String afterSummaryHash, String metadataJson,
                                      boolean callerTransaction) {
        OperationAuditEnrichment enrichment =
                enrichActiveOrderOperationAudit(batchExecutionId, afterSummaryHash, metadataJson);
        MesProEdhrOperationAuditCommand command = new MesProEdhrOperationAuditCommand()
                .setRequestId("EDHR-AUD-" + java.util.UUID.randomUUID())
                .setObjectType(objectType)
                .setObjectId(objectId)
                .setBatchExecutionId(batchExecutionId)
                .setExecutionId(executionId)
                .setWorkTaskId(workTaskId)
                .setRouteId(routeId)
                .setRouteProcessId(routeProcessId)
                .setReportId(reportId)
                .setRecordCategory(recordCategory)
                .setOperationType(operationType)
                .setActionName(actionName)
                .setActorUserId(currentUserId())
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode(permissionCode)
                .setPermissionDecision(permissionDecision)
                .setResultStatus(resultStatus)
                .setBeforeSummaryHash(beforeSummaryHash)
                .setAfterSummaryHash(enrichment.afterSummaryHash())
                .setMetadataJson(enrichment.metadataJson());
        if (callerTransaction) {
            operationAuditService.recordInCallerTransaction(command);
        } else {
            operationAuditService.record(command);
        }
    }

    private OperationAuditEnrichment enrichActiveOrderOperationAudit(Long batchExecutionId,
                                                                     String afterSummaryHash,
                                                                     String metadataJson) {
        if (batchExecutionId == null) {
            return new OperationAuditEnrichment(metadataJson, afterSummaryHash);
        }
        JSONObject metadata = StrUtil.isBlank(metadataJson) ? new JSONObject(true) : JSON.parseObject(metadataJson);
        if (metadata == null) {
            throw new IllegalStateException("active order operation audit metadata is invalid: " + batchExecutionId);
        }
        List<MesProEdhrBatchExecutionOriginDO> origins =
                batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId);
        if (origins == null || origins.isEmpty()) {
            Long activeOrderId = metadata.getLong("activeOrderId");
            if (activeOrderId == null || StrUtil.isNotBlank(afterSummaryHash)) {
                return new OperationAuditEnrichment(metadata.toJSONString(), afterSummaryHash);
            }
            String sourceSnapshotHash = metadata.getString("sourceSnapshotHash");
            if (StrUtil.isBlank(sourceSnapshotHash)) {
                throw new IllegalStateException("active order operation audit source snapshot hash is missing: "
                        + batchExecutionId);
            }
            return new OperationAuditEnrichment(metadata.toJSONString(), normalizeAuditSummaryHash(sourceSnapshotHash));
        }
        List<Long> activeOrderIds = origins.stream()
                .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (activeOrderIds.isEmpty()) {
            return new OperationAuditEnrichment(metadataJson, afterSummaryHash);
        }
        if (activeOrderIds.size() > 1) {
            throw new IllegalStateException("active order operation audit has multiple active order origins: "
                    + batchExecutionId);
        }
        Long activeOrderId = activeOrderIds.get(0);
        Long existingActiveOrderId = metadata.getLong("activeOrderId");
        if (existingActiveOrderId != null && !Objects.equals(existingActiveOrderId, activeOrderId)) {
            throw new IllegalStateException("active order operation audit source mismatch: " + batchExecutionId);
        }
        metadata.put("activeOrderId", activeOrderId);
        String resolvedAfterSummaryHash = afterSummaryHash;
        if (StrUtil.isBlank(resolvedAfterSummaryHash)) {
            List<String> sourceSnapshotHashes = origins.stream()
                    .map(MesProEdhrBatchExecutionOriginDO::getSourceSnapshotHash)
                    .filter(StrUtil::isNotBlank)
                    .distinct()
                    .toList();
            if (sourceSnapshotHashes.size() > 1) {
                throw new IllegalStateException("active order operation audit has multiple source snapshot hashes: "
                        + batchExecutionId);
            }
            if (sourceSnapshotHashes.isEmpty()) {
                throw new IllegalStateException("active order operation audit source snapshot hash is missing: "
                        + batchExecutionId);
            }
            resolvedAfterSummaryHash = sourceSnapshotHashes.get(0);
        }
        return new OperationAuditEnrichment(metadata.toJSONString(), normalizeAuditSummaryHash(resolvedAfterSummaryHash));
    }

    private String normalizeAuditSummaryHash(String summaryHash) {
        if (StrUtil.isBlank(summaryHash) || summaryHash.length() <= 64) {
            return summaryHash;
        }
        return DigestUtil.sha256Hex(summaryHash);
    }

    private record OperationAuditEnrichment(String metadataJson, String afterSummaryHash) {
    }

    private MesProEdhrBatchProvisioningRecordDO createProvisioningRecord(
            MesProEdhrBatchExecutionDO batch, MesBatchExecutionProvisionCommand command) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (batch == null || batch.getId() == null || command == null
                || StrUtil.isBlank(command.getSourceCredentialId())
                || StrUtil.isBlank(command.getSourceSnapshotHash())
                || StrUtil.isBlank(command.getSourceVersion())
                || StrUtil.isBlank(command.getSourceBundleHash())) {
            throw new IllegalStateException("BATCH_PROVISIONING_SOURCE_INCOMPLETE");
        }
        MesProEdhrBatchProvisioningRecordDO existing = provisioningRecordMapper
                .selectByIdempotencyKey(tenantId, command.getIdempotencyKey());
        if (existing != null) {
            if (!Objects.equals(existing.getBatchExecutionId(), batch.getId())
                    || !Objects.equals(existing.getSourceSnapshotHash(), command.getSourceSnapshotHash())) {
                throw new IllegalStateException("BATCH_PROVISIONING_IDEMPOTENCY_CONFLICT");
            }
            return existing;
        }
        String sourceCredentialHash = command.getCompletionBackfillReceiptHash();
        MesProEdhrBatchProvisioningRecordDO record = new MesProEdhrBatchProvisioningRecordDO()
                .setTenantId(tenantId).setBatchExecutionId(batch.getId())
                .setEntryType(command.getEntryType()).setEntryBusinessId(command.getEntryBusinessId())
                .setSourceCredentialId(command.getSourceCredentialId()).setSourceCredentialHash(sourceCredentialHash)
                .setSourceSnapshotHash(command.getSourceSnapshotHash()).setSourceBundleHash(command.getSourceBundleHash())
                .setSourceVersion(command.getSourceVersion()).setIdempotencyKey(command.getIdempotencyKey())
                .setStatus(MesBatchProvisioningStatus.BATCH_PROVISIONING.name()).setAttemptCount(1);
        if (provisioningRecordMapper.insert(record) != 1 || record.getId() == null) {
            throw new IllegalStateException("BATCH_PROVISIONING_RECORD_PERSIST_FAILED");
        }
        return record;
    }

    /** Keep the entry contract traceable until Flow 6 owns durable source relations. */
    private String entryAuditMetadata(MesBatchExecutionProvisionCommand command) {
        return entryAuditMetadata(command, null);
    }

    private String entryAuditMetadata(MesBatchExecutionProvisionCommand command, Long provisioningReceiptId) {
        if (command == null) {
            return null;
        }
        JSONObject metadata = new JSONObject(true);
        String entryType = MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(command.getEntryType())
                && command.getActiveOrderId() != null
                ? MesProEdhrBatchTraceFormalSourceResolver.ACTIVE_ORDER_COMPLETION : command.getEntryType();
        metadata.put("entryType", entryType);
        metadata.put("entryBusinessId", command.getEntryBusinessId());
        metadata.put("sourceCredentialType", command.getSourceCredentialType());
        metadata.put("sourceCredentialId", command.getSourceCredentialId());
        metadata.put("sourceRelationId", command.getSourceRelationId());
        metadata.put("sourceContextHash", command.getSourceContextHash());
        metadata.put("sourceSnapshotHash", command.getSourceSnapshotHash());
        metadata.put("sourceVersion", command.getSourceVersion());
        metadata.put("sourceBundleHash", command.getSourceBundleHash());
        JSONArray sourceEvidence = JSON.parseArray(JSON.toJSONString(
                command.getSourceEvidence() == null ? List.of() : command.getSourceEvidence()));
        metadata.put("originKey", command.getActiveOrderId() == null
                ? entryType + ":" + command.getSourceCredentialId()
                : "ACTIVE_ORDER:" + command.getActiveOrderId());
        metadata.put("expectedSourceVersion", command.getExpectedSourceVersion());
        metadata.put("activeOrderId", command.getActiveOrderId());
        metadata.put("workOrderId", command.getWorkOrderId());
        metadata.put("batchCode", command.getBatchCode());
        metadata.put("routeId", command.getRouteId());
        metadata.put("routeVersionId", command.getRouteVersionId());
        metadata.put("bindingVersion", command.getBindingVersion());
        metadata.put("batchPickListRelationId", command.getBatchPickListRelationId());
        metadata.put("completionBackfillReceiptId", command.getCompletionBackfillReceiptId());
        metadata.put("completionBackfillReceiptHash", command.getCompletionBackfillReceiptHash());
        metadata.put("sourceCredentialHash", command.getCompletionBackfillReceiptHash());
        metadata.put("idempotencyKey", command.getIdempotencyKey());
        metadata.put("payloadHash", command.getPayloadHash());
        metadata.put("completionTransactionId", command.getCompletionTransactionId());
        metadata.put("completionVersion", command.getCompletionVersion());
        metadata.put("pickListBindingId", command.getPickListBindingId());
        metadata.put("pickListId", command.getPickListId());
        metadata.put("pickListSources", JSON.parseArray(JSON.toJSONString(
                command.getPickListSources() == null ? List.of() : command.getPickListSources())));
        metadata.put("activeOrderPickListBindingCount", command.getPickListSources() == null
                ? 0 : command.getPickListSources().size());
        if (command.getOrderExceptions() != null && !command.getOrderExceptions().isEmpty()) {
            metadata.put("orderExceptions", command.getOrderExceptions().stream()
                    .map(MesOrderException::snapshotFields).toList());
        }
        metadata.put("hasActualLoss", command.getCompletionBackfillReceipt() == null
                ? null : command.getCompletionBackfillReceipt().getHasActualLoss());
        metadata.put("batchProvisionReceiptId", provisioningReceiptId);
        metadata.put("batchProvisionStatus", provisioningReceiptId == null
                ? null : MesBatchProvisioningStatus.BATCH_PROVISIONING.name());
        if (provisioningReceiptId != null) {
            JSONObject provisionEvidence = new JSONObject(true);
            provisionEvidence.put("sourceType", "BATCH_PROVISION_RECEIPT");
            provisionEvidence.put("sourceId", String.valueOf(provisioningReceiptId));
            provisionEvidence.put("sourceObjectType", "BATCH_PROVISIONING_RECORD");
            provisionEvidence.put("sourceObjectId", String.valueOf(provisioningReceiptId));
            provisionEvidence.put("sourceVersion", command.getSourceVersion());
            provisionEvidence.put("sourceSnapshotHash", command.getSourceSnapshotHash());
            provisionEvidence.put("witnessHash", command.getSourceSnapshotHash());
            provisionEvidence.put("sourceIdentityKey", "BATCH_PROVISION_RECEIPT:BATCH_PROVISIONING_RECORD:"
                    + provisioningReceiptId + "::");
            provisionEvidence.put("relationStatus", "BOUND");
            provisionEvidence.put("snapshotJson", JSON.toJSONString(Map.of(
                    "sourceType", "BATCH_PROVISION_RECEIPT",
                    "sourceId", provisioningReceiptId,
                    "witnessHash", command.getSourceSnapshotHash(),
                    "sourceSnapshotHash", command.getSourceSnapshotHash())));
            sourceEvidence.add(provisionEvidence);
        }
        metadata.put("sourceEvidence", sourceEvidence);
        return metadata.toJSONString();
    }

    private void publishBatchProvisioned(MesProEdhrBatchExecutionDO batch,
                                         MesBatchExecutionProvisionCommand command,
                                         Long provisioningReceiptId) {
        if (batch == null || batch.getId() == null || command == null
                || applicationEventPublisher == null
                || provisioningReceiptId == null) {
            throw new IllegalStateException("FLOW7_PROVISIONED_EVENT_PUBLISHER_NOT_READY");
        }
        String witness = command.getIdempotencyKey();
        String suffix = DigestUtil.sha256Hex(witness == null ? String.valueOf(batch.getId()) : witness)
                .substring(0, 32);
        String sourceCredentialHash = command.getCompletionBackfillReceiptHash();
        MesProEdhrBatchProvisionedEvent event = new MesProEdhrBatchProvisionedEvent()
                .setTenantId(TenantContextHolder.getRequiredTenantId())
                .setBatchExecutionId(batch.getId()).setProvisioningReceiptId(provisioningReceiptId)
                .setEventId("FLOW7-TXC-" + batch.getId() + "-" + suffix)
                .setIdempotencyKey("FLOW7-TXC-IDEM-" + batch.getId() + "-" + suffix)
                .setExpectedSourceSnapshotHash(command.getSourceSnapshotHash())
                .setExpectedSourceBundleHash(command.getSourceBundleHash())
                .setExpectedCompletionBackfillReceiptHash(command.getCompletionBackfillReceiptHash())
                .setExpectedSourceVersion(command.getSourceVersion())
                .setExpectedSourceCredentialId(command.getSourceCredentialId())
                .setExpectedSourceCredentialHash(sourceCredentialHash)
                .setCapturedBy(currentUserId());
        applicationEventPublisher.publishEvent(event);
    }

    private record SpecialNodeAttachmentOwnerConfig(String attachmentCode,
                                                    String candidateSourceType,
                                                    List<Long> candidateSourceIds) {
    }
    private record FrozenBatchUseConfig(JSONObject processConfig,
                                        JSONObject node,
                                        JSONObject reportConfig,
                                        String reportId) {

        private Integer routeProcessSort() {
            return node == null ? null : node.getInteger("sort");
        }

        private Integer reportSort() {
            return reportConfig == null ? null : reportConfig.getInteger("reportSort");
        }
    }

    private record ResolvedRouteFormBinding(MesProRouteFlowProcessBatchRecordDO record,
                                            MesProBatchRecordReportDO report) {
    }

    private record BatchTaskConfig(MesProRouteProcessDO routeProcess,
                                   MesProProcessDO process,
                                   MesProRouteFlowProcessBatchRecordDO batchRecord,
                                   MesProBatchRecordReportDO report,
                                   String executionMode,
                                   Long predecessorRouteProcessId,
                                   String specialNodeType,
                                   String specialNodeName,
                                   Integer specialSort) {

        private static BatchTaskConfig special(String nodeType, String nodeName, Integer sort) {
            return new BatchTaskConfig(null, null, null, null, EXECUTION_MODE_SEQUENTIAL,
                    null, nodeType, nodeName, sort);
        }
    }

    private record ResolvedBatchRecordReport(MesProBatchRecordReportDO report,
                                             String reportId,
                                             Long definitionId,
                                             Long versionId) {
    }

    private record TaskGate(boolean available, String message) {
    }

    private record TaskActionContext(String currentUserRole,
                                     List<String> allowedActions,
                                     String disabledReason,
                                     Long activeWorkTaskId,
                                     String activeWorkTaskType,
                                     String actionUrl) {
    }

    private record BatchSignatureTimeEvidence(LocalDateTime selectedSignedAt,
                                              LocalDateTime signatureDisplayAt,
                                              String signatureTimeMode,
                                              String selectedTimeZone,
                                              String selectedTimeReason,
                                              String selectedTimePolicyVersion,
                                              String selectedTimeAuditHash) {
    }

    private record AssistVisibleScope(String scopeKey, JSONObject fillableScope) {
    }

    private static final class BatchArchivePdfWriter {

        private final PDDocument document;
        private final PDType0Font font;
        private PDPageContentStream contentStream;
        private float cursorY;

        private BatchArchivePdfWriter(PDDocument document, PDType0Font font) throws IOException {
            this.document = document;
            this.font = font;
            addPage();
        }

        private void writeTitle(String text) throws IOException {
            ensureSpace(BATCH_ARCHIVE_PDF_TITLE_FONT_SIZE + BATCH_ARCHIVE_PDF_LEADING);
            contentStream.beginText();
            contentStream.setFont(font, BATCH_ARCHIVE_PDF_TITLE_FONT_SIZE);
            contentStream.newLineAtOffset(BATCH_ARCHIVE_PDF_MARGIN, cursorY);
            contentStream.showText(sanitize(text));
            contentStream.endText();
            cursorY -= BATCH_ARCHIVE_PDF_TITLE_FONT_SIZE + BATCH_ARCHIVE_PDF_LEADING;
        }

        private void writeLine(String text) throws IOException {
            for (String wrappedLine : wrap(text)) {
                ensureSpace(BATCH_ARCHIVE_PDF_LEADING);
                contentStream.beginText();
                contentStream.setFont(font, BATCH_ARCHIVE_PDF_FONT_SIZE);
                contentStream.newLineAtOffset(BATCH_ARCHIVE_PDF_MARGIN, cursorY);
                contentStream.showText(sanitize(wrappedLine));
                contentStream.endText();
                cursorY -= BATCH_ARCHIVE_PDF_LEADING;
            }
        }

        private void ensureSpace(float requiredHeight) throws IOException {
            if (cursorY - requiredHeight >= BATCH_ARCHIVE_PDF_MARGIN) {
                return;
            }
            contentStream.close();
            addPage();
        }

        private void addPage() throws IOException {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            contentStream = new PDPageContentStream(document, page);
            cursorY = page.getMediaBox().getHeight() - BATCH_ARCHIVE_PDF_MARGIN;
        }

        private void close() throws IOException {
            if (contentStream != null) {
                contentStream.close();
            }
        }

        private List<String> wrap(String text) {
            String source = sanitize(text);
            if (source.isEmpty()) {
                return List.of("");
            }
            List<String> wrapped = new ArrayList<>();
            int index = 0;
            while (index < source.length()) {
                int end = Math.min(index + BATCH_ARCHIVE_PDF_WRAP_CHARS, source.length());
                wrapped.add(source.substring(index, end));
                index = end;
            }
            return wrapped;
        }

        private String sanitize(String value) {
            return StrUtil.nullToEmpty(value).replace('\r', ' ').replace('\n', ' ');
        }
    }

    /** Keep internal record context in server diagnostics, while formatting only business details for users. */
    private static cn.iocoder.yudao.framework.common.exception.ServiceException readableBusinessFailure(
            cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode, Object[] businessDetails,
            Object... diagnosticContext) {
        org.slf4j.LoggerFactory.getLogger(MesProEdhrBatchExecutionServiceImpl.class).warn("Business operation rejected, code={}, context={}",
                errorCode.getCode(), java.util.Arrays.toString(diagnosticContext));
        return cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(errorCode, businessDetails);
    }
}
