package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionNormalizationTest {

    @Test
    fun `sub version numbers group under their base version`() {
        assertEquals("maimai", normalizeVersion("10002"))
        assertEquals("maimai PLUS", normalizeVersion("11007"))
        assertEquals("GreeN", normalizeVersion("12009"))
        assertEquals("舞萌DX", normalizeVersion("20106"))
        assertEquals("舞萌DX 2024", normalizeVersion("24511"))
        assertEquals("舞萌DX 2025", normalizeVersion("25008"))
        assertEquals("舞萌DX 2026", normalizeVersion("25506"))
        assertEquals("舞萌DX 2026", normalizeVersion("25599"))
        // 未来新版本基础号未知时保持原样，避免被误并进 2026。
        assertEquals("26000", normalizeVersion("26000"))
    }

    @Test
    fun `lxns version titles are kept in national server naming`() {
        assertEquals("GreeN", normalizeVersion("GreeN"))
        assertEquals("MiLK PLUS", normalizeVersion("MiLK PLUS"))
        assertEquals("FiNALE", normalizeVersion("FiNALE"))
        assertEquals("舞萌DX", normalizeVersion("舞萌DX"))
        assertEquals("舞萌DX 2021", normalizeVersion("舞萌DX 2021"))
        assertEquals("舞萌DX 2026", normalizeVersion("舞萌DX 2026"))
    }

    @Test
    fun `legacy japanese names are converted to national server naming`() {
        assertEquals("GreeN", normalizeVersion("maimai GreeN"))
        assertEquals("MiLK PLUS", normalizeVersion("maimai MiLK PLUS"))
        assertEquals("FiNALE", normalizeVersion("maimai FiNALE"))
        assertEquals("舞萌DX 2021", normalizeVersion("maimai でらっくす Splash"))
        assertEquals("舞萌DX 2022", normalizeVersion("maimai でらっくす UNiVERSE PLUS"))
        assertEquals("舞萌DX 2024", normalizeVersion("maimai でらっくす BUDDiES"))
        assertEquals("舞萌DX 2026", normalizeVersion("maimai でらっくす PRiSM PLUS"))
    }

    @Test
    fun `dx era detection follows national server naming`() {
        assertTrue(isDxEraVersion("舞萌DX"))
        assertTrue(isDxEraVersion("舞萌DX 2021"))
        assertTrue(isDxEraVersion("maimai でらっくす PRiSM"))
        assertFalse(isDxEraVersion("FiNALE"))
        assertFalse(isDxEraVersion("MiLK PLUS"))
    }

    @Test
    fun `compact version labels keep meaningful prefixes`() {
        assertEquals("maimai", shortVersionLabel("maimai"))
        assertEquals("maimai+", shortVersionLabel("maimai PLUS"))
        assertEquals("GreeN+", shortVersionLabel("GreeN PLUS"))
        assertEquals("舞萌DX", shortVersionLabel("舞萌DX"))
        assertEquals("舞萌DX 2026", shortVersionLabel("舞萌DX 2026"))
    }
}
