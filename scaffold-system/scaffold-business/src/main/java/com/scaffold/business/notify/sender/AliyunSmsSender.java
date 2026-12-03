package com.scaffold.business.notify.sender;

import com.scaffold.common.exception.BusinessException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * 阿里云短信发送器：实现 RPC 风格签名（HMAC-SHA1），调用 Dysmsapi SendSms。
 * 文档：https://help.aliyun.com/document_detail/101343.html
 */
public final class AliyunSmsSender {
    private static final String ENDPOINT = "https://dysmsapi.aliyuncs.com/";
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private AliyunSmsSender() {
    }

    /** 发送结果：ok 是否成功，message 平台返回码或错误说明。 */
    public record SendResult(boolean ok, String message, String bizId) {
    }

    public static SendResult send(String accessKeyId, String accessKeySecret, String phone,
            String signName, String templateCode, String templateParamJson) {
        if (accessKeyId == null || accessKeyId.isBlank() || accessKeySecret == null || accessKeySecret.isBlank()) {
            throw new BusinessException("阿里云短信密钥未配置，请在消息中心发送配置中填写");
        }
        TreeMap<String, String> params = new TreeMap<>();
        params.put("AccessKeyId", accessKeyId);
        params.put("Action", "SendSms");
        params.put("Format", "JSON");
        params.put("PhoneNumbers", phone);
        params.put("RegionId", "cn-hangzhou");
        params.put("SignName", signName);
        params.put("SignatureMethod", "HMAC-SHA1");
        params.put("SignatureNonce", UUID.randomUUID().toString());
        params.put("SignatureVersion", "1.0");
        params.put("TemplateCode", templateCode);
        params.put("TemplateParam", templateParamJson);
        params.put("Timestamp", ZonedDateTime.now(ZoneOffset.UTC).format(UTC));
        params.put("Version", "2017-05-25");
        try {
            String query = params.entrySet().stream()
                    .map(entry -> percentEncode(entry.getKey()) + "=" + percentEncode(entry.getValue()))
                    .reduce((a, b) -> a + "&" + b).orElse("");
            String stringToSign = "GET&" + percentEncode("/") + "&" + percentEncode(query);
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec((accessKeySecret + "&").getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String signature = Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
            HttpResponse<String> response = http().send(HttpRequest.newBuilder()
                    .uri(URI.create(ENDPOINT + "?Signature=" + percentEncode(signature) + "&" + query))
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            Map<String, Object> body = Json.readValue(response.body());
            String code = String.valueOf(body.get("Code"));
            boolean ok = "OK".equals(code);
            return new SendResult(ok, ok ? "发送成功" : "阿里云返回 " + code + "：" + body.get("Message"), String.valueOf(body.get("BizId")));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            return new SendResult(false, "阿里云短信请求失败：" + ex.getMessage(), null);
        }
    }

    private static HttpClient http() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /** RFC3986 百分号编码：加号转 %20，星号转 %2A，波浪号还原。 */
    private static String percentEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
    }
}
