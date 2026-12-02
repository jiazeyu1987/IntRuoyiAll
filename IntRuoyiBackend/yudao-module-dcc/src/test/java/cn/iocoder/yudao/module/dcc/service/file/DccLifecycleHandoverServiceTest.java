package cn.iocoder.yudao.module.dcc.service.file;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DccLifecycleHandoverServiceTest {
 @Test void pendingDelegationCannotBeTransferred() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_MATRIX_APPROVAL");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("MATRIX_APPROVAL");
  when(task.getDelegationState()).thenReturn(org.flowable.task.api.DelegationState.PENDING);
  assertEquals("任务正在委派，请先完成委派处理",DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void onlySelectedDepartmentObligationChanges() {
  assertEquals("3,7,9",DccLifecycleHandoverService.replaceAt("3,3,9",3L,7L,1));
  assertThrows(IllegalStateException.class,()->DccLifecycleHandoverService.replaceAt("3,9",3L,7L,1));
 }
 @Test void preservesSeparateDepartmentObligations() {
  assertEquals("7,7,9",DccLifecycleHandoverService.replace("3,3,9",3L,7L));
 }
 @Test void failsWhenOriginalPersonMissingRatherThanInventingMembership() {
  assertThrows(IllegalStateException.class,()->DccLifecycleHandoverService.replace("9",3L,7L));
 }
 @Test void completedStageCannotBeTransferred() {
  var file=new DccControlledFileDO(); file.setStatus("APPROVED");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("MATRIX_APPROVAL");
  assertNotNull(DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void externalDocumentControlReviewIsSupported() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_DOC_CONTROL_REVIEW");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("DOC_CONTROL_REVIEW");
  assertNull(DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void runtimeSnapshotKeepsUnrelatedPeople() {
  assertEquals(java.util.List.of(7L,9L),DccLifecycleHandoverService.replaceMembers(java.util.List.of(3L,9L),3L,7L));
 }
 @Test void reworkIsNotAnApprovalHandover() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_APPLICANT_REWORK");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("APPLICANT_REWORK");
  assertNotNull(DccLifecycleHandoverService.blocker(file,task));
 }
}
