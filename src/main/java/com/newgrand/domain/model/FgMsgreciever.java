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
 * i8 消息自由呼接收人表 fg_msgreciever
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("fg_msgreciever")
public class FgMsgreciever implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "phid", type = IdType.INPUT)
    private Long phid;

    private String ccode;

    private Long cno;

    private String msgtype;

    private String msgreciever;

    private String msgrecvtype;

    private String msgrecvmobile;

    private String cStatus;

    private LocalDateTime tempdeletetime;

    private String tempdeleteflag;

    private String type;

    private String iscopyer;

    private LocalDateTime readtime;

    private String userreply;

    private String holdflg;
}