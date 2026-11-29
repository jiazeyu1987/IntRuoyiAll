package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureAuthorizationPageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DccSignatureAuthorizationUserMapperTest {

    @Test
    void userDisplayFilterProducesSqlThatTenantInterceptorCanParse() throws Exception {
        DccSignatureAuthorizationUserMapper mapper = mock(
                DccSignatureAuthorizationUserMapper.class, CALLS_REAL_METHODS);
        AtomicReference<QueryWrapper<AdminUserDO>> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(invocation.getArgument(1));
            return invocation.getArgument(0);
        }).when(mapper).selectPage(any(), any());

        String script = String.join(" ", DccSignatureAuthorizationUserMapper.class
                .getMethod("selectPage", IPage.class, QueryWrapper.class)
                .getAnnotation(Select.class).value());
        Configuration configuration = new Configuration();
        for (String term : new String[]{"yingtaigroupadmin", "管理员", "Alice"}) {
            DccElectronicSignatureAuthorizationPageReqVO request =
                    new DccElectronicSignatureAuthorizationPageReqVO();
            request.setListFilters("[{\"key\":\"user\",\"operator\":\"contains\",\"value\":\"" + term + "\"}]");
            mapper.selectAuthorizationPage(request);
            var boundSql = new XMLLanguageDriver().createSqlSource(configuration, script, Map.class)
                    .getBoundSql(Map.of("ew", captured.get()));

            // Parse the actual SELECT and dynamic predicate, rather than a simplified expression.
            assertNotNull(CCJSqlParserUtil.parse(boundSql.getSql()));
            assertTrue(boundSql.getSql().contains("FROM system_users u"));
            assertTrue(boundSql.getSql().contains("u.deleted"));
            assertFalse(boundSql.getSql().contains(term), "Filter values must remain bound parameters");
        }
    }
}
