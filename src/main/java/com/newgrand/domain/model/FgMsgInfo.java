package com.newgrand.domain.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * i8 消息自由呼主表 fg_msginfo
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("fg_msginfo")
public class FgMsgInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "phid", type = IdType.INPUT)
    private Long phid;

    private String ccode;

    private String cname;

    private String sender;

    private LocalDateTime sendtime;

    private String remarks;

    private String cStatus;

    private String msgtype;

    private String sendertype;

    private String linkurl;

    private String tempdeleteflag;

    private LocalDateTime tempdeletetime;

    private String msgguid;

    private String isnfc;

    private String relatename;

    private String relateurl;

    private String msgcontent;

    private String isemerg;

    private String appurl;

    private String bizmsgentryid;

    private Integer isDelaySend;

    private LocalDateTime delayTime;

    private String delayData;

    private String expandInfo;
}