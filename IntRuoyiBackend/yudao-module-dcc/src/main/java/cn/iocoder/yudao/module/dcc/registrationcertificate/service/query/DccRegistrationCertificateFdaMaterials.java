package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Resolves the immutable business file identities used by both the detail view and PDF delivery. */
public final class DccRegistrationCertificateFdaMaterials {
    private DccRegistrationCertificateFdaMaterials() {}

    private static final String LETTER = "FDA_SE_LETTER";
    public static final List<String> ORDER = List.of(LETTER, "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_INDICATIONS_FOR_USE");
    private static final List<String> LABELS = List.of("SE Letter", "510(k) Summary", "Indications for Use");

    public record Snapshot(Long id, int revision, DccRegistrationCertificateFacts facts) {}
    public record Change(Long id, Long sourceSnapshotId, Long resultingSnapshotId,
                         String sourceKpNumber, String targetKpNumber, Map<String, List<Long>> references) {}
    public record File(Long id, String ownerType, Long ownerId, String fileKind, Long correctionSnapshotId) {
        public File(Long id, String ownerType, Long ownerId, String fileKind) {
            this(id, ownerType, ownerId, fileKind, null);
        }
        String category() {
            if ("VERSION".equals(ownerType)) {
                if ("REGISTRATION_CERTIFICATE".equals(fileKind)) return LETTER;
                if (LETTER.equals(fileKind)) return "";
            } else if (!"CHANGE".equals(ownerType)) return "";
            return fileKind;
        }
    }
    public record Part(String category, Long fileId, Long sourceSnapshotId, String ownerType, Long ownerId,
                       String fileKind) {}
    public record Selection(Long snapshotId, String kpNumber, List<Part> parts, List<String> errors) {
        public void requireComplete() {
            if (!errors.isEmpty()) throw invalidParamException(String.join("；", errors));
            if (kpNumber == null || kpNumber.isBlank() || !ORDER.equals(parts.stream().map(Part::category).toList())
                    || parts.stream().map(Part::fileId).distinct().count() != ORDER.size()) {
                throw invalidParamException("510(k) 材料与快照不一致，无法合并");
            }
        }
    }

