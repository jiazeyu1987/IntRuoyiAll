package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccApprovalPreparationProofMapper;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DccApprovalPreparationProofStoreTest {
    @Test void receiptsSurviveNewServiceInstancesAndRejectChangedPayloadTypeTenantOrUnknownToken() throws Exception {
        var ds=new JdbcDataSource();ds.setURL("jdbc:h2:mem:proof"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        try(var connection=ds.getConnection();var statement=connection.createStatement()){
            statement.execute("CREATE TABLE dcc_approval_preparation_proof(tenant_id BIGINT NOT NULL,proof_type VARCHAR(16) NOT NULL,token_hash CHAR(64) NOT NULL,payload_json CLOB NOT NULL,create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,PRIMARY KEY(tenant_id,proof_type,token_hash))");
        }
        var config=new Configuration(new Environment("proof",new JdbcTransactionFactory(),ds));
        config.addMapper(DccApprovalPreparationProofMapper.class);
        var factory=new SqlSessionFactoryBuilder().build(config);
        try(var first=factory.openSession(true);var second=factory.openSession(true)){
            TenantContextHolder.setTenantId(1L);
            var issuer=store(first);String token=issuer.issue("MATRIX","{\"actor\":7,\"value\":\"原审批配置\"}");
            assertEquals(43,token.length());
            var verifier=store(second);
            assertTrue(verifier.matches("MATRIX","{\"value\":\"原审批配置\",\"actor\":7}",token));
            assertFalse(verifier.matches("MATRIX","{\"actor\":8,\"value\":\"原审批配置\"}",token));
            assertFalse(verifier.matches("OBSOLETE","{\"actor\":7,\"value\":\"原审批配置\"}",token));
            assertFalse(verifier.matches("MATRIX","{}","a".repeat(43)));
            assertFalse(verifier.matches("MATRIX","{}",null));
            TenantContextHolder.setTenantId(2L);
            assertFalse(verifier.matches("MATRIX","{\"actor\":7,\"value\":\"原审批配置\"}",token));
            assertNotEquals(token,verifier.issue("MATRIX","{\"actor\":7,\"value\":\"原审批配置\"}"));
        }finally{TenantContextHolder.clear();try(var c=ds.getConnection();var s=c.createStatement()){s.execute("SHUTDOWN");}}
    }
    private DccApprovalPreparationProofStore store(SqlSession session){
        var store=new DccApprovalPreparationProofStore();ReflectionTestUtils.setField(store,"mapper",session.getMapper(DccApprovalPreparationProofMapper.class));return store;
    }
}
