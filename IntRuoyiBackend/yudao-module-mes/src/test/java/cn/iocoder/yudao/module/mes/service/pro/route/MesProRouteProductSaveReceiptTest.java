package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.test.core.util.AssertUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product.MesProRouteProductSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProRouteProductSaveReceiptTest {
    @Mock private MesProCraftService craftService;
    @Mock private MesProRouteVersionMapper routeVersionMapper;
    @Spy @InjectMocks private MesProRouteProductServiceImpl service;

    private MesProRouteVersionDO version(String hash) {
        return MesProRouteVersionDO.builder().id(12L).routeId(7L).active(false)
                .lifecycleStatus("DRAFT").routeSnapshotSha256(hash).build();
    }

    private MesProRouteProductSaveReqVO request() {
        var request = new MesProRouteProductSaveReqVO();
        request.setRouteId(7L);
        request.setRouteVersionId(12L);
        request.setItemId(20L);
        return request;
    }

    @Test
    void receiptReadsBeforeAndAfterWithinTheCatalogLock() {
        var request = request();
        when(routeVersionMapper.selectById(12L)).thenReturn(version("before"), version("after"));
        doReturn(12L).when(service).createRouteProduct(request);
        var receipt = service.saveCandidateRouteProduct(request, "before");
        assertEquals(new MesProRouteProductService.CandidateProductSaveReceipt(12L, "before", "after"), receipt);
        var order = inOrder(craftService, routeVersionMapper, service);
        order.verify(craftService).lockCatalog();
        order.verify(routeVersionMapper).selectById(12L);
        order.verify(service).createRouteProduct(request);
        order.verify(routeVersionMapper).selectById(12L);
    }

    @Test
    void staleFingerprintPreventsProductMutation() {
        var request = request();
        when(routeVersionMapper.selectById(12L)).thenReturn(version("someone-else"));
        AssertUtils.assertServiceException(() -> service.saveCandidateRouteProduct(request, "before"),
                PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT, 12L);
        verify(service, never()).createRouteProduct(any());
    }

    @Test
    void missingFingerprintOrVersionDoesNotLockOrWrite() {
        var request = request();
        AssertUtils.assertServiceException(() -> service.saveCandidateRouteProduct(request, " "),
                PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, 12L);
        request.setRouteVersionId(null);
        AssertUtils.assertServiceException(() -> service.saveCandidateRouteProduct(request, "before"),
                PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, (Object) null);
        verifyNoInteractions(craftService, routeVersionMapper);
        verify(service, never()).createRouteProduct(any());
    }

    @Test
    void failedProductWriteDoesNotReturnOrReadSuccessReceipt() {
        var request = request();
        when(routeVersionMapper.selectById(12L)).thenReturn(version("before"));
        doThrow(new IllegalStateException("save failed")).when(service).createRouteProduct(request);
        assertThrows(IllegalStateException.class, () -> service.saveCandidateRouteProduct(request, "before"));
        verify(routeVersionMapper, times(1)).selectById(12L);
    }

    @Test
    void copyAndImmediateUnbindReturnTheirOwnAtomicReceipts() {
        when(routeVersionMapper.selectById(12L)).thenReturn(
                version("before"), version("copied"), version("copied"), version("unbound"));
        doReturn(12L).when(service).copyCandidateRouteProduct(7L, 12L, 20L, 21L);
        doNothing().when(service).unbindRouteProduct(7L, 21L);
        assertEquals("copied", service.copyCandidateRouteProductWithReceipt(7L, 12L, 20L, 21L, "before")
                .routeSnapshotSha256());
        var receipt = service.unbindRouteProductWithReceipt(7L, 21L, 12L, "copied");
        assertEquals("copied", receipt.previousRouteSnapshotSha256());
        assertEquals("unbound", receipt.routeSnapshotSha256());
        verify(service).unbindRouteProduct(7L, 21L);
        verify(craftService, times(2)).lockCatalog();
    }
}
