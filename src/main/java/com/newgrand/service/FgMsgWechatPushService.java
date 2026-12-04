package com.newgrand.service;

/**
 * i8 消息自由呼推送微信服务号模板消息
 */
public interface FgMsgWechatPushService {

    /**
     * 根据消息主键 phid 查询消息与接收人并推送微信模板
     */
    void pushWechatByMsgId(String msgId);
}