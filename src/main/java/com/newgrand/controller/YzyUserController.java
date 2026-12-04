package com.newgrand.controller;

import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.newgrand.service.YzyUserResolveService;
import com.newgrand.utils.i8util.I8ResultUtil;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Api(tags = "粤政易用户与i8账号")
@RestController
@RequestMapping("/YzyUser")
public class YzyUserController {

    @Autowired
    private YzyUserResolveService yzyUserResolveService;

    @ApiOperation(value = "根据粤政易code解析i8用户编码", notes = "调用粤政易getuserinfo取userid，经linzhi_rybd_d1.yzy→xm(phid)查fg3_user.userno")
    @RequestMapping(value = "/getUsernoByCode", method = RequestMethod.GET)
    public Object getUsernoByCode(
            @ApiParam(value = "粤政易授权code", required = true) @RequestParam("code") String code) {
        if (StringUtils.isEmpty(code)) {
            return I8ResultUtil.error("code不能为空");
        }
        try {
            String userno = yzyUserResolveService.resolveUsernoByCode(code);
            Map<String, String> data = new HashMap<>();
            data.put("userno", userno);
            return I8ResultUtil.success("查询成功", data);
        } catch (Exception e) {
            log.error("根据code解析userno失败, code={}", code, e);
            return I8ResultUtil.error(e.getMessage());
        }
    }
}