package com.newgrand.service;

import com.alibaba.fastjson.JSONObject;
import com.newgrand.config.YzyProperties;

/**
 * 粤政易应用消息（文本卡片）
 */
public interface YzyMessageService {

    /**
     * 发送文本卡片消息，成功返回 jobid
     */
    String sendTextCard(String touser, String title, String description, String url) throws Exception;

    /** 主动刷新 access_token（一般走缓存即可） */
    String refreshAccessToken() throws Exception;

    boolean isConfigured();

    /** 凭证与网关是否足以调用 gettoken（不依赖 agentid） */
    boolean isTokenConfigured();

    /**
     * 根据前端 OAuth code 调用粤政易 getuserinfo，返回粤政易用户 ID（userid）
     */
    String getUserIdByCode(String code) throws Exception;
}