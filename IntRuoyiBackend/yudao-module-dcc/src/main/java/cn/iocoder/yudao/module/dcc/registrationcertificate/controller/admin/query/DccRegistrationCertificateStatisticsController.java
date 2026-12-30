package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateStatisticsMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dcc/registration-certificates")
public class DccRegistrationCertificateStatisticsController {
    private final DccRegistrationCertificateStatisticsMapper mapper;
    private final DccRegistrationCertificateBusinessClock clock;
    public DccRegistrationCertificateStatisticsController(DccRegistrationCertificateStatisticsMapper mapper,
            DccRegistrationCertificateBusinessClock clock) { this.mapper=mapper; this.clock=clock; }
    public record Counts(long effective, long invalid, long total) {}
    @GetMapping("/statistics")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:query-current')")
    public CommonResult<Map<String,Counts>> statistics() {
        return success(count(mapper.selectFormalObjects(TenantContextHolder.getRequiredTenantId(), clock.businessDate())));
    }
    private static final Set<String> K_TYPES = Set.of("TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K");

    private record CeKey(String productName, String tradeName, Set<String> certificateNumbers) {}

    private static String normalize(String value) {
        return value == null ? "" : value.strip().replaceAll("(?U)\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static CeKey ceKey(String name, Map<String, Object> row) {
        String json = (String) row.get("ceCertificates");
        Set<String> numbers = json == null ? Set.of() : JsonUtils.parseArray(json, CeCertificate.class).stream()
                .map(item -> normalize(item.getCertificateNo()))
                .filter(number -> !number.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        return new CeKey(normalize(name), normalize((String) row.get("tradeName")), numbers);
    }

    public static Map<String, Counts> count(List<Map<String, Object>> rows) {
        Map<Object, Boolean> second = new HashMap<>(), third = new HashMap<>();
        Map<Object, Boolean> ceSecond = new HashMap<>(), ceThird = new HashMap<>();
        Map<Object, Boolean> domestic = new HashMap<>(), ce = new HashMap<>();
        Map<String, Boolean> kNumbers = new HashMap<>(), pNumbers = new HashMap<>();
        for (var row : rows) {
            boolean valid = "ACTIVE".equals(row.get("certificateStatus"))
                    && "CURRENT".equals(row.get("versionStatus")) && ((Number) row.get("expired")).intValue() == 0;
            String kind = (String) row.get("kind");
            String category = DccRegistrationCertificateClassification.label(kind, (String) row.get("classification"));
            if ("DOMESTIC".equals(kind)) {
                if (!"第二类".equals(category) && !"第三类".equals(category)) continue;
                Object id = Objects.requireNonNull(row.get("id"));
                ("第二类".equals(category) ? second : third).merge(id, valid, Boolean::logicalOr);
                domestic.merge(id, valid, Boolean::logicalOr);
            } else if ("CE".equals(kind)) {
                if (category == null || !(row.get("productName") instanceof String name) || name.isBlank()) continue;
                CeKey product = ceKey(name, row);
                switch (category) {
                    case "Class IIa", "Class IIb" -> ceSecond.merge(product, valid, Boolean::logicalOr);
                    case "Class III" -> ceThird.merge(product, valid, Boolean::logicalOr);
                    default -> { continue; }
                }
                // An overlapping product belongs to both breakdowns but only once to the union.
                ce.merge(product, valid, Boolean::logicalOr);
            } else if ("FDA".equals(kind) && row.get("submissionType") instanceof String type
                    && row.get("kpNumber") instanceof String raw) {
                String number = raw.strip().toUpperCase(Locale.ROOT);
                if (K_TYPES.contains(type) && number.matches("K[0-9]+")) {
                    kNumbers.merge(number, valid, Boolean::logicalOr);
                } else if ("PMA".equals(type) && number.matches("P[0-9]+")) {
                    pNumbers.merge(number, valid, Boolean::logicalOr);
                }
            }
        }
        Counts k = counts(kNumbers), p = counts(pNumbers);
        Counts fda = new Counts(k.effective() + p.effective(), k.invalid() + p.invalid(), k.total() + p.total());
        return Map.of("second", counts(second), "third", counts(third), "total", counts(domestic),
                "ceSecond", counts(ceSecond), "ceThird", counts(ceThird), "ceTotal", counts(ce), "fda", fda, "fdaK", k, "fdaP", p);
    }

    private static Counts counts(Map<?, Boolean> objects) {
        long effective = objects.values().stream().filter(Boolean::booleanValue).count();
        return new Counts(effective, objects.size() - effective, objects.size());
    }
}
