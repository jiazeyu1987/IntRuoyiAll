package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.query.DccRegistrationCertificateStatisticsController;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateStatisticsTest {
    private Map<String,Object> row(long id,String category,boolean valid) {
        return Map.of("kind","DOMESTIC","id",id,"classification",category,"certificateStatus",valid?"ACTIVE":"VOIDED",
                "versionStatus",valid?"CURRENT":"VOIDED","expired",0);
    }
    @Test void countsFormalObjectsOnceAndExcludesFiling() {
        var rows=new ArrayList<Map<String,Object>>();
        rows.add(row(1,"第二类",true)); rows.add(row(2,"II",true)); rows.add(row(3,"第二类",false));
        rows.add(row(4,"第三类",true)); rows.add(row(5,"III",false)); rows.add(row(6,"第三类",false));
        rows.add(row(1,"第二类",true)); rows.add(row(7,"第一类",true));
        var result=DccRegistrationCertificateStatisticsController.count(rows);
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2,1,3),result.get("second"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,2,3),result.get("third"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(3,3,6),result.get("total"));
    }
    @Test void expiredCurrentIsInvalidAndExpiryDayRemainsValid() {
        var expired=new HashMap<>(row(1,"第二类",true)); expired.put("expired",1);
        var result=DccRegistrationCertificateStatisticsController.count(List.of(expired,row(2,"第二类",true)));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1,1,2),result.get("total"));
    }

    private Map<String, Object> fda(String type, String number, boolean valid) {
        return Map.of("kind", "FDA", "submissionType", type, "kpNumber", number,
                "certificateStatus", valid ? "ACTIVE" : "VOIDED", "versionStatus", "CURRENT", "expired", 0);
    }

    @Test void countsDistinctKAndPNumbersWithValidVersionTakingPrecedence() {
        var result = DccRegistrationCertificateStatisticsController.count(List.of(
                fda("TRADITIONAL_510K", "K240012", true),
                fda("SPECIAL_510K", "K240012", false),
                fda("PMA", " p240012 ", false),
                fda("PMA", "P240012", true),
                fda("PMA", "P240013", false),
                fda("PMA", "K240014", true),
                fda("EXEMPT", "P240015", true),
                fda("PMA", "", true)));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1, 0, 1), result.get("fdaK"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(1, 1, 2), result.get("fdaP"));
        assertEquals(new DccRegistrationCertificateStatisticsController.Counts(2, 1, 3), result.get("fda"));
    }
}
