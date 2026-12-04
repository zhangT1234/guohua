package com.newgrand.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.UUID;

/**
 * 智能总线 API 网关请求签名（见 API 网关开发者手册 1.1.3.5）
 */
public final class YzyApiGatewaySignUtil {

    public static final String HEADER_PAASID = "x-tif-paasid";
    public static final String HEADER_SIGNATURE = "x-tif-signature";
    public static final String HEADER_TIMESTAMP = "x-tif-timestamp";
    public static final String HEADER_NONCE = "x-tif-nonce";

    private YzyApiGatewaySignUtil() {
    }

    /**
     * 向请求头写入 x-tif-paasid / x-tif-timestamp / x-tif-nonce / x-tif-signature
     */
    public static void applySignHeaders(Map<String, String> headers, String paasId, String paasToken) {
        if (headers == null || isBlank(paasId) || isBlank(paasToken)) {
            return;
        }
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String signature = sign(timestamp, paasToken, nonce);
        headers.put(HEADER_PAASID, paasId.trim());
        headers.put(HEADER_TIMESTAMP, timestamp);
        headers.put(HEADER_NONCE, nonce);
        headers.put(HEADER_SIGNATURE, signature);
    }

    /**
     * signature = UPPER_HEX( SHA256( timestamp + PaaSToken + nonce + timestamp ) )
     */
    public static String sign(String timestamp, String paasToken, String nonce) {
        String signData = timestamp + paasToken + nonce + timestamp;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(signData.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02X", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}