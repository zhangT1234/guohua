package com.newgrand.service;

/**
 * 粤政易 code → i8 userno
 */
public interface YzyUserResolveService {

    /**
     * 根据粤政易 OAuth code 解析 i8 用户编码 userno
     */
    String resolveUsernoByCode(String code) throws Exception;
}