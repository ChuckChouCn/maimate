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
        assertEquals("舞萌DX 2027", normalizeVersion("26000"))
        assertEquals("舞萌DX 2027", normalizeVersion("26006"))
        // 未来新版本基础号未知时保持原样，避免被误并进上一个版本。
        assertEquals("27000", normalizeVersion("27000"))
    }

    @Test
    fun `lxns genre names are normalized to national server labels`() {
        assertEquals("舞萌", normalizeGenre("maimai"))
        assertEquals("流行&动漫", normalizeGenre("POPSアニメ"))
        assertEquals("niconico & VOCALOID", normalizeGenre("niconicoボーカロイド"))
        assertEquals("东方Project", normalizeGenre("東方Project"))
        assertEquals("其他游戏", normalizeGenre("ゲームバラエティ"))
        assertEquals("音击&中二节奏", normalizeGenre("オンゲキCHUNITHM"))
        assertEquals("舞萌", normalizeGenre("舞萌"))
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
        assertEquals("舞萌DX 2027", normalizeVersion("maimai でらっくす CiRCLE"))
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
        assertEquals("舞萌DX 2027", shortVersionLabel("舞萌DX 2027"))
    }
}
