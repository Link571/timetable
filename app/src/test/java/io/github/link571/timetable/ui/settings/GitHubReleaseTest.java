package io.github.link571.timetable.ui.settings;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static io.github.link571.timetable.ui.settings.GitHubRelease.Status.*;

public class GitHubReleaseTest {
    @Test public void comparesVersionNumbersNumerically() {
        assertEquals(NEWER, GitHubRelease.compare("2.9.9", "v2.10.0").status);
        assertEquals(NEWER, GitHubRelease.compare("2.0.1", "2.0.2").status);
        assertEquals(CURRENT, GitHubRelease.compare("2.0.1", "v1.10.9").status);
    }

    @Test public void equivalentVersionsDoNotPrompt() {
        assertEquals(CURRENT, GitHubRelease.compare("2.0.1", "V2.0.1").status);
        assertEquals(CURRENT, GitHubRelease.compare("2.0.0", "v2.0").status);
    }

    @Test public void unrecognizedTagsCannotTriggerDownloads() {
        assertEquals(UNKNOWN_TAG, GitHubRelease.compare("2.0.1", "v3.0.0-beta").status);
        assertEquals(UNKNOWN_TAG, GitHubRelease.compare("2.0.1", "https://example.com").status);
    }
}
