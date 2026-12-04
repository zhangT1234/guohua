package com.newgrand.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.newgrand.domain.model.Fg3User;
import com.newgrand.domain.model.LinzhiRybdD1;
import com.newgrand.mapper.Fg3UserMapper;
import com.newgrand.mapper.LinzhiRybdD1Mapper;
import com.newgrand.service.YzyMessageService;
import com.newgrand.service.YzyUserResolveService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class YzyUserResolveServiceImpl implements YzyUserResolveService {

    @Autowired
    private YzyMessageService yzyMessageService;

    @Autowired
    private LinzhiRybdD1Mapper linzhiRybdD1Mapper;

    @Autowired
    private Fg3UserMapper fg3UserMapper;

    @Override
    public String resolveUsernoByCode(String code) throws Exception {
        String yzyUserId = yzyMessageService.getUserIdByCode(code);
        log.info("根据 code 换取粤政易 userid={}", yzyUserId);

        LinzhiRybdD1 binding = linzhiRybdD1Mapper.selectOne(
                new QueryWrapper<LinzhiRybdD1>().eq("yzy", yzyUserId));
        if (binding == null || StringUtils.isEmpty(binding.getXm())) {
            throw new IllegalStateException("linzhi_rybd_d1 未找到绑定, yzy=" + yzyUserId);
        }
        String phid = binding.getXm();
        log.info("linzhi_rybd_d1 命中 xm(phid)={}, yzy={}", phid, yzyUserId);

        Fg3User user = fg3UserMapper.selectById(phid);
        if (user == null || StringUtils.isEmpty(user.getUserno())) {
            throw new IllegalStateException("fg3_user 未找到用户或 userno 为空, phid=" + phid);
        }
        log.info("fg3_user 解析 userno={}, phid={}", user.getUserno(), phid);
        return user.getUserno();
    }
}