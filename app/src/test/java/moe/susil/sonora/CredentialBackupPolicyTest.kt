package moe.susil.sonora

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class CredentialBackupPolicyTest {

    private fun rules(path: String): Element =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/res/xml/$path"))
            .documentElement

    private fun sharedPreferenceExclusions(root: Element): Set<String> {
        val excludes = root.getElementsByTagName("exclude")
        return (0 until excludes.length).mapNotNull { index ->
            val exclusion = excludes.item(index) as Element
            exclusion.getAttribute("path").takeIf { exclusion.getAttribute("domain") == "sharedpref" }
        }.toSet()
    }

    /** Credential stores, legacy plaintext fallbacks and device-bound session state. */
    private val excluded = setOf(
        "sonora_auth.xml",
        "sonora_auth_plain.xml",
        "sonora_sources.xml",
        "sonora_sources_plain.xml",
        "bitchord_tester.xml",
        "bitchord_tester_secure.xml",
        "bitchord_addon_auth.xml",
        "bitchord_addon_auth_secure.xml",
        "sonora_listen_together.xml",
        "sonora_party_secret.xml",
        "sonora_party_secret_plain.xml",
        "sonora_drive_backup.xml",
        "sonora_recognition_history.xml",
        "sonora_recognition_provider.xml",
    )

    private fun extractionSection(name: String): Element =
        rules("data_extraction_rules.xml").getElementsByTagName(name).item(0) as Element

    private fun assertCredentialExclusions(section: Element, label: String) {
        val actual = sharedPreferenceExclusions(section)
        excluded.forEach { name -> assertTrue("$name missing from $label", name in actual) }
    }

    @Test
    fun `credentials are excluded from legacy Android backup`() {
        assertCredentialExclusions(rules("backup_rules.xml"), "backup_rules")
    }

    @Test
    fun `credentials are excluded from Android cloud backup`() {
        assertCredentialExclusions(extractionSection("cloud-backup"), "cloud-backup")
    }

    @Test
    fun `credentials are excluded independently from Android device transfer`() {
        assertCredentialExclusions(extractionSection("device-transfer"), "device-transfer")
    }

    @Test
    fun `settings stay in backup now that their credentials live in AuthStore`() {
        // AppSettings moves credentials to AuthStore. Ordinary settings must
        // remain eligible for backup and device transfer.
        listOf(
            rules("backup_rules.xml"),
            extractionSection("cloud-backup"),
            extractionSection("device-transfer"),
        ).forEach { section ->
            assertFalse("sonora_settings.xml must stay eligible in ${section.tagName}",
                "sonora_settings.xml" in sharedPreferenceExclusions(section))
        }
    }
}
