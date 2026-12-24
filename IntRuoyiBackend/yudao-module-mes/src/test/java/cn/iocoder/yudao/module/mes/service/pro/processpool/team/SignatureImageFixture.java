package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.signature.api.SignatureImageProvider;
import org.springframework.test.util.ReflectionTestUtils;

public final class SignatureImageFixture {
    private SignatureImageFixture() {}

    public static void install(Object kernel) {
        var provider = new SignatureImageProvider() {
            public com.fasterxml.jackson.databind.JsonNode capture(Long actorId) {
                return cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree("{\"state\":\"CAPTURED\",\"snapshot\":{\"imageId\":\"1\",\"versionNo\":\"1\",\"fileId\":\"3\",\"fileUrl\":\"signed.png\",\"contentType\":\"image/png\",\"fileSize\":\"120\",\"imageStatus\":\"ACTIVE\",\"verifiedStatus\":\"VALID\",\"sha256\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}}");
            }
            public com.fasterxml.jackson.databind.JsonNode captureLocked(Long actorId) {
                return capture(actorId);
            }
        };
        ReflectionTestUtils.setField(kernel, "signatureImages", provider);
    }
}
