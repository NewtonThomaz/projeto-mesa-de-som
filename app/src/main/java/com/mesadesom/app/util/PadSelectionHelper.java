package com.mesadesom.app.util;

import java.util.Collection;
import java.util.Set;

public final class PadSelectionHelper {
    private PadSelectionHelper() {
    }

    public static <T> boolean toggle(Set<T> selectedIds, T id) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id);
            return false;
        }
        selectedIds.add(id);
        return true;
    }

    public static <T> boolean areAllSelected(Set<T> selectedIds, Collection<T> visibleIds) {
        if (visibleIds == null || visibleIds.isEmpty()) {
            return false;
        }
        for (T id : visibleIds) {
            if (!selectedIds.contains(id)) {
                return false;
            }
        }
        return true;
    }

    public static <T> void toggleSelectAllVisible(Set<T> selectedIds, Collection<T> visibleIds) {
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
