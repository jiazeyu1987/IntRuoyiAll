package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.SignatureImageProvider;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class DccSignatureImageProvider implements SignatureImageProvider {
    private final DccElectronicSignatureImageService images;

    public DccSignatureImageProvider(DccElectronicSignatureImageService images) {
        this.images = images;
    }

    @Override
    public JsonNode capture(Long actorId) {
        var image = images.requireSigningSnapshot(actorId);
        var evidence = metadata(image);
        images.markReferenced(image.getImageId());
        return evidence;
    }

    @Override
    public JsonNode captureLocked(Long actorId) {
        var image = images.requireActiveSnapshotLocked(actorId);
        var evidence = metadata(image);
        images.markReferencedLocked(actorId, image.getImageId());
        return evidence;
    }

    static JsonNode metadata(DccElectronicSignatureImageSnapshot image) {
        return JsonUtils.parseTree(JsonUtils.toJsonString(Map.of("state", "CAPTURED", "snapshot", Map.of(
                "imageId", image.getImageId().toString(), "versionNo", image.getVersionNo().toString(),
                "fileId", image.getFileId().toString(), "fileUrl", image.getFileUrl(), "sha256", image.getSha256(),
                "contentType", image.getContentType(), "fileSize", image.getFileSize().toString(),
                "imageStatus", image.getImageStatus(), "verifiedStatus", image.getVerifiedStatus()))));
    }
}
