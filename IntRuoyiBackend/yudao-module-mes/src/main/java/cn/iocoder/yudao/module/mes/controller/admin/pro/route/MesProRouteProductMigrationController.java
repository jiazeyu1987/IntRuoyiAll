package cn.iocoder.yudao.module.mes.controller.admin.pro.route;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationService.Preview;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationService.CorrectionLine;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProductMigrationService.CorrectionPreview;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/mes/pro/route-product/migration")
@RequiredArgsConstructor
@Validated
public class MesProRouteProductMigrationController {
    private static final String READ = "@ss.hasPermission('mes:pro-route:query') and @ss.hasPermission('mes:pro-route:version-query')";
    private static final String EDIT = READ + " and @ss.hasPermission('mes:pro-route:update') and @ss.hasPermission('mes:pro-route:version-create')";
    private final MesProRouteProductMigrationService service;

    public record Selection(@NotNull @Positive Long itemId, @NotNull @Positive Long sourceRouteId,
                            @NotNull @Positive Long targetRouteId, boolean futureOnly) {}
    public record Create(@NotNull @Valid Selection selection, @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String fingerprint,
                         @NotBlank @Size(max = 300) String reason) {}
    public record Correction(@NotNull @Positive Long sourceRouteId,
                             @NotEmpty @Size(max = 100) List<@NotNull @Valid CorrectionLine> lines, boolean futureOnly) {}
    public record CreateCorrection(@NotNull @Valid Correction selection,
                                   @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String fingerprint,
                                   @NotBlank @Size(max = 300) String reason) {}

    @PostMapping("/correction/preview")
    @PreAuthorize(EDIT)
    public CommonResult<CorrectionPreview> previewCorrection(@RequestBody @Valid Correction selection) {
        return success(service.previewCorrection(selection.sourceRouteId(), selection.lines(), selection.futureOnly()));
    }

    @PostMapping("/correction/create")
    @PreAuthorize(EDIT)
    public CommonResult<Long> createCorrection(@RequestBody @Valid CreateCorrection request) {
        var selection = request.selection();
        return success(service.createCorrection(selection.sourceRouteId(), selection.lines(), request.fingerprint(), request.reason(), selection.futureOnly()));
    }

    public record Entry(Long id, Long correctionId, Long itemId, String itemCode, String specification, String sourceLabel, String targetLabel,
                        Integer bomCount, String reason, String status, String decisionReason,
                        Long publishedSourceVersionId, Long publishedTargetVersionId, boolean futureOnly) {}

    @PostMapping("/preview")
    @PreAuthorize(EDIT)
    public CommonResult<Preview> preview(@RequestBody @Valid Selection selection) {
        return success(service.preview(selection.itemId(), selection.sourceRouteId(), selection.targetRouteId(), selection.futureOnly()));
    }

    @PostMapping("/create")
    @PreAuthorize(EDIT)
    public CommonResult<Long> create(@RequestBody @Valid Create request) {
        Selection selection = request.selection();
        return success(service.create(selection.itemId(), selection.sourceRouteId(), selection.targetRouteId(),
                request.fingerprint(), request.reason(), selection.futureOnly()));
    }

    @GetMapping("/list")
    @PreAuthorize(READ)
    public CommonResult<List<Entry>> list(@RequestParam @Positive Long routeId) {
        return success(service.history(routeId).stream().map(row -> new Entry(row.getId(), row.getCorrectionId(), row.getItemId(), row.getItemCode(),
                row.getSpecification(), row.getSourceLabel(), row.getTargetLabel(), row.getBomCount(), row.getReason(),
                row.getStatus(), row.getDecisionReason(), row.getPublishedSourceVersionId(), row.getPublishedTargetVersionId(), row.isFutureOnly())).toList());
    }

    @PostMapping("/submit")
    @PreAuthorize(EDIT + " and @ss.hasPermission('mes:pro-route:version-submit')")
    public CommonResult<String> submit(@RequestParam @Positive Long id) {
        return success(service.submit(id));
    }

    @PostMapping("/cancel")
    @PreAuthorize(READ + " and @ss.hasPermission('mes:pro-route:update') and @ss.hasPermission('mes:pro-route:version-cancel')")
    public CommonResult<Boolean> cancel(@RequestParam @Positive Long id) {
        service.cancel(id);
        return success(true);
    }
}
