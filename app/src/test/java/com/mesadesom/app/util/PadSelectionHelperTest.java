package com.mesadesom.app.util;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PadSelectionHelperTest {

    @Test
    public void toggleAddsAndRemovesPadId() {
        Set<Long> selected = new LinkedHashSet<>();

        assertTrue(PadSelectionHelper.toggle(selected, 10L));
        assertTrue(selected.contains(10L));
        assertEquals(1, selected.size());

        assertFalse(PadSelectionHelper.toggle(selected, 10L));
        assertTrue(selected.isEmpty());
    }

    @Test
    public void toggleSelectAllVisibleMarksAllThenClearsOnlyVisible() {
        Set<Long> selected = new LinkedHashSet<>();
        selected.add(99L); // Selecionado em outra categoria/filtro
        List<Long> visible = Arrays.asList(1L, 2L, 3L);

        assertFalse(PadSelectionHelper.areAllSelected(selected, visible));

        PadSelectionHelper.toggleSelectAllVisible(selected, visible);
        assertTrue(PadSelectionHelper.areAllSelected(selected, visible));
        assertEquals(4, selected.size());

        PadSelectionHelper.toggleSelectAllVisible(selected, visible);
        assertFalse(PadSelectionHelper.areAllSelected(selected, visible));
        assertEquals(1, selected.size());
        assertTrue(selected.contains(99L));
    }

    @Test
    public void emptyVisibleListIsNotConsideredAllSelected() {
        Set<Long> selected = new LinkedHashSet<>();
        selected.add(1L);
        assertFalse(PadSelectionHelper.areAllSelected(selected, Collections.emptyList()));
        PadSelectionHelper.toggleSelectAllVisible(selected, Collections.emptyList());
        assertEquals(1, selected.size());
    }

    @Test
    public void worksWithStringIdsForAcervoBatchSelection() {
        Set<String> selected = new LinkedHashSet<>();
        List<String> cornetas = Arrays.asList("corneta_001", "corneta_002", "corneta_003");

        assertTrue(PadSelectionHelper.toggle(selected, "cancao_001"));
        PadSelectionHelper.toggleSelectAllVisible(selected, cornetas);
        assertTrue(PadSelectionHelper.areAllSelected(selected, cornetas));
        assertEquals(4, selected.size());

        PadSelectionHelper.toggleSelectAllVisible(selected, cornetas);
        assertEquals(1, selected.size());
        assertTrue(selected.contains("cancao_001"));
    }
}
