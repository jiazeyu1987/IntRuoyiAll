package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionItemDetail;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.PqcResultValueValidator;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.*;

/** All setters affect detached batch projections, never signed source evidence. */
@Component
@RequiredArgsConstructor
public class MesReleasedPqcFields implements MesReleasedCorrectionFieldProvider {
    private final MesPqcProcessInspectionAggregateDetailMapper aggregates;
    private final MesPqcInspectionTaskMapper tasks;
    private final MesProProcessPoolEventMapper events;
    private final MesPqcItemEquipmentConfigService equipment;

    @Override
    public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        List<MesReleasedCorrectionField> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        List<MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionDetail> submissions=new ArrayList<>();
        if(view.getPqcSubmissions()!=null) submissions.addAll(view.getPqcSubmissions());
        if(view.getProcesses()!=null) for(var process:view.getProcesses()) if(process.getPqcSubmissions()!=null) submissions.addAll(process.getPqcSubmissions());
        {
            for (var submission : submissions) {
                if (submission.getProcessInspectionItems() == null || submission.getProcessInspectionItems().isEmpty()) continue;
                Map<Long,List<MesPqcProcessInspectionAggregateDetailDO>> byTask = new LinkedHashMap<>();
                for (var item : submission.getProcessInspectionItems()) {
                    Long id = item.getAggregateDetailId();
                    if (id == null || !seen.add(id)) throw fail("检验样本缺少唯一标识或重复");
                    var source = aggregates.selectById(id);
                    if (source == null || !Objects.equals(source.getSampleNo(),item.getSampleNo()) || !Objects.equals(source.getItemCode(),item.getItemCode())
                            || submission.getPqcTaskIds()==null || !submission.getPqcTaskIds().contains(source.getPqcTaskId())) throw fail("检验样本来源不一致");
                    item.setPqcTaskId(source.getPqcTaskId()).setSubmittedEventId(source.getEventId())
                            .setSelectedEquipmentId(source.getSelectedEquipmentId()).setSelectedEquipmentCode(source.getSelectedEquipmentCode());
                    byTask.computeIfAbsent(source.getPqcTaskId(), k -> new ArrayList<>()).add(source);
                }
                Map<Long,Integer> quantities = new HashMap<>();
                Map<Long,Integer> losses = new HashMap<>();
                for (var entry : byTask.entrySet()) {
                    Long taskId=entry.getKey(); var task=tasks.selectById(taskId);
                    if(task==null) throw fail("检验任务不存在");
                    var event=events.selectById(task.getSubmittedEventId());
                    if(event==null) throw fail("原检验提交不存在");
                    var payload=JsonUtils.parseObject(event.getRawPayload(),Map.class);
                    int loss=integer(payload.get("scrapQuantity"));
                    Map<String,List<MesPqcProcessInspectionAggregateDetailDO>> originals=new TreeMap<>();
                    for(var row:entry.getValue()) originals.computeIfAbsent(row.getItemCode(),k->new ArrayList<>()).add(row);
                    Map<String,List<String>> values=new TreeMap<>();
                    for(var item:originals.entrySet()) {
                        item.getValue().sort(Comparator.comparing(MesPqcProcessInspectionAggregateDetailDO::getSampleNo));
                        var numbers=item.getValue().stream().map(MesPqcProcessInspectionAggregateDetailDO::getSampleNo).toList();
                        if(!MesPqcInspectionItemPlan.completeSamples(task,item.getKey(),numbers)) throw fail("原始检验样本不符合冻结抽样规则");
                        values.put(item.getKey(),item.getValue().stream().map(MesPqcProcessInspectionAggregateDetailDO::getMeasuredValue).toList());
                    }
                    quantities.put(taskId,values.values().stream().mapToInt(List::size).max().orElseThrow()); losses.put(taskId,loss);
                    Map<String,Object> original=new LinkedHashMap<>(); original.put("items",values); original.put("scrapQuantity",loss);
                    var options=originals.entrySet().stream().map(e -> new MesReleasedCorrectionField.Option(e.getKey(),e.getValue().get(0).getItemName())).toList();
                    String group="检验 / "+task.getInspectionType()+" / 第"+task.getRoundNo()+"轮 / 任务"+taskId;
                    java.util.function.Function<Object,Checked> check=value -> {
                        var checked=check(value,task,originals);
                        if(view.getWorkOrderQuantity()==null || BigDecimal.valueOf(checked.quantity()).compareTo(view.getWorkOrderQuantity())>0) throw fail("检验数量不能超过原订单数量");
                        return checked;
                    };
                    result.add(new MesReleasedCorrectionField(identity(batchId,taskId,"samples"),group,"逐支检验值、实际检验数量及损耗","pqc_samples",original,options,null,true,
                            "检验更正须复核：超限、不合格、检验数量或损耗变化均须重新评估放行影响",v -> check.apply(v),v -> {
                        var checked=check.apply(v);
                        Map<String,PqcSubmissionItemDetail> devices=new HashMap<>();
                        submission.getProcessInspectionItems().stream().filter(i -> Objects.equals(i.getPqcTaskId(),taskId)).forEach(i -> devices.putIfAbsent(i.getItemCode(),i));
                        List<PqcSubmissionItemDetail> current=new ArrayList<>(submission.getProcessInspectionItems());
                        current.removeIf(i -> Objects.equals(i.getPqcTaskId(),taskId));
                        for(var item:checked.items.entrySet()) {
                            var template=originals.get(item.getKey()).get(0);
                            for(int n=0;n<item.getValue().size();n++) {
                                var val=item.getValue().get(n);
                                current.add(new PqcSubmissionItemDetail().setPqcTaskId(taskId).setSubmittedEventId(task.getSubmittedEventId())
                                        .setSampleNo(n+1).setItemCode(template.getItemCode()).setItemName(template.getItemName())
                                        .setInspectionMethod(template.getInspectionMethod()).setStandardText(template.getStandardText())
                                        .setSelectedEquipmentId(devices.get(item.getKey()).getSelectedEquipmentId()).setSelectedEquipmentCode(devices.get(item.getKey()).getSelectedEquipmentCode())
                                        .setSelectedEquipmentName(devices.get(item.getKey()).getSelectedEquipmentName()).setSelectedEquipmentNumber(devices.get(item.getKey()).getSelectedEquipmentNumber())
                                        .setMeasuredValue(val.normalizedValue()).setItemResult(val.normalizedValue()).setJudgement(val.judgement()));
                            }
                        }
                        submission.setProcessInspectionItems(current);
                        quantities.put(taskId,checked.quantity); losses.put(taskId,checked.loss);
                        submission.setActualInspectionQuantity(quantities.values().stream().mapToInt(Integer::intValue).max().orElseThrow());
                        submission.setScrapQuantity(losses.values().stream().mapToInt(Integer::intValue).sum());
                    }));
                    // Equipment is attached to a QA item, and therefore applies to every sample of that item.
                    var configured=equipment.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(task.getDccProjectCodeId(),task.getRegulationVersionId(),originals.keySet());
                    for(var item:originals.entrySet()) {
                        String code=item.getKey(); var template=item.getValue().get(0);
                        var allowed=configured.getOrDefault(code,List.of());
                        var choices=allowed.stream().map(e -> new MesReleasedCorrectionField.Option(equipmentSnapshot(e.equipmentId(),e.equipmentCode(),e.equipmentName(),e.equipmentNumber()),e.equipmentName()+" / "+e.equipmentNumber())).toList();
                        if(template.getSelectedEquipmentId()!=null) result.add(new MesReleasedCorrectionField(identity(batchId,taskId,"equipment:"+code),group,template.getItemName()+" / 实际检验设备","select",equipmentSnapshot(template.getSelectedEquipmentId(),template.getSelectedEquipmentCode(),template.getSelectedEquipmentName(),template.getSelectedEquipmentNumber()),choices,null,true,"设备更正须核对检验有效性",
                                v -> { if(allowed.stream().noneMatch(e -> Objects.equals(equipmentSnapshot(e.equipmentId(),e.equipmentCode(),e.equipmentName(),e.equipmentNumber()),v))) throw fail("必须选择原任务规程配置的检验设备"); },
                                v -> {
                                    var selected=readEquipmentSnapshot(v);
                                    submission.getProcessInspectionItems().stream().filter(i -> Objects.equals(i.getPqcTaskId(),taskId)&&Objects.equals(i.getItemCode(),code)).forEach(i -> applyEquipment(i,selected)); }));
                        else if(template.getSelectedEquipmentNumber()!=null && !template.getSelectedEquipmentNumber().isBlank()) result.add(new MesReleasedCorrectionField(identity(batchId,taskId,"equipmentNumber:"+code),group,template.getItemName()+" / 手填设备编号","text",template.getSelectedEquipmentNumber(),List.of(),null,true,"设备编号更正须核对检验有效性",
                                v -> { if(!(v instanceof String s)||s.isBlank()||s.length()>128) throw fail("设备编号须为1至128字文字"); },
                                v -> submission.getProcessInspectionItems().stream().filter(i -> Objects.equals(i.getPqcTaskId(),taskId)&&Objects.equals(i.getItemCode(),code)).forEach(i -> i.setSelectedEquipmentNumber((String)v))));
                    }
                }
            }
        }
        return result;
    }
    static String equipmentSnapshot(Long id,String code,String name,String number) { return JsonUtils.toJsonString(Arrays.asList(id,code,name,number)); }
    static MesPqcItemEquipmentOption readEquipmentSnapshot(Object value) {
        if(!(value instanceof String text)) throw fail("设备更正快照无效");
        var snapshot=JsonUtils.parseObject(text,List.class);
        if(snapshot==null || snapshot.size()!=4 || snapshot.get(0)==null || !(snapshot.get(2) instanceof String) || !(snapshot.get(3) instanceof String)) throw fail("设备更正快照不完整");
        Long id;
        try { id=new BigDecimal(snapshot.get(0).toString()).longValueExact(); }
        catch(NumberFormatException|ArithmeticException ex) { throw fail("设备快照标识无效"); }
        return new MesPqcItemEquipmentOption(null,id,(String)snapshot.get(1),(String)snapshot.get(2),(String)snapshot.get(3),null,null);
    }
    static void applyEquipment(PqcSubmissionItemDetail row,MesPqcItemEquipmentOption selected) {
        row.setSelectedEquipmentId(selected.equipmentId()).setSelectedEquipmentCode(selected.equipmentCode())
                .setSelectedEquipmentName(selected.equipmentName()).setSelectedEquipmentNumber(selected.equipmentNumber());
    }
    record Checked(Map<String,List<PqcResultValueValidator.ValidatedValue>> items,int quantity,int loss) {}
    static Checked check(Object value,cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO task,Map<String,List<MesPqcProcessInspectionAggregateDetailDO>> originals) {
        if(!(value instanceof Map<?,?> map)||!(map.get("items") instanceof Map<?,?> items)||!items.keySet().equals(originals.keySet())) throw fail("检验项目必须与原任务完全一致");
        Map<String,List<PqcResultValueValidator.ValidatedValue>> checked=new TreeMap<>(); Map<String,Integer> quantities=new HashMap<>();
        for(var entry:originals.entrySet()) {
            if(!(items.get(entry.getKey()) instanceof List<?> samples)||samples.isEmpty()) throw fail("必须填写每支样品的检验值");
            // The order quantity is the immutable upper bound in the frozen sampling evidence for patrol tasks.
            var evidence=MesPqcInspectionItemPlan.requireSampling(task).get(entry.getKey());
            if(evidence!=null && samples.size()>evidence.totalQuantity()) throw fail("检验样本数量不能超过原抽样批量");
            var template=entry.getValue().get(0); List<PqcResultValueValidator.ValidatedValue> rows=new ArrayList<>();
            for(Object sample:samples) {
                if(!(sample instanceof String)&&!(sample instanceof Number)) throw fail("检验值须为文字或数值");
                try { rows.add(PqcResultValueValidator.validate(template.getResultType(),sample.toString(),template.getStandardLowerLimit(),template.getStandardUpperLimit(),template.getStandardPrecision())); }
                catch(IllegalArgumentException ex) { throw fail("检验值不符合原标准："+ex.getMessage()); }
            }
            checked.put(entry.getKey(),rows); quantities.put(entry.getKey(),rows.size());
        }
        int quantity=quantities.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
        if(!MesPqcInspectionItemPlan.matchesActualQuantities(task,quantities,quantity)) throw fail("实际检验数量不能少于原冻结抽样标准");
        int loss=integer(map.get("scrapQuantity")); if(loss>quantity) throw fail("检验损耗不能超过实际检验数量");
        return new Checked(checked,quantity,loss);
    }
    static int integer(Object value) {
        try { int n=new BigDecimal(String.valueOf(value)).intValueExact(); if(n<0) throw fail("数量不能为负数"); return n; }
        catch(NumberFormatException|ArithmeticException ex) { throw fail("数量必须为非负整数"); }
    }
    private static ServiceException fail(String message) { return new ServiceException(400,message); }
    private static String identity(Long batch,Long task,String field) { return JsonUtils.toJsonString(Arrays.asList("PQC_TASK",batch,task,field)); }
}
