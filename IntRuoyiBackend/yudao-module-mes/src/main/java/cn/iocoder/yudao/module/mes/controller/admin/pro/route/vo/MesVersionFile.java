package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 未提交对象表示继承，空编号明确移除。文件名只由服务器从原件记录取得。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MesVersionFile {
    private String fileId;
    private String name;
}
