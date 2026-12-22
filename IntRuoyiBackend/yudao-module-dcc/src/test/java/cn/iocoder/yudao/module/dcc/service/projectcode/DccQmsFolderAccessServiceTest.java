package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Folder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DccQmsFolderAccessServiceTest {
    @Test void onlyPathsFromAnActiveProjectRootCanConferAccess() {
        var scope = DccQmsFolderAccessService.expand(1L, 7L, Set.of(2L, 3L, 5L, 6L, 8L), List.of(
                new Folder(1L, 7L, 0L, "root"),
                new Folder(2L, 7L, 1L, "granted"),
                new Folder(3L, 7L, 2L, "nested grant"),
                new Folder(4L, 7L, 3L, "new child"),
                new Folder(5L, 7L, 90L, "orphan"),
                new Folder(6L, 7L, 7L, "cycle"),
                new Folder(7L, 7L, 6L, "cycle"),
                new Folder(8L, 8L, 2L, "foreign project"),
                new Folder(9L, 7L, 1L, "sibling")));
        assertEquals(Set.of(1L,2L,3L,4L), scope.visibleIds());
        assertEquals(Set.of(2L,3L,4L), scope.downloadIds());
    }

    @Test void directChildGrantSurvivesRevokingItsParentButDoesNotExposeSibling() {
        var folders = List.of(new Folder(1L, 7L, 0L, "root"), new Folder(2L, 7L, 1L, "child"),
                new Folder(3L, 7L, 1L, "sibling"));
        var parent = DccQmsFolderAccessService.expand(1L, 7L, Set.of(1L, 2L), folders);
        assertEquals(Set.of(1L,2L,3L), parent.downloadIds());
        var child = DccQmsFolderAccessService.expand(1L, 7L, Set.of(2L), folders);
        assertEquals(Set.of(1L,2L), child.visibleIds());
        assertEquals(Set.of(2L), child.downloadIds());
    }
}
