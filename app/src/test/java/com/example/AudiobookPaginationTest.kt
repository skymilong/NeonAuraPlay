package com.example

import com.example.data.model.AudiobookPagination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookPaginationTest {

    @Test
    fun segmentSizeSwitchesAtThousandBoundary() {
        assertEquals(50, AudiobookPagination.segmentSizeForTotal(1))
        assertEquals(50, AudiobookPagination.segmentSizeForTotal(500))
        assertEquals(50, AudiobookPagination.segmentSizeForTotal(1000))
        assertEquals(100, AudiobookPagination.segmentSizeForTotal(1001))
        assertEquals(100, AudiobookPagination.segmentSizeForTotal(4235))
    }

    @Test
    fun buildSegmentsFor500EpisodesProducesTenSegmentsOf50() {
        val segments = AudiobookPagination.buildSegments(500)
        assertEquals(10, segments.size)
        assertEquals("1-50", segments.first().label)
        assertEquals(0, segments.first().startOffset)
        assertEquals(50, segments.first().count)
        assertEquals("451-500", segments.last().label)
        assertEquals(450, segments.last().startOffset)
        assertEquals(50, segments.last().count)
    }

    @Test
    fun buildSegmentsFor4235EpisodesProducesFortyThreeSegmentsOf100() {
        val segments = AudiobookPagination.buildSegments(4235)
        assertEquals(43, segments.size)
        assertEquals("1-100", segments.first().label)
        assertEquals(0, segments.first().startOffset)
        assertEquals(100, segments.first().count)
        assertEquals("3901-4000", segments[39].label)
        assertEquals(3900, segments[39].startOffset)
        assertEquals(100, segments[39].count)
        assertEquals("4201-4235", segments.last().label)
        assertEquals(4200, segments.last().startOffset)
        assertEquals(35, segments.last().count)
    }

    @Test
    fun buildSegmentsForZeroOrNegativeIsEmpty() {
        assertTrue(AudiobookPagination.buildSegments(0).isEmpty())
        assertTrue(AudiobookPagination.buildSegments(-12).isEmpty())
    }

    @Test
    fun displayNumberAndAscendingIndexWorkForBothSortOrders() {
        // Ascending: segment starting at 200, item 57 -> episode 258, 0-based ascending index 257
        assertEquals(
            258,
            AudiobookPagination.displayEpisodeNumber(
                segmentStartOffset = 200,
                indexInSegment = 57,
                totalEpisodes = 500,
                sortAscending = true
            )
        )
        assertEquals(
            257,
            AudiobookPagination.ascendingIndexForSegmentItem(
                segmentStartOffset = 200,
                indexInSegment = 57,
                totalEpisodes = 500,
                sortAscending = true
            )
        )

        // Descending: first segment (startOffset=0), item 1 in 500-episode book -> episode 499, ascending index 498
        assertEquals(
            499,
            AudiobookPagination.displayEpisodeNumber(
                segmentStartOffset = 0,
                indexInSegment = 1,
                totalEpisodes = 500,
                sortAscending = false
            )
        )
        assertEquals(
            498,
            AudiobookPagination.ascendingIndexForSegmentItem(
                segmentStartOffset = 0,
                indexInSegment = 1,
                totalEpisodes = 500,
                sortAscending = false
            )
        )
    }

    @Test
    fun extractEpisodeNumberHintParsesNumericAndChinesePatterns() {
        assertEquals(258, AudiobookPagination.extractEpisodeNumberHint("258"))
        assertEquals(258, AudiobookPagination.extractEpisodeNumberHint("第258集"))
        assertEquals(3500, AudiobookPagination.extractEpisodeNumberHint("第 3500 章"))
        assertEquals(12, AudiobookPagination.extractEpisodeNumberHint("12回"))
        assertNull(AudiobookPagination.extractEpisodeNumberHint("0"))
        assertNull(AudiobookPagination.extractEpisodeNumberHint("千里之外"))
        assertNull(AudiobookPagination.extractEpisodeNumberHint("   "))
    }
}
