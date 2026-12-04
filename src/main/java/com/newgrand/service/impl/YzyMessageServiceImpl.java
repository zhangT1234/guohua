package com.newgrand.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.newgrand.config.YzyProperties;
import com.newgrand.service.YzyMessageService;
import com.newgrand.utils.CacheInfo;
import com.newgrand.utils.CacheUtil;
import com.newgrand.utils.HttpUtils;
import com.newgrand.utils.YzyApiGatewaySignUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpResponse;
import org.apache.http.util.EntityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
public class YzyMessageServiceImpl implements YzyMessageService {

    private static final String YZY_ACCESS_TOKEN_CACHE_KEY = "yzy:access_token";
    private static final String GET_TOKEN_PATH = "/ebus/yzyapi/cgi-bin/gettoken";
    private static final String MESSAGE_SEND_PATH = "/ebus/yzyapi/cgi-bin/message/send";
    private static final String GET_USER_INFO_PATH = "/ebus/yzyapi/cgi-bin/user/getuserinfo";

    @Autowired
    private YzyProperties yzyProperties;

    @Override
    public boolean isConfigured() {
        return isTokenConfigured() && yzyProperties.getAgentid() != null;
    }

    @Override
    public boolean isTokenConfigured() {
        return StringUtils.isNotEmpty(yzyProperties.getGatewayBaseUrl())
                && StringUtils.isNotEmpty(yzyProperties.getCorpid())
                && StringUtils.isNotEmpty(yzyProperties.getCorpsecret());
    }

    @Override
    public String refreshAccessToken() throws Exception {
        if (!isTokenConfigured()) {
            throw new IllegalStateException("粤政易 corpid/corpsecret/gatewayBaseUrl 未配置完整");
        }
        Map<String, String> headers = createSignedHeaders();
        Map<String, String> querys = new HashMap<>();
        querys.put("corpid", yzyProperties.getCorpid());
        querys.put("corpsecret", yzyProperties.getCorpsecret());
        String gateway = trimBaseUrl(yzyProperties.getGatewayBaseUrl());
        log.info("粤政易 gettoken 请求 gateway={}, path={}, corpid={}, gatewayHeaders={}",
                gateway, GET_TOKEN_PATH, yzyProperties.getCorpid(), summarizeGatewayHeaders(headers));
        HttpResponse response = HttpUtils.doGet(gateway, GET_TOKEN_PATH, headers, querys);
        String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        log.info("粤政易 gettoken 响应: {}", body);
        JSONObject json = JSONObject.parseObject(body);
        if (json == null) {
            throw new IllegalStateException("gettoken 返回为空: " + body);
        }
        if (json.getIntValue("errcode") != 0) {
            throw new IllegalStateException("gettoken 失败: " + body);
        }
        String token = json.getString("access_token");
        int expiresIn = json.getIntValue("expires_in");
        if (expiresIn <= 0) {
            expiresIn = 7200;
        }
        CacheInfo cacheInfo = new CacheInfo();
        cacheInfo.setInfo(token);
        cacheInfo.setValidTime(System.currentTimeMillis() + (expiresIn - 300L) * 1000L);
        CacheUtil.put(YZY_ACCESS_TOKEN_CACHE_KEY, cacheInfo);
        log.info("粤政易 access_token 刷新成功, expires_in={}, access_token={}", expiresIn, token);
        return token;
    }

    private synchronized String getAccessToken() throws Exception {
        CacheInfo cached = CacheUtil.get(YZY_ACCESS_TOKEN_CACHE_KEY);
        if (cached != null && StringUtils.isNotEmpty(cached.getInfo())) {
            log.info("粤政易使用缓存 access_token={}", cached.getInfo());
            return cached.getInfo();
        }
        log.info("粤政易缓存无有效 access_token，开始刷新");
        return refreshAccessToken();
    }

    @Override
    public String sendTextCard(String touser, String title, String description, String url) throws Exception {
        if (StringUtils.isEmpty(touser)) {
            throw new IllegalArgumentException("touser 不能为空");
        }
        String accessToken = getAccessToken();
        log.info("粤政易 message/send 使用 access_token={}", accessToken);
        JSONObject textcard = new JSONObject();
        textcard.put("title", title);
        textcard.put("description", description);
        textcard.put("url", url);
        if (StringUtils.isNotEmpty(yzyProperties.getTextCardBtnTxt())) {
            textcard.put("btntxt", yzyProperties.getTextCardBtnTxt());
        }
        JSONObject body = new JSONObject();
        body.put("touser", touser);
        body.put("msgtype", "textcard");
        body.put("agentid", yzyProperties.getAgentid());
        body.put("textcard", textcard);

        Map<String, String> headers = createSignedHeaders();
        headers.put("Content-Type", "application/json;charset=UTF-8");
        Map<String, String> querys = new HashMap<>();
        querys.put("access_token", accessToken);
        String gateway = trimBaseUrl(yzyProperties.getGatewayBaseUrl());
        String bodyJson = body.toJSONString();
        log.info(
                "粤政易 message/send 完整入参 gateway={}, path={}, query=access_token={}, gatewayHeaders={}, body={}",
                gateway, MESSAGE_SEND_PATH, accessToken, summarizeGatewayHeaders(headers), bodyJson);

        HttpResponse response = HttpUtils.doPost(
                gateway,
                MESSAGE_SEND_PATH,
                "POST",
                headers,
                querys,
                bodyJson);
        String respBody = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        log.info("粤政易 message/send 响应: {}", respBody);
        JSONObject result = JSONObject.parseObject(respBody);
        if (result == null) {
            throw new IllegalStateException("message/send 返回为空: " + respBody);
        }
        int errcode = result.getIntValue("errcode");
        if (errcode == 42001 || errcode == 40014 || errcode == 40001) {
            log.warn("粤政易 access_token 可能失效, errcode={}, 重试一次", errcode);
            CacheUtil.remove(YZY_ACCESS_TOKEN_CACHE_KEY);
            return sendTextCard(touser, title, description, url);
        }
        if (errcode != 0) {
            throw new IllegalStateException("message/send 失败: " + respBody);
        }
        String jobid = result.getString("jobid");
        if (StringUtils.isNotEmpty(result.getString("invaliduser"))) {
            log.warn("粤政易 message/send 存在 invaliduser: {}", result.getString("invaliduser"));
        }
        log.info("粤政易文本卡片已提交, jobid={}, touser={}", jobid, touser);
        return jobid;
    }

