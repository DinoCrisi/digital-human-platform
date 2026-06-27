package com.lingying.digitalhuman.integration.volcengine.portable;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.BitSet;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * 火山 OpenAPI V4 签名（从 {@code ArkOpenApiV4Signer} 拷贝，便于整包迁移）。
 */
public final class PortableArkOpenApiV4Signer {

    private static final BitSet URLENCODER = new BitSet(256);
    private static final String HEX = "0123456789abcdef";
    private static final Charset UTF_8 = StandardCharsets.UTF_8;
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String SIGN_HEADER = "content-type;host;x-content-sha256;x-date";

    static {
        int i;
        for (i = 'a'; i <= 'z'; i++) {
            URLENCODER.set(i);
        }
        for (i = 'A'; i <= 'Z'; i++) {
            URLENCODER.set(i);
        }
        for (i = '0'; i <= '9'; i++) {
            URLENCODER.set(i);
        }
        URLENCODER.set('-');
        URLENCODER.set('_');
        URLENCODER.set('.');
        URLENCODER.set('~');
    }

    private PortableArkOpenApiV4Signer() {
    }

    public static SignedHeaders sign(String method,
                                     String host,
                                     String path,
                                     byte[] body,
                                     Map<String, String> queryMap,
                                     Date date,
                                     String ak,
                                     String sk,
                                     String region,
                                     String service) throws Exception {
        byte[] requestBody = body == null ? new byte[0] : body;
        String xContentSha256 = hashSHA256(requestBody);
        String xDate = formatXDate(date == null ? new Date() : date);
        String shortXDate = xDate.substring(0, 8);
        String contentType = "application/json";

        TreeMap<String, String> sortedQuery = new TreeMap<String, String>(queryMap);
        String canonicalQuery = buildCanonicalQuery(sortedQuery);

        String canonicalRequest = method + "\n" + path + "\n" + canonicalQuery + "\n"
                + "content-type:" + contentType + "\n"
                + "host:" + host + "\n"
                + "x-content-sha256:" + xContentSha256 + "\n"
                + "x-date:" + xDate + "\n"
                + "\n"
                + SIGN_HEADER + "\n"
                + xContentSha256;

        String hashedCanonicalRequest = hashSHA256(canonicalRequest.getBytes(UTF_8));
        String credentialScope = shortXDate + "/" + region + "/" + service + "/request";
        String stringToSign = "HMAC-SHA256\n" + xDate + "\n" + credentialScope + "\n" + hashedCanonicalRequest;
        byte[] signingKey = genSigningSecretKeyV4(sk, shortXDate, region, service);
        String signature = toHex(hmacSHA256(signingKey, stringToSign));

        String authorization = "HMAC-SHA256"
                + " Credential=" + ak + "/" + credentialScope
                + ", SignedHeaders=" + SIGN_HEADER
                + ", Signature=" + signature;

        SignedHeaders headers = new SignedHeaders();
        headers.authorization = authorization;
        headers.xDate = xDate;
        headers.xContentSha256 = xContentSha256;
        headers.contentType = contentType;
        headers.queryString = canonicalQuery;
        return headers;
    }

    private static String formatXDate(Date date) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'");
        sdf.setTimeZone(TimeZone.getTimeZone("GMT"));
        return sdf.format(date);
    }

    private static String buildCanonicalQuery(TreeMap<String, String> queryMap) {
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> entry : queryMap.entrySet()) {
            if (query.length() > 0) {
                query.append("&");
            }
            query.append(signStringEncoder(entry.getKey()))
                    .append("=")
                    .append(signStringEncoder(entry.getValue()));
        }
        return query.toString();
    }

    private static String signStringEncoder(String source) {
        if (source == null) {
            return "";
        }
        StringBuilder buf = new StringBuilder(source.length());
        ByteBuffer bb = UTF_8.encode(source);
        while (bb.hasRemaining()) {
            int b = bb.get() & 0xff;
            if (URLENCODER.get(b)) {
                buf.append((char) b);
            } else if (b == 32) {
                buf.append("%20");
            } else {
                buf.append('%');
                buf.append(Character.toUpperCase(HEX.charAt(b >> 4)));
                buf.append(Character.toUpperCase(HEX.charAt(b & 15)));
            }
        }
        return buf.toString();
    }

    private static String hashSHA256(byte[] content) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return toHex(md.digest(content));
    }

    private static byte[] hmacSHA256(byte[] key, String content) throws Exception {
        Mac mac = Mac.getInstance(HMAC_SHA256);
        mac.init(new SecretKeySpec(key, HMAC_SHA256));
        return mac.doFinal(content.getBytes(UTF_8));
    }

    private static byte[] genSigningSecretKeyV4(String secretKey, String date, String region, String service) throws Exception {
        byte[] kDate = hmacSHA256(secretKey.getBytes(UTF_8), date);
        byte[] kRegion = hmacSHA256(kDate, region);
        byte[] kService = hmacSHA256(kRegion, service);
        return hmacSHA256(kService, "request");
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(HEX.charAt((b >> 4) & 0x0f));
            sb.append(HEX.charAt(b & 0x0f));
        }
        return sb.toString();
    }

    public static class SignedHeaders {
        public String authorization;
        public String xDate;
        public String xContentSha256;
        public String contentType;
        public String queryString;
    }
}
