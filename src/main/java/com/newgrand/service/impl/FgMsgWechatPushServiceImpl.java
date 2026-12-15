package com.newgrand.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.newgrand.domain.model.Fg3User;
import com.newgrand.domain.model.FgMsgInfo;
import com.newgrand.domain.model.FgMsgreciever;
import com.newgrand.domain.model.UserWechat;
import com.newgrand.mapper.Fg3UserMapper;
import com.newgrand.mapper.FgMsgInfoMapper;
import com.newgrand.mapper.FgMsgrecieverMapper;
import com.newgrand.mapper.UserWechatMapper;
import com.newgrand.service.FgMsgWechatPushService;
import com.newgrand.utils.i8util.StringHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Slf4j
public class FgMsgWechatPushServiceImpl implements FgMsgWechatPushService {

    /** 与待办推送共用模板 */
    private static final String TEMPLATE_ID = "8qei9c1-onqk4REhVIeATldDdRqE_KlRU_p2wbqgnJo";

    /** 报表预览类消息（需配置跳转链接） */
    private static final String REPORT_PREVIEW_RELATE_URL_PREFIX =
            "/sub/report/tableDesign/TableManager/preview";

    private static final DateTimeFormatter SEND_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Value("${i8.appurl}")
    private String i8App;

    @Value("${i8.databaseName}")
    private String i8DbName;

    @Autowired
    private FgMsgInfoMapper fgMsgInfoMapper;

    @Autowired
    private FgMsgrecieverMapper fgMsgrecieverMapper;

    @Autowired
    private Fg3UserMapper fg3UserMapper;

    @Autowired
    private UserWechatMapper userWechatMapper;

    @Autowired
    private WorkFlowService workFlowService;

    @Override
    public void pushWechatByMsgId(String msgId) {
        if (StringUtils.isEmpty(msgId)) {
            log.error("消息自由呼推送失败: msgId 为空");
            return;
        }
        Long phid;
        try {
            phid = Long.parseLong(msgId.trim());
        } catch (NumberFormatException e) {
            log.error("消息自由呼推送失败: msgId 非法, msgId={}", msgId);
            return;
        }
        FgMsgInfo fgMsgInfo = fgMsgInfoMapper.selectById(phid);
        if (fgMsgInfo == null) {
            log.error("消息自由呼推送失败: 未找到 fg_msginfo, phid={}", phid);
            return;
        }
        List<FgMsgreciever> receivers = fgMsgrecieverMapper.selectList(
                new QueryWrapper<FgMsgreciever>().eq("cno", phid));
        if (receivers == null || receivers.isEmpty()) {
            log.warn("消息自由呼无接收人, phid={}", phid);
            return;
        }

        boolean reportPreview = isReportPreviewMsg(fgMsgInfo.getRelateurl());
        String titleForWechat = truncate19(StringHelper.nullToEmpty(fgMsgInfo.getCname()));
        String senderName = truncate19(resolveSenderName(fgMsgInfo.getSender()));
        String sendTime = truncate19(formatSendTime(fgMsgInfo.getSendtime()));
        String reportId = reportPreview ? extractReportId(fgMsgInfo.getAppurl()) : null;
        String accountNo = i8DbName == null ? "" : i8DbName.replace("ng", "");

        log.info("消息自由呼开始推送微信, phid={}, receivers={}, reportPreview={}, reportId={}",
                phid, receivers.size(), reportPreview, reportId);

        for (FgMsgreciever row : receivers) {
            String receiverKey = StringHelper.nullToEmpty(row.getMsgreciever()).trim();
            if (receiverKey.isEmpty()) {
                continue;
            }
            String userno = resolveUserno(receiverKey);
            if (StringUtils.isEmpty(userno)) {
                log.info("消息自由呼无法解析 userno, phid={}, msgreciever={}", phid, receiverKey);
                continue;
            }
            UserWechat userWechat = userWechatMapper.selectOne(
                    new QueryWrapper<UserWechat>().eq("username", userno));
            if (userWechat == null || StringUtils.isEmpty(userWechat.getOpenid())) {
                log.info("消息自由呼未绑定 openid, phid={}, userno={}", phid, userno);
                continue;
            }
            JSONObject bodyJSON = new JSONObject();
            JSONObject dataJSON = new JSONObject();
            bodyJSON.put("touser", userWechat.getOpenid());
            bodyJSON.put("template_id", TEMPLATE_ID);
            dataJSON.put("thing15", JSONObject.parseObject("{\"value\":\"" + escapeJsonValue(titleForWechat) + "\",\"color\":\"#173177\"}"));
            dataJSON.put("thing23", JSONObject.parseObject("{\"value\":\"" + escapeJsonValue(senderName) + "\",\"color\":\"#173177\"}"));
            dataJSON.put("time32", JSONObject.parseObject("{\"value\":\"" + escapeJsonValue(sendTime) + "\",\"color\":\"#173177\"}"));
            bodyJSON.put("data", dataJSON);
            if (reportPreview && StringUtils.isNotEmpty(reportId)) {
                bodyJSON.put("url", buildReportDetailUrl(userno, accountNo, reportId));
            }
            String result = workFlowService.sendMsg(bodyJSON);
            log.info("消息自由呼微信推送结果, phid={}, userno={}, result={}", phid, userno, result);
        }
    }

