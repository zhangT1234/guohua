# 全局公共参数

**全局Header参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| Authorization | ngTokenKey$NEWGRAND-WEB$1783472828000$799230406000001$f27c9c80-d981-4883-958a-b4cf27282fd0$ja | string | 是 | - |
| AppAttribute | i8&6.5 | string | 是 | - |

**全局Query参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| 暂无参数 |

**全局Body参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| 暂无参数 |

**全局认证方式**

> 无需认证

# 状态码说明

| 状态码 | 中文描述 |
| --- | ---- |
| 暂无参数 |

# 6.5

> 创建人: 阿利墨德

> 更新人: 阿利墨德

> 创建时间: 2025-07-04 11:35:00

> 更新时间: 2025-07-04 11:35:00

```text
暂无描述
```

**目录Header参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| 暂无参数 |

**目录Query参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| 暂无参数 |

**目录Body参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| 暂无参数 |

**目录认证信息**

> 继承父级

**Query**

## 6系登录接口-supLogin

> 创建人: 阿利墨德

> 更新人: 阿利墨德

> 创建时间: 2026-10-27 09:19:00

> 更新时间: 2026-10-27 09:46:51

##### 作用

> 当前接口通过param参数传递加密后的登录信息，登录验证成功返回当前有效token信息，并反写当前请求cookie到响应中。

**body参数加密方式：aes加密
加密密文：d(3D0;Iad(3D0;Ia**

##### java加密方式

```java
基于第三方的hutool帮助类
//加密
AES aes = SecureUtil.aes(ENCRYPT_CODE.getBytes());
        HashMap<String, String> map = new HashMap<>();
        map.put("userNo", "xqm");
        String body = aes.encryptHex(NGJsonUtil.toJsonString(map));
//解密
   String ENCRYPT_CODE = "d(3D0;Iad(3D0;Ia";
   AES aes = SecureUtil.aes(ENCRYPT_CODE.getBytes());
   body = aes.decryptStr(body);
```

##### 待加密的字符串json原文

```json
{
"userCode":"用户登录账号",
"pwd":"密码",//密码原文或者数据库中存储的加密密文
"uCode":"帐套",//账套号
}
```

##### 案例

```json
{
"tm": 1793064410151,//当前时间戳,
"userId":"xqm",//账号
"userPwd":"123456",//密码
"dataBase":"0001", //账套不带NG
"language": "zh-CN", //多语言

}
```

**接口状态**

> 开发中

**接口URL**

> /SUP/Login/supLogin

**请求方式**

> GET

**Content-Type**

> form-data

**请求Body参数**

| 参数名 | 示例值 | 参数类型 | 是否必填 | 参数描述 |
| --- | --- | ---- | ---- | ---- |
| body | a862b3ca3b09a7baae685b56eb097c4dcfb92d1d3f0f5f5577cbea02ad57d5ff | string | 是 | - |

**认证方式**

> 继承父级

**响应示例**

* 成功(200)

```javascript
暂无数据
```

* 失败(404)

```javascript
暂无数据
```

**Query**
