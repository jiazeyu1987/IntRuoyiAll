package cn.iocoder.yudao.module.system.controller.admin.permission;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.service.permission.TenantCommonMenuService;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TenantCommonMenuControllerTest {
    AnnotationConfigApplicationContext context;
    TenantCommonMenuController controller;
    TenantCommonMenuService service;
    SecurityFrameworkService security;

    @BeforeEach void setup() {
        context=new AnnotationConfigApplicationContext();
        service=mock(TenantCommonMenuService.class);
        security=mock(SecurityFrameworkService.class);
        context.getBeanFactory().registerSingleton("service",service);
        context.getBeanFactory().registerSingleton("ss",security);
        context.register(Config.class);
        context.refresh();
        controller=context.getBean(TenantCommonMenuController.class);
        var actor=new LoginUser();actor.setId(10L);actor.setTenantId(176L);actor.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,List.of()));
        TenantContextHolder.setTenantId(176L);
    }
    @AfterEach void cleanup() {
        context.close();TenantContextHolder.clear();SecurityContextHolder.clearContext();
    }

    @Test void ordinaryUserCannotConfigureEvenWithMenuAssignmentPermission() {
        when(security.hasPermission("system:permission:assign-role-menu")).thenReturn(true);
        assertThrows(AccessDeniedException.class,controller::get);
        assertThrows(AccessDeniedException.class,()->controller.save(change(176L)));
        verifyNoInteractions(service);
    }
    @Test void administratorStillNeedsMenuAssignmentPermission() {
        when(security.hasAnyRoles(any(String[].class))).thenReturn(true);
        assertThrows(AccessDeniedException.class,controller::get);
        assertThrows(AccessDeniedException.class,()->controller.save(change(176L)));
        verifyNoInteractions(service);
    }
    @Test void ownTenantAdminCanConfigureButStaleTenantAndCrossTenantCannotWrite() {
        when(security.hasAnyRoles(any(String[].class))).thenReturn(true);
        when(security.hasPermission("system:permission:assign-role-menu")).thenReturn(true);
        assertEquals(176L,controller.get().getData().tenantId());
        assertTrue(controller.save(change(176L)).getData());
        verify(service).assign(Set.of(1200L),"reason","key");
        assertThrows(RuntimeException.class,()->controller.save(change(177L)));
        TenantContextHolder.setTenantId(177L);
        assertThrows(RuntimeException.class,controller::get);
        verify(service,times(1)).assign(anySet(),anyString(),anyString());
    }
    static TenantCommonMenuController.Change change(Long tenant) {
        return new TenantCommonMenuController.Change(tenant,Set.of(1200L),"reason","key");
    }
    @Configuration @EnableMethodSecurity
    @Import(TenantCommonMenuController.class)
    static class Config {}
}
