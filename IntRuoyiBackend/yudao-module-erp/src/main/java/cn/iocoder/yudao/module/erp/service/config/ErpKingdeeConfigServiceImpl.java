package cn.iocoder.yudao.module.erp.service.config;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.controller.admin.config.vo.ErpKingdeeActiveConnectionRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.config.vo.ErpKingdeeActiveConnectionSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.config.vo.ErpKingdeeConfigRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.config.vo.ErpKingdeeConfigSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.config.vo.ErpKingdeeConnectionOptionRespVO;
import cn.iocoder.yudao.module.erp.enums.ErpKingdeeConnectionTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.infra.controller.admin.config.vo.ConfigSaveReqVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.config.ConfigDO;
import cn.iocoder.yudao.module.infra.service.config.TenantConfigService;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Arrays;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_ACTIVE_CONNECTION_CONFIG_MISSING;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_CONNECTION_CONFIG_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_CONNECTION_CONFIG_MISSING;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_EXTERNAL_WRITE_DISABLED;

@Service
@Validated
public class ErpKingdeeConfigServiceImpl implements ErpKingdeeConfigService {

    public static final String CONFIG_KEY = "yudao.erp.kingdee.config";
    public static final String PRODUCTION_CONNECTION_CONFIG_KEY = "yudao.erp.kingdee.connection.production";
    public static final String ACTIVE_CONNECTION_CONFIG_KEY = "yudao.erp.kingdee.connection.active";
    public static final String EXTERNAL_WRITE_ENABLED_CONFIG_KEY = "yudao.erp.kingdee.external-write-enabled";
    private static final String CONFIG_CATEGORY = "erp";
    private static final String CONFIG_NAME = "ERP金蝶连接配置";
    private static final String CONFIG_REMARK = "ERP Kingdee config JSON";
    private static final String PRODUCTION_CONNECTION_CONFIG_NAME = "ERP金蝶正式账套连接";
    private static final String PRODUCTION_CONNECTION_CONFIG_REMARK = "ERP Kingdee production connection JSON";
    private static final String ACTIVE_CONNECTION_CONFIG_NAME = "ERP金蝶当前连接";
    private static final String ACTIVE_CONNECTION_CONFIG_REMARK = "ERP Kingdee active connection type";
    private static final String EXTERNAL_WRITE_ENABLED_CONFIG_NAME = "ERP外部写入权限开关";
    private static final String EXTERNAL_WRITE_ENABLED_CONFIG_REMARK = "ERP external write permission switch";

    @Resource
    private ErpKingdeeProperties defaultKingdeeProperties;
    @Resource
    private TenantConfigService tenantConfigService;

    @Resource
    private ErpKingdeeSourceLock sourceLock;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<ErpKingdeeSourceEvidenceProvider> sourceEvidenceProviders = java.util.Collections.emptyList();
    @Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSourceEvidenceMapper sourceEvidenceMapper;

