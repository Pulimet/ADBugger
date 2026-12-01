package model

import kotlin.test.Test
import kotlin.test.assertEquals

class AppDataTest {
    @Test
    fun `parses SharedPreferences xml`() {
        val xml = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="user">a &amp; b</string>
                <boolean name="dark" value="true" />
                <int name="count" value="3" />
                <long name="ts" value="1700000000000" />
                <string name="empty"></string>
                <set name="tags">
                    <string>x</string>
                    <string>y</string>
                </set>
            </map>
        """.trimIndent()
        assertEquals(
            listOf(
                PrefEntry("user", "string", "a & b"),
                PrefEntry("dark", "boolean", "true"),
                PrefEntry("count", "int", "3"),
                PrefEntry("ts", "long", "1700000000000"),
                PrefEntry("empty", "string", ""),
                PrefEntry("tags", "set", "x, y"),
            ),
            AppData.parsePrefs(xml)
        )
    }

    @Test
    fun `lists files only and filters by suffix`() {
        val ls = listOf(
            "drwx------ 2 u0_a1 u0_a1 4096 2024-05-01 10:00 cache",
            "-rw------- 1 u0_a1 u0_a1 100 2024-05-01 10:00 a.xml",
            "-rw------- 1 u0_a1 u0_a1 100 2024-05-01 10:00 b.db",
        )
        assertEquals(listOf("a.xml"), AppData.fileNames(ls, ".xml"))
        assertEquals(listOf("a.xml", "b.db"), AppData.fileNames(ls))
        assertEquals("/data/data/p/databases", AppData.dir("p", "databases"))
    }
}
