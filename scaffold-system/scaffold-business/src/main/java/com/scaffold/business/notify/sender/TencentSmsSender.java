package com.scaffold.business.notify.sender;

import com.scaffold.common.exception.BusinessException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * 腾讯云短信发送器：实现 TC3-HMAC-SHA256 签名，调用 SMS SendSms（API 3.0）。
 * 文档：https://cloud.tencent.com/document/api/382/55981
 */
public final class TencentSmsSender {
    private static final String HOST = "sms.tencentcloudapi.com";
    private static final String SERVICE = "sms";
    private static final String VERSION = "2021-01-11";
    private static final String REGION = "ap-guangzhou";

    private TencentSmsSender() {
    }

    public record SendResult(boolean ok, String message, String serialNo) {
    }

    public static SendResult send(String secretId, String secretKey, String sdkAppId, String phone,
            String signName, String templateId, List<String> templateParamSet) {
        if (secretId == null || secretId.isBlank() || secretKey == null || secretKey.isBlank() || sdkAppId == null || sdkAppId.isBlank()) {
            throw new BusinessException("腾讯云短信配置未完整，请在消息中心发送配置中填写 SecretId、SecretKey 与 SmsSdkAppId");
        }
        // 手机号要求 E.164：国内号码补 +86
        String e164 = phone.startsWith("+") ? phone : "+86" + phone;
        String body = "{\"PhoneNumberSet\":[\"" + e164 + "\"],\"SmsSdkAppId\":\"" + sdkAppId + "\",\"SignName\":\""
                + escape(signName) + "\",\"TemplateId\":\"" + templateId + "\",\"TemplateParamSet\":"
                + templateParamJson(templateParamSet) + "}";
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String timestamp = String.valueOf(now.toEpochSecond());
        String date = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        try {
            String canonicalRequest = "POST\n/\n\ncontent-type:application/json; charset=utf-8\nhost:" + HOST
                    + "\n\ncontent-type;host\n" + sha256Hex(body);
            String stringToSign = "TC3-HMAC-SHA256\n" + timestamp + "\n" + date + "/" + SERVICE + "/tc3_request\n"
                    + sha256Hex(canonicalRequest);
            byte[] secretDate = hmac(sha256Bytes("TC3" + secretKey), date.getBytes(StandardCharsets.UTF_8));
            byte[] secretService = hmac(secretDate, SERVICE.getBytes(StandardCharsets.UTF_8));
            byte[] secretSigning = hmac(secretService, "tc3_request".getBytes(StandardCharsets.UTF_8));
            String signature = HexFormat.of().formatHex(hmac(secretSigning, stringToSign.getBytes(StandardCharsets.UTF_8)));
            HttpResponse<String> response = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
                    .send(HttpRequest.newBuilder()
                            .uri(URI.create("https://" + HOST + "/"))
                            .header("Content-Type", "application/json; charset=utf-8")
                            .header("Host", HOST)
                            .header("X-TC-Action", "SendSms")
                            .header("X-TC-Version", VERSION)
                            .header("X-TC-Region", REGION)
                            .header("X-TC-Timestamp", timestamp)
                            .header("Authorization", "TC3-HMAC-SHA256 Credential=" + secretId + "/" + date + "/"
                                    + SERVICE + "/tc3_request, SignedHeaders=content-type;host, Signature=" + signature)
                            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                            .build(), HttpResponse.BodyHandlers.ofString());
            Map<String, Object> root = Json.readValue(response.body());
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) root.get("Response");
            if (data == null) return new SendResult(false, "腾讯云返回无 Response 节点：" + response.body(), null);
            Object error = data.get("Error");
            if (error != null) return new SendResult(false, "腾讯云返回错误：" + error, null);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> statusSet = (List<Map<String, Object>>) data.get("SendStatusSet");
            if (statusSet == null || statusSet.isEmpty()) return new SendResult(false, "腾讯云返回无 SendStatusSet", null);
            Map<String, Object> status = statusSet.get(0);
            boolean ok = "Ok".equalsIgnoreCase(String.valueOf(status.get("Status")));
            return new SendResult(ok, ok ? "发送成功" : "腾讯云返回 " + status.get("Code") + "：" + status.get("Message"),
                    String.valueOf(status.get("SerialNo")));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            return new SendResult(false, "腾讯云短信请求失败：" + ex.getMessage(), null);
        }
    }

    private static String templateParamJson(List<String> values) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) builder.append(',');
            builder.append('"').append(escape(values.get(i))).append('"');
        }
        return builder.append(']').toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static byte[] sha256Bytes(String text) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private static String sha256Hex(String text) {
        return HexFormat.of().formatHex(sha256Bytes(text));
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception ex) {
            throw new IllegalStateException("HmacSHA256 不可用", ex);
        }
    }
}