    @Override
    public ErpKingdeeConfigRespVO getConfig() {
        ErpKingdeeConnectionTypeEnum activeType = resolveActiveConnectionType();
        ErpKingdeeProperties properties = getTestProperties();
        if (activeType == ErpKingdeeConnectionTypeEnum.PRODUCTION) {
            applyConnection(properties, loadProductionConnection());
        }
        return JsonUtils.parseObject(JsonUtils.toJsonString(properties), ErpKingdeeConfigRespVO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfig(ErpKingdeeConfigSaveReqVO saveReqVO) {
        org.redisson.api.RLock sourceBoundaryLock = sourceLock.acquire();
        try {
        ErpKingdeeProperties effectiveProperties = cloneDefaultProperties();
        applyOverrides(effectiveProperties, saveReqVO);
        effectiveProperties.validateProductSyncConfig();
        effectiveProperties.validateBomSyncConfig();
        effectiveProperties.validateProductionOrderCreateConfig();
        effectiveProperties.validatePurchaseOrderSyncConfig();
        effectiveProperties.validateSaleOrderSyncConfig();

        ErpKingdeeConnectionTypeEnum activeType = resolveActiveConnectionType();
        ConfigDO previous = tenantConfigService.getConfigByKey(CONFIG_KEY);
        if (activeType == ErpKingdeeConnectionTypeEnum.TEST
                && (previous == null || StrUtil.isBlank(previous.getValue()))) {
            // Initialization is explicit: never infer an old source from application defaults.
            assertNoSourceEvidence();
        } else {
            assertSourceUnchanged(resolveProperties(activeType), effectiveProperties);
        }
        if (activeType == ErpKingdeeConnectionTypeEnum.TEST) {
            saveHiddenConfig(CONFIG_KEY, CONFIG_NAME, CONFIG_REMARK, JsonUtils.toJsonString(saveReqVO));
            return;
        }

        ErpKingdeeConfigSaveReqVO testConfig = toSaveReqVO(getTestProperties());
        copySharedSyncConfig(testConfig, saveReqVO);
        saveHiddenConfig(CONFIG_KEY, CONFIG_NAME, CONFIG_REMARK, JsonUtils.toJsonString(testConfig));
        saveHiddenConfig(PRODUCTION_CONNECTION_CONFIG_KEY, PRODUCTION_CONNECTION_CONFIG_NAME,
                PRODUCTION_CONNECTION_CONFIG_REMARK,
                JsonUtils.toJsonString(ErpKingdeeConnectionConfig.from(saveReqVO)));
        } finally { sourceLock.releaseAfterTransaction(sourceBoundaryLock); }
    }

    @Override
    public ErpKingdeeProperties getEffectiveProperties() {
        return resolveProperties(resolveActiveConnectionType());
    }

    @Override
    public ErpKingdeeActiveConnectionRespVO getActiveConnection() {
        ErpKingdeeConnectionTypeEnum activeType = resolveActiveConnectionType();
        resolveProperties(activeType).validateBaseConfig();
        return buildActiveConnectionResponse(activeType);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ErpKingdeeActiveConnectionRespVO updateActiveConnection(
            ErpKingdeeActiveConnectionSaveReqVO saveReqVO) {
        org.redisson.api.RLock sourceBoundaryLock = sourceLock.acquire();
        try {
        ErpKingdeeConnectionTypeEnum targetType =
                ErpKingdeeConnectionTypeEnum.requiredOf(StrUtil.trim(saveReqVO.getConnectionType()));
        resolveProperties(targetType).validateBaseConfig();
        ConfigDO currentSelection = tenantConfigService.getConfigByKey(ACTIVE_CONNECTION_CONFIG_KEY);
        if (currentSelection == null || StrUtil.isBlank(currentSelection.getValue())) {
            assertNoSourceEvidence();
        } else {
            assertSourceUnchanged(getEffectiveProperties(), resolveProperties(targetType));
        }
        saveHiddenConfig(ACTIVE_CONNECTION_CONFIG_KEY, ACTIVE_CONNECTION_CONFIG_NAME,
                ACTIVE_CONNECTION_CONFIG_REMARK, targetType.getType());
        return buildActiveConnectionResponse(targetType);
        } finally { sourceLock.releaseAfterTransaction(sourceBoundaryLock); }
    }

    private void assertSourceUnchanged(ErpKingdeeProperties current, ErpKingdeeProperties target) {
        boolean same = java.util.Objects.equals(current.getBaseUrl(), target.getBaseUrl())
                && java.util.Objects.equals(current.getAcctId(), target.getAcctId());
        if (!same) assertNoSourceEvidence();
    }

    private void assertNoSourceEvidence() {
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        if (sourceEvidenceMapper.hasEvidence(tenantId)
                || sourceEvidenceProviders.stream().anyMatch(provider -> provider.hasEvidence(tenantId))) {
            throw exception(KINGDEE_CONNECTION_CONFIG_INVALID, "当前账套",
                    "该租户已有金蝶同步数据、水位、运行记录或无法证明来源的物料，不能更换来源地址或账套。请先完成独立的数据迁移；修改同一来源的连接凭据和同步配置不受影响");
        }
    }

    private ErpKingdeeProperties resolveProperties(ErpKingdeeConnectionTypeEnum connectionType) {
        ErpKingdeeProperties properties = getTestProperties();
        if (connectionType == ErpKingdeeConnectionTypeEnum.TEST) {
            return properties;
        }
        applyConnection(properties, getProductionConnection());
        return properties;
    }

    @Resource
    private cn.iocoder.yudao.module.infra.dal.mysql.config.ConfigMapper platformConfigMapper;

    @Override
    public void validateNewTenantSource(String sourceUrl, String sourceAccount) {
        var type = readActiveConnectionType(platformConfigMapper.selectByKey(ACTIVE_CONNECTION_CONFIG_KEY));
        var properties = readTestProperties(platformConfigMapper.selectByKey(CONFIG_KEY));
        if (type == ErpKingdeeConnectionTypeEnum.PRODUCTION) {
            var connection = readProductionConnection(platformConfigMapper.selectByKey(PRODUCTION_CONNECTION_CONFIG_KEY));
            validateProductionConnection(connection);
            applyConnection(properties, connection);
        }
        properties.validateBaseConfig();
        if (!java.util.Objects.equals(sourceUrl, properties.getBaseUrl())
                || !java.util.Objects.equals(sourceAccount, properties.getAcctId())) {
            throw new ErpOperationRejectedException("新租户初始 ERP 地址或账套与来源不一致，请先单独新建租户并配置相同来源，再选择已有租户");
        }
    }

    private ErpKingdeeProperties getTestProperties() {
        return readTestProperties(tenantConfigService.getConfigByKey(CONFIG_KEY));
    }

    private ErpKingdeeProperties readTestProperties(ConfigDO config) {
        ErpKingdeeProperties properties = cloneDefaultProperties();
        if (config == null || StrUtil.isBlank(config.getValue())) {
            throw exception(KINGDEE_CONNECTION_CONFIG_MISSING, ErpKingdeeConnectionTypeEnum.TEST.getName());
        }
        ErpKingdeeConfigSaveReqVO saveReqVO;
        try {
            saveReqVO = JsonUtils.parseObject(config.getValue(), ErpKingdeeConfigSaveReqVO.class);
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_CONNECTION_CONFIG_INVALID,
                    ErpKingdeeConnectionTypeEnum.TEST.getName(), "JSON 格式错误");
        }
        if (saveReqVO == null) {
            throw exception(KINGDEE_CONNECTION_CONFIG_INVALID,
                    ErpKingdeeConnectionTypeEnum.TEST.getName(), "配置内容为空");
        }
        applyOverrides(properties, saveReqVO);
        return properties;
    }

    private ErpKingdeeConnectionTypeEnum resolveActiveConnectionType() {
        return readActiveConnectionType(tenantConfigService.getConfigByKey(ACTIVE_CONNECTION_CONFIG_KEY));
    }

    private ErpKingdeeConnectionTypeEnum readActiveConnectionType(ConfigDO config) {
        if (config == null || StrUtil.isBlank(config.getValue())) {
            throw exception(KINGDEE_ACTIVE_CONNECTION_CONFIG_MISSING);
        }
        return ErpKingdeeConnectionTypeEnum.requiredOf(StrUtil.trim(config.getValue()));
    }

    private ErpKingdeeConnectionConfig getProductionConnection() {
        ErpKingdeeConnectionConfig connectionConfig = loadProductionConnection();
        validateProductionConnection(connectionConfig);
        return connectionConfig;
    }

    private ErpKingdeeConnectionConfig loadProductionConnection() {
        return readProductionConnection(tenantConfigService.getConfigByKey(PRODUCTION_CONNECTION_CONFIG_KEY));
    }

    private ErpKingdeeConnectionConfig readProductionConnection(ConfigDO config) {
        if (config == null || StrUtil.isBlank(config.getValue())) {
            throw exception(KINGDEE_CONNECTION_CONFIG_MISSING,
                    ErpKingdeeConnectionTypeEnum.PRODUCTION.getName());
        }
        ErpKingdeeConnectionConfig connectionConfig;
        try {
            connectionConfig = JsonUtils.parseObject(config.getValue(), ErpKingdeeConnectionConfig.class);
        } catch (RuntimeException ex) {
            throw exception(KINGDEE_CONNECTION_CONFIG_INVALID,
                    ErpKingdeeConnectionTypeEnum.PRODUCTION.getName(), "JSON 格式错误");
        }
        return connectionConfig;
    }

    private void validateProductionConnection(ErpKingdeeConnectionConfig connectionConfig) {
        if (connectionConfig == null) {
            throw exception(KINGDEE_CONNECTION_CONFIG_INVALID,
                    ErpKingdeeConnectionTypeEnum.PRODUCTION.getName(), "配置内容为空");
        }
        if (StrUtil.isBlank(connectionConfig.getBaseUrl())) {
            throw productionConnectionInvalid("基础地址为空");
        }
        if (StrUtil.isBlank(connectionConfig.getAcctId())) {
            throw productionConnectionInvalid("账套 ID 为空");
        }
        if (StrUtil.isBlank(connectionConfig.getUsername())) {
            throw productionConnectionInvalid("用户名为空");
        }
        if (StrUtil.isBlank(connectionConfig.getPassword())) {
            throw productionConnectionInvalid("密码为空");
        }
        if (StrUtil.isBlank(connectionConfig.getAppId())) {
            throw productionConnectionInvalid("应用 ID 为空");
        }
        if (StrUtil.isBlank(connectionConfig.getSignedData())) {
            throw productionConnectionInvalid("SimPas 签名数据为空");
        }
        if (StrUtil.isBlank(connectionConfig.getTimestamp())) {
            throw productionConnectionInvalid("SimPas 签名时间戳为空");
        }
        if (connectionConfig.getLcid() == null) {
            throw productionConnectionInvalid("语言 LCID 为空");
        }
    }

    private RuntimeException productionConnectionInvalid(String reason) {
        return exception(KINGDEE_CONNECTION_CONFIG_INVALID,
                ErpKingdeeConnectionTypeEnum.PRODUCTION.getName(), reason);
    }

    private ErpKingdeeActiveConnectionRespVO buildActiveConnectionResponse(
            ErpKingdeeConnectionTypeEnum activeType) {
        ErpKingdeeActiveConnectionRespVO response = new ErpKingdeeActiveConnectionRespVO();
        response.setActiveConnectionType(activeType.getType());
        response.setActiveConnectionName(activeType.getName());
        response.setOptions(Arrays.stream(ErpKingdeeConnectionTypeEnum.values())
                .map(item -> new ErpKingdeeConnectionOptionRespVO(item.getType(), item.getName()))
                .collect(Collectors.toList()));
        return response;
    }

    private void saveHiddenConfig(String key, String name, String remark, String value) {
        ConfigDO existingConfig = tenantConfigService.getConfigByKey(key);
        ConfigSaveReqVO configSaveReqVO = new ConfigSaveReqVO();
        configSaveReqVO.setId(existingConfig != null ? existingConfig.getId() : null);
        configSaveReqVO.setCategory(CONFIG_CATEGORY);
        configSaveReqVO.setName(name);
        configSaveReqVO.setKey(key);
        configSaveReqVO.setValue(value);
        configSaveReqVO.setVisible(Boolean.FALSE);
        configSaveReqVO.setRemark(remark);
        if (existingConfig == null) {
            tenantConfigService.createConfig(configSaveReqVO);
        } else {
            tenantConfigService.updateConfig(configSaveReqVO);
        }
    }

    @Override
    public boolean isExternalWriteEnabled() {
        ConfigDO config = tenantConfigService.getConfigByKey(EXTERNAL_WRITE_ENABLED_CONFIG_KEY);
        return config != null && Boolean.parseBoolean(StrUtil.trim(config.getValue()));
    }

    @Override
    public void updateExternalWriteEnabled(Boolean enabled) {
        ConfigDO existingConfig = tenantConfigService.getConfigByKey(EXTERNAL_WRITE_ENABLED_CONFIG_KEY);
        ConfigSaveReqVO configSaveReqVO = new ConfigSaveReqVO();
        configSaveReqVO.setId(existingConfig != null ? existingConfig.getId() : null);
        configSaveReqVO.setCategory(CONFIG_CATEGORY);
        configSaveReqVO.setName(EXTERNAL_WRITE_ENABLED_CONFIG_NAME);
        configSaveReqVO.setKey(EXTERNAL_WRITE_ENABLED_CONFIG_KEY);
        configSaveReqVO.setValue(String.valueOf(Boolean.TRUE.equals(enabled)));
        configSaveReqVO.setVisible(Boolean.FALSE);
        configSaveReqVO.setRemark(EXTERNAL_WRITE_ENABLED_CONFIG_REMARK);
        if (existingConfig == null) {
            tenantConfigService.createConfig(configSaveReqVO);
        } else {
            tenantConfigService.updateConfig(configSaveReqVO);
        }
    }

    @Override
    public void assertExternalWriteEnabled() {
        if (!isExternalWriteEnabled()) {
            throw exception(KINGDEE_EXTERNAL_WRITE_DISABLED);
        }
    }

    private ErpKingdeeProperties cloneDefaultProperties() {
        return JsonUtils.parseObject(JsonUtils.toJsonString(defaultKingdeeProperties), ErpKingdeeProperties.class);
    }

    private ErpKingdeeConfigSaveReqVO toSaveReqVO(ErpKingdeeProperties properties) {
        return JsonUtils.parseObject(JsonUtils.toJsonString(properties), ErpKingdeeConfigSaveReqVO.class);
    }

    private void copySharedSyncConfig(ErpKingdeeConfigSaveReqVO target, ErpKingdeeConfigSaveReqVO source) {
        target.setProduct(source.getProduct());
        target.setBom(source.getBom());
        target.setProductionOrder(source.getProductionOrder());
        target.setPurchaseOrder(source.getPurchaseOrder());
        target.setSaleOrder(source.getSaleOrder());
    }

    private void applyConnection(ErpKingdeeProperties target, ErpKingdeeConnectionConfig source) {
        target.setBaseUrl(source.getBaseUrl());
        target.setAcctId(source.getAcctId());
        target.setUsername(source.getUsername());
        target.setPassword(source.getPassword());
        target.setAppId(source.getAppId());
        target.setSignedData(source.getSignedData());
        target.setTimestamp(source.getTimestamp());
        target.setLcid(source.getLcid());
    }

    private void applyOverrides(ErpKingdeeProperties target, ErpKingdeeConfigSaveReqVO source) {
        target.setBaseUrl(source.getBaseUrl());
        target.setAcctId(source.getAcctId());
        target.setUsername(source.getUsername());
        target.setPassword(source.getPassword());
        target.setAppId(source.getAppId());
        target.setSignedData(source.getSignedData());
        target.setTimestamp(source.getTimestamp());
        target.setLcid(source.getLcid());
        if (source.getProduct() != null) {
            target.getProduct().setQueryLimit(source.getProduct().getQueryLimit());
        }
        if (source.getProductionOrder() != null) {
            target.getProductionOrder().setQueryLimit(source.getProductionOrder().getQueryLimit());
            target.getProductionOrder().setTemplateBillNo(source.getProductionOrder().getTemplateBillNo());
        }
        if (source.getBom() != null) {
            target.getBom().setQueryLimit(source.getBom().getQueryLimit());
        }
        if (source.getPurchaseOrder() != null) {
            target.getPurchaseOrder().setPurchaseOrgNumber(source.getPurchaseOrder().getPurchaseOrgNumber());
            target.getPurchaseOrder().setQueryDays(source.getPurchaseOrder().getQueryDays());
            target.getPurchaseOrder().setQueryLimit(source.getPurchaseOrder().getQueryLimit());
        }
        if (source.getSaleOrder() != null) {
            target.getSaleOrder().setQueryDays(source.getSaleOrder().getQueryDays());
            target.getSaleOrder().setQueryLimit(source.getSaleOrder().getQueryLimit());
        }
    }

    @Data
    private static class ErpKingdeeConnectionConfig {

        private String baseUrl;
        private String acctId;
        private String username;
        private String password;
        private String appId;
        private String signedData;
        private String timestamp;
        private Integer lcid;

        private static ErpKingdeeConnectionConfig from(ErpKingdeeConfigSaveReqVO source) {
            ErpKingdeeConnectionConfig connectionConfig = new ErpKingdeeConnectionConfig();
            connectionConfig.setBaseUrl(source.getBaseUrl());
            connectionConfig.setAcctId(source.getAcctId());
            connectionConfig.setUsername(source.getUsername());
            connectionConfig.setPassword(source.getPassword());
            connectionConfig.setAppId(source.getAppId());
            connectionConfig.setSignedData(source.getSignedData());
            connectionConfig.setTimestamp(source.getTimestamp());
            connectionConfig.setLcid(source.getLcid());
            return connectionConfig;
        }

    }

}
