package com.maimai.favpoc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectibleSourceBookTest {

    private val book = CollectibleSourceBook.fromJson(
        """
        {
          "format": "maimate-collectible-sources",
          "updatedAt": "2026-12-22T00:00:00Z",
          "cnVersion": "舞萌DX 2027（CiRCLE）",
          "areas": [
            {
              "id": "トリコロちほー",
              "name": "三色区域",
              "jpName": "トリコロちほー",
              "cnName": "三色区域",
              "status": "available",
              "openStart": "2026-12-16",
              "openEnd": "",
              "group": "舞萌DX 2027（CiRCLE）原创区域",
              "partners": ["maiぱっど"],
              "note": "国服当前开放",
              "itemCounts": {"icon": 2, "plate": 1, "frame": 1}
            },
            {
              "id": "Phigrosちほー",
              "name": "Phigros区域",
              "jpName": "Phigrosちほー",
              "cnName": "Phigros区域",
              "status": "limited",
              "openStart": "2026-11-11",
              "openEnd": "2027-02-02",
              "group": "活动区域",
              "partners": [],
              "note": "国服当前开放"
            },
            {
              "id": "ドラゴンちほー2",
              "name": "龙之区域2",
              "jpName": "ドラゴンちほー2",
              "cnName": "龙之区域2",
              "status": "ended",
              "group": "日服区域",
              "note": "国服当前不在开放列表"
            },
            {
              "id": "けものフレンズ2ちほー",
              "name": "けものフレンズ2ちほー",
              "jpName": "けものフレンズ2ちほー",
              "cnName": "",
              "status": "never_in_cn",
              "group": "从未在国服实装",
              "note": "maimai DX · 区域奖励曲已在日服下架"
            }
          ],
          "partners": [
            {
              "id": "ラズ（ツムギボシ）",
              "name": "ラズ（ツムギボシ）",
              "status": "available",
              "areaIds": ["トリコロちほー"]
            },
            {
              "id": "乙姫(すぷらっしゅ)",
              "name": "乙姫(すぷらっしゅ)",
              "status": "limited",
              "areaIds": ["Phigrosちほー"],
              "note": "限时伙伴"
            }
          ],
          "items": {
            "icon:101": {
              "status": "available",
              "refs": [{"type": "partner", "id": "ラズ（ツムギボシ）"}]
            },
            "plate:301": {
              "status": "limited",
              "endDate": "2027-02-02",
              "refs": [{"type": "area", "id": "Phigrosちほー"}, {"type": "partner", "id": "乙姫(すぷらっしゅ)"}]
            },
            "frame:100101": {
              "status": "ended",
              "refs": [{"type": "area", "id": "ドラゴンちほー2"}]
            },
            "icon:102": {"status": "unknown", "refs": []},
            "icon:103": {
              "status": "never_in_cn",
              "refs": [{"type": "partner", "id": "missing-partner"}]
            }
          }
        }
        """.trimIndent(),
    )

    @Test
    fun parsesAreasPartnersAndItems() {
        assertEquals("舞萌DX 2027（CiRCLE）", book.cnVersion)
        assertEquals(4, book.areas.size)
        assertEquals(2, book.partners.size)
        assertEquals(5, book.items.size)
        assertFalse(book.isEmpty)

        val area = book.area("トリコロちほー")
        assertNotNull(area)
        area!!
        assertEquals("三色区域", area.displayName)
        assertEquals("トリコロちほー", area.secondaryName)
        assertEquals(CollectibleAvailability.AVAILABLE, area.status)
        assertEquals(2, area.iconCount)
        assertEquals(1, area.count(CollectibleKind.PLATE))

        val partner = book.partner("ラズ（ツムギボシ）")
        assertNotNull(partner)
        partner!!
        assertEquals(CollectibleAvailability.AVAILABLE, partner.status)
        assertEquals(listOf("トリコロちほー"), partner.areaIds)
        assertEquals("限时伙伴", book.partner("乙姫(すぷらっしゅ)")?.note)
    }

    @Test
    fun sourceLookupAndAvailabilityFilterWork() {
        val available = book.sourceFor(CollectibleKind.ICON, 101)
        assertNotNull(available)
        available!!
        assertEquals(CollectibleAvailability.AVAILABLE, available.status)
        assertEquals(
            CollectibleSourceRef(CollectibleEntityType.PARTNER, "ラズ（ツムギボシ）"),
            available.refs.single(),
        )

        val limited = book.sourceFor(CollectibleKind.PLATE, 301)
        assertNotNull(limited)
        limited!!
        assertEquals("2027-02-02", limited.endDate)
        assertEquals(2, limited.refs.size)

        assertNull(book.sourceFor(CollectibleKind.FRAME, 999))

        assertTrue(book.matches(CollectibleKind.ICON, 101, CollectibleAvailabilityFilter.OBTAINABLE))
        assertTrue(book.matches(CollectibleKind.PLATE, 301, CollectibleAvailabilityFilter.OBTAINABLE))
        assertFalse(book.matches(CollectibleKind.FRAME, 100101, CollectibleAvailabilityFilter.OBTAINABLE))
        assertTrue(book.matches(CollectibleKind.FRAME, 100101, CollectibleAvailabilityFilter.ENDED))
        assertTrue(book.matches(CollectibleKind.ICON, 103, CollectibleAvailabilityFilter.NEVER_IN_CN))
        // Missing item source is conservatively treated as unknown.
        assertTrue(book.matches(CollectibleKind.ICON, 999, CollectibleAvailabilityFilter.UNKNOWN))
        assertFalse(book.matches(CollectibleKind.ICON, 999, CollectibleAvailabilityFilter.OBTAINABLE))

        val items = listOf(
            CollectibleItem(101, "A", "", "", ""),
            CollectibleItem(102, "B", "", "", ""),
            CollectibleItem(103, "C", "", "", ""),
        )
        val obtainable = book.filter(items, CollectibleKind.ICON, CollectibleAvailabilityFilter.OBTAINABLE)
        assertEquals(listOf(101), obtainable.map { it.id })
        val unknown = book.filter(items, CollectibleKind.ICON, CollectibleAvailabilityFilter.UNKNOWN)
        assertEquals(listOf(102), unknown.map { it.id })
        assertEquals(items, book.filter(items, CollectibleKind.ICON, CollectibleAvailabilityFilter.ALL))
    }

    @Test
    fun partnerNameLookupNormalizesWidth() {
        val partner = book.partnerByName("乙姫（すぷらっしゅ）")
        assertNotNull(partner)
        assertEquals("乙姫(すぷらっしゅ)", partner?.id)
        assertNull(book.partnerByName("存在しない"))
    }
}
