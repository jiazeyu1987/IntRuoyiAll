package cn.iocoder.yudao.module.system.service.datasync;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 数据同步八个业务列表共用的逐条修改记录。仅保留业务方明确传入的变动字段。 */
@Service
@RequiredArgsConstructor
public class DataSyncEditHistoryService {

    private final JdbcTemplate jdbc;

    public record Change(String detailId, String field, String before, String after) {}
    public record Entry(String id, String operatorId, String operatorName, LocalDateTime createTime,
                        List<Change> changes) {}

    public String permissionFor(String resource) {
        return switch (resource) {
            case "product" -> "erp:product:update";
            case "stock" -> "erp:data-stock:operate";
            case "bom" -> "erp:data-bom:operate";
            case "material" -> "erp:data-material:operate";
            case "pick" -> "erp:data-pick:operate";
            case "replenish" -> "erp:data-replenishment:operate";
            case "inventory" -> "erp:data-inventory:operate";
            case "workorder" -> "mes:pro-work-order:update";
            default -> throw invalidParamException("未知的数据同步页签");
        };
    }

    // 强制加入调用方的写事务，任一步失败都不能留下未记录的修改或孤立的历史。
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void record(String resource, String recordId, Object before, Object after) {
        permissionFor(resource);
        LoginUser actor = currentActor();
        List<Change> changes = new ArrayList<>();
        compareFields(before, after, null, changes);
        if (changes.isEmpty()) {
            throw invalidParamException("没有需要保存的修改");
        }
        int count = jdbc.update("""
                INSERT INTO system_data_sync_edit_history
                    (tenant_id, resource_type, record_id, operator_id, operator_name, changes_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """, actor.getTenantId(), resource, recordId, actor.getId(),
                SecurityFrameworkUtils.getLoginUserNickname(), JsonUtils.toJsonString(changes));
        if (count != 1) {
            throw new IllegalStateException("修改记录保存失败");
        }
    }

    @Transactional(readOnly = true)
    public PageResult<Entry> getPage(String resource, String recordId, PageParam page) {
        Long tenantId = currentActor().getTenantId();
        String filter = " FROM system_data_sync_edit_history WHERE tenant_id = ? AND resource_type = ? AND record_id = ?";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + filter, Long.class, tenantId, resource, recordId);
        long offset = (page.getPageNo() - 1L) * page.getPageSize();
        List<Entry> entries = jdbc.query("SELECT id, operator_id, operator_name, create_time, changes_json" + filter
                        + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, index) -> new Entry(rs.getString("id"), rs.getString("operator_id"),
                        rs.getString("operator_name"), rs.getTimestamp("create_time").toLocalDateTime(),
                        JsonUtils.parseArray(rs.getString("changes_json"), Change.class)),
                tenantId, resource, recordId, page.getPageSize(), offset);
        return new PageResult<>(entries, total);
    }

    private static LoginUser currentActor() {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        LoginUser actor = SecurityFrameworkUtils.getLoginUser();
        if (TenantContextHolder.isIgnore() || actor == null || actor.getId() == null
                || !tenantId.equals(actor.getTenantId())) {
            throw new AccessDeniedException("当前用户与修改记录所属租户不一致");
        }
        return actor;
    }

    // 主表和明细分别对比。明细按服务端锁定、重读时一致的顺序传入，逐行核对实际主键。
    private static void compareFields(Object before, Object after, String detailId, List<Change> changes) {
        if (!(before instanceof Map<?, ?> oldRow) || !(after instanceof Map<?, ?> newRow)
                || !oldRow.keySet().equals(newRow.keySet())) {
            throw new IllegalStateException("修改记录前后字段不一致");
        }
        oldRow.forEach((key, oldValue) -> {
            Object newValue = newRow.get(key);
            if (oldValue instanceof List<?> oldLines && newValue instanceof List<?> newLines) {
                if (oldLines.size() != newLines.size()) throw new IllegalStateException("单据明细数发生变化");
                for (int i = 0; i < oldLines.size(); i++) {
                    if (!(oldLines.get(i) instanceof Map<?, ?> left) || !(newLines.get(i) instanceof Map<?, ?> right)
                            || left.get("id") == null || !left.get("id").equals(right.get("id"))) {
                        throw new IllegalStateException("修改记录的明细编号不一致");
                    }
                    compareFields(left, right, left.get("id").toString(), changes);
                }
                return;
            }
            String from = displayValue(oldValue);
            String to = displayValue(newValue);
            if (!Objects.equals(from, to)) {
                changes.add(new Change(detailId, key.toString(), from, to));
            }
        });
    }

    private static String displayValue(Object value) {
        if (value instanceof BigDecimal decimal) return decimal.stripTrailingZeros().toPlainString();
        if (value instanceof LocalDateTime time) return time.toString().replace('T', ' ');
        return Objects.toString(value, null);
    }
}
