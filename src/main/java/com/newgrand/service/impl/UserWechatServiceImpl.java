package com.newgrand.service.impl;

import cn.hutool.core.util.XmlUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.symmetric.AES;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.newgrand.domain.model.Fg3User;
import com.newgrand.domain.model.UserWechat;
import com.newgrand.domain.model.WechatLoginResult;
import com.newgrand.mapper.Fg3UserMapper;
import com.newgrand.mapper.UserWechatMapper;
import com.newgrand.service.UserWechatService;
import com.newgrand.utils.CacheInfo;
import com.newgrand.utils.CacheUtil;
import com.newgrand.utils.HttpUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.Header;
import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 用户 openid 绑定服务实现
 */
@Slf4j
@Service
public class UserWechatServiceImpl implements UserWechatService {

    private static final int QR_EXPIRE_SECONDS = 600;
    private static final int SCAN_BIND_EXPIRE_SECONDS = 60;
    private static final String QR_SCENE_CACHE_PREFIX = "wechat:qr:scene:";
    /** 扫码后 sceneStr -> openid 缓存前缀 */
    public static final String QR_SCAN_CACHE_PREFIX = "wechat:qr:scan:";
    private static final String QRSCENE_PREFIX = "qrscene_";
    private static final int SCENE_GENERATE_MAX_RETRY = 5;
    private static final int COOKIE_MAX_AGE = 604800;

    @Value("${wechat.token:yuanzang}")
    private String wechatToken;

    /** 登录相关接口根地址，如 https://gdyz.gd.gov.cn */
    @Value("${i8.loginUrl:}")
    private String loginUrl;

    @Value("${i8.database}")
    private String i8Database;

    /** 6系 supLogin AES 密钥 */
    private static final String SUP_LOGIN_AES_KEY = "d(3D0;Iad(3D0;Ia";

    /** H5 登录固定 Authorization */
    private static final String KERNEL_SESSION_AUTH =
            "ngTokenKey$NEWGRAND-WEB$1787918668$761f13a7-53b9-47e1-88c1-67bfa4472040$ja";

    private static final String APP_ATTRIBUTE = "i8&6.5";

    @Autowired
    private UserWechatMapper userWechatMapper;

    @Autowired
    private Fg3UserMapper fg3UserMapper;

    @Autowired
    private WorkFlowService workFlowService;

    @Override
    public UserWechat getByUsername(String username) {
        return userWechatMapper.selectOne(
                new QueryWrapper<UserWechat>().eq("username", username));
    }

    @Override
    public UserWechat getByOpenid(String openid) {
        return userWechatMapper.selectOne(
                new QueryWrapper<UserWechat>().eq("openid", openid));
    }

    @Override
    public UserWechat getByCode(String code) {
        if (StringUtils.isEmpty(code)) {
            return null;
        }
        String openid = workFlowService.getOpenid(code);
        if (StringUtils.isEmpty(openid)) {
            return null;
        }
        UserWechat userWechat = getByOpenid(openid);
        // 未绑定也返回 openid，便于前端继续走绑定流程
        if (userWechat == null) {
            return UserWechat.builder().openid(openid).build();
        }
        return userWechat;
    }

    @Override
    public Map<String, String> createTempQrCode() {
        String sceneStr = generateUniqueSceneStr();
        if (StringUtils.isEmpty(sceneStr)) {
            log.error("生成唯一 scene_str 失败");
            return null;
        }

        JSONObject scene = new JSONObject();
        scene.put("scene_str", sceneStr);
        JSONObject actionInfo = new JSONObject();
        actionInfo.put("scene", scene);
        JSONObject body = new JSONObject();
        body.put("expire_seconds", QR_EXPIRE_SECONDS);
        body.put("action_name", "QR_STR_SCENE");
        body.put("action_info", actionInfo);

        try {
            String ticket = createQrTicket(body, true);
            if (StringUtils.isEmpty(ticket)) {
                CacheUtil.remove(QR_SCENE_CACHE_PREFIX + sceneStr);
                return null;
            }

            CacheInfo cacheInfo = CacheUtil.get(QR_SCENE_CACHE_PREFIX + sceneStr);
            if (cacheInfo != null) {
                cacheInfo.setInfo(ticket);
                CacheUtil.put(QR_SCENE_CACHE_PREFIX + sceneStr, cacheInfo);
            }

            String qrUrl = "https://mp.weixin.qq.com/cgi-bin/showqrcode?ticket="
                    + URLEncoder.encode(ticket, StandardCharsets.UTF_8.name());
            Map<String, String> result = new HashMap<>();
            result.put("qrUrl", qrUrl);
            result.put("sceneStr", sceneStr);
            return result;
        } catch (Exception e) {
            CacheUtil.remove(QR_SCENE_CACHE_PREFIX + sceneStr);
            log.error("创建微信临时二维码失败", e);
            return null;
        }
    }

