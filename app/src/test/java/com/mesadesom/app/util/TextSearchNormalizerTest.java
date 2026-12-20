package com.mesadesom.app.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TextSearchNormalizerTest {

    @Test
    public void normalizesAccentsAndCase() {
        assertEquals("cancao do exercito", TextSearchNormalizer.normalize("  Canção do   Exército "));
        assertEquals("toques de corneta", TextSearchNormalizer.normalize("TOQUES DE CORNETA"));
        assertEquals("", TextSearchNormalizer.normalize(null));
    }

    @Test
    public void matchesQueriesWithoutAccents() {
        assertTrue(TextSearchNormalizer.matches("cancao", "Canção do Exército", "Canções"));
        assertTrue(TextSearchNormalizer.matches("exercito", "Canção do Exército", "Canções"));
        assertTrue(TextSearchNormalizer.matches("corneta", "Alto", "Toques de Corneta"));
        assertTrue(TextSearchNormalizer.matches("volver", "Meia Volta Volver (2)", "Toques de Corneta"));
        assertTrue(TextSearchNormalizer.matches("", "Qualquer Som"));
        assertFalse(TextSearchNormalizer.matches("hino", "Alto", "Toques de Corneta"));
    }
}
