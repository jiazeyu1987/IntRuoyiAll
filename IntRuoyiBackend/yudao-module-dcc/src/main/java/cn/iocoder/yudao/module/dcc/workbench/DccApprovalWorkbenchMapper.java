package cn.iocoder.yudao.module.dcc.workbench;
import org.apache.ibatis.annotations.Mapper;
import java.util.*;
@Mapper
@com.baomidou.mybatisplus.annotation.InterceptorIgnore(tenantLine="true")
public interface DccApprovalWorkbenchMapper {
    long countBrokenDomain(Map<String,Object> parameters);
    Long count(Map<String,Object> parameters);
    List<DccApprovalWorkbenchRow> chunk(Map<String,Object> parameters);
    List<DccApprovalWorkbenchRow> rows(Map<String,Object> parameters);
}
