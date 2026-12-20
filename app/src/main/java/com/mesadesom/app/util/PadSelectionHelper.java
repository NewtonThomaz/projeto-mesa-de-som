package com.mesadesom.app.util;

import java.util.Collection;
import java.util.Set;

public final class PadSelectionHelper {
    private PadSelectionHelper() {
    }

    public static boolean toggle(Set<Long> selectedIds, long id) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id);
            return false;
        }
        selectedIds.add(id);
        return true;
    }

    public static boolean areAllSelected(Set<Long> selectedIds, Collection<Long> visibleIds) {
        if (visibleIds == null || visibleIds.isEmpty()) {
            return false;
        }
        for (Long id : visibleIds) {
            if (!selectedIds.contains(id)) {
                return false;
            }
        }
        return true;
    }

    public static void toggleSelectAllVisible(Set<Long> selectedIds, Collection<Long> visibleIds) {
        if (visibleIds == null || visibleIds.isEmpty()) {
            return;
        }
        if (areAllSelected(selectedIds, visibleIds)) {
            selectedIds.removeAll(visibleIds);
        } else {
            selectedIds.addAll(visibleIds);
        }
    }
}