    private boolean isReportPreviewMsg(String relateurl) {
        return StringUtils.isNotEmpty(relateurl)
                && relateurl.startsWith(REPORT_PREVIEW_RELATE_URL_PREFIX);
    }

    /**
     * sender 为 system 时显示为「监管平台自动推送」
     */
    private String resolveSenderName(String senderKey) {
        if ("system".equalsIgnoreCase(StringHelper.nullToEmpty(senderKey).trim())) {
            return "监管平台自动推送";
        }
        return resolveDisplayName(senderKey);
    }

    /**
     * 从 fg_msginfo.appurl JSON 中解析 reportId
     */
    private String extractReportId(String appurl) {
        if (StringUtils.isEmpty(appurl)) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(appurl);
            if (root == null) {
                return null;
            }
            JSONObject reportDetail = root.getJSONObject("reportDetail");
            if (reportDetail == null) {
                return null;
            }
            String reportId = reportDetail.getString("reportId");
            return StringUtils.isEmpty(reportId) ? null : reportId.trim();
        } catch (Exception e) {
            log.warn("解析 fg_msginfo.appurl 中的 reportId 失败, appurl={}", appurl, e);
            return null;
        }
    }

    /**
     * 报表详情 H5 跳转地址：
     * {i8.appurl}&userName={userno}&accountNo={accountNo}#/sub/platform_react/report/detail?reportId={reportId}
     */
    private String buildReportDetailUrl(String userno, String accountNo, String reportId) {
        return i8App + "&userName=" + userno
                + "&accountNo=" + accountNo
                + "#/sub/platform_react/report/detail?reportId=" + reportId;
    }

    private String formatSendTime(LocalDateTime sendtime) {
        if (sendtime == null) {
            return SEND_TIME_FORMAT.format(LocalDateTime.now());
        }
        return SEND_TIME_FORMAT.format(sendtime);
    }

    /**
     * 接收人/发送人字段可能是 phid 或 userno
     */
    private String resolveUserno(String key) {
        Fg3User user = fg3UserMapper.selectById(key);
        if (user != null && StringUtils.isNotEmpty(user.getUserno())) {
            return user.getUserno();
        }
        return key;
    }

    private String resolveDisplayName(String senderKey) {
        if (StringUtils.isEmpty(senderKey)) {
            return "";
        }
        Fg3User user = fg3UserMapper.selectById(senderKey.trim());
        if (user != null && StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername();
        }
        user = fg3UserMapper.selectOne(new QueryWrapper<Fg3User>().eq("userno", senderKey.trim()));
        if (user != null && StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername();
        }
        return senderKey;
    }

    private static String truncate19(String text) {
        if (text == null) {
            return "";
        }
        if (text.length() >= 19) {
            return text.substring(0, 19);
        }
        return text;
    }

    private static String escapeJsonValue(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}