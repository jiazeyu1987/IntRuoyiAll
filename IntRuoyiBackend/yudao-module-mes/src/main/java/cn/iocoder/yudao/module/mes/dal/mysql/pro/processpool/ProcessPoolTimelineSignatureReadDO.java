package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** Exact formal signature references for already visible timeline events. */
@Data
@Accessors(chain = true)
public class ProcessPoolTimelineSignatureReadDO {
    private Long eventId;
    private String signatureType;
    private Long signatureId;
    private String signerName;
    private LocalDateTime signedAt;
    private LocalDateTime completedAt;
}
