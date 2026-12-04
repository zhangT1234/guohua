package com.newgrand.domain.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 林芝人员绑定：xm 为 i8 操作员主键，yzy 为粤政易用户 ID
 */
@Data
@TableName("linzhi_rybd_d1")
public class LinzhiRybdD1 implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 操作员主键(i8侧) */
    @TableField("xm")
    private String xm;

    @TableField("sjhm")
    private String sjhm;

    /** 粤政易用户 ID，对应 message/send 的 touser */
    @TableField("yzy")
    private String yzy;

    @TableField("bm")
    private String bm;
}