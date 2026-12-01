package cn.iocoder.yudao.module.mes.api.workstation;

import cn.iocoder.yudao.module.mes.dal.mysql.md.workstation.MesMdWorkstationMachineMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class MesWorkstationReferenceApiImpl implements MesWorkstationReferenceApi {
    @Resource
    private MesMdWorkstationMachineMapper workstationMachineMapper;

    @Override
    public boolean hasMachineryReference(Long machineryId) {
        return !workstationMachineMapper.selectListByMachineryIds(List.of(machineryId)).isEmpty();
    }
}
