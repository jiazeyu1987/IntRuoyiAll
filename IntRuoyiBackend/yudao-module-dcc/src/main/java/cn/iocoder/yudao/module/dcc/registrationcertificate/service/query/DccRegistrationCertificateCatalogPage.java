package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService.Directory;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService.Node;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public record DccRegistrationCertificateCatalogPage(
        Directory directory, long directoryId, Map<Long, Integer> counts, int certificateTotal,
        int versionTotal, int total, int pageNo, boolean hasCertificates, List<DccRegistrationCertificatePageItem> list) {

    /** Lightweight identities, in the same order as the SQL result. No snapshots are read for off-page rows. */
    @Data
    public static class Match {
        private Long certificateId;
        private Long versionId;
        private Long productCatalogId;
        private Long directoryNodeId;
        private String catalogProductCode;
    }

    static final class Selection {
        final Map<Long, Node> nodes;
        final long directoryId;
        final List<Match> rows = new ArrayList<>();
        final Map<Long, Integer> counts = new HashMap<>();

        Selection(Directory directory, long requested, List<Long> ancestors, List<Match> matches) {
            nodes = directory.nodes().stream().collect(Collectors.toMap(Node::id, Function.identity()));
            long resolved = requested;
            if (requested != 0 && !nodes.containsKey(requested) && ancestors != null) {
                resolved = ancestors.stream().filter(nodes::containsKey).reduce((first, last) -> last).orElse(0L);
            }
            directoryId = resolved;
            DccProductCatalogDirectoryService.path(nodes, directoryId);
            Map<Long, Set<Long>> certificates = new HashMap<>();
            Map<Long, List<Long>> paths = new HashMap<>();
            for (Match match : matches) {
                var path = paths.computeIfAbsent(match.getDirectoryNodeId(), id -> id == null ? List.of()
                        : DccProductCatalogDirectoryService.path(nodes, id).stream().map(Node::id).toList());
                // Unbound certificates remain searchable in the full list but belong to no product.
                if (!path.isEmpty()) {
                    certificates.computeIfAbsent(0L, key -> new HashSet<>()).add(match.getCertificateId());
                }
                for (Long id : path) {
                    certificates.computeIfAbsent(id, key -> new HashSet<>()).add(match.getCertificateId());
                }
                if (directoryId == 0 || path.contains(directoryId)) rows.add(match);
            }
            certificates.forEach((id, ids) -> counts.put(id, ids.size()));
        }

        List<Long> versions() {
            return rows.stream().map(Match::getVersionId).distinct().toList();
        }

        int certificateTotal() {
            return directoryId == 0 ? (int) rows.stream().map(Match::getCertificateId).distinct().count()
                    : counts.getOrDefault(directoryId, 0);
        }
    }
}
