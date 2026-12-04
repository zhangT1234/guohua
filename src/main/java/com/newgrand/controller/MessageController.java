package com.newgrand.controller;

import com.alibaba.fastjson.JSONObject;
import com.newgrand.service.FgMsgWechatPushService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.CompletableFuture;

/**
 * i8 消息自由呼二开回调（路由与 i8 seconddev.integration 约定一致）
 */
@RequestMapping("/SecondDev/api/Message")
@RestController
@Slf4j
public class MessageController {

    @Autowired
    private FgMsgWechatPushService fgMsgWechatPushService;

    @PostMapping(value = "/Add")
    void Add(@RequestBody JSONObject obj) {
        log.info("---------------------------------消息接口Add---------------------------------");
        log.info("obj:{}", obj);
        if (!obj.containsKey("id") || !obj.containsKey("sender")) {
            log.error("参数错误！！！");
            return;
        }
        String msgId = obj.getString("id");
        CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("消息自由呼 Add 延迟被中断, id={}", msgId);
                return;
            }
            fgMsgWechatPushService.pushWechatByMsgId(msgId);
        });
    }

    @PostMapping(value = "/Update")
    void Update(@RequestBody JSONObject obj) {
        log.info("---------------------------------消息接口Update---------------------------------");
        log.info("obj:{}", obj);
    }

    @PostMapping(value = "/Delete")
    void Delete(@RequestBody JSONObject obj) {
        log.info("---------------------------------消息接口Delete---------------------------------");
        log.info("obj:{}", obj);
    }
}