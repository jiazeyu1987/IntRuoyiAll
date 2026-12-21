package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DccControlledFileIdentityUpdateReqVO {
    @NotBlank(message = "文件名不能为空")
    @Size(max = 256, message = "文件名不能超过256个字符")
    private String fileName;
    @NotBlank(message = "文件编号不能为空")
    @Size(max = 64, message = "文件编号不能超过64个字符")
    private String fileNumber;
    @NotBlank(message = "版本号不能为空")
    @Size(max = 64, message = "版本号不能超过64个字符")
    private String versionNo;
    @NotBlank(message = "缺少原文件名，请刷新列表")
    private String expectedFileName;
    @NotBlank(message = "缺少原文件编号，请刷新列表")
    private String expectedFileNumber;
    @NotBlank(message = "缺少原版本号，请刷新列表")
    private String expectedVersionNo;
}