    /**
     * 生成32位唯一随机 scene_str，并预占本地缓存（有效期600秒）
     */
    private String generateUniqueSceneStr() {
        for (int i = 0; i < SCENE_GENERATE_MAX_RETRY; i++) {
            String sceneStr = UUID.randomUUID().toString().replace("-", "");
            CacheInfo cacheInfo = new CacheInfo();
            cacheInfo.setInfo("");
            cacheInfo.setValidTime(System.currentTimeMillis() + QR_EXPIRE_SECONDS * 1000L);
            if (CacheUtil.putIfAbsent(QR_SCENE_CACHE_PREFIX + sceneStr, cacheInfo)) {
                return sceneStr;
            }
        }
        return null;
    }

    @Override
    public boolean checkSignature(String signature, String timestamp, String nonce) {
        if (StringUtils.isEmpty(signature) || StringUtils.isEmpty(timestamp) || StringUtils.isEmpty(nonce)) {
            return false;
        }
        String[] arr = new String[]{wechatToken, timestamp, nonce};
        Arrays.sort(arr);
        String sha1 = SecureUtil.sha1(arr[0] + arr[1] + arr[2]);
        return signature.equals(sha1);
    }

    @Override
    public void handleEventPush(String xml) {
        if (StringUtils.isEmpty(xml)) {
            return;
        }
        Map<String, Object> msg;
        try {
            msg = XmlUtil.xmlToMap(xml);
        } catch (Exception e) {
            log.error("解析微信事件推送 XML 失败", e);
            return;
        }
        if (msg == null) {
            return;
        }
        String msgType = stringVal(msg.get("MsgType"));
        if (!"event".equalsIgnoreCase(msgType)) {
            return;
        }
        String event = stringVal(msg.get("Event"));
        String eventKey = stringVal(msg.get("EventKey"));
        String openid = stringVal(msg.get("FromUserName"));
        String sceneStr = resolveSceneStr(event, eventKey);
        if (StringUtils.isEmpty(sceneStr) || StringUtils.isEmpty(openid)) {
            return;
        }
        // 仅处理本系统生成的二维码场景值
        if (!CacheUtil.hasKey(QR_SCENE_CACHE_PREFIX + sceneStr)) {
            log.info("扫码场景值不在本地缓存中, sceneStr={}", sceneStr);
            return;
        }
        CacheInfo scanCache = new CacheInfo();
        scanCache.setInfo(openid);
        scanCache.setValidTime(System.currentTimeMillis() + SCAN_BIND_EXPIRE_SECONDS * 1000L);
        CacheUtil.put(QR_SCAN_CACHE_PREFIX + sceneStr, scanCache);
        log.info("扫码绑定缓存成功, sceneStr={}, openid={}, expire={}s",
                sceneStr, openid, SCAN_BIND_EXPIRE_SECONDS);
    }

    /**
     * SCAN: EventKey 即为 scene_str；
     * 未关注扫码关注: EventKey 为 qrscene_ + scene_str
     */
    private String resolveSceneStr(String event, String eventKey) {
        if (StringUtils.isEmpty(event) || StringUtils.isEmpty(eventKey)) {
            return null;
        }
        if ("SCAN".equalsIgnoreCase(event)) {
            return eventKey;
        }
        if ("subscribe".equalsIgnoreCase(event) && eventKey.startsWith(QRSCENE_PREFIX)) {
            return eventKey.substring(QRSCENE_PREFIX.length());
        }
        return null;
    }

