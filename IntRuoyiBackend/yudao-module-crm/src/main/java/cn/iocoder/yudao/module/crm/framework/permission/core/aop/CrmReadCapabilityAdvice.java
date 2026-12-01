package cn.iocoder.yudao.module.crm.framework.permission.core.aop;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.crm.controller.admin.followup.vo.CrmFollowUpRecordRespVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import jakarta.annotation.Resource;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import java.util.*;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.controller.admin.product.vo.product.CrmProductRespVO;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import cn.iocoder.yudao.module.crm.controller.admin.business.vo.business.CrmBusinessRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.customer.CrmCustomerRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.clue.vo.CrmClueRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.receivable.vo.receivable.CrmReceivableRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.receivable.vo.plan.CrmReceivablePlanRespVO;

/** Attach object READ capabilities without calling detail endpoints or catching access failures. */
@RestControllerAdvice(basePackages = "cn.iocoder.yudao.module.crm.controller.admin")
public class CrmReadCapabilityAdvice implements ResponseBodyAdvice<Object> {
    @Resource private CrmPermissionService permissionService;
    @Resource private CrmPermissionEvaluator evaluator;
    private record Check(int type, Long id, Consumer<Boolean> assign) {}
    @Override public boolean supports(MethodParameter parameter, Class<? extends HttpMessageConverter<?>> converter) { return true; }
    @Override public Object beforeBodyWrite(Object body, MethodParameter parameter, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        List<Check> checks = new ArrayList<>();
        collect(body, checks);
        Map<Integer, List<Check>> groups = checks.stream().filter(check -> check.id() != null)
                .collect(Collectors.groupingBy(Check::type));
        var context = evaluator.newReadContext();
        groups.forEach((type, group) -> {
            Set<Long> ids = group.stream().map(Check::id).collect(Collectors.toSet());
            Map<Long, List<CrmPermissionDO>> permissions = permissionService.getPermissionListByBiz(type, ids).stream()
                    .collect(Collectors.groupingBy(CrmPermissionDO::getBizId));
            Map<Long, Boolean> allowed = new HashMap<>();
            group.forEach(check -> check.assign().accept(allowed.computeIfAbsent(check.id(), id ->
                    evaluator.hasPermission(permissions.get(id), CrmPermissionLevelEnum.READ.getLevel(), context))));
        });
        return body;
    }
    private static void add(List<Check> checks, int type, Long id, Consumer<Boolean> assign) {
        assign.accept(false);
        if (id != null) checks.add(new Check(type, id, assign));
    }
    private static void collect(Object value, List<Check> checks) {
        if (value instanceof CommonResult<?> result) { collect(result.getData(), checks); return; }
        if (value instanceof PageResult<?> page) { collect(page.getList(), checks); return; }
        if (value instanceof Collection<?> list) { list.forEach(item -> collect(item, checks)); return; }
        if (value instanceof CrmFollowUpRecordRespVO vo) {
            collect(vo.getBusinesses(), checks);
            // Existing follow-up contact summaries reuse BusinessRespVO, but are CONTACT objects.
            if (vo.getContacts() != null) vo.getContacts().forEach(contact -> add(checks, CrmBizTypeEnum.CRM_CONTACT.getType(), contact.getId(), contact::setCanReadDetail));
            return;
        }
        if (value instanceof CrmProductRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_PRODUCT.getType(), vo.getId(), vo::setCanReadDetail);
            return;
        }
        if (value instanceof CrmBusinessRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_BUSINESS.getType(), vo.getId(), vo::setCanReadDetail);
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getCustomerId(), vo::setCanReadCustomer);
            return;
        }
        if (value instanceof CrmCustomerRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getId(), vo::setCanReadDetail);
            return;
        }
        if (value instanceof CrmContactRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_CONTACT.getType(), vo.getId(), vo::setCanReadDetail);
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getCustomerId(), vo::setCanReadCustomer);
            add(checks, CrmBizTypeEnum.CRM_CONTACT.getType(), vo.getParentId(), vo::setCanReadParent);
            return;
        }
        if (value instanceof CrmClueRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_CLUE.getType(), vo.getId(), vo::setCanReadDetail);
            return;
        }
        if (value instanceof CrmContractRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_CONTRACT.getType(), vo.getId(), vo::setCanReadDetail);
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getCustomerId(), vo::setCanReadCustomer);
            add(checks, CrmBizTypeEnum.CRM_BUSINESS.getType(), vo.getBusinessId(), vo::setCanReadBusiness);
            add(checks, CrmBizTypeEnum.CRM_CONTACT.getType(), vo.getSignContactId(), vo::setCanReadSignContact);
            return;
        }
        if (value instanceof CrmReceivableRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_RECEIVABLE.getType(), vo.getId(), vo::setCanReadDetail);
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getCustomerId(), vo::setCanReadCustomer);
            add(checks, CrmBizTypeEnum.CRM_CONTRACT.getType(), vo.getContractId(), vo::setCanReadContract);
            return;
        }
        if (value instanceof CrmReceivablePlanRespVO vo) {
            add(checks, CrmBizTypeEnum.CRM_RECEIVABLE_PLAN.getType(), vo.getId(), vo::setCanReadDetail);
            add(checks, CrmBizTypeEnum.CRM_CUSTOMER.getType(), vo.getCustomerId(), vo::setCanReadCustomer);
            add(checks, CrmBizTypeEnum.CRM_CONTRACT.getType(), vo.getContractId(), vo::setCanReadContract);
            return;
        }
    }
}
