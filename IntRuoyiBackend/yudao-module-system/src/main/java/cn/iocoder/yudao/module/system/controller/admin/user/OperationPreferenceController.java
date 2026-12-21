package cn.iocoder.yudao.module.system.controller.admin.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/** 仅操作本人的界面偏好。三个身份维度都由服务端确定，不能由请求指定。 */
@RestController
@RequestMapping("/system/user/profile/preferences")
@PreAuthorize("isAuthenticated()")
@Validated
@RequiredArgsConstructor
public class OperationPreferenceController {

    private static final String GROUP = "production|inspection|leader|config|record|list";
    private static final String KEY = "enabled"
            + "|production[.](?:order|process|scheduleTab)"
            + "|inspection[.](?:order|range|position)"
            + "|leader[.](?:inspectionTab|productionTab|range|orderDetail)"
            + "|config[.](?:commonItems|commonTab|project|qaTab|routeStart|routeView|timeline)"
            + "|record[.](?:detailTab|fillMode|formTab|lastTask|previewMode|releaseView|reportCategory"
            + "|reportCode|reportDefinition|reviewTab|traceTab)"
            + "|list[.]sort[.](?:activeOrders|scheduleOrder)"
            + "|list[.]filters[.](?:mes[.]processPool[.]teamLeader[.](?:activeOrders|productionPersonnel|pqcPersonnel)"
            + "|mes[.]pro[.](?:scheduleOrder[.](?:main|admissionDiff)|workorder[.]main|route[.]main[.]admin-layout-v1))"
            + "|list[.]size[.][a-zA-Z0-9._%:~-]{1,160}";
    private static final String OWNER = "tenant_id = ? AND login_tenant_id = ? AND user_id = ?";
    private final JdbcTemplate jdbc;

    public record Setting(@NotBlank @Pattern(regexp = KEY) String key,
                          @NotBlank @Size(max = 12000) String value) {
        @AssertTrue(message = "操作偏好值无效")
        public boolean isValueValid() {
            if (key == null || value == null) return false;
            if ("enabled".equals(key)) return "true".equals(value) || "false".equals(value);
            if (key.startsWith("list.size.")) return value.matches("10|20|30|50|100");
            return key.startsWith("list.filters.") || value.length() <= 512;
        }
    }

    private record Owner(long tenant, long loginTenant, long user) {}

    private Owner owner() {
        LoginUser login = Objects.requireNonNull(SecurityFrameworkUtils.getLoginUser());
        return new Owner(TenantContextHolder.getRequiredTenantId(), login.getTenantId(), login.getId());
    }

    @GetMapping
    public CommonResult<Map<String, String>> list() {
        Owner scope = owner();
        Map<String, String> values = new LinkedHashMap<>();
        jdbc.query("SELECT pref_key, pref_value FROM system_operation_preference WHERE " + OWNER,
                rs -> { values.put(rs.getString(1), rs.getString(2)); }, scope.tenant, scope.loginTenant, scope.user);
        return success(values);
    }

    @PutMapping
    public CommonResult<Boolean> save(@RequestBody @Valid Setting setting) {
        Owner scope = owner();
        jdbc.update("""
                INSERT INTO system_operation_preference (tenant_id, login_tenant_id, user_id, pref_key, pref_value)
                VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE pref_value = ?
                """, scope.tenant, scope.loginTenant, scope.user, setting.key, setting.value, setting.value);
        return success(true);
    }

    @DeleteMapping
    public CommonResult<Boolean> reset(@RequestParam @Pattern(regexp = GROUP + "|all") String group) {
        Owner scope = owner();
        // 重置偏好不改变用户的记忆开关。
        String prefix = "all".equals(group) ? "%" : group + ".%";
        jdbc.update("DELETE FROM system_operation_preference WHERE " + OWNER + " AND pref_key <> 'enabled' AND pref_key LIKE ?",
                scope.tenant, scope.loginTenant, scope.user, prefix);
        return success(true);
    }
}
