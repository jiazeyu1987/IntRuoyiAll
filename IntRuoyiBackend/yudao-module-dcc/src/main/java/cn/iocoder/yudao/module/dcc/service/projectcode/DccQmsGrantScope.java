package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.Target;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** One request's organization facts. Old DEPT rows mean direct members only. */
final class DccQmsGrantScope {
    static final String USER = "USER", LEGACY = "DEPT", TREE = "TREE";
    final Map<Long, Dept> departments = new LinkedHashMap<>();
    final Map<Long, Member> users = new LinkedHashMap<>();
    final Map<Long, String> unavailable = new HashMap<>();
    final Map<Long, List<Long>> paths = new HashMap<>();
    final Map<Long, Integer> counts = new HashMap<>();

    DccQmsGrantScope(List<Dept> depts, List<Member> members) {
        LocalDateTime now = LocalDateTime.now();
        depts.forEach(d -> departments.put(d.id(), d));
        depts.forEach(d -> paths.put(d.id(), path(d.id())));
        for (Member member : members) {
            users.put(member.id(), member);
            String reason = member.unavailable(now);
            unavailable.put(member.id(), reason);
            if (reason.isEmpty()) {
                for (Long id : pathOf(member.deptId())) counts.merge(id, 1, Integer::sum);
            }
        }
    }

    private List<Long> path(Long id) {
        Set<Long> seen = new LinkedHashSet<>();
        while (id != null && id > 0) {
            Dept d = departments.get(id);
            if (d == null || d.status() != 0 || !seen.add(id)) return List.of();
            id = d.parentId();
        }
        return Long.valueOf(0).equals(id) ? List.copyOf(seen) : List.of();
    }

    List<Long> pathOf(Long id) {
        return paths.getOrDefault(id, List.of());
    }

    String departmentName(Long id) {
        if (id == null) return "未分配部门";
        if (!departments.containsKey(id)) return "失效部门 #" + id;
        if (pathOf(id).isEmpty()) return departments.get(id).name() + "（已停用或层级失效）";
        List<Long> chain = new ArrayList<>(pathOf(id));
        Collections.reverse(chain);
        return chain.stream().map(i -> departments.get(i).name()).collect(Collectors.joining(" / "));
    }

    // Both the real download gate and the authorization dialog match these same subject keys.
    List<Subject> keys(Member user) {
        if (!unavailable.get(user.id()).isEmpty()) return List.of();
        List<Subject> result = new ArrayList<>();
        result.add(new Subject(USER, user.id()));
        Dept direct = departments.get(user.deptId());
        if (direct != null && direct.status() == 0) result.add(new Subject(LEGACY, direct.id()));
        for (Long id : pathOf(user.deptId())) result.add(new Subject(TREE, id));
        return result;
    }

    static Subject subject(Grant grant) {
        return new Subject(grant.subjectType(), grant.subjectId());
    }

    Target target(Subject s) {
        Member member = users.get(s.id());
        String name = switch (s.type()) {
            case USER -> member == null ? "失效人员 #" + s.id() : member.label();
            case LEGACY -> departmentName(s.id()) + "（历史授权，仅直属）";
            case TREE -> departmentName(s.id()) + "（含下级）";
            default -> throw new ServiceException(400, "未知授权类型，请核对数据");
        };
        return new Target(s.type(), s.id().toString(), name);
    }

    void validateNew(Subject s) {
        boolean valid = USER.equals(s.type()) ? "".equals(unavailable.get(s.id()))
                : TREE.equals(s.type()) && !pathOf(s.id()).isEmpty();
        if (!valid) throw new ServiceException(400, "新增对象不可用或不在当前租户范围，请重新核对");
    }
}
