package com.daejeontransit.app

import com.daejeontransit.app.data.isNewerVersion
import com.daejeontransit.app.data.parseReleaseVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test fun `버전은 글자가 아니라 숫자로 비교한다`() {
        assertTrue(isNewerVersion("1.0.18", "1.0.9"))
        assertTrue(isNewerVersion("1.1.0", "1.0.99"))
        assertFalse(isNewerVersion("1.0.18", "1.0.18"))
        assertFalse(isNewerVersion("1.0.17", "1.0.18"))
        assertFalse(isNewerVersion("이상한 값", "1.0.18"))
    }

    @Test fun `나루 릴리스 주소에서만 버전을 읽는다`() {
        assertEquals("1.0.18", parseReleaseVersion("https://github.com/JiNS03/Naru/releases/tag/v1.0.18"))
        listOf(
            null, "", "https://github.com/JiNS03/Naru/releases",
            "https://evil.example/JiNS03/Naru/releases/tag/v9.9.9",
            "http://github.com/JiNS03/Naru/releases/tag/v9.9.9",
            "https://github.com/JiNS03/Naru/releases/tag/v9.9.9/../x",
            "https://github.com/JiNS03/Naru/releases/tag/v1.0.18-beta",
        ).forEach { assertNull(it, parseReleaseVersion(it)) }
    }
}
