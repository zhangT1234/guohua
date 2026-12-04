package com.newgrand.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 粤政易消息推送（3.1.1 gettoken + 3.1.6 textcard）
 */
@Data
@Component
@ConfigurationProperties(prefix = "yzy")
public class YzyProperties {

    /** 是否启用粤政易文本卡片推送 */
    private boolean enabled = false;

    /** API 网关地址，如 https://xtbg.digitalgd.com.cn，末尾不要 / */
    private String gatewayBaseUrl = "";

    /** 单位 ID，待对方提供 */
    private String corpid = "";

    /** 应用凭证密钥 corpsecret，待对方提供 */
    private String corpsecret = "";

    /** 单位应用 agentid */
    private Integer agentid;

    /** 文本卡片按钮文字，默认「办理」，不超过 4 个字 */
    private String textCardBtnTxt = "办理";

    /** 智能总线 API 网关调用方 PaaSID（x-tif-paasid） */
    private String paasId = "";

    /** 智能总线 API 网关 PaaSToken，用于 x-tif-signature */
    private String paasToken = "";
}