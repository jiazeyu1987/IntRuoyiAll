package cn.iocoder.yudao.module.dcc.service.productcatalog;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.tenant.TenantCreatedEvent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_CATALOG_DIRECTORY_INVALID;

/** Nodes are the hierarchy of dcc_product_catalog. Only the existing product workflow creates details. */
@Service
public class DccProductCatalogDirectoryService {
    public record Node(long id, long parentId, int depth, String name, String productSequence, long sortOrder) {
        public String label() {
            return productSequence == null ? name : productSequence + " " + name;
        }
    }

    public record Detail(long id, long nodeId, String productCode) {}
    public record Directory(List<Node> nodes, List<Detail> details) {}
    public record Edit(@Min(0) long parentId, @Min(1) @Max(4) int depth,
                       @NotBlank @Size(max = 512) String name, @Size(max = 64) String productSequence,
                       Move confirmedMove) {}
    public record Move(String originalPath, String targetPath, int details, int certificates, boolean crossSource) {}

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public DccProductCatalogDirectoryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public static long tenant() {
        if (TenantContextHolder.isIgnore()) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "目录操作必须指定租户");
        return TenantContextHolder.getRequiredTenantId();
    }

    /** The same initial sources as the migration, only on creation of a new tenant. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void initializeSources(TenantCreatedEvent event) {
        long tenantId = tenant();
        if (!Objects.equals(event.tenantId(), tenantId)) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "目录初始化租户不匹配");
        }
        initializeSource(tenantId, "瑛泰产品", "瑛泰产品（含璞慧、七木）", 1);
        initializeSource(tenantId, "子公司产品", "子公司产品", 2);
    }

    private void initializeSource(long tenantId, String key, String name, int order) {
        jdbc.update("""
                INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,source_key,sort_order)
                SELECT ?,0,1,?,?,? WHERE NOT EXISTS (
                  SELECT 1 FROM dcc_product_catalog_node WHERE tenant_id=? AND source_key=?)
                """, tenantId, name, key, order, tenantId, key);
    }

    @Transactional(readOnly = true)
    public Directory directory() {
        var nodes = nodes(false);
        var details = jdbc.query("""
                SELECT id, directory_node_id, product_code FROM dcc_product_catalog
                WHERE tenant_id=? AND deleted=0 ORDER BY id
                """, (rs, i) -> new Detail(rs.getLong(1), rs.getLong(2), rs.getString(3)), tenant());
        details.forEach(detail -> require(nodes, detail.nodeId()));
        return new Directory(List.copyOf(nodes.values()), details);
    }

    // A single tenant's nodes are locked in the same order for edits, imports and product approvals.
    public Map<Long, Node> nodes(boolean lock) {
        Map<Long, Node> result = new LinkedHashMap<>();
        jdbc.query("""
                SELECT id,parent_id,depth,name,product_sequence,sort_order FROM dcc_product_catalog_node
                 WHERE tenant_id=? ORDER BY parent_id,sort_order,id
                """ + (lock ? " FOR UPDATE" : ""), rs -> {
            Node node = new Node(rs.getLong(1), rs.getLong(2), rs.getInt(3),
                    rs.getString(4), rs.getString(5), rs.getLong(6));
            result.put(node.id(), node);
        }, tenant());
        return result;
    }

    private static Node require(Map<Long, Node> nodes, long id) {
        Node node = nodes.get(id);
        if (node == null) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "目录节点不存在或已删除，请刷新目录");
        return node;
    }

    public static List<Node> path(Map<Long, Node> nodes, long id) {
        List<Node> path = new ArrayList<>();
        int depth = 5;
        while (id != 0) {
            Node node = require(nodes, id);
            if (node.depth() >= depth) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "目录父子层级无效");
            path.add(node);
            depth = node.depth();
            id = node.parentId();
        }
        Collections.reverse(path);
        return path;
    }

    public static List<Long> productNodes(Map<Long, Node> nodes, long id) {
        if (id != 0) require(nodes, id);
        return nodes.values().stream().filter(node -> node.depth() == 4)
                .filter(node -> id == 0 || path(nodes, node.id()).stream().anyMatch(n -> n.id() == id))
                .map(Node::id).toList();
    }

    private static String fullPath(List<Node> path) {
        return path.stream().map(Node::label).collect(Collectors.joining(" / ", "全部产品 / ", ""));
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static long nextOrder(Map<Long, Node> nodes, long parentId) {
        return 1 + nodes.values().stream().filter(n -> n.parentId() == parentId)
                .mapToLong(Node::sortOrder).max().orElse(0);
    }

    private Node validate(Map<Long, Node> nodes, Node old, Edit edit) {
        long parentId = edit.parentId();
        int depth = edit.depth();
        int parentDepth = parentId == 0 ? 0 : require(nodes, parentId).depth();
        // Existing products without categories can keep their original parent. New paths must be complete.
        if (depth < 1 || depth > 4 || old != null && old.depth() != depth
                || (old == null || old.parentId() != parentId) && depth != parentDepth + 1) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "上级目录层级不正确");
        }
        String name = text(edit.name());
        String seq = depth == 4 ? text(edit.productSequence()) : null;
        if (name == null) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "名称不能为空");
        if ((depth == 2 || depth == 3) && name.length() > 255) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "类别名称不能超过 255 个字符");
        }
        if (depth == 4 && seq == null && (old == null || old.productSequence() != null)) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "产品序号不能为空");
        }
        long id = old == null ? 0 : old.id();
        if (find(nodes, parentId, depth, name, seq, id) != null) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, depth == 4 ? "同级已存在相同名称和序号的产品" : "同级已存在相同名称");
        }
        return new Node(id, parentId, depth, name, seq, old != null && old.parentId() == parentId
                ? old.sortOrder() : nextOrder(nodes, parentId));
    }

    private static Node find(Map<Long, Node> nodes, long parentId, int depth, String name, String seq, long exclude) {
        return nodes.values().stream().filter(n -> n.parentId() == parentId && n.depth() == depth
                && n.id() != exclude && n.name().equalsIgnoreCase(name) && Objects.equals(n.productSequence(), seq))
                .findFirst().orElse(null);
    }

    @Transactional(rollbackFor = Exception.class)
    public long create(Edit edit) {
        var nodes = nodes(true);
        return insert(validate(nodes, null, edit));
    }

    private long insert(Node node) {
        var key = new GeneratedKeyHolder();
        long tenantId = tenant();
        String actor = Objects.toString(getLoginUserId(), "");
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO dcc_product_catalog_node
                    (tenant_id,parent_id,depth,name,product_sequence,sort_order,creator,updater)
                    VALUES (?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, tenantId);
            statement.setLong(2, node.parentId());
            statement.setInt(3, node.depth());
            statement.setString(4, node.name());
            statement.setString(5, node.productSequence());
            statement.setLong(6, node.sortOrder());
            statement.setString(7, actor);
            statement.setString(8, actor);
            return statement;
        }, key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    @Transactional(readOnly = true)
    public Move preview(long id, Edit edit) {
        var nodes = nodes(false);
        var old = require(nodes, id);
        return impact(nodes, old, validate(nodes, old, edit));
    }

    private Move impact(Map<Long, Node> nodes, Node old, Node change) {
        var from = path(nodes, old.id());
        var to = path(nodes, change.parentId());
        to.add(change);
        boolean cross = from.get(0).id() != to.get(0).id();
        var ids = productNodes(nodes, old.id());
        if (ids.isEmpty()) return new Move(fullPath(from), fullPath(to), 0, 0, cross);
        String match = cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql
                .DccRegistrationCertificateQueryMapper.SqlProvider.CATALOG_MATCH;
        return named.queryForObject("""
                SELECT COUNT(DISTINCT product.id), COUNT(DISTINCT c.id)
                  FROM dcc_product_catalog product
             LEFT JOIN (dcc_registration_certificate c
                  JOIN dcc_registration_certificate_version v ON v.tenant_id=c.tenant_id AND v.certificate_id=c.id
                    AND v.deleted=0 AND v.status IN ('CURRENT','PENDING_EFFECTIVE')
                  JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=c.tenant_id AND s.version_id=v.id AND s.deleted=0
                    AND ((v.id=c.current_version_id AND s.id=c.current_snapshot_id) OR
                         (v.id=c.pending_version_id AND s.id=(SELECT s2.id FROM dcc_registration_certificate_snapshot s2
                            WHERE s2.tenant_id=c.tenant_id AND s2.version_id=v.id AND s2.deleted=0
                            ORDER BY s2.revision_no DESC, s2.id DESC LIMIT 1))))
                    ON c.tenant_id=product.tenant_id AND c.deleted=0 AND c.status IN ('ACTIVE','PENDING_FIRST_EFFECTIVE')
                   AND %s
                 WHERE product.tenant_id=:tenant AND product.deleted=0 AND product.directory_node_id IN (:ids)
                """.formatted(match), Map.of("tenant", tenant(), "ids", ids), (rs, i) ->
                new Move(fullPath(from), fullPath(to), rs.getInt(1), rs.getInt(2), cross));
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(long id, Edit edit) {
        var nodes = nodes(true);
        Node old = require(nodes, id);
        Node change = validate(nodes, old, edit);
        if (old.parentId() != change.parentId()) {
            Move impact = impact(nodes, old, change);
            if ((impact.crossSource() || impact.details() > 0) && !impact.equals(edit.confirmedMove())) {
                throw exception(DCC_CATALOG_DIRECTORY_INVALID, "请核对最新路径和影响数量，重新确认移动");
            }
        }
        jdbc.update("""
                UPDATE dcc_product_catalog_node SET parent_id=?,name=?,product_sequence=?,sort_order=?,updater=?
                 WHERE tenant_id=? AND id=?
                """, change.parentId(), change.name(), change.productSequence(), change.sortOrder(),
                getLoginUserId(), tenant(), id);
        if (change.depth() == 1) return;
        nodes.put(id, change);
        // Keep existing catalog columns readable for the original product page and its workbook.
        // Original import keys, product codes, detail IDs and certificate bindings never change here.
        for (long product : productNodes(nodes, id)) {
            var path = path(nodes, product);
            Node leaf = require(nodes, product);
            jdbc.update("""
                    UPDATE dcc_product_catalog SET category_level1=?,category_level2=?,product_sequence=?,product=?,updater=?
                     WHERE tenant_id=? AND deleted=0 AND directory_node_id=?
                    """, level(path, 2), level(path, 3), leaf.productSequence(), leaf.name(),
                    getLoginUserId(), tenant(), product);
        }
    }

    private static String level(List<Node> path, int depth) {
        return path.stream().filter(n -> n.depth() == depth).map(Node::name).findFirst().orElse(null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reorder(long id, int direction) {
        var nodes = nodes(true);
        var node = require(nodes, id);
        if (node.depth() == 1 || (direction != -1 && direction != 1)) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "排序请求无效");
        }
        var siblings = new ArrayList<>(nodes.values().stream()
                .filter(n -> n.parentId() == node.parentId() && n.depth() == node.depth()).toList());
        int index = siblings.indexOf(node);
        int target = index + direction;
        if (target < 0 || target >= siblings.size()) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "已经到达同级边界");
        Collections.swap(siblings, index, target);
        for (int i = 0; i < siblings.size(); i++) {
            if (siblings.get(i).sortOrder() == i + 1) continue;
            jdbc.update("UPDATE dcc_product_catalog_node SET sort_order=?,updater=? WHERE tenant_id=? AND id=?",
                    i + 1, getLoginUserId(), tenant(), siblings.get(i).id());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(long id) {
        var nodes = nodes(true);
        if (require(nodes, id).depth() == 1) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "来源不能删除");
        if (nodes.values().stream().anyMatch(n -> n.parentId() == id)) {
            throw exception(DCC_CATALOG_DIRECTORY_INVALID, "已有下级目录，不能删除");
        }
        var rows = jdbc.queryForList("""
                SELECT p.id FROM dcc_product_catalog p WHERE p.tenant_id=? AND p.directory_node_id=?
                 AND (p.deleted=0 OR EXISTS (SELECT 1 FROM dcc_registration_certificate_product b
                      WHERE b.tenant_id=p.tenant_id AND b.product_catalog_id=p.id)
                   OR EXISTS (SELECT 1 FROM dcc_project_product_relation r
                      WHERE r.tenant_id=p.tenant_id AND r.product_catalog_id=p.id AND r.deleted=0)
                   OR EXISTS (SELECT 1 FROM dcc_data_relation d
                      WHERE d.tenant_id=p.tenant_id AND d.product_catalog_id=p.id AND d.deleted=0)
                   OR EXISTS (SELECT 1 FROM dcc_controlled_file f
                      WHERE f.tenant_id=p.tenant_id AND f.product_catalog_id=p.id AND f.deleted=0)
                   OR EXISTS (SELECT 1 FROM dcc_project_product_create_request q
                      WHERE q.tenant_id=p.tenant_id AND q.generated_product_catalog_id=p.id AND q.deleted=0))
                 FOR UPDATE
                """, Long.class, tenant(), id);
        if (!rows.isEmpty()) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "已有产品明细或业务关联，不能删除");
        jdbc.update("DELETE FROM dcc_product_catalog_node WHERE tenant_id=? AND id=?", tenant(), id);
    }

    /** Called in the existing transaction after an approved, imported or edited detail is saved. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void linkDetail(long detailId) {
        var nodes = nodes(true);
        var row = jdbc.queryForMap("""
                SELECT p.directory_node_id,p.category_level1,p.category_level2,p.product,p.product_sequence,s.id AS source_id
                  FROM dcc_product_catalog p LEFT JOIN dcc_product_catalog_node s
                    ON s.tenant_id=p.tenant_id AND s.source_key=p.data_source
                 WHERE p.tenant_id=? AND p.id=? AND p.deleted=0 FOR UPDATE
                """, tenant(), detailId);
        Long current = (Long) row.get("directory_node_id");
        Long source = current == null ? (Long) row.get("source_id") : Long.valueOf(path(nodes, current).get(0).id());
        if (source == null) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "产品原始来源不存在，请核对目录初始化");
        long parent = source;
        var columns = List.of("category_level1", "category_level2", "product");
        for (int depth = 2; depth <= 4; depth++) {
            String name = text((String) row.get(columns.get(depth - 2)));
            if (name == null && depth < 4) continue;
            if (name == null) throw exception(DCC_CATALOG_DIRECTORY_INVALID, "产品名称不能为空");
            String seq = depth == 4 ? text((String) row.get("product_sequence")) : null;
            Node existing = find(nodes, parent, depth, name, seq, 0);
            parent = existing == null ? insert(new Node(0, parent, depth, name, seq, nextOrder(nodes, parent)))
                    : existing.id();
        }
        if (!Objects.equals(current, parent)) {
            jdbc.update("UPDATE dcc_product_catalog SET directory_node_id=? WHERE tenant_id=? AND id=? AND deleted=0",
                    parent, tenant(), detailId);
        }
    }
}
