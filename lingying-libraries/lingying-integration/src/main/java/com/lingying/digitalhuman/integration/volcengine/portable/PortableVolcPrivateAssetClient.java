package com.lingying.digitalhuman.integration.volcengine.portable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.http.VolcPooledHttpClient;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * 私域素材 CreateAsset / GetAsset / CreateAssetGroup（AK/SK + V4 签名）。
 */
final class PortableVolcPrivateAssetClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PortableRealPersonVideoConfig cfg;

    PortableVolcPrivateAssetClient(PortableRealPersonVideoConfig cfg) {
        this.cfg = cfg;
    }

    JsonNode createAsset(String groupId, String sourceUrl, String assetType, String projectName) throws Exception {
        Map<String, Object> payload = new HashMap<String, Object>();
        payload.put("GroupId", groupId);
        payload.put("URL", sourceUrl);
        payload.put("AssetType", assetType);
        String pn = normalizeProjectName(projectName);
        if (pn != null) {
            payload.put("ProjectName", pn);
        }
        return doArkCall("CreateAsset", payload);
    }

    JsonNode getAsset(String assetId, String projectName) throws Exception {
        Map<String, Object> payload = new HashMap<String, Object>();
        payload.put("Id", assetId);
        String pn = normalizeProjectName(projectName);
        if (pn != null) {
            payload.put("ProjectName", pn);
        }
        return doArkCall("GetAsset", payload);
    }

    JsonNode createAssetGroup(String groupName, String description, String projectName) throws Exception {
        Map<String, Object> payload = new HashMap<String, Object>();
        payload.put("Name", groupName);
        payload.put("Description", description);
        payload.put("GroupType", "AIGC");
        String pn = normalizeProjectName(projectName);
        if (pn != null) {
            payload.put("ProjectName", pn);
        }
        return doArkCall("CreateAssetGroup", payload);
    }

    private JsonNode doArkCall(String action, Map<String, Object> payload) throws Exception {
        String host = cfg.getPrivateAssetHost().trim();
        String path = normalizePath(cfg.getPrivateAssetPath());
        Map<String, String> queryMap = new HashMap<String, String>();
        queryMap.put("Action", action);
        queryMap.put("Version", "2024-01-01");
        byte[] body = MAPPER.writeValueAsBytes(payload);

        PortableArkOpenApiV4Signer.SignedHeaders signed = PortableArkOpenApiV4Signer.sign(
                "POST",
                host,
                path,
                body,
                queryMap,
                new Date(),
                cfg.getPrivateAssetAccessKey().trim(),
                cfg.getPrivateAssetSecretKey().trim(),
                cfg.getPrivateAssetRegion().trim(),
                cfg.getPrivateAssetService().trim());

        String requestUrl = cfg.getPrivateAssetSchema().trim() + "://" + host + path + "?" + signed.queryString;
        Map<String, String> headers = VolcPooledHttpClient.headers(
                "X-Date", signed.xDate,
                "X-Content-Sha256", signed.xContentSha256,
                "Content-Type", signed.contentType,
                "Authorization", signed.authorization);

        try {
            String responseBody = VolcPooledHttpClient.post(
                    requestUrl,
                    body,
                    headers,
                    cfg.getPrivateAssetConnectTimeoutMs(),
                    cfg.getPrivateAssetReadTimeoutMs());
            return MAPPER.readTree(responseBody);
        } catch (Exception e) {
            throw BusinessException.error("Ark " + action + " 失败: " + e.getMessage());
        }
    }

    static String readText(JsonNode root, String... keys) {
        JsonNode current = root;
        for (String key : keys) {
            if (current == null || current.isMissingNode()) {
                return null;
            }
            current = current.path(key);
        }
        if (current == null || current.isMissingNode() || current.isNull()) {
            return null;
        }
        String value = current.asText();
        return value == null ? null : value.trim();
    }

    private static String normalizePath(String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) {
            return "/";
        }
        String p = rawPath.trim();
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        return p;
    }

    private static String normalizeProjectName(String rawProjectName) {
        if (rawProjectName == null) {
            return null;
        }
        String value = rawProjectName.trim();
        if (value.isEmpty() || "default".equalsIgnoreCase(value)) {
            return null;
        }
        return value;
    }
}
