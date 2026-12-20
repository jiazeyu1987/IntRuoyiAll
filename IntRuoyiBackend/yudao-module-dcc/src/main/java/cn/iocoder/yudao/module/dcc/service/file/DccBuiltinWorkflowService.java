package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.BpmModelMetaInfoVO;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService;
import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.io.IOException;
import java.util.Objects;

/** Internal fixed routes are installed by the application; administrators maintain only business matrices. */
@Service
public class DccBuiltinWorkflowService {
    private static final String CATEGORY="DCC_SYSTEM_FIXED_V6";
    @Resource private RepositoryService repositoryService;
    @Resource private BpmProcessDefinitionService definitions;
    @Resource private JdbcTemplate jdbc;

    @Transactional(propagation=Propagation.REQUIRES_NEW, rollbackFor=Exception.class)
    public ProcessDefinition require(String key) {
        return installOrVerify(key);
    }

    // The new tenant is not yet committed. REQUIRES_NEW would block on the tenant row held by its creator.
    @Transactional(propagation=Propagation.MANDATORY, rollbackFor=Exception.class)
    public void initializeCopiedTenant(long target) {
        if (!Objects.equals(target,TenantContextHolder.getRequiredTenantId()))
            throw new IllegalStateException("文控审批初始化租户不一致");
        installOrVerify(DccControlledFileProcessDefinitionKeys.UPLOAD);
        installOrVerify(DccControlledFileProcessDefinitionKeys.REVISION);
        installOrVerify(DccControlledFileProcessDefinitionKeys.OBSOLETE);
    }

    private ProcessDefinition installOrVerify(String key) {
        String resource=switch(key) {
            case DccControlledFileProcessDefinitionKeys.UPLOAD -> "upload";
            case DccControlledFileProcessDefinitionKeys.REVISION -> "revision";
            case DccControlledFileProcessDefinitionKeys.OBSOLETE -> "obsolete";
            default -> throw new IllegalArgumentException("不支持的固定文控流程："+key);
        };
        Long tenant=TenantContextHolder.getRequiredTenantId();
        if(TenantContextHolder.isIgnore()) throw new IllegalStateException("固定文控流程必须指定租户");
        // Serialize first installation across servers, without a separate business configuration table.
        if(jdbc.queryForList("SELECT id FROM system_tenant WHERE id=? AND deleted=0 FOR UPDATE",Long.class,tenant).size()!=1)
            throw new IllegalStateException("固定文控流程的租户不存在");
        var existing=repositoryService.createProcessDefinitionQuery().processDefinitionTenantId(tenant.toString())
                .processDefinitionKey(key).processDefinitionCategory(CATEGORY).list();
        if(existing.size()>1) throw new IllegalStateException("固定文控流程重复安装");
        if(!existing.isEmpty()) return verify(existing.get(0),key);
        byte[] xml;
        try { xml=new ClassPathResource("dcc/workflow/"+resource+".bpmn20.xml").getContentAsByteArray(); }
        catch(IOException failure) { throw new IllegalStateException("系统内置文控流程资源缺失",failure); }
        var model=(org.flowable.engine.impl.persistence.entity.ModelEntity)repositoryService.newModel();
        model.setId("DCC_SYSTEM_FIXED:"+key);
        model.setKey(key);model.setName(switch(resource){case "upload"->"DCC受控文件上传审批";case "revision"->"DCC受控文件升版审批";default->"DCC受控文件作废审批";});model.setCategory(CATEGORY);
        var metadata=new BpmModelMetaInfoVO();metadata.setType(10);metadata.setFormType(20);metadata.setVisible(false);
        metadata.setFormCustomCreatePath("/dcc/controlled-file/upload");metadata.setFormCustomViewPath("/dcc/controlled-file/detail");
        metadata.setAllowCancelRunningProcess(true);metadata.setAllowWithdrawTask(false);metadata.setSort(0L);
        String id=definitions.createProcessDefinition(model,metadata,xml,null,null);
        return verify(definitions.getProcessDefinition(id),key);
    }

    private ProcessDefinition verify(ProcessDefinition definition,String key) {
        if(definition==null || definition.isSuspended() || !Objects.equals(key,definition.getKey())
                || !Objects.equals(TenantContextHolder.getRequiredTenantId().toString(),definition.getTenantId()))
            throw new IllegalStateException("系统固定文控流程身份或状态无效");
        var expectedContract=DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key)
                ? DccApplicationExecutionContractService.PUBLIC : DccApplicationExecutionContractService.PUBLIC_V2;
        var graph=DccWorkflowDefinitionCatalog.require(expectedContract,key,
                DccLifecycleEffectiveContractResolver.definitionDigest(definitions.getProcessDefinitionBpmnModel(definition.getId())));
        var metadata=definitions.getProcessDefinitionInfo(definition.getId());
        var expectedRule=DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key)
                ? DccWorkflowDefinitionCatalog.FlowRule.PUBLIC_V5_OBSOLETE_APPROVAL_END
                : DccWorkflowDefinitionCatalog.FlowRule.PUBLIC_V6_DELAYED_EFFECTIVE_CONFIRM;
        if(graph.flowRule()!=expectedRule
                || metadata==null || metadata.getAutoApprovalType()!=null || !Boolean.FALSE.equals(metadata.getVisible()))
            throw new IllegalStateException("系统固定文控流程配置无效");
        return definition;
    }
}
