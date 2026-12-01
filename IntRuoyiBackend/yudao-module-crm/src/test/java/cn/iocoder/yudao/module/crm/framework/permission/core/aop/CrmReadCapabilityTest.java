package cn.iocoder.yudao.module.crm.framework.permission.core.aop;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.util.CrmPermissionUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class CrmReadCapabilityTest {
    private static CrmPermissionDO permission(long user, int level) {
        return new CrmPermissionDO().setUserId(user).setLevel(level).setBizId(10L);
    }
    @Test void sharedPolicyPreservesAdminPoolOwnerTeamSubordinateAndDenial() {
        var evaluator = new CrmPermissionEvaluator();
        var users = mock(AdminUserApi.class);
        ReflectionTestUtils.setField(evaluator, "adminUserApi", users);
        when(users.getUserListBySubordinate(1L)).thenReturn(List.of());
        try (var admin = mockStatic(CrmPermissionUtils.class); var login = mockStatic(WebFrameworkUtils.class)) {
            admin.when(CrmPermissionUtils::isCrmAdmin).thenReturn(false);
            login.when(WebFrameworkUtils::getLoginUserId).thenReturn(1L);
            assertTrue(evaluator.hasPermission(null, 2));
            assertFalse(evaluator.hasPermission(null, 3));
            assertTrue(evaluator.hasPermission(List.of(permission(2, 2)), 2));
            var owner = permission(2, 1);
            assertFalse(evaluator.hasPermission(List.of(owner), 2));
            assertTrue(evaluator.hasPermission(List.of(permission(1, 1)), 2));
            assertTrue(evaluator.hasPermission(List.of(owner, permission(1, 2)), 2));
            assertTrue(evaluator.hasPermission(List.of(owner, permission(1, 3)), 2));
            assertFalse(evaluator.hasPermission(List.of(owner, permission(1, 2)), 3));
            when(users.getUserListBySubordinate(1L)).thenReturn(List.of(new AdminUserRespDTO().setId(2L)));
            assertTrue(evaluator.hasPermission(List.of(owner), 2));
            admin.when(CrmPermissionUtils::isCrmAdmin).thenReturn(true);
            assertTrue(evaluator.hasPermission(List.of(owner), 3));
        }
    }
    @Test void adviceAssignsIndependentOwnAndCustomerCapabilitiesInWrappedPage() {
        var advice = new CrmReadCapabilityAdvice();
        var service = mock(cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService.class);
        var evaluator = mock(CrmPermissionEvaluator.class);
        ReflectionTestUtils.setField(advice, "permissionService", service);
        ReflectionTestUtils.setField(advice, "evaluator", evaluator);
        var own = permission(1, 1).setBizId(10L);
        var customer = permission(2, 1).setBizId(20L);
        when(service.getPermissionListByBiz(eq(4), anyCollection())).thenReturn(List.of(own));
        when(service.getPermissionListByBiz(eq(2), anyCollection())).thenReturn(List.of(customer));
        when(evaluator.hasPermission(eq(List.of(own)), eq(2), any())).thenReturn(true);
        when(evaluator.hasPermission(eq(List.of(customer)), eq(2), any())).thenReturn(false);
        var vo = new cn.iocoder.yudao.module.crm.controller.admin.business.vo.business.CrmBusinessRespVO();
        vo.setId(10L); vo.setCustomerId(20L);
        var page = new cn.iocoder.yudao.framework.common.pojo.PageResult<>(List.of(vo), 1L);
        var body = cn.iocoder.yudao.framework.common.pojo.CommonResult.success(page);
        assertSame(body, advice.beforeBodyWrite(body, null, null, null, null, null));
        assertTrue(vo.getCanReadDetail());
        assertFalse(vo.getCanReadCustomer());
        verify(service).getPermissionListByBiz(4, Set.of(10L));
        verify(service).getPermissionListByBiz(2, Set.of(20L));
    }

    @Test void responseContextLoadsSubordinatesOnceAndDoesNotLeakToAnotherResponse() {
        var evaluator = new CrmPermissionEvaluator();
        var users = mock(AdminUserApi.class);
        ReflectionTestUtils.setField(evaluator, "adminUserApi", users);
        when(users.getUserListBySubordinate(1L)).thenReturn(List.of());
        try (var admin = mockStatic(CrmPermissionUtils.class); var login = mockStatic(WebFrameworkUtils.class)) {
            login.when(WebFrameworkUtils::getLoginUserId).thenReturn(1L);
            var context = evaluator.newReadContext();
            for (int i = 0; i < 30; i++) assertFalse(evaluator.hasPermission(List.of(permission(2, 1)), 2, context));
            verify(users, times(1)).getUserListBySubordinate(1L);
            admin.verify(CrmPermissionUtils::isCrmAdmin, times(1));
            when(users.getUserListBySubordinate(1L)).thenReturn(List.of(new AdminUserRespDTO().setId(2L)));
            assertTrue(evaluator.hasPermission(List.of(permission(2, 1)), 2, evaluator.newReadContext()));
            verify(users, times(2)).getUserListBySubordinate(1L);
        }
    }
    @Test void relatedTypesAndFollowupContactsUseExactObjectPolicies() {
        var advice = new CrmReadCapabilityAdvice();
        var service = mock(cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService.class);
        var evaluator = new CrmPermissionEvaluator();
        var users = mock(AdminUserApi.class);
        ReflectionTestUtils.setField(evaluator, "adminUserApi", users);
        ReflectionTestUtils.setField(advice, "permissionService", service);
        ReflectionTestUtils.setField(advice, "evaluator", evaluator);
        when(users.getUserListBySubordinate(1L)).thenReturn(List.of());
        when(service.getPermissionListByBiz(anyInt(), anyCollection())).thenAnswer(invocation -> {
            int type = invocation.getArgument(0);
            Collection<Long> ids = invocation.getArgument(1);
            return ids.stream().map(id -> permission(type == 3 ? 2 : 1, 1).setBizId(id)).toList();
        });
        var contract = new cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractRespVO();
        contract.setId(10L); contract.setCustomerId(20L); contract.setBusinessId(30L); contract.setSignContactId(40L);
        var contact = new cn.iocoder.yudao.module.crm.controller.admin.contact.vo.CrmContactRespVO();
        contact.setId(40L); contact.setParentId(41L);
        var plan = new cn.iocoder.yudao.module.crm.controller.admin.receivable.vo.plan.CrmReceivablePlanRespVO();
        plan.setId(50L); plan.setCustomerId(20L); plan.setContractId(10L);
        var product = new cn.iocoder.yudao.module.crm.controller.admin.product.vo.product.CrmProductRespVO();
        product.setId(60L);
        var followup = new cn.iocoder.yudao.module.crm.controller.admin.followup.vo.CrmFollowUpRecordRespVO();
        var contactSummary = new cn.iocoder.yudao.module.crm.controller.admin.business.vo.business.CrmBusinessRespVO();
        contactSummary.setId(40L); followup.setContacts(List.of(contactSummary));
        try (var admin = mockStatic(CrmPermissionUtils.class); var login = mockStatic(WebFrameworkUtils.class)) {
            login.when(WebFrameworkUtils::getLoginUserId).thenReturn(1L);
            advice.beforeBodyWrite(List.of(contract, contact, plan, product, followup), null, null, null, null, null);
            assertTrue(contract.getCanReadDetail()); assertTrue(contract.getCanReadCustomer());
            assertTrue(contract.getCanReadBusiness()); assertFalse(contract.getCanReadSignContact());
            assertFalse(contact.getCanReadDetail()); assertFalse(contact.getCanReadParent()); assertFalse(contact.getCanReadCustomer());
            assertTrue(plan.getCanReadDetail()); assertTrue(plan.getCanReadCustomer()); assertTrue(plan.getCanReadContract());
            assertTrue(product.getCanReadDetail()); assertFalse(contactSummary.getCanReadDetail());
            verify(service).getPermissionListByBiz(3, Set.of(40L, 41L));
            verify(users, times(1)).getUserListBySubordinate(1L);
        }
    }
}
