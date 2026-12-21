package cn.iocoder.yudao.module.system.service.notify;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessageMyPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessagePageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyMessageDO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyTemplateDO;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyMessageMapper;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.List;
import java.util.Map;

/**
 * 站内信 Service 实现类
 *
 * @author xrcoder
 */
@Service
@Validated
public class NotifyMessageServiceImpl implements NotifyMessageService {

    @Resource
    private NotifyMessageMapper notifyMessageMapper;

    @Autowired(required = false)
    private List<NotifyMessageReadEnricher> readEnrichers = List.of();

    private List<NotifyMessageMapper.UnreadFilter> unreadFilters = List.of();

    // system 可独立部署；已加载模块的过滤器必须全部实例化，构造或查询异常直接上抛。
    @Autowired
    void configureUnreadFilters(org.springframework.beans.factory.ObjectProvider<NotifyMessageMapper.UnreadFilter> filters) {
        unreadFilters = filters.orderedStream().toList();
    }

    private NotifyMessageDO readProjection(NotifyMessageDO source) {
        if (source == null) return null;
        NotifyMessageDO result = BeanUtils.toBean(source, NotifyMessageDO.class);
        if (source.getTemplateParams() != null) {
            result.setTemplateParams(new LinkedHashMap<>(source.getTemplateParams()));
        }
        readEnrichers.forEach(enricher -> enricher.enrich(result));
        return result;
    }

    private List<NotifyMessageDO> readProjections(List<NotifyMessageDO> source) {
        List<NotifyMessageDO> result = new ArrayList<>(source.size());
        source.forEach(message -> result.add(readProjection(message)));
        return result;
    }

    @Override
    public Long createNotifyMessage(Long userId, Integer userType,
                                    NotifyTemplateDO template, String templateContent, Map<String, Object> templateParams) {
        return createNotifyMessage(userId, userType, template, templateContent, templateParams, null);
    }

    @Override
    public Long createNotifyMessage(Long userId, Integer userType, NotifyTemplateDO template,
                                    String templateContent, Map<String, Object> templateParams, String businessKey) {
        NotifyMessageDO message = new NotifyMessageDO().setUserId(userId).setUserType(userType)
                .setTenantId(TenantContextHolder.getRequiredTenantId())
                .setBusinessKey(businessKey)
                .setTemplateId(template.getId()).setTemplateCode(template.getCode())
                .setTemplateType(template.getType()).setTemplateNickname(template.getNickname())
                .setTemplateContent(templateContent).setTemplateParams(templateParams).setReadStatus(false);
        notifyMessageMapper.insert(message);
        return message.getId();
    }

    @Override
    public NotifyMessageDO getNotifyMessageByBusinessKey(String businessKey) {
        return notifyMessageMapper.selectByBusinessKey(TenantContextHolder.getRequiredTenantId(), businessKey);
    }

    @Override
    public NotifyMessageDO getNotifyMessageByBusinessKeyForUpdate(String businessKey) {
        return notifyMessageMapper.selectByBusinessKeyForUpdate(
                TenantContextHolder.getRequiredTenantId(), businessKey);
    }

    @Override
    public PageResult<NotifyMessageDO> getNotifyMessagePage(NotifyMessagePageReqVO pageReqVO) {
        PageResult<NotifyMessageDO> page = notifyMessageMapper.selectPage(pageReqVO);
        return new PageResult<>(readProjections(page.getList()), page.getTotal());
    }

    @Override
    public PageResult<NotifyMessageDO> getMyMyNotifyMessagePage(NotifyMessageMyPageReqVO pageReqVO, Long userId, Integer userType) {
        PageResult<NotifyMessageDO> page = notifyMessageMapper.selectPage(pageReqVO, userId, userType, unreadFilters);
        return new PageResult<>(readProjections(page.getList()), page.getTotal());
    }

    @Override
    public NotifyMessageDO getNotifyMessage(Long id) {
        return readProjection(notifyMessageMapper.selectById(id));
    }

    @Override
    public NotifyMessageDO getMyNotifyMessage(Long id, Long userId) {
        if (id == null || id <= 0 || userId == null || userId <= 0) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.NOTIFY_MESSAGE_NOT_EXISTS);
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        NotifyMessageDO message = notifyMessageMapper.selectById(id);
        if (message == null || userId == null
                || !tenantId.equals(message.getTenantId())
                || !userId.equals(message.getUserId())
                || !cn.iocoder.yudao.framework.common.enums.UserTypeEnum.ADMIN.getValue().equals(message.getUserType())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.NOTIFY_MESSAGE_NOT_EXISTS);
        }
        return readProjection(message);
    }

    @Override
    public List<NotifyMessageDO> getUnreadNotifyMessageList(Long userId, Integer userType, Integer size) {
        return readProjections(notifyMessageMapper.selectUnreadListByUserIdAndUserType(userId, userType, size, unreadFilters));
    }

    @Override
    public List<NotifyMessageDO> getUnreadCeEffectiveMessages(Long userId, Integer userType) {
        return readProjections(notifyMessageMapper.selectUnreadCeEffectiveMessages(
                TenantContextHolder.getRequiredTenantId(), userId, userType));
    }

    @Override
    public Long getUnreadNotifyMessageCount(Long userId, Integer userType) {
        return notifyMessageMapper.selectUnreadCountByUserIdAndUserType(userId, userType, unreadFilters);
    }

    @Override
    public int updateNotifyMessageRead(Collection<Long> ids, Long userId, Integer userType) {
        return notifyMessageMapper.updateListRead(ids, userId, userType);
    }

    @Override
    public int updateAllNotifyMessageRead(Long userId, Integer userType) {
        return notifyMessageMapper.updateListRead(userId, userType);
    }

}
