package cn.iocoder.yudao.module.signature.api;

import com.fasterxml.jackson.databind.JsonNode;

/** Capture immutable metadata in the signing transaction. Never look up the current image on a later read. */
public interface SignatureImageProvider {
    JsonNode capture(Long actorId);
    JsonNode captureLocked(Long actorId);
}