    static List<Selection> resolve(Long versionId, List<Snapshot> snapshots, List<Change> changes, List<File> files) {
        if (snapshots.isEmpty()) return List.of();
        var ordered = snapshots.stream().sorted(Comparator.comparingInt(Snapshot::revision)).toList();
        Map<Long, Snapshot> byId = new LinkedHashMap<>();
        Map<Long, Change> owners = new LinkedHashMap<>();
        Map<Long, File> bound = new LinkedHashMap<>();
        for (var row : ordered) byId.put(row.id(), row);
        for (var change : changes) owners.put(change.id(), change);
        Map<String, List<Long>> initial = new LinkedHashMap<>();
        Map<Long, Map<String, List<Long>>> replacements = new LinkedHashMap<>();
        Map<Long, Map<String, List<Long>>> corrected = new LinkedHashMap<>();
        for (var file : files) {
            if (!ORDER.contains(file.category()) || bound.putIfAbsent(file.id(), file) != null) continue;
            if ("VERSION".equals(file.ownerType()) && versionId.equals(file.ownerId())) {
                var source = file.correctionSnapshotId() == null ? initial
                        : corrected.computeIfAbsent(file.correctionSnapshotId(), key -> new LinkedHashMap<>());
                source.computeIfAbsent(file.category(), key -> new ArrayList<>()).add(file.id());
            } else if ("CHANGE".equals(file.ownerType())) {
                replacements.computeIfAbsent(file.ownerId(), key -> new LinkedHashMap<>())
                        .computeIfAbsent(file.category(), key -> new ArrayList<>()).add(file.id());
            }
        }
        List<Selection> result = new ArrayList<>();
        var first = ordered.get(0);
        Selection previous = null;
        boolean changed = false;
        for (var row : ordered) {
            var events = changes.stream().filter(c -> row.id().equals(c.resultingSnapshotId())).toList();
            changed |= !events.isEmpty() || corrected.containsKey(row.id());
            if (!row.facts().is510k()) {
                previous = null;
                continue;
            }
            String k = row.facts().getKpNumber();
            var references = row.facts().getFdaFileReferences();
            var errors = new ArrayList<String>();
            var parts = new ArrayList<Part>();
            if (k == null || k.isBlank()) {
                errors.add("所选快照缺少 K 号");
            } else if (events.size() > 1) {
                errors.add("同一快照对应多次变更，无法确认文件版本");
            } else if (!events.isEmpty()) {
                var event = events.get(0);
                if (!consistent(event, byId)) errors.add("变更申请的新旧 K 号与快照不一致");
                if (references == null) references = event.references();
                else if (event.references() != null && !references.equals(event.references()))
                    errors.add("申请冻结的材料与生效快照不一致");
            } else if (references == null && !changed && first.facts().is510k()
                    && Objects.equals(first.facts().getKpNumber(), k)) {
                // Creation binds the three materials to VERSION, without a references map.
                references = initial;
            }
            if (references == null) errors.add("该历史快照未记录完整材料关联");
            if (errors.isEmpty()) {
                var uploaded = row == first ? initial : events.isEmpty() ? corrected.getOrDefault(row.id(), Map.of())
                        : replacements.getOrDefault(events.get(0).id(), Map.of());
                for (int i = 0; i < ORDER.size(); i++) {
                    String category = ORDER.get(i);
                    String label = LABELS.get(i);
                    List<Long> ids = references.get(category);
                    if (ids == null || ids.isEmpty()) {
                        errors.add(label + " 缺件");
                        continue;
                    }
                    if (ids.size() != 1) {
                        errors.add(label + " 有多个候选，无法确认有效版本");
                        continue;
                    }
                    if (uploaded.containsKey(category) && !ids.equals(uploaded.get(category))) {
                        errors.add(label + " 与本次绑定的材料不一致");
                        continue;
                    }
                    var file = bound.get(ids.get(0));
                    if (file == null || !category.equals(file.category())) {
                        errors.add(label + " 未绑定、已失效或分类不符");
                        continue;
                    }
                    var owner = "CHANGE".equals(file.ownerType()) ? owners.get(file.ownerId()) : null;
                    var origin = "VERSION".equals(file.ownerType()) && versionId.equals(file.ownerId())
                            ? (file.correctionSnapshotId() == null ? first : byId.get(file.correctionSnapshotId()))
                            : owner == null ? null : byId.get(owner.resultingSnapshotId());
                    if (origin == null || origin.revision() > row.revision() || !origin.facts().is510k()
                            || (owner != null && !consistent(owner, byId))) {
                        errors.add(label + " 的来源快照不明确");
                    } else if (!k.equals(origin.facts().getKpNumber())) {
                        errors.add(label + " 属于其他 K 号，不能沿用（当前 K 号缺件）");
                    } else if (origin.revision() < row.revision() && (previous == null ||
                            !k.equals(previous.kpNumber()) || previous.parts().stream()
                            .noneMatch(p -> p.category().equals(category) && p.fileId().equals(file.id())))) {
                        errors.add(label + " 不是上一快照的有效文件，不能沿用");
                    } else {
                        parts.add(new Part(category, file.id(), origin.id(), file.ownerType(), file.ownerId(), file.fileKind()));
                    }
                }
            }
            previous = new Selection(row.id(), k, List.copyOf(parts), List.copyOf(errors));
            result.add(previous);
        }
        return result;
    }

    private static boolean consistent(Change change, Map<Long, Snapshot> snapshots) {
        var before = snapshots.get(change.sourceSnapshotId());
        var after = snapshots.get(change.resultingSnapshotId());
        return before != null && after != null && before.revision() < after.revision()
                && (change.sourceKpNumber() == null || Objects.equals(change.sourceKpNumber(), before.facts().getKpNumber()))
                && (change.targetKpNumber() == null || Objects.equals(change.targetKpNumber(), after.facts().getKpNumber()));
    }
}
