package cn.iocoder.yudao.module.dcc.service.category;

import cn.iocoder.yudao.module.dcc.controller.admin.category.vo.DccCategoryDirectoryBindingSaveReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.category.vo.DccFileCategorySaveReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccCategoryDirectoryBindingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO;

import java.util.List;
import java.util.Map;

public interface DccFileCategoryAdminService {
    Long createCategory(DccFileCategorySaveReqVO reqVO);
    void updateCategory(DccFileCategorySaveReqVO reqVO);
    void disableCategory(Long id);
    void deleteCategory(Long id);
    /** 删除未被业务使用的类别及其配套配置，与文件类型删除处于同一事务。 */
    void deleteUnusedConfiguration(Long id);
    DccFileCategoryDO getCategory(Long id);
    /** Returns only categories with an explicit valid approval source; never repairs unknown stored values. */
    List<DccFileCategoryDO> getCategoryList();
    Map<Long, Long> getCategoryDirectoryBindingMap();
    DccCategoryDirectoryBindingDO bindDirectory(Long categoryId, DccCategoryDirectoryBindingSaveReqVO reqVO);
}
