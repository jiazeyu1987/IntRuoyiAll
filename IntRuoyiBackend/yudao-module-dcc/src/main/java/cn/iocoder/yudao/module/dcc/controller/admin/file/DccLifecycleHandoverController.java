package cn.iocoder.yudao.module.dcc.controller.admin.file;
import cn.iocoder.yudao.framework.common.pojo.*;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccLifecycleHandoverReqVO;
import cn.iocoder.yudao.module.dcc.service.file.DccLifecycleHandoverService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
@RestController @RequestMapping("/dcc/lifecycle-handover") @Validated
public class DccLifecycleHandoverController {
 @Resource private DccLifecycleHandoverService service;
 @GetMapping("/page")
 @PreAuthorize("@ss.hasPermission('system:user:update') and @ss.hasPermission('dcc:controlled-file:approve')")
 public CommonResult<PageResult<DccLifecycleHandoverService.Row>> page(@Valid PageParam page,@RequestParam Long assigneeUserId){return success(service.page(page,assigneeUserId));}
 @PutMapping
 @PreAuthorize("@ss.hasPermission('system:user:update') and @ss.hasPermission('dcc:controlled-file:approve')")
 public CommonResult<Boolean> handover(@Valid @RequestBody DccLifecycleHandoverReqVO request){service.handover(getLoginUserId(),request);return success(true);}
}
