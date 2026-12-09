package cn.iocoder.yudao.module.dcc.service.file;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DccApprovalMatrixTokenServiceTest {
    @org.junit.jupiter.api.AfterEach void clearTenant(){cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
    @Test void storedReceiptSurvivesServiceRecreationAndRejectsTampering() {
        var old=service();
        var proof=old.issueNativeSupervisor(context(),"a".repeat(64),"definition","b".repeat(64),List.of(11L),
                new DccDirectSupervisorSource.Evidence(1L,7L,12L,"FORMAL_ORG","relation","v1"));
        var restarted=service();
        assertThrows(IllegalArgumentException.class,()->restarted.verifyRecordedNativeSupervisor(proof.sourceDigest(),proof.sourceToken()));
        ReflectionTestUtils.setField(restarted,"proofStore",ReflectionTestUtils.getField(old,"proofStore"));
        assertEquals(proof.payload(),restarted.verifyRecordedNativeSupervisor(proof.sourceDigest(),proof.sourceToken()));
        restarted.requireNativeSupervisor(proof,proof.sourceDigest(),proof.sourceToken());
        assertThrows(IllegalArgumentException.class,()->restarted.verifyRecordedNativeSupervisor("c".repeat(64),proof.sourceToken()));
        String tampered=proof.sourceToken().substring(0,proof.sourceToken().indexOf('.')+1)+"A".repeat(43);
        assertThrows(IllegalArgumentException.class,()->restarted.verifyRecordedNativeSupervisor(proof.sourceDigest(),tampered));
    }
    DccApprovalMatrixTokenService service(){var service=new DccApprovalMatrixTokenService();DccApprovalProofTestSupport.attach(service);return service;}
    DccApprovalMatrixTokenService.Context context(){return new DccApprovalMatrixTokenService.Context(1L,7L,8L,9L,10L,"NEW",null,"upload-operation-1");}
    String baseline()throws Exception{Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.isRegularFile(root.resolve("AGENTS.md")))root=root.getParent();return DccApprovalMatrixCanonicalizer.canonicalize(JsonUtils.parseObject(Files.readString(root.resolve("doc/tasks/20261011-dcc-w02-types-matrix/immutable-public-matrix-v2.fixture.json")),Map.class));}
    @Test void baselineAndConfirmationBindDifferentPurposesAndExactContext()throws Exception{
        var service=service();var context=context();String baseline=baseline();String token=service.issueBaseline(context,baseline);
        assertEquals(baseline,service.verifyBaseline(context,token));
        String confirmed=service.issueConfirmation(context,baseline,11L,3,"b".repeat(64));
        service.requireConfirmation(context,confirmed,baseline,11L,3,"b".repeat(64));
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(context,confirmed));
        assertThrows(IllegalArgumentException.class,()->service.requireConfirmation(context,confirmed,baseline,12L,4,"c".repeat(64)));
    }
    @Test void tamperWrongActorTenantTypeAndUnknownReceiptFailBeforeTrustingBaseline()throws Exception{
        var service=service();String token=service.issueBaseline(context(),baseline());
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(context(),token.substring(0,token.length()-1)+"x"));
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(new DccApprovalMatrixTokenService.Context(2L,7L,8L,9L,10L,"NEW",null,"upload-operation-1"),token));
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(new DccApprovalMatrixTokenService.Context(1L,8L,8L,9L,10L,"NEW",null,"upload-operation-1"),token));
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(new DccApprovalMatrixTokenService.Context(1L,7L,8L,9L,10L,"REVISION",null,"upload-operation-1"),token));
        var unknown=service();
        assertThrows(IllegalArgumentException.class,()->unknown.verifyBaseline(context(),token));
    }
    @Test void changingEncodedPayloadCannotReuseAnIssuedReceipt()throws Exception{
        var service=service();String token=service.issueBaseline(context(),baseline());
        var parts=token.split("\\.");
        String raw=new String(Base64.getUrlDecoder().decode(parts[0]),java.nio.charset.StandardCharsets.UTF_8);
        String changed=Base64.getUrlEncoder().withoutPadding().encodeToString(raw.replace("upload-operation-1","upload-operation-2").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class,()->service.verifyBaseline(context(),changed+"."+parts[1]));
    }
}
