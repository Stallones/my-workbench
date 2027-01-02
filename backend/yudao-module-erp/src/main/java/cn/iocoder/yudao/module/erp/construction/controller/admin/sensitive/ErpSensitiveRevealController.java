package cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo.SensitiveRevealReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo.SensitiveRevealRespVO;
import cn.iocoder.yudao.module.erp.construction.service.sensitive.ErpSensitiveRevealService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 敏感字段按需查看")
@RestController
@RequestMapping("/erp/sensitive")
@Validated
public class ErpSensitiveRevealController {

    @Resource
    private ErpSensitiveRevealService sensitiveRevealService;

    @PostMapping("/reveal")
    @Operation(summary = "按需查看单条敏感字段明文（内部校验模块权限并记录审计日志）")
    public CommonResult<SensitiveRevealRespVO> reveal(@Valid @RequestBody SensitiveRevealReqVO reqVO) {
        return success(new SensitiveRevealRespVO(sensitiveRevealService.reveal(reqVO)));
    }

}
