package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MesProEdhrWorkTaskOrderStatusTest {
    @Test
    void acceptsErpFinishedOrderButRejectsDraftCancelledAndMissingStatus() {
        assertTrue(MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(1));
        assertTrue(MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(2));
        assertFalse(MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(0));
        assertFalse(MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(3));
        assertFalse(MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(null));
    }
}