    private String stringVal(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    @Override
    public WechatLoginResult loginBySceneStr(String sceneStr) {
        if (StringUtils.isEmpty(sceneStr)) {
            return null;
        }
        CacheInfo scanCache = CacheUtil.get(QR_SCAN_CACHE_PREFIX + sceneStr);
        if (scanCache == null || StringUtils.isEmpty(scanCache.getInfo())) {
            log.info("扫码缓存不存在或已过期, sceneStr={}", sceneStr);
            return null;
        }
        // 消费扫码缓存，避免前端轮询重复触发登录
        CacheUtil.remove(QR_SCAN_CACHE_PREFIX + sceneStr);
        CacheUtil.remove(QR_SCENE_CACHE_PREFIX + sceneStr);
        String openid = scanCache.getInfo();
        UserWechat userWechat = getByOpenid(openid);
        if (userWechat == null || StringUtils.isEmpty(userWechat.getUsername())) {
            log.info("未找到 openid 绑定用户, openid={}", openid);
            return null;
        }
        String loginId = userWechat.getUsername();
        try {
            Fg3User fg3User = fg3UserMapper.selectOne(
                    new QueryWrapper<Fg3User>().eq("userno", loginId));
            if (fg3User == null || StringUtils.isEmpty(fg3User.getPwd())) {
                log.error("未找到用户密码, loginId={}", loginId);
                return null;
            }
            return postKernelSession(loginId, fg3User.getPwd());
        } catch (Exception e) {
            log.error("微信扫码登录失败, sceneStr={}, loginId={}", sceneStr, loginId, e);
            return null;
        }
    }

    @Override
    public boolean mockSceneCache(String sceneStr, String openid) {
        if (StringUtils.isEmpty(sceneStr) || StringUtils.isEmpty(openid)) {
            return false;
        }
        CacheInfo sceneCache = new CacheInfo();
        sceneCache.setInfo("mock");
        sceneCache.setValidTime(System.currentTimeMillis() + QR_EXPIRE_SECONDS * 1000L);
        CacheUtil.put(QR_SCENE_CACHE_PREFIX + sceneStr, sceneCache);

        CacheInfo scanCache = new CacheInfo();
        scanCache.setInfo(openid);
        scanCache.setValidTime(System.currentTimeMillis() + SCAN_BIND_EXPIRE_SECONDS * 1000L);
        CacheUtil.put(QR_SCAN_CACHE_PREFIX + sceneStr, scanCache);
        log.info("测试写入扫码缓存成功, sceneStr={}, openid={}", sceneStr, openid);
        return true;
    }

    /**
     * 调用 6 系登录接口 /SUP/Login/supLogin。
     * body 为 AES 加密后的登录 JSON（密钥 d(3D0;Iad(3D0;Ia）。
     * 若返回 msg 中含 sessionID，说明账号已在别处登录，先踢人再重试登录。
     * 踢人需携带 supLogin 响应 Cookie 中的 KickOutUserOff（踢人凭证）。
     */
    private WechatLoginResult postKernelSession(String userId, String userPwd) throws Exception {
        String base = trimSlash(loginUrl);
        String encryptedBody = buildSupLoginBody(userId, userPwd);

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            WechatLoginResult result = doSupLogin(httpClient, base, encryptedBody);
            if (result == null || isLoginSuccess(result.getLoginData())) {
                return result;
            }
            JSONObject onlineInfo = parseOnlineUserFromMsg(result.getLoginData());
            if (onlineInfo == null || StringUtils.isEmpty(onlineInfo.getString("sessionID"))) {
                log.error("supLogin 登录失败: {}", result.getLoginData());
                return result;
            }
            String kickOutCookie = findCookieValue(result.getCookies(), "KickOutUserOff");
            log.info("检测到账号已在线，准备踢人后重登, userId={}, sessionID={}, hasKickOutUserOff={}",
                    onlineInfo.getString("userId"), onlineInfo.getString("sessionID"),
                    StringUtils.isNotEmpty(kickOutCookie));
            if (!killOnlineUser(httpClient, base, onlineInfo, kickOutCookie)) {
                log.error("KillOnlineUser 失败, onlineInfo={}", onlineInfo);
                return result;
            }
            // 踢人成功后重新加密（含新时间戳）再登录
            return doSupLogin(httpClient, base, buildSupLoginBody(userId, userPwd));
        }
    }

    private String buildSupLoginBody(String userId, String userPwd) {
        JSONObject loginPayload = new JSONObject();
        loginPayload.put("tm", System.currentTimeMillis());
        loginPayload.put("userId", userId);
        loginPayload.put("userPwd", userPwd);
        loginPayload.put("dataBase", i8Database);
        loginPayload.put("language", "zh-CN");
        String plainBody = loginPayload.toJSONString();
        AES aes = SecureUtil.aes(SUP_LOGIN_AES_KEY.getBytes(StandardCharsets.UTF_8));
        String encryptedBody = aes.encryptHex(plainBody);
        log.info("supLogin 加密前: {}", plainBody);
        log.info("supLogin 加密后: {}", encryptedBody);
        return encryptedBody;
    }

