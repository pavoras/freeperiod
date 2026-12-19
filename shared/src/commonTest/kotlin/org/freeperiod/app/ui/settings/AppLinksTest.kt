package org.freeperiod.app.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLinksTest {
    // The policy lives on the project's own GitHub Pages site; tools/check.ps1 blocks the old placeholder domain.
    @Test fun privacyLinkPointsToTheProjectSite() {
        assertEquals("https://pavoras.github.io/freeperiod/privacy/", AppLinks.PRIVACY_URL)
    }
}