    @Override
    public String getUserIdByCode(String code) throws Exception {
        if (StringUtils.isEmpty(code)) {
            throw new IllegalArgumentException("code 不能为空");
        }
        if (!isTokenConfigured()) {
            throw new IllegalStateException("粤政易 corpid/corpsecret/gatewayBaseUrl 未配置完整");
        }
        return doGetUserIdByCode(code, false);
    }

    private String doGetUserIdByCode(String code, boolean retried) throws Exception {
        String accessToken = getAccessToken();
        Map<String, String> headers = createSignedHeaders();
        Map<String, String> querys = new HashMap<>();
        querys.put("access_token", accessToken);
        querys.put("code", code);
        String gateway = trimBaseUrl(yzyProperties.getGatewayBaseUrl());
        log.info("粤政易 getuserinfo 请求 gateway={}, path={}, access_token={}, code={}, gatewayHeaders={}",
                gateway, GET_USER_INFO_PATH, accessToken, code, summarizeGatewayHeaders(headers));
        HttpResponse response = HttpUtils.doGet(gateway, GET_USER_INFO_PATH, headers, querys);
        String respBody = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        log.info("粤政易 getuserinfo 响应: {}", respBody);
        JSONObject result = JSONObject.parseObject(respBody);
        if (result == null) {
            throw new IllegalStateException("getuserinfo 返回为空: " + respBody);
        }
        int errcode = result.getIntValue("errcode");
        if ((errcode == 42001 || errcode == 40014 || errcode == 40001) && !retried) {
            log.warn("粤政易 getuserinfo access_token 可能失效, errcode={}, 重试一次", errcode);
            CacheUtil.remove(YZY_ACCESS_TOKEN_CACHE_KEY);
            return doGetUserIdByCode(code, true);
        }
        if (errcode != 0) {
            throw new IllegalStateException("getuserinfo 失败: " + respBody);
        }
        String userId = result.getString("UserId");
        if (StringUtils.isEmpty(userId)) {
            userId = result.getString("userid");
        }
        if (StringUtils.isEmpty(userId)) {
            throw new IllegalStateException("getuserinfo 未返回 UserId/userid: " + respBody);
        }
        log.info("粤政易 getuserinfo 解析 userid={}", userId);
        return userId;
    }

    private Map<String, String> createSignedHeaders() {
        Map<String, String> headers = new HashMap<>();
        if (isGatewaySignConfigured()) {
            YzyApiGatewaySignUtil.applySignHeaders(
                    headers, yzyProperties.getPaasId(), yzyProperties.getPaasToken());
        }
        return headers;
    }

    private boolean isGatewaySignConfigured() {
        return StringUtils.isNotEmpty(yzyProperties.getPaasId())
                && StringUtils.isNotEmpty(yzyProperties.getPaasToken());
    }

    private static Map<String, String> summarizeGatewayHeaders(Map<String, String> headers) {
        Map<String, String> summary = new HashMap<>();
        if (headers == null) {
            return summary;
        }
        if (headers.containsKey(YzyApiGatewaySignUtil.HEADER_PAASID)) {
            summary.put(YzyApiGatewaySignUtil.HEADER_PAASID, headers.get(YzyApiGatewaySignUtil.HEADER_PAASID));
            summary.put(YzyApiGatewaySignUtil.HEADER_TIMESTAMP, headers.get(YzyApiGatewaySignUtil.HEADER_TIMESTAMP));
            summary.put(YzyApiGatewaySignUtil.HEADER_NONCE, headers.get(YzyApiGatewaySignUtil.HEADER_NONCE));
            summary.put(YzyApiGatewaySignUtil.HEADER_SIGNATURE, headers.get(YzyApiGatewaySignUtil.HEADER_SIGNATURE));
        }
        return summary;
    }

    private static String trimBaseUrl(String baseUrl) {
        if (baseUrl == null) {
            return "";
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}