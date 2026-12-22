package cn.iocoder.yudao.module.dcc.controller.admin.file;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileIdentityUpdateReqVO;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileIdentityService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dcc/controlled-files")
@Validated
public class DccControlledFileIdentityController {
    @Resource
    private DccControlledFileIdentityService identityService;

    @PutMapping("/{id:\\d+}/identity")
    @Operation(summary = "文控修改文件名、文件编号和版本号")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<Boolean> updateIdentity(@PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFileIdentityUpdateReqVO request) {
        identityService.updateIdentity(getLoginUserId(), id, request);
        return success(true);
    }
}
