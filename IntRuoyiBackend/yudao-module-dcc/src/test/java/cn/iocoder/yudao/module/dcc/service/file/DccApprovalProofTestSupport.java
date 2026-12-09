package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccApprovalPreparationProofMapper;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** In-memory database port for existing workflow unit fixtures; real SQL is covered separately. */
final class DccApprovalProofTestSupport {
    static DccApprovalPreparationProofStore attach(Object target) {
        if(TenantContextHolder.getTenantId()==null)TenantContextHolder.setTenantId(1L);
        Map<List<Object>,String> rows=new HashMap<>();
        var mapper=mock(DccApprovalPreparationProofMapper.class);
        when(mapper.insert(anyLong(),anyString(),anyString(),anyString())).thenAnswer(call->{
            rows.put(List.of(call.getArgument(0),call.getArgument(1),call.getArgument(2)),call.getArgument(3));return 1;
        });
        when(mapper.selectPayload(anyLong(),anyString(),anyString())).thenAnswer(call->
                rows.get(List.of(call.getArgument(0),call.getArgument(1),call.getArgument(2))));
        var store=new DccApprovalPreparationProofStore();ReflectionTestUtils.setField(store,"mapper",mapper);
        ReflectionTestUtils.setField(target,"proofStore",store);return store;
    }
}
