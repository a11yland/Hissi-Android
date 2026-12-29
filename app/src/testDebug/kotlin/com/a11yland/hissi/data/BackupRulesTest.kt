package com.a11yland.hissi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

// Auto Backup (FR4a) keeps exactly the favorites DataStore. The rules name the
// file by path, so a rename of FAVORITES_DATASTORE_NAME fails here instead of
// silently dropping the favorites from backups.
@RunWith(AndroidJUnit4::class)
class BackupRulesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val expectedPath = "datastore/$FAVORITES_DATASTORE_NAME.preferences_pb"

    // One entry per <include> with its enclosing section; the caller also
    // gets the number of <exclude> elements.
    private data class Rule(val section: String, val domain: String?, val path: String?)

    private fun rules(resId: Int): Pair<List<Rule>, Int> {
        val parser = context.resources.getXml(resId)
        val includes = mutableListOf<Rule>()
        var excludes = 0
        val sections = ArrayDeque<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "cloud-backup", "device-transfer", "full-backup-content" -> sections.addLast(parser.name)
                    "include" -> includes += Rule(
                        section = sections.lastOrNull().orEmpty(),
                        domain = parser.getAttributeValue(null, "domain"),
                        path = parser.getAttributeValue(null, "path"),
                    )
                    "exclude" -> excludes++
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "cloud-backup", "device-transfer", "full-backup-content" -> sections.removeLast()
                }
            }
            event = parser.next()
        }
        return includes to excludes
    }

    @Test
    fun fullBackupContentKeepsOnlyTheFavoritesFile() {
        val (includes, excludes) = rules(R.xml.backup_rules)
        assertEquals(listOf(Rule("full-backup-content", "file", expectedPath)), includes)
        assertEquals(0, excludes)
    }

    @Test
    fun dataExtractionRulesKeepOnlyTheFavoritesFileInBackupAndTransfer() {
        val (includes, excludes) = rules(R.xml.data_extraction_rules)
        assertEquals(
            listOf(
                Rule("cloud-backup", "file", expectedPath),
                Rule("device-transfer", "file", expectedPath),
            ),
            includes,
        )
        assertEquals(0, excludes)
    }
}
