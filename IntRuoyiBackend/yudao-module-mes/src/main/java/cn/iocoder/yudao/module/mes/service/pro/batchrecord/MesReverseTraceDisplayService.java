package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.*;

/** Presentation only: names must never replace the IDs used by formal trace matching. */
@Service
public class MesReverseTraceDisplayService {
    @Resource private MesProcessPoolTeamEmployeeProfileMapper employeeMapper;
    @Resource private AdminUserApi userApi;

    public CatalogResponse describe(CatalogResponse response) {
        Map<String, String> names = new HashMap<>();
        for (CatalogItem item : response.getItems()) {
            String name;
            if (item.getCategory() == Category.PERSON) {
                String namespace = item.getEvidenceKey().split(":")[1];
                String key = namespace + ":" + item.getSavedValue();
                name = names.computeIfAbsent(key, ignored -> personName(namespace, item.getSavedValue()));
            } else if (item.getCategory() == Category.EQUIPMENT) {
                Map<String, String> context = item.getSourceContext();
                String field = item.getEvidenceKey().startsWith("EQUIPMENT:PRODUCTION:")
                        ? "deviceName" : "selectedEquipmentName";
                name = context == null ? null : context.get(field);
            } else {
                continue;
            }
            if (name == null || name.isBlank()) {
                throw new ServiceException(400, "反查条件的" + (item.getCategory() == Category.PERSON ? "人员姓名" : "设备名称")
                        + "缺失，请补全来源记录后重试");
            }
            item.setDisplayValue(name);
        }
        return response;
    }

    private String personName(String namespace, String value) {
        Long id = Long.valueOf(value);
        if (Objects.equals(namespace, "MES_EMPLOYEE_PROFILE")) {
            var employee = employeeMapper.selectById(id);
            return employee == null ? null : employee.getEmployeeName();
        }
        if (Objects.equals(namespace, "SYSTEM_USER")) {
            var user = userApi.getUser(id);
            return user == null ? null : user.getNickname();
        }
        throw new ServiceException(400, "反查人员身份类型无法识别");
    }
}