    private WechatLoginResult doSupLogin(CloseableHttpClient httpClient, String base, String encryptedBody)
            throws Exception {
        HttpPost httpPost = new HttpPost(base + "/SUP/Login/supLogin");
        applyLoginHeaders(httpPost, base);
        List<NameValuePair> form = new ArrayList<>();
        form.add(new BasicNameValuePair("body", encryptedBody));
        httpPost.setEntity(new UrlEncodedFormEntity(form, StandardCharsets.UTF_8));
        try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
            String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            JSONObject loginData = JSONObject.parseObject(body);
            if (loginData == null) {
                log.error("supLogin 返回为空, body={}", body);
                return null;
            }
            // 失败时也可能带回 KickOutUserOff，踢人接口需要该 Cookie
            List<WechatLoginResult.CookieItem> cookies = parseSetCookies(response.getHeaders("Set-Cookie"));
            return WechatLoginResult.builder()
                    .loginData(loginData)
                    .cookies(cookies)
                    .build();
        }
    }

    /**
     * 从 supLogin 失败响应的 msg 中解析在线会话信息。
     * msg 示例：{"message":"...","ipAddress":"...","sessionID":"...","userId":"...","uCode":"..."}
     */
    private JSONObject parseOnlineUserFromMsg(JSONObject loginData) {
        if (loginData == null) {
            return null;
        }
        String msg = loginData.getString("msg");
        if (StringUtils.isEmpty(msg)) {
            return null;
        }
        try {
            JSONObject onlineInfo = JSONObject.parseObject(msg);
            if (onlineInfo == null || StringUtils.isEmpty(onlineInfo.getString("sessionID"))) {
                return null;
            }
            return onlineInfo;
        } catch (Exception e) {
            log.warn("解析 supLogin msg 失败, msg={}", msg);
            return null;
        }
    }

    /**
     * 调用 /SUP/Login/KillOnlineUser 踢掉已在线用户。
     * 参数：ipAddress、sessionID、userId、account（取自 uCode）；
     * Cookie 须携带 supLogin 返回的 KickOutUserOff，否则会报「非法的踢人凭证」。
     */
    private boolean killOnlineUser(CloseableHttpClient httpClient, String base, JSONObject onlineInfo,
                                   String kickOutCookie) throws Exception {
        String ipAddress = onlineInfo.getString("ipAddress");
        String sessionID = onlineInfo.getString("sessionID");
        String killUserId = onlineInfo.getString("userId");
        String account = onlineInfo.getString("uCode");
        if (StringUtils.isEmpty(sessionID) || StringUtils.isEmpty(killUserId) || StringUtils.isEmpty(account)) {
            log.error("KillOnlineUser 参数不完整, onlineInfo={}", onlineInfo);
            return false;
        }
        if (StringUtils.isEmpty(kickOutCookie)) {
            log.error("KillOnlineUser 缺少 KickOutUserOff cookie, onlineInfo={}", onlineInfo);
            return false;
        }
        StringBuilder url = new StringBuilder(base).append("/SUP/Login/KillOnlineUser?")
                .append("ipAddress=").append(URLEncoder.encode(nullToEmpty(ipAddress), StandardCharsets.UTF_8.name()))
                .append("&sessionID=").append(URLEncoder.encode(sessionID, StandardCharsets.UTF_8.name()))
                .append("&userId=").append(URLEncoder.encode(killUserId, StandardCharsets.UTF_8.name()))
                .append("&account=").append(URLEncoder.encode(account, StandardCharsets.UTF_8.name()));
        HttpGet httpGet = new HttpGet(url.toString());
        applyLoginHeaders(httpGet, base);
        httpGet.setHeader("Cookie", "KickOutUserOff=" + kickOutCookie);
        try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
            String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            log.info("KillOnlineUser 响应: {}", body);
            JSONObject result = JSONObject.parseObject(body);
            if (result == null) {
                // 无 JSON 体时按 HTTP 状态判断
                int status = response.getStatusLine().getStatusCode();
                return status >= 200 && status < 300;
            }
            return isApiSuccess(result);
        }
    }

    private String findCookieValue(List<WechatLoginResult.CookieItem> cookies, String name) {
        if (cookies == null || StringUtils.isEmpty(name)) {
            return null;
        }
        for (WechatLoginResult.CookieItem cookie : cookies) {
            if (cookie != null && name.equalsIgnoreCase(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void applyLoginHeaders(HttpRequestBase request, String base) {
        request.setHeader("Accept", "*/*");
        request.setHeader("Authorization", KERNEL_SESSION_AUTH);
        request.setHeader("AppAttribute", APP_ATTRIBUTE);
        request.setHeader("Origin", base);
        request.setHeader("Referer", base + "/");
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private boolean isLoginSuccess(JSONObject loginData) {
        return isApiSuccess(loginData);
    }

    private boolean isApiSuccess(JSONObject data) {
        if (data == null) {
            return false;
        }
        if ("Success".equalsIgnoreCase(data.getString("status"))) {
            return true;
        }
        if (data.getBooleanValue("Success") || data.getBooleanValue("success")) {
            return true;
        }
        return "success".equalsIgnoreCase(data.getString("Status"));
    }

    private List<WechatLoginResult.CookieItem> parseSetCookies(Header[] setCookieHeaders) {
        List<WechatLoginResult.CookieItem> cookies = new ArrayList<>();
        if (setCookieHeaders == null) {
            return cookies;
        }
        for (Header header : setCookieHeaders) {
            String raw = header.getValue();
            if (StringUtils.isEmpty(raw)) {
                continue;
            }
            String[] parts = raw.split(";");
            if (parts.length == 0 || !parts[0].contains("=")) {
                continue;
            }
            String[] nv = parts[0].split("=", 2);
            String name = nv[0].trim();
            String value = nv.length > 1 ? nv[1].trim() : "";
            Integer maxAge = COOKIE_MAX_AGE;
            for (int i = 1; i < parts.length; i++) {
                String attr = parts[i].trim();
                if (attr.toLowerCase().startsWith("max-age=")) {
                    try {
                        maxAge = Integer.parseInt(attr.substring(8).trim());
                    } catch (NumberFormatException ignored) {
                        // keep default
                    }
                }
            }
            cookies.add(WechatLoginResult.CookieItem.builder()
                    .name(name)
                    .value(value)
                    .maxAge(maxAge)
                    .build());
        }
        return cookies;
    }

    private String trimSlash(String url) {
        if (url == null) {
            return "";
        }
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }

    private String createQrTicket(JSONObject body, boolean retryOnTokenInvalid) throws Exception {
        String accessToken = workFlowService.getToken();
        if (StringUtils.isEmpty(accessToken)) {
            log.error("微信创建二维码失败: access_token 为空，请检查公众号 appid/secret 及 IP 白名单");
            return null;
        }
        Map<String, String> headers = new HashMap<>();
        Map<String, String> querys = new HashMap<>();
        querys.put("access_token", accessToken);
        HttpResponse response = HttpUtils.doPost(WorkFlowService.WECHAT_HOST, "/cgi-bin/qrcode/create",
                "POST", headers, querys, body.toJSONString());
        String resultStr = EntityUtils.toString(response.getEntity(), "utf-8");
        JSONObject result = JSONObject.parseObject(resultStr);
        if (result == null) {
            return null;
        }
        if (result.containsKey("ticket")) {
            return result.getString("ticket");
        }
        int errcode = result.getIntValue("errcode");
        log.error("微信创建二维码失败: {}", resultStr);
        if (retryOnTokenInvalid && (errcode == 40001 || errcode == 42001)) {
            CacheUtil.remove(WorkFlowService.ACCESS_TOKEN_KEY);
            return createQrTicket(body, false);
        }
        return null;
    }

    @Override
    public UserWechat saveByOpenid(String openid, String username) {
        if (StringUtils.isEmpty(openid) || StringUtils.isEmpty(username)) {
            return null;
        }
        // 本地已有 openid 或 username 对应关系时先删除
        userWechatMapper.delete(new QueryWrapper<UserWechat>()
                .eq("openid", openid)
                .or()
                .eq("username", username));

        Date now = new Date();
        UserWechat entity = UserWechat.builder()
                .username(username)
                .openid(openid)
                .insertDt(now)
                .updateDt(now)
                .build();
        if (userWechatMapper.insert(entity) > 0) {
            return entity;
        }
        return null;
    }

    @Override
    public boolean bind(String username, String openid) {
        Date now = new Date();
        UserWechat exist = getByUsername(username);
        if (exist == null) {
            UserWechat entity = UserWechat.builder()
                    .username(username)
                    .openid(openid)
                    .insertDt(now)
                    .updateDt(now)
                    .build();
            return userWechatMapper.insert(entity) > 0;
        }
        exist.setOpenid(openid);
        exist.setUpdateDt(now);
        return userWechatMapper.updateById(exist) > 0;
    }

    @Override
    public boolean save(UserWechat userWechat) {
        if (userWechat.getInsertDt() == null) {
            userWechat.setInsertDt(new Date());
        }
        if (userWechat.getUpdateDt() == null) {
            userWechat.setUpdateDt(new Date());
        }
        return userWechatMapper.insert(userWechat) > 0;
    }

    @Override
    public boolean update(UserWechat userWechat) {
        userWechat.setUpdateDt(new Date());
        return userWechatMapper.updateById(userWechat) > 0;
    }
}
