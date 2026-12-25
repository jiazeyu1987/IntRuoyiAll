package cn.iocoder.yudao.module.dcc.controller.admin.productcatalog;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateQueryService;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService.Edit;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogDirectoryService.Move;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dcc/product-catalog/directory")
@Validated
public class DccProductCatalogDirectoryController {

    private static final String MANAGE = DccRegistrationCertificateQueryService.DIRECTORY_READ
            + " and @ss.hasPermission('dcc:project-code:query')";
    private static final String EDIT = MANAGE + " and @ss.hasPermission('dcc:project-code:update')";
    private final DccProductCatalogDirectoryService directory;

    public DccProductCatalogDirectoryController(DccProductCatalogDirectoryService directory) {
        this.directory = directory;
    }

    @PostMapping
    @PreAuthorize(MANAGE + " and @ss.hasPermission('dcc:project-code:create')")
    public CommonResult<Long> create(@Valid @RequestBody Edit edit) {
        return success(directory.create(edit));
    }

    @PostMapping("/{id}/impact")
    @PreAuthorize(EDIT)
    public CommonResult<Move> impact(@Positive @PathVariable("id") long id, @Valid @RequestBody Edit edit) {
        return success(directory.preview(id, edit));
    }

    @PutMapping("/{id}")
    @PreAuthorize(EDIT)
    public CommonResult<Boolean> update(@Positive @PathVariable("id") long id, @Valid @RequestBody Edit edit) {
        directory.update(id, edit);
        return success(true);
    }

    @PutMapping("/{id}/order")
    @PreAuthorize(EDIT)
    public CommonResult<Boolean> order(@Positive @PathVariable("id") long id, @RequestParam("direction") int direction) {
        directory.reorder(id, direction);
        return success(true);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(MANAGE + " and @ss.hasPermission('dcc:project-code:delete')")
    public CommonResult<Boolean> delete(@Positive @PathVariable("id") long id) {
        directory.delete(id);
        return success(true);
    }
}
