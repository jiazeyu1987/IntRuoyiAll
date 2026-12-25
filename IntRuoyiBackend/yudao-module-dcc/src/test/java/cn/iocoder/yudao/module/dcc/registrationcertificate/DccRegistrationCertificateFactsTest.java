package cn.iocoder.yudao.module.dcc.registrationcertificate;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class DccRegistrationCertificateFactsTest {
 @Test void filingOnlyUsesDomesticAliasesAndRejectsHiddenFactsOrMissingValues() {
  var facts=new DccRegistrationCertificateFacts();
  facts.setCertificateType("DOMESTIC");
  facts.setOwnProduct(false);
  facts.setClassification("第一类");
  assertThrows(ServiceException.class, facts::validateCreation);
  facts.setCertificateNo("  " + "备".repeat(128) + "  ");
  assertThrows(ServiceException.class, facts::validateCreation);
  facts.setApprovalDate(LocalDate.of(2026, 1, 1));
  assertDoesNotThrow(facts::validateCreation);
  assertEquals("备".repeat(128),facts.getCertificateNo());
  facts.setCertificateNo("备".repeat(129));
  assertThrows(ServiceException.class, facts::validateCreation);
  facts.setCertificateNo("备-001");
  facts.setExpiryDate(LocalDate.of(2020, 1, 1));
  assertThrows(ServiceException.class, facts::validateCreation);
  for (String classification : List.of("第一类", "一类", "I类", "Ⅰ类", "I", "Ⅰ", "i 类")) {
   facts.setClassification(classification);
   assertTrue(facts.isFiling());
   assertFalse(facts.isExpired(LocalDate.of(2026, 1, 1)));
  }
  for (String classification : List.of("第三类", "II类", "3112", "Class I")) {
   facts.setClassification(classification);
   assertFalse(facts.isFiling());
  }
  for (String type : List.of("FDA", "CE")) {
   facts.setCertificateType(type);
   facts.setClassification("I");
   assertFalse(facts.isFiling());
  }
 }

 @Test void classificationMustMatchTheSelectedTypeEvenWhenNamesOverlap() {
  var options = java.util.Map.of(
    "DOMESTIC", List.of("第一类", "第二类", "第三类"),
    "CE", List.of("Class I", "Class Is", "Class Im", "Class Ir", "Class IIa", "Class IIb", "Class III"),
    "FDA", List.of("Class I", "Class II", "Class III"));
  var values = new java.util.HashSet<>(List.of("II", "二类", "Class IIc", "自定义", "Class i"));
  options.values().forEach(values::addAll);
  options.forEach((type, allowed) -> {
   var facts = base(type);
   facts.setCertificateStatus(null);
   if (!"FDA".equals(type)) facts.setExpiryDate(LocalDate.of(2030,1,1));
   if ("CE".equals(type)) facts.setApprovalDate(LocalDate.of(2026,1,1));
   if ("DOMESTIC".equals(type)) {
    facts.setCertificateNo("CN-1");
    facts.setFirstObtainedDate(LocalDate.of(2025,1,1));
    facts.setEffectiveDate(LocalDate.of(2026,1,1));
   }
   for (String value : values) {
    if ("DOMESTIC".equals(type)) {
     boolean filing = "第一类".equals(value);
     facts.setApprovalDate(LocalDate.of(2026,1,1));
     facts.setFirstObtainedDate(filing ? null : LocalDate.of(2025,1,1));
     facts.setEffectiveDate(filing ? null : LocalDate.of(2026,1,1));
     facts.setExpiryDate(filing ? null : LocalDate.of(2030,1,1));
    }
    facts.setClassification(value);
    if ("CE".equals(type)) ceCreationFields(facts);
    if (allowed.contains(value)) assertDoesNotThrow(facts::validateCreation);
    else assertThrows(ServiceException.class, facts::validateCreation, type + " " + value);
   }
  });
 }

 @Test void traditional510kRequiresNumberForUploadAndReplacementWhileExemptDoesNot(){
  var f=base("FDA");f.setSubmissionType("TRADITIONAL_510K");f.setCustomerHeld(true);f.setCustomerTradeName("客户甲");f.setCertificateHolder("Customer A");
  f.setApprovalLetterStatus("VALID");f.setFactoryRegistrationStatus("ACTIVE");
  for(String number:new String[]{null,"","   "}){f.setKpNumber(number);
   assertEquals("请填写K/P号",assertThrows(ServiceException.class,f::validate).getMessage());
   assertEquals("请填写K/P号",assertThrows(ServiceException.class,f::validateCreation).getMessage());}
  f.setKpNumber("K001");assertDoesNotThrow(f::validateCreation);
  f.setSubmissionType("EXEMPT");f.setKpNumber(null);assertDoesNotThrow(f::validateCreation);
 }
 @Test void creationRejectsRemovedFieldsWithoutChangingChangeValidation() {
  var ce=base("CE");ce.setCertificateStatus(null);ce.setExpiryDate(LocalDate.of(2030,1,1));
  assertEquals("CE注册证必须填写批准日期",assertThrows(ServiceException.class,ce::validateCreation).getMessage());
  ce.setApprovalDate(LocalDate.of(2027,1,1));ceCreationFields(ce);
  assertDoesNotThrow(ce::validateCreation);assertNull(ce.getFirstObtainedDate());assertEquals(ce.getApprovalDate(),ce.getEffectiveDate());
  ce.setFirstObtainedDate(LocalDate.of(2025,1,1));assertDoesNotThrow(ce::validateCreation);assertEquals(LocalDate.of(2025,1,1),ce.getFirstObtainedDate());assertEquals(ce.getApprovalDate(),ce.getEffectiveDate());
  ce.setFirstObtainedDate(ce.getApprovalDate().plusDays(1));assertThrows(ServiceException.class,ce::validateCreation);ce.setFirstObtainedDate(null);
  ce.setProductCode("CE-LEGACY");assertThrows(ServiceException.class,ce::validateCreation);ce.setProductCode(null);
  ce.setModelSpecifications(List.of("A"));assertThrows(ServiceException.class,ce::validateCreation);assertDoesNotThrow(ce::validate);ce.setModelSpecifications(null);
  ce.setEffectiveDate(LocalDate.of(2028,1,1));assertEquals("CE生效日期必须等于批准日期",assertThrows(ServiceException.class,ce::validateCreation).getMessage());ce.setEffectiveDate(ce.getApprovalDate());
  ce.setChangeDescription("变更内容");assertThrows(ServiceException.class,ce::validateCreation);
  var domestic=base("DOMESTIC");domestic.setCertificateStatus(null);domestic.setCertificateNo("CN-1");domestic.setFirstObtainedDate(LocalDate.of(2025,1,1));domestic.setEffectiveDate(LocalDate.of(2025,1,2));domestic.setExpiryDate(LocalDate.of(2030,1,1));
  domestic.setProjectCode("CUSTOMER-CN");domestic.setApprovalDate(LocalDate.of(2025,1,1));assertDoesNotThrow(domestic::validateCreation);
  domestic.setApprovalDate(null);assertEquals("国内首次获批日期必填",assertThrows(ServiceException.class,domestic::validateCreation).getMessage());assertDoesNotThrow(domestic::validate);
  domestic.setApprovalDate(LocalDate.of(2025,1,1));assertDoesNotThrow(domestic::validateCreation);assertEquals(LocalDate.of(2029,12,31),domestic.getExpiryDate());domestic.setChangeDescription("变更内容");assertThrows(ServiceException.class,domestic::validateCreation);assertDoesNotThrow(domestic::validate);
  var fda=base("FDA");fda.setSubmissionType("PMA");fda.setKpNumber("P001");fda.setCustomerHeld(false);fda.setApprovalLetterStatus("VALID");fda.setFactoryRegistrationStatus("ACTIVE");fda.setApprovalDate(LocalDate.of(2025,1,1));
  assertDoesNotThrow(fda::validateCreation);fda.setChangeDescription("变更内容");assertThrows(ServiceException.class,fda::validateCreation);assertDoesNotThrow(fda::validate);
 }
 @Test void fdaHasNoInventedEffectiveOrExpiryDates(){
  var facts=base("FDA");facts.setSubmissionType("TRADITIONAL_510K");facts.setKpNumber("K001");facts.setCustomerHeld(true);facts.setCustomerTradeName("客户甲");facts.setCertificateHolder("Customer A");
  facts.setApprovalLetterStatus("VALID");facts.setFactoryRegistrationStatus("ACTIVE");facts.setCertificateHolder("Customer A");
  assertDoesNotThrow(facts::validate);var saved=DccRegistrationCertificateFacts.parse(facts.toJson());
  assertNull(saved.getEffectiveDate());assertNull(saved.getExpiryDate());assertEquals("Customer A",saved.getCertificateHolder());
 }
 @Test void fdaCustomerRequiresBothNameAndHolderAndClearsBothWhenDisabled(){
  var facts=base("FDA");facts.setSubmissionType("TRADITIONAL_510K");facts.setKpNumber("K001");facts.setApprovalLetterStatus("VALID");facts.setCustomerHeld(true);facts.setCustomerTradeName("客户甲");
  facts.setCustomerTradeName(null);assertEquals("客户持证时请填写客户商品名",assertThrows(ServiceException.class,facts::validateCreation).getMessage());
  facts.setCustomerTradeName("客户甲");facts.setCertificateHolder("  ");
  assertTrue(assertThrows(ServiceException.class,facts::validateCreation).getMessage().contains("持证主体"));
  facts.setCertificateHolder(" 510(k) holder ");assertDoesNotThrow(facts::validateCreation);
  assertEquals("510(k) holder",DccRegistrationCertificateFacts.parse(facts.toJson()).getCertificateHolder());
  assertEquals("客户甲",DccRegistrationCertificateFacts.parse(facts.toJson()).getCustomerTradeName());
  facts.setCustomerHeld(false);facts.validateCreation();
  assertNull(facts.getCertificateHolder());assertNull(facts.getCustomerName());assertNull(facts.getCustomerTradeName());
 }
 @Test void pmaStillRequiresCustomerNameAndHolderWhile510kUsesCustomerTradeName() {
  var facts=base("FDA");facts.setSubmissionType("PMA");facts.setKpNumber("P001");facts.setApprovalLetterStatus("VALID");facts.setCustomerHeld(true);
  assertEquals("客户持证时请填写客户名称",assertThrows(ServiceException.class,facts::validateCreation).getMessage());
  facts.setCustomerName("客户甲");assertTrue(assertThrows(ServiceException.class,facts::validateCreation).getMessage().contains("持证主体"));
  facts.setCertificateHolder("Customer holder");assertDoesNotThrow(facts::validateCreation);
  assertEquals("客户甲",facts.getCustomerName());assertNull(facts.getCustomerTradeName());
  facts.setCustomerHeld(false);assertDoesNotThrow(facts::validateCreation);assertNull(facts.getCustomerName());assertNull(facts.getCertificateHolder());
 }
 @Test void ceRevisionNumberAndIssueDateAreIndependentlyOptional(){
  var facts=base("CE");facts.setFirstObtainedDate(LocalDate.of(2020,1,1));facts.setExpiryDate(LocalDate.of(2030,1,1));var first=new DccRegistrationCertificateFacts.CeCertificate();first.setRevision("Rev.0");
  var second=new DccRegistrationCertificateFacts.CeCertificate();second.setRevision("Rev.1");second.setIssueDate(LocalDate.of(2026,10,30));facts.setCeCertificates(List.of(first,second));
  assertDoesNotThrow(facts::validate);second.setRevision("Rev.0");assertDoesNotThrow(facts::validate);
 }
 @Test void dateOrderAndUntrustedLinksAreRejected(){
  var facts=base("DOMESTIC");facts.setCertificateNo("CERT-01");facts.setFirstObtainedDate(LocalDate.of(2026,1,1));facts.setEffectiveDate(LocalDate.of(2026,2,1));facts.setExpiryDate(LocalDate.of(2027,2,1));
  assertDoesNotThrow(facts::validate);facts.setRegistrationLink("javascript:alert(1)");assertThrows(ServiceException.class,facts::validate);
  facts.setRegistrationLink("https://example.test/certificate");facts.setExpiryDate(facts.getEffectiveDate());assertThrows(ServiceException.class,facts::validate);
 }
 @Test void datesSerializeAsIsoStringsForSqlFiltering(){
  var f=base("CE");f.setExpiryDate(LocalDate.of(2030,1,1));var ce=new DccRegistrationCertificateFacts.CeCertificate();ce.setRevision("Rev.1");ce.setIssueDate(LocalDate.of(2026,10,30));f.setCeCertificates(List.of(ce));
  var json=f.toJson();assertTrue(json.contains("\"expiryDate\":\"2030-01-01\""));assertTrue(json.contains("\"issueDate\":\"2026-10-30\""));assertEquals(f.getExpiryDate(),DccRegistrationCertificateFacts.parse(json).getExpiryDate());
 }
 @Test void ceInitialDateIsOptionalAndModelEntriesAreExplicitDistinctFacts(){
  var f=base("CE");f.setExpiryDate(LocalDate.of(2030,1,1));
  assertDoesNotThrow(f::validate);
  assertNull(f.getFirstObtainedDate());
  f.setFirstObtainedDate(LocalDate.of(2020,1,1));f.setModelSpecifications(List.of(" A ","B"));
  assertDoesNotThrow(f::validate);assertEquals(List.of("A","B"),f.getModelSpecifications());
  assertNull(f.getEffectiveDate());assertNull(f.getCeCertificates());
  f.setModelSpecifications(List.of("A"," A "));assertThrows(ServiceException.class,f::validate);
  f.setModelSpecifications(List.of(" "));assertThrows(ServiceException.class,f::validate);
 }
 @Test void fdaRejectsHiddenDomesticDates(){var f=base("FDA");f.setExpiryDate(LocalDate.of(2020,1,1));assertThrows(ServiceException.class,f::validate);assertFalse(f.isExpired(LocalDate.now()));}
 @Test void missingMigrationIsAnError(){assertThrows(ServiceException.class,()->DccRegistrationCertificateFacts.parse(null));assertThrows(ServiceException.class,()->DccRegistrationCertificateFacts.parse(""));}
 @Test void otherDomesticProjectCodeIsAnIndependentStatedFact(){
  var f=base("DOMESTIC");f.setCertificateNo("OTHER001");f.setFirstObtainedDate(LocalDate.of(2026,1,1));f.setEffectiveDate(LocalDate.of(2026,2,1));f.setExpiryDate(LocalDate.of(2028,2,1));f.setProjectCode("CUSTOMER-PRJ-01");
  assertDoesNotThrow(f::validate);assertEquals("CUSTOMER-PRJ-01",DccRegistrationCertificateFacts.parse(f.toJson()).getProjectCode());
  f.setProjectCode(null);assertDoesNotThrow(f::validate);
 }
 @Test void textLimitsAcceptBoundaryAndReportTheOffendingField() {
  var facts=base("CE");facts.setExpiryDate(LocalDate.of(2030,1,1));
  facts.setCertificateNo("字".repeat(128));facts.setClassification("字".repeat(64));facts.setRemark("字".repeat(1024));
  assertDoesNotThrow(facts::validate);
  facts.setCertificateNo("字".repeat(129));assertEquals("注册证号长度不能超过128个字符",assertThrows(ServiceException.class,facts::validate).getMessage());facts.setCertificateNo(null);
  facts.setClassification("字".repeat(65));assertEquals("产品分类长度不能超过64个字符",assertThrows(ServiceException.class,facts::validate).getMessage());facts.setClassification("II");
  facts.setRemark("字".repeat(1025));assertEquals("备注长度不能超过1024个字符",assertThrows(ServiceException.class,facts::validate).getMessage());
 }
 @Test void validatesEveryCeCertificateNumberBeforeProjection() {
  var facts=base("CE");facts.setExpiryDate(LocalDate.of(2030,1,1));
  var first=new DccRegistrationCertificateFacts.CeCertificate();first.setRevision("Rev.0");first.setCertificateNo("字".repeat(128));
  var last=new DccRegistrationCertificateFacts.CeCertificate();last.setRevision("Rev.1");last.setCertificateNo("VALID");facts.setCeCertificates(List.of(first,last));
  assertDoesNotThrow(facts::validate);first.setCertificateNo("字".repeat(129));
  assertEquals("CE证书编号长度不能超过128个字符",assertThrows(ServiceException.class,facts::validate).getMessage());
 }
 @Test void changedApprovalOrModelsRequireFreshDescriptionWhileStatusDoesNot() {
  var fda=base("FDA");fda.setSubmissionType("PMA");fda.setCustomerHeld(false);fda.setApprovalLetterStatus("VALID");fda.setFactoryRegistrationStatus("ACTIVE");fda.setKpNumber("P1");fda.setChangeDescription("历史说明");
  var changed=DccRegistrationCertificateFacts.parse(fda.toJson());changed.setFactoryRegistrationStatus("INACTIVE");assertDoesNotThrow(()->changed.validateChangeFrom(fda));
  changed.setKpNumber("P2");assertThrows(ServiceException.class,()->changed.validateChangeFrom(fda));changed.setChangeDescription("新P号替代原批准信息");assertDoesNotThrow(()->changed.validateChangeFrom(fda));
  var ce=base("CE");ce.setExpiryDate(LocalDate.of(2030,1,1));ce.setChangeDescription("历史调整");
  var models=DccRegistrationCertificateFacts.parse(ce.toJson());models.setModelSpecifications(List.of("A"));assertThrows(ServiceException.class,()->models.validateChangeFrom(ce));models.setChangeDescription("本次增加A型号");assertDoesNotThrow(()->models.validateChangeFrom(ce));
  models.setOtherContentDescription("其他内容");assertEquals("其他内容",DccRegistrationCertificateFacts.parse(models.toJson()).getOtherContentDescription());
 }
 private static void ceCreationFields(DccRegistrationCertificateFacts f) {
  f.setProductNameEn("Test device");f.setNotifiedBodyCode("0123");
  var first=new DccRegistrationCertificateFacts.CeCertificate();first.setCertificateNo("CE-1");
  if("Class III".equals(f.getClassification())){
   first.setCertificateType("EU_QMS");var second=new DccRegistrationCertificateFacts.CeCertificate();
   second.setCertificateType("EU_TD");second.setCertificateNo("CE-2");f.setCeCertificates(List.of(first,second));
  }else f.setCeCertificates(List.of(first));
 }
 private static DccRegistrationCertificateFacts base(String type){var f=new DccRegistrationCertificateFacts();f.setCertificateType(type);f.setOwnProduct(false);f.setClassification("DOMESTIC".equals(type) ? "第二类" : "CE".equals(type) ? "Class IIa" : "Class II");if(!"FDA".equals(type))f.setCertificateStatus("VALID");else{f.setProductNameEn("Test device");f.setProductCode("ABC");f.setApprovalDate(LocalDate.of(2026,1,1));f.setTradeName("无");f.setSubmissionType("EXEMPT");f.setRegulationCode("21 CFR 870.1330");f.setListingNumber("D498215");f.setListingDate(LocalDate.of(2026,1,1));f.setCustomerHeld(false);f.setFactoryRegistrationStatus("ACTIVE");}return f;}
}